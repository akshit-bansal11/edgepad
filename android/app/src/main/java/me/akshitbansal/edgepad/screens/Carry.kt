package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
 */
object Carry {
    private const val POPOVER_FROM = 0.85f
    private val decelerate = DecelerateInterpolator()

    // The One UI curve: starts quickly and settles gently.
    private val smooth = PathInterpolator(0.22f, 0.25f, 0f, 1f)
    private var mark: CarryMath.Box? = null
    private var markedAt = 0L

    // Weak, because this is a process-wide object: a strong View here would hold a finished activity alive.
    private var hostRef = WeakReference<FrameLayout>(null)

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
     * [outgoing] away to reveal it. With [crossFadeOnly] it is a short cross-fade. With animations removed or off it
     * is instant.
     */
    fun swap(
        host: FrameLayout,
        incoming: View,
        outgoing: View?,
        forward: Boolean,
        crossFadeOnly: Boolean,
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
        // Pages are see-through, painted by the window; the page sliding over another needs the window's colour of its
        // own while it moves, or the page under it shows through its gaps. Only for the slide, and only that long.
        val top = if (forward) incoming else outgoing
        val painted = !crossFadeOnly && top.background == null
        if (painted) {
            top.background =
                host.rootView.background
                    ?.constantState
                    ?.newDrawable()
        }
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
     * Nothing is hidden, and nothing runs, with animations removed or off.
     */
    fun reveal(
        window: Window,
        owner: View,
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
                    decor.scaleX = POPOVER_FROM
                    decor.scaleY = POPOVER_FROM
                    decor
                        .animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(Motion.ms(Motion.REVEAL))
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
