package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.graphics.Outline
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.transition.Fade
import androidx.transition.Slide
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import androidx.transition.TransitionValues
import androidx.transition.Visibility
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Space
import java.lang.ref.WeakReference

/**
 * The pure arithmetic of [Carry], free of Android types so a JVM test can run it. Lengths are in pixels.
 */
object CarryMath {
    /** A rectangle in screen coordinates. */
    data class Box(
        val l: Float,
        val t: Float,
        val r: Float,
        val b: Float,
    )

    /** How long a mark stays the origin of the next popover. */
    const val FRESH_MS = 600L

    /** How far the page under a sliding one moves toward the start edge, as a share of the width. */
    const val BEHIND_SHARE = 0.3f

    /** How much the page under a sliding one is dimmed at the deepest, as alpha. */
    const val BEHIND_ALPHA = 0.7f

    /** Where the page under a sliding one sits: [depth] 0 is at rest, 1 is fully covered. [rtl] flips the side. */
    fun behindX(
        depth: Float,
        width: Float,
        rtl: Boolean,
    ) = (if (rtl) 1f else -1f) * width * BEHIND_SHARE * depth

    /** The alpha of the page under a sliding one at [depth]. */
    fun behindAlpha(depth: Float) = 1f - (1f - BEHIND_ALPHA) * depth

    /** Whether a mark made at [markedAtMs] still belongs to the tap that is now being handled. */
    fun fresh(
        markedAtMs: Long,
        nowMs: Long,
    ) = nowMs - markedAtMs <= FRESH_MS

    /** The clip of a page growing from the tile [from]: the tile at [at] 0, the whole [width] by [height] at 1. */
    fun between(
        from: Box,
        width: Float,
        height: Float,
        at: Float,
    ) = Box(from.l * (1f - at), from.t * (1f - at), from.r + (width - from.r) * at, from.b + (height - from.b) * at)

    /** The corner radius of that clip: the tile's [radius] at [at] 0, square corners at 1. */
    fun radius(
        radius: Float,
        at: Float,
    ) = radius * (1f - at)

    /** The alpha of a page shrinking into its tile, [elapsed] of the way: whole, then gone over the last third. */
    fun shrinkAlpha(elapsed: Float) = ((1f - elapsed) * SHRINK_PARTS).coerceIn(0f, 1f)

    /**
     * The alpha of the Controls popup arriving under a page shrinking into one of its tiles, [elapsed] of the way:
     * nothing for the first third, then in evenly, whole when the shrink ends.
     */
    fun arriveAlpha(elapsed: Float) = ((elapsed * SHRINK_PARTS - 1f) / (SHRINK_PARTS - 1f)).coerceIn(0f, 1f)

    /**
     * Whether a tile remembered in a stage [wasWidth] by [wasHeight] still stands where it did in one [width] by
     * [height]: the same size, and the tile inside it.
     */
    fun fits(
        box: Box,
        wasWidth: Int,
        wasHeight: Int,
        width: Int,
        height: Int,
    ): Boolean =
        wasWidth == width && wasHeight == height && box.l >= 0f && box.t >= 0f &&
            box.r > box.l && box.b > box.t && box.r <= width && box.b <= height

    private const val SHRINK_PARTS = 3f
}

/**
 * The page under a sliding one (One UI): while the top page covers it, it keeps a short way toward the start edge
 * and dims a little, and it comes back the same way. Appearing is the top page leaving, disappearing is it arriving.
 */
private class Behind : Visibility() {
    override fun onAppear(
        sceneRoot: ViewGroup,
        view: View,
        startValues: TransitionValues?,
        endValues: TransitionValues?,
    ): Animator = shift(sceneRoot, view, 1f, 0f)

    override fun onDisappear(
        sceneRoot: ViewGroup,
        view: View,
        startValues: TransitionValues?,
        endValues: TransitionValues?,
    ): Animator = shift(sceneRoot, view, 0f, 1f)

    private fun shift(
        sceneRoot: ViewGroup,
        view: View,
        from: Float,
        to: Float,
    ): Animator {
        val w = sceneRoot.width.toFloat()
        val rtl = sceneRoot.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val fromX = CarryMath.behindX(from, w, rtl)
        val toX = CarryMath.behindX(to, w, rtl)
        return ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_X, fromX, toX),
            PropertyValuesHolder.ofFloat(View.ALPHA, CarryMath.behindAlpha(from), CarryMath.behindAlpha(to)),
        )
    }
}

/**
 * Page changes and popovers. A page change is the One UI slide, built on AndroidX Transition: going forward the new
 * page slides in from the end edge over the old one, which moves a short way toward the start edge and dims; Back is
 * the mirror. An immersive screen only cross-fades. The transition is built per change and gone when it ends, so
 * nothing runs while idle and no layer is kept. A new [swap] first finishes the one in flight so a second tap
 * performs the second action (UX-29). A popover grows from its button.
 *
 * A screen opened from a Controls tile grows out of that tile and Back shrinks it into the tile again (UX-32): the
 * page is uncovered by a rounded clip, never scaled or moved, so the touch grid of the keyboard and the gamepad is
 * exact from the first frame, which is why those only cross-fade otherwise.
 */
object Carry {
    private const val POPOVER_FROM = 0.85f

    /** How long the Controls popup takes to fade out of the way of a growing page, and back in over a shrinking one. */
    const val POPUP_FADE_MS = 90L

    private val decelerate = DecelerateInterpolator()

    // The One UI curve: starts quickly and settles gently.
    internal val smooth = PathInterpolator(0.22f, 0.25f, 0f, 1f)
    private var mark: CarryMath.Box? = null
    private var markedAt = 0L

    // Weak, because this is a process-wide object: a strong View here would hold a finished activity alive.
    private var hostRef = WeakReference<FrameLayout>(null)

    /** The grow or shrink in flight, else null. */
    private var growing: ValueAnimator? = null

    /** Remembers [view]'s screen rectangle as the origin of the next popover. */
    fun mark(view: View) {
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        remember(
            CarryMath.Box(
                at[0].toFloat(),
                at[1].toFloat(),
                (at[0] + view.width).toFloat(),
                (at[1] + view.height).toFloat(),
            ),
        )
    }

    /** As [mark], for a button drawn on a canvas, with its rectangle already in screen coordinates. */
    fun mark(rect: RectF) = remember(CarryMath.Box(rect.left, rect.top, rect.right, rect.bottom))

    private fun remember(box: CarryMath.Box) {
        mark = box
        markedAt = SystemClock.uptimeMillis()
    }

    /** Where on the screen the tap being handled landed: the pressed view's rectangle, or null. */
    fun origin() = freshMark()

    private fun freshMark() = mark?.takeIf { CarryMath.fresh(markedAt, SystemClock.uptimeMillis()) }

    /**
     * Puts [incoming] in [host] in place of [outgoing]. [forward] slides it in over [outgoing]; not forward slides
     * [outgoing] away to reveal it. With [crossFadeOnly] it is a short cross-fade. With a [tile], in [host]'s
     * coordinates, it grows out of the tile going forward and shrinks into it going back, whatever [crossFadeOnly]
     * says. With animations removed or off it is instant.
     */
    fun swap(
        host: FrameLayout,
        incoming: View,
        outgoing: View?,
        forward: Boolean,
        crossFadeOnly: Boolean,
        tile: CarryMath.Box? = null,
    ) {
        cancel()
        if (outgoing === incoming) return
        // A change dropped before its first frame never ran its end listener: whatever it left behind goes now.
        for (i in host.childCount - 1 downTo 0) {
            if (host.getChildAt(i) !== outgoing) host.removeViewAt(i)
        }
        // TalkBack announces a pane by its title when it appears: the screen's own heading, as setContentView did.
        if (incoming.accessibilityPaneTitle == null) incoming.accessibilityPaneTitle = heading(incoming)
        (incoming.parent as? ViewGroup)?.removeView(incoming)
        incoming.visibility = View.VISIBLE
        incoming.alpha = 1f
        incoming.translationX = 0f
        if (outgoing == null || !host.isLaidOut || host.width <= 0 || !Motion.enabled()) {
            outgoing?.let(host::removeView)
            host.addView(incoming)
            return
        }
        hostRef = WeakReference(host)
        outgoing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (tile != null) {
            grow(host, incoming, outgoing, forward, tile)
            return
        }
        // Pages are see-through, painted by the window; the page sliding over another needs the window's colour of its
        // own while it moves, or the page under it shows through its gaps. Only for the slide, and only that long.
        val top = if (forward) incoming else outgoing
        val painted = !crossFadeOnly && top.background == null
        if (painted) paint(host, top)
        val set = transition(forward, crossFadeOnly)
        set.addListener(
            object : TransitionListenerAdapter() {
                override fun onTransitionEnd(transition: Transition) {
                    if (painted) top.background = null
                    outgoing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    outgoing.visibility = View.VISIBLE
                    if (outgoing.parent === host) host.removeView(outgoing)
                    transition.removeListener(this)
                }
            },
        )
        TransitionManager.beginDelayedTransition(host, set)
        // The old page stays in the tree, beneath or above the new one, so the transition moves it in place.
        if (forward) {
            host.addView(incoming)
            if (!crossFadeOnly) outgoing.visibility = View.GONE
        } else {
            host.addView(incoming, 0)
            outgoing.visibility = View.GONE
        }
    }

    private fun paint(
        host: View,
        page: View,
    ) {
        page.background =
            host.rootView.background
                ?.constantState
                ?.newDrawable()
    }

    /**
     * Uncovers [incoming] from [tile] over [outgoing], or not [opening] closes [outgoing] down to [tile] over
     * [incoming]. Everything it sets is undone when it ends, however it ends.
     */
    private fun grow(
        host: FrameLayout,
        incoming: View,
        outgoing: View,
        opening: Boolean,
        tile: CarryMath.Box,
    ) {
        val top = if (opening) incoming else outgoing
        val painted = top.background == null
        if (painted) paint(host, top)
        val width = host.width
        val height = host.height
        val radius = Space.CARD_RADIUS * host.resources.displayMetrics.density
        // 0 is the tile, 1 the whole stage.
        var at = if (opening) 0f else 1f
        top.outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(
                    view: View,
                    outline: Outline,
                ) {
                    val box = CarryMath.between(tile, width.toFloat(), height.toFloat(), at)
                    outline.setRoundRect(
                        box.l.toInt(),
                        box.t.toInt(),
                        box.r.toInt(),
                        box.b.toInt(),
                        CarryMath.radius(radius, at),
                    )
                }
            }
        top.clipToOutline = true
        if (opening) host.addView(incoming) else host.addView(incoming, 0)
        // A rotation the activity handles itself leaves the tile somewhere else: the move ends where it is going.
        val resized =
            View.OnLayoutChangeListener { view, l, t, r, b, _, _, _, _ ->
                if (r - l != width || b - t != height) view.post { endGrow() }
            }
        host.addOnLayoutChangeListener(resized)
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = Motion.ms(Motion.SCENE)
        animator.interpolator = smooth
        animator.addUpdateListener {
            val done = it.animatedValue as Float
            at = if (opening) done else 1f - done
            top.invalidateOutline()
            if (!opening) top.alpha = CarryMath.shrinkAlpha(it.animatedFraction)
        }
        animator.addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    growing = null
                    host.removeOnLayoutChangeListener(resized)
                    top.clipToOutline = false
                    top.outlineProvider = ViewOutlineProvider.BACKGROUND
                    top.alpha = 1f
                    if (painted) top.background = null
                    outgoing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    if (outgoing.parent === host) host.removeView(outgoing)
                }
            },
        )
        growing = animator
        animator.start()
    }

    /** Finishes a grow or shrink in flight at once; a slide or a cross-fade is left to run. */
    fun endGrow() {
        growing?.end()
    }

    /** The top page goes by [Slide] and the one under it by [Behind]; the cross-fade is a [Fade] of the page above. */
    private fun transition(
        forward: Boolean,
        crossFadeOnly: Boolean,
    ): TransitionSet {
        val set = TransitionSet()
        if (crossFadeOnly) {
            set.addTransition(Fade(if (forward) Fade.IN else Fade.OUT))
            set.setDuration(Motion.ms(Motion.REVEAL))
        } else {
            val top = Slide(Gravity.END)
            top.mode = if (forward) Visibility.MODE_IN else Visibility.MODE_OUT
            val under = Behind()
            under.mode = if (forward) Visibility.MODE_OUT else Visibility.MODE_IN
            set.addTransition(top)
            set.addTransition(under)
            set.setDuration(Motion.ms(Motion.SCENE))
        }
        set.setInterpolator(smooth)
        return set
    }

    /** Finishes a swap in flight at once: end listeners run and every property is reset. */
    fun cancel() {
        endGrow()
        val host = hostRef.get() ?: return
        // After Android rebuilds the activity (a rotation, a theme change) this can still be the old page holder,
        // out of its window. AndroidX then compares a null window id and throws, every time the new activity opens
        // (#187). A detached holder has nothing on screen to finish, so it is let go.
        if (!host.isAttachedToWindow) {
            hostRef.clear()
            return
        }
        TransitionManager.endTransitions(host)
    }

    /**
     * Grows a dialog or popover from the last mark, else from [owner]'s centre, scale 0.85 to 1 with a fade over
     * [Motion.REVEAL]. The window is hidden at once and starts on its first draw so it never flashes at full size.
     * Not [grow] only fades it, over [POPUP_FADE_MS]. Nothing is hidden, and nothing runs, with animations removed
     * or off.
     */
    fun reveal(
        window: Window,
        owner: View,
        grow: Boolean = true,
    ) {
        if (!Motion.enabled()) return
        val decor = window.decorView
        decor.alpha = 0f
        decor.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (decor.viewTreeObserver.isAlive) decor.viewTreeObserver.removeOnPreDrawListener(this)
                    val at = IntArray(2)
                    decor.getLocationOnScreen(at)
                    val box = freshMark()
                    val cx = if (box != null) (box.l + box.r) / 2f else centre(owner, 0)
                    val cy = if (box != null) (box.t + box.b) / 2f else centre(owner, 1)
                    decor.pivotX = cx - at[0]
                    decor.pivotY = cy - at[1]
                    decor.scaleX = if (grow) POPOVER_FROM else 1f
                    decor.scaleY = if (grow) POPOVER_FROM else 1f
                    decor
                        .animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(Motion.ms(if (grow) Motion.REVEAL else POPUP_FADE_MS))
                        .setInterpolator(decelerate)
                        .start()
                    return true
                }
            },
        )
    }

    private fun centre(
        view: View,
        axis: Int,
    ): Float {
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        return at[axis] + (if (axis == 0) view.width else view.height) / 2f
    }

    /** The first visible heading in [view]'s tree, or null when it has none (an immersive surface). */
    private fun heading(view: View): CharSequence? {
        if (view.visibility != View.VISIBLE) return null
        if (view is TextView && view.isAccessibilityHeading && !view.text.isNullOrEmpty()) return view.text
        if (view !is ViewGroup) return null
        for (i in 0 until view.childCount) {
            heading(view.getChildAt(i))?.let { return it }
        }
        return null
    }
}
