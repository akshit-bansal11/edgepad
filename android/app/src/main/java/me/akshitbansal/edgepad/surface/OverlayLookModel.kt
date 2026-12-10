package me.akshitbansal.edgepad.surface

/** The font families an overlay can use. [id] is stored, so never renumber; [family] is null for the app's Lato. */
enum class OverlayFont(
    val id: Int,
    val family: String?,
) {
    LATO(0, null),
    INTER(1, "inter"),
    MANROPE(2, "manrope"),
    SPACE_GROTESK(3, "space_grotesk"),
    OUTFIT(4, "outfit"),
    JETBRAINS_MONO(5, "jetbrains_mono"),
    ;

    companion object {
        /** The font stored as [id]; anything unknown is Lato. */
        fun of(id: Int): OverlayFont = entries.firstOrNull { it.id == id } ?: LATO
    }
}

/** How an overlay arranges its parts; stored as 0 and 1. */
enum class OverlayLayout { STACKED, ONE_LINE }

/** The clock's hour format; stored as 24 and 12. */
enum class ClockHours(
    val stored: Int,
) {
    H24(24),
    H12(12),
}

/** A colour value meaning "the surface accent", so a migrated Blue follows the theme. */
const val ACCENT_TOKEN = 0x01000000

/** No colour picked for any part. */
val NO_COLOURS = IntArray(0)

/**
 * What one overlay looks like now: its [style], which parts are [hidden] (a bit set), its [scale], and the look
 * controls. [colours] is indexed like [OverlayCatalogue.colours].
 */
class OverlayLook(
    val overlay: Overlay,
    val style: Int,
    val hidden: Int,
    val scale: Float,
    val font: OverlayFont = OverlayFont.LATO,
    val fontSize: Float = 1f,
    val layout: OverlayLayout = OverlayCatalogue.defaultLayout(overlay, style),
    val hours: ClockHours = ClockHours.H24,
    val colours: IntArray = NO_COLOURS,
) {
    fun shows(part: OverlayPart): Boolean = OverlayRules.shows(overlay, hidden, part)

    /** 0 = the part's default; [ACCENT_TOKEN] = the surface accent; else 0xFFRRGGBB. */
    fun colour(i: Int): Int = if (i in colours.indices) colours[i] else 0
}

/** Reads preference values by key. Lets [LookCodec] run without a Context. */
interface KeyValues {
    fun has(k: String): Boolean

    fun int(
        k: String,
        d: Int,
    ): Int

    fun float(
        k: String,
        d: Float,
    ): Float
}

/** Turns an [OverlayLook] into stored keys and back. Pure. `prefix` is `overlay.<NAME>.` or `w.<id>.`. */
object LookCodec {
    fun read(
        o: Overlay,
        prefix: String,
        scale: Float,
        get: KeyValues,
    ): OverlayLook {
        val style = OverlayRules.style(o, get.int(prefix + "style", OverlayCatalogue.defaultStyle(o)))
        val layout =
            when (get.int(prefix + "layout", -1)) {
                0 -> OverlayLayout.STACKED
                1 -> OverlayLayout.ONE_LINE
                else -> OverlayCatalogue.defaultLayout(o, style)
            }
        val twelve = get.int(prefix + "hours", ClockHours.H24.stored) == ClockHours.H12.stored
        val hours = if (twelve) ClockHours.H12 else ClockHours.H24
        val colours = OverlayCatalogue.colours(o)
        return OverlayLook(
            overlay = o,
            style = style,
            hidden = OverlayRules.clean(o, get.int(prefix + "hidden", 0)),
            scale = scale,
            font = OverlayFont.of(get.int(prefix + "font", OverlayFont.LATO.id)),
            fontSize = OverlayRules.fontSize(get.float(prefix + "fontSize", 1f)),
            layout = layout,
            hours = hours,
            colours = IntArray(colours.size) { get.int(prefix + "col." + colours[it].key, 0) },
        )
    }

    /** The keys that store [look] under [prefix]; a null value means the key is removed (it is at its default). */
    fun writes(
        look: OverlayLook,
        prefix: String,
    ): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        out[prefix + "style"] = look.style
        out[prefix + "hidden"] = if (look.hidden == 0) null else look.hidden
        out[prefix + "font"] = if (look.font == OverlayFont.LATO) null else look.font.id
        out[prefix + "fontSize"] = if (look.fontSize == 1f) null else OverlayRules.fontSize(look.fontSize)
        out[prefix + "layout"] = look.layout.ordinal
        out[prefix + "hours"] = if (look.hours == ClockHours.H24) null else look.hours.stored
        val colours = OverlayCatalogue.colours(look.overlay)
        for (i in colours.indices) {
            val value = look.colour(i)
            out[prefix + "col." + colours[i].key] = if (value == 0) null else value
        }
        return out
    }
}
