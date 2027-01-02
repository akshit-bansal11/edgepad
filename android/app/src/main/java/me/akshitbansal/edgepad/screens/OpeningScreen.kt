package me.akshitbansal.edgepad.screens

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.LogoMotion
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type

/** True on a fresh start (not a rotation) whose version has not had its opening yet. Outside the object: no Android. */
fun openingDue(
    rotated: Boolean,
    shownVersion: String,
    version: String,
): Boolean = !rotated && shownVersion != version

/**
 * The opening screen, shown on the first launch and once after each update: the logo drawing itself over the
 * trackpad's thin grid, the name, the version, links to the project on GitHub and to Discord, and a line saying a tap goes on. It never
 * dismisses itself. Always dark, whatever the theme: it is the logo's own stage. As the logo begins to fill, the name
 * rises in and the rest fades in, each over 300 ms; with the system's animations off everything is already there.
 */
object OpeningScreen {
    private const val LOGO_DP = 112f
    private const val GRID_DP = 22f
    private const val GRID_ALPHA = 14
    private const val NAME_SP = 34f
    private const val SMALL_SP = 14f

    // A first greeting, not a move between places: it keeps its length.
    private const val FADE_IN_MS = 300L

    // The words come in as the logo begins to fill.
    private val WORDS_AT = LogoMotion.FILL_AT_MS.toLong()
    private const val RISE_DP = 8f
    private const val BUTTON_RADIUS_DP = 24f
    private const val LINK_ICON_DP = 20f
    private const val HINT_BOTTOM_DP = 32f
    private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private val ground = Color.parseColor("#0B0C0E")
    private val ink = ThemeColours.DARK_INK
    private val grey = ThemeColours.DARK_DIM
    private val pill = inkAt(0x14)
    private val pillEdge = inkAt(0x3D)
    private val pressed = inkAt(0x29)

    /** The opening's ink at [alpha] (0 to 255). */
    private fun inkAt(alpha: Int): Int = ThemeColours.DARK_INK and RGB_MASK or (alpha shl ALPHA_SHIFT)

    /** The trackpad's grid under everything: one hairline every [GRID_DP], the ink at about 5.5%. */
    private class Ground(
        context: Context,
    ) : FrameLayout(context) {
        private val density = resources.displayMetrics.density
        private val line =
            Paint().apply {
                color = ink
                alpha = GRID_ALPHA
                strokeWidth = Space.HAIR * density
            }
        private var lines = FloatArray(0)

        init {
            setBackgroundColor(ground)
            setWillNotDraw(false)
        }

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            val step = GRID_DP * density
            val across = (w / step).toInt() + 1
            val down = (h / step).toInt() + 1
            lines = FloatArray((across + down) * LINE_FLOATS)
            var at = 0
            for (i in 0 until across) {
                lines[at++] = i * step
                lines[at++] = 0f
                lines[at++] = i * step
                lines[at++] = h.toFloat()
            }
            for (j in 0 until down) {
                lines[at++] = 0f
                lines[at++] = j * step
                lines[at++] = w.toFloat()
                lines[at++] = j * step
            }
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawLines(lines, line)
        }

        private companion object {
            const val LINE_FLOATS = 4
        }
    }

    fun build(
        ui: Ui,
        version: String,
        onGithub: () -> Unit,
        onDiscord: () -> Unit,
        onContinue: () -> Unit,
    ): View {
        // The grid keeps its real size, and the bar insets are pixels: both stay on the unscaled Ui.
        val stage = ui.staged()
        val context = stage.context
        val root = Ground(ui.context)
        // The logo's lines come from beyond its own bounds.
        root.clipChildren = false
        root.clipToPadding = false
        root.contentDescription = ui.string(R.string.opening_screen_cd, version)
        root.setOnClickListener { onContinue() }
        ui.padToBars(root)

        val name = label(context, ui.string(R.string.app_name), NAME_SP, ink, bold = true)
        val versionLine = label(context, ui.string(R.string.opening_version, version), SMALL_SP, grey)
        versionLine.fontFeatureSettings = "tnum"
        val github =
            linkButton(
                stage,
                R.drawable.ic_github,
                R.string.opening_github,
                R.string.opening_github_cd,
                onGithub,
            )
        val discord =
            linkButton(
                stage,
                R.drawable.ic_discord,
                R.string.opening_discord,
                R.string.opening_discord_cd,
                onDiscord,
            )
        // Never under a full touch target in real dp, also where the screen scales down.
        listOf(github, discord).forEach { it.minimumHeight = maxOf(it.minimumHeight, ui.dp(Space.TOUCH)) }
        val hint = label(context, ui.string(R.string.opening_continue), SMALL_SP, grey, announced = true)
        val sideways = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val column =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                clipChildren = false
                addView(LogoView(context), LinearLayout.LayoutParams(stage.dp(LOGO_DP), stage.dp(LOGO_DP)))
                addView(name, spaced(stage.dp(Space.XL)))
                addView(versionLine, spaced(stage.dp(Space.XS)))
                // One width, the wider button's: a wrapping column stretches its children to its widest.
                val links =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(github, LinearLayout.LayoutParams(MATCH, WRAP))
                        addView(discord, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = stage.dp(Space.S) })
                    }
                addView(links, spaced(stage.dp(Space.XL + Space.S)))
                // Sideways the screen is too short for the hint to sit at the bottom clear of the buttons, so it
                // joins the column under them.
                if (sideways) addView(hint, spaced(stage.dp(Space.L)))
            }
        root.addView(column, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        if (!sideways) {
            root.addView(
                hint,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                    bottomMargin = stage.dp(HINT_BOTTOM_DP)
                },
            )
        }

        val rest = listOf(versionLine, github, discord, hint)
        val still = !Motion.enabled()
        if (!still) {
            name.alpha = 0f
            name.translationY = stage.dp(RISE_DP).toFloat()
            // Invisible, not just clear: a button that cannot be seen must not be tappable.
            rest.forEach { it.visibility = View.INVISIBLE }
            // Timed from the first real draw, as LogoView's motion is, never from attach: a held launch screen lets the
            // view attach but holds every draw, and animators started at attach would run on unseen.
            val firstDraw =
                object : ViewTreeObserver.OnDrawListener {
                    var started = false

                    override fun onDraw() {
                        if (started) return
                        started = true
                        reveal()
                        // A listener cannot remove itself while the tree is drawing.
                        root.post { root.viewTreeObserver.removeOnDrawListener(this) }
                    }

                    fun reveal() {
                        name
                            .animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setStartDelay(WORDS_AT)
                            .setDuration(Motion.ms(FADE_IN_MS))
                            .start()
                        rest.forEach { view ->
                            view.alpha = 0f
                            view
                                .animate()
                                .alpha(1f)
                                .setStartDelay(WORDS_AT)
                                .setDuration(Motion.ms(FADE_IN_MS))
                                .withStartAction { view.visibility = View.VISIBLE }
                                .start()
                        }
                    }
                }
            root.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        v.viewTreeObserver.addOnDrawListener(firstDraw)
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        v.viewTreeObserver.removeOnDrawListener(firstDraw)
                        name.animate().cancel()
                        rest.forEach { it.animate().cancel() }
                    }
                },
            )
        }
        return root
    }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = top }

    private fun label(
        context: Context,
        text: String,
        sp: Float,
        colour: Int,
        bold: Boolean = false,
        announced: Boolean = false,
    ) = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(colour)
        typeface = if (bold) Type.bold else Type.face
        gravity = Gravity.CENTER
        // The root announces the name and version once; these lines would repeat it.
        if (!announced) importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun linkButton(
        ui: Ui,
        icon: Int,
        text: Int,
        description: Int,
        onClick: () -> Unit,
    ): View {
        val context = ui.context
        val shape =
            GradientDrawable().apply {
                cornerRadius = ui.dp(BUTTON_RADIUS_DP).toFloat()
                setColor(pill)
                setStroke(ui.dp(Space.HAIR), pillEdge)
            }
        val mark =
            ImageView(context).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(ink)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        val word = label(context, ui.string(text), SMALL_SP + 1f, ink, bold = true)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = ui.dp(Space.TOUCH)
            setPaddingRelative(ui.dp(Space.L), 0, ui.dp(Space.XL), 0)
            background = RippleDrawable(ColorStateList.valueOf(pressed), shape, null)
            contentDescription = ui.string(description)
            addView(mark, LinearLayout.LayoutParams(ui.dp(LINK_ICON_DP), ui.dp(LINK_ICON_DP)))
            addView(word, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.dp(Space.S) })
            setOnClickListener { onClick() }
        }
    }
}
