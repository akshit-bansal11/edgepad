package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.ImageView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Palette
import kotlin.math.hypot
import kotlin.math.max

private const val TAG = "ThemeReveal"

/** A rebuild that has not come by now is not coming: the picture is let go. */
private const val GIVE_UP_MS = 3_000L

/**
 * A theme chosen by a control opens as a circle from that control. The activity is rebuilt for it, so one picture of
 * the old screen is kept under the new one while the new one is uncovered, and recycled as soon as that ends. Where the
 * circle is skipped, the theme just changes.
 */
internal object ThemeReveal {
    /** Whether a change gets the circle at all. */
    fun wanted(
        motion: Boolean,
        lowMemory: Boolean,
        secret: Boolean,
        looksDifferent: Boolean,
    ): Boolean = motion && !lowMemory && !secret && looksDifferent

    /** How far the circle has to grow from ([x], [y]) to cover a [width] by [height] screen. */
    fun reach(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ): Float = hypot(max(x, width - x), max(y, height - y))

    private class Shot(
        val picture: Bitmap,
        val x: Float,
        val y: Float,
    )

    private var pending: Shot? = null
    private var running: Animator? = null

    // Lazy: the pure rules here are unit tested, where there is no main looper to ask for.
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val giveUp = Runnable { drop() }

    /** Takes the picture, before the theme is changed to one that is [dark] or not. */
    fun capture(
        activity: Activity,
        dark: Boolean,
    ) {
        drop()
        val screen = activity.window.decorView
        val manager = activity.getSystemService(ActivityManager::class.java)
        val low =
            manager == null ||
                manager.isLowRamDevice ||
                ActivityManager.MemoryInfo().also(manager::getMemoryInfo).lowMemory
        // A secure window shows a code, a PIN or the laptop's screen: none of it goes into a picture.
        val secret = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        if (!wanted(Motion.enabled(), low, secret, Palette.of(activity).dark != dark)) return
        if (screen.width <= 0 || screen.height <= 0) return
        val began = SystemClock.elapsedRealtime()
        val picture =
            try {
                Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888).also {
                    screen.draw(Canvas(it))
                }
            } catch (e: OutOfMemoryError) {
                Log.d(TAG, "no room for the picture", e)
                return
            } catch (e: IllegalArgumentException) {
                // A view holding a hardware bitmap cannot be drawn into a picture.
                Log.d(TAG, "the screen could not be drawn", e)
                return
            }
        Log.d(TAG, "snapshot: ${SystemClock.elapsedRealtime() - began} ms, ${picture.allocationByteCount} bytes")
        val at = Carry.origin()
        val place = IntArray(2)
        screen.getLocationOnScreen(place)
        val x = if (at != null) (at.l + at.r) / 2f - place[0] else screen.width / 2f
        val y = if (at != null) (at.t + at.b) / 2f - place[1] else screen.height / 2f
        pending = Shot(picture, x, y)
        main.postDelayed(giveUp, GIVE_UP_MS)
    }

    /** Uncovers [root], the rebuilt screen, over the picture, if one is waiting. */
    fun play(
        activity: Activity,
        root: View,
    ) {
        val shot = pending ?: return
        pending = null
        main.removeCallbacks(giveUp)
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        if (content == null || root.parent !== content) {
            shot.picture.recycle()
            return
        }
        val old =
            ImageView(activity).apply {
                setImageBitmap(shot.picture)
                scaleType = ImageView.ScaleType.MATRIX
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        content.addView(old, 0)
        // Pages are see-through over the window's colour; the new screen needs its own while the old lies under it.
        val before = root.background
        root.setBackgroundColor(Palette.of(activity).background)

        fun finish() {
            root.background = before
            content.removeView(old)
            old.setImageDrawable(null)
            shot.picture.recycle()
            running = null
        }
        root.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    root.viewTreeObserver.removeOnPreDrawListener(this)
                    // A screen of another size was turned or resized meanwhile: the picture no longer fits it.
                    if (content.width != shot.picture.width || content.height != shot.picture.height) {
                        finish()
                        return true
                    }
                    val far = reach(shot.x, shot.y, content.width.toFloat(), content.height.toFloat())
                    running =
                        ViewAnimationUtils
                            .createCircularReveal(root, shot.x.toInt(), shot.y.toInt(), 0f, far)
                            .apply {
                                duration = Motion.ms(Motion.REVEAL)
                                interpolator = PathInterpolator(0.2f, 0.7f, 0.3f, 1f)
                                addListener(
                                    object : AnimatorListenerAdapter() {
                                        override fun onAnimationEnd(animation: Animator) = finish()
                                    },
                                )
                                start()
                            }
                    return true
                }
            },
        )
    }

    /** The activity is going: a running circle ends, and unless it is being rebuilt the picture goes too. */
    fun stop(rebuilding: Boolean) {
        running?.end()
        if (!rebuilding) drop()
    }

    private fun drop() {
        main.removeCallbacks(giveUp)
        pending?.picture?.recycle()
        pending = null
    }
}
