package me.akshitbansal.edgepad

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue

/**
 * The app's colours, read from resources so night mode picks the dark set (values-night) with no code.
 * Edgepad 2.0: grouped cards ([card]) on a soft ground ([background]), [ink] text with [dim] secondary text,
 * [line] separators inside a card, [faint] for a pressed row or a neutral fill, and one [accent] for what is
 * selected, on, live or the main action, with [onAccent] drawn on it. [track] is a switch or slider when off; [off] stays the quiet neutral fill.
 */
class Palette(
    val background: Int,
    val card: Int,
    val popover: Int,
    val line: Int,
    val faint: Int,
    val ink: Int,
    val dim: Int,
    val accent: Int,
    val onAccent: Int,
    val accentSoft: Int,
    val off: Int,
    val track: Int,
    val danger: Int,
    val levelGreen: Int,
    val levelYellow: Int,
    val levelOrange: Int,
    val levelRed: Int,
    val dark: Boolean,
) {
    companion object {
        fun of(context: Context): Palette =
            Palette(
                context.getColor(R.color.panel),
                context.getColor(R.color.card),
                context.getColor(R.color.popover),
                context.getColor(R.color.line),
                context.getColor(R.color.faint),
                context.getColor(R.color.ink),
                context.getColor(R.color.dim),
                context.getColor(R.color.accent),
                context.getColor(R.color.on_accent),
                context.getColor(R.color.accent_soft),
                context.getColor(R.color.off),
                context.getColor(R.color.track),
                context.getColor(R.color.danger),
                context.getColor(R.color.level_green),
                context.getColor(R.color.level_yellow),
                context.getColor(R.color.level_orange),
                context.getColor(R.color.level_red),
                dark =
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES,
            )
    }
}

/**
 * The type scale, in sp. One family everywhere, in three weights: Lato (OFL, bundled in res/font) where it has the
 * language's glyphs ([R.bool.lato_covers]), the system sans-serif where it does not.
 */
object Type {
    /** Set by the activity before any view is built; a resource font needs a Context to load. */
    lateinit var face: Typeface
        private set

    /** Names, titles, buttons and anything chosen. */
    lateinit var bold: Typeface
        private set

    /** Large titles and the numbers a dial shows. */
    lateinit var black: Typeface
        private set

    fun load(context: Context) {
        // Loaded on every start rather than once: a language change recreates the activity but keeps the process.
        if (context.resources.getBoolean(R.bool.lato_covers)) {
            face = context.resources.getFont(R.font.lato_regular)
            bold = context.resources.getFont(R.font.lato_bold)
            black = context.resources.getFont(R.font.lato_black)
        } else {
            face = Typeface.DEFAULT
            bold = Typeface.DEFAULT_BOLD
            black = Typeface.create(Typeface.DEFAULT, BLACK_WEIGHT, false)
        }
    }

    /** Lato Black's weight, asked of the system font when Lato is not used. */
    private const val BLACK_WEIGHT = 900

    /** A tag or badge, and the small abbreviation over a dial's value. */
    const val MICRO = 12f

    /** Sub-lines under a name, footnotes under a card, section headers, and a segmented control's options. */
    const val SMALL = 13f

    /** Button labels, and a sub-screen's name in its nav bar. */
    const val LABEL = 17f

    /** Row labels, running text and names in a list. */
    const val BODY = 16f

    /** A page's headline. */
    const val TITLE = 24f

    /** A top-level screen's large title. */
    const val LARGE_TITLE = 32f

    /** A moving title's small form in the bar, and the least it shrinks to before an ellipsis. */
    const val SMALL_TITLE = 18f
    const val TITLE_MIN = 12f

    /** The value beside a row. */
    const val VALUE = 15f

    const val TRACKING_TIGHT = -0.01f

    /** Line height, as a multiple of the size, for anything that runs to more than one line. */
    const val LEADING = 1.4f

    /** Where a line of text's visual centre sits above its baseline, as a fraction of the size. */
    const val CAP_CENTRE = 0.35f

    /** The label paint drawn on a canvas piece: bold, centred, sized at [SMALL]. */
    fun pieceLabel(metrics: DisplayMetrics): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textAlign = Paint.Align.CENTER
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, SMALL, metrics)
        }
}

/**
 * The motion durations, in ms: press, reveal, scene. Faster than the house ceilings of UX-27 (160, 300, 400) by the
 * owner's decision of 2026-12-28. What is not a move between places keeps a length of its own. Every animator takes
 * one of these through [ms] and every ambient loop starts only when [enabled]. Both are the one switch for Remove
 * animations (the Accessibility page, mirrored into [removed]) and for the system's animation scale at 0.
 */
object Motion {
    const val PRESS = 120L
    const val REVEAL = 180L
    const val SCENE = 220L

    /**
     * Remove animations: nothing in the app moves or grows. The one thing that still fades is the reconnecting
     * loader's slow dim and brighten, which is its reduced version.
     */
    @Volatile var removed = false

    /** Whether anything may animate at all. */
    fun enabled() = !removed && ValueAnimator.areAnimatorsEnabled()

    /** [base] as the duration of one animator: zero when animations are removed. */
    fun ms(base: Long) = if (removed) 0L else base
}

/** The spacing scale, in dp. */
object Space {
    const val HAIR = 1f
    const val XS = 4f
    const val S = 8f
    const val M = 12f
    const val L = 16f
    const val XL = 24f

    /** Between a name and the sub-line under it. */
    const val SUB_GAP = 2f

    /** The smallest touch target anywhere in the app. */
    const val TOUCH = 48f

    /** A settings row. */
    const val ROW = 52f

    /** A full-width button. */
    const val BUTTON = 50f

    /** A screen's nav bar. */
    const val BAR = 48f

    /** A page's side margin. */
    const val PAGE = 16f

    /** Inside a grouped card, either side. */
    const val CARD_PAD = 16f

    /** A grouped card's corners. */
    const val CARD_RADIUS = 14f

    /** An icon tile or a small preview inside a row. */
    const val TILE_RADIUS = 10f

    /** A panel that stands on its own over the ground: an options sheet, a preview, a drawing. */
    const val PANEL_RADIUS = 16f

    /** A shape nested [gap] dp inside one rounded [outer]: concentric with it, so the two corners run parallel. */
    fun inner(
        outer: Float,
        gap: Float,
    ): Float = maxOf(outer - gap, 0f)
}
