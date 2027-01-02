package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.R
import kotlin.math.roundToInt

/** One part of an overlay that the owner can hide. The order inside [Overlay.hideable] is the stored bit order. */
enum class OverlayPart(
    val nameRes: Int,
) {
    DAY(R.string.part_day),
    DATE(R.string.part_date),
    CPU(R.string.sys_cpu),
    GPU(R.string.sys_gpu),
    RAM(R.string.stat_ram),
    VRAM(R.string.sys_vram),
    GRAPH(R.string.part_graph),
    DOWNLOAD(R.string.sys_down),
    UPLOAD(R.string.sys_up),
    APP_ICON(R.string.part_app_icon),
    APP_LINE(R.string.part_app_line),
    PROGRESS(R.string.part_progress),
    SEEK_BACK(R.string.media_seek_back),
    PREVIOUS(R.string.part_previous),
    NEXT(R.string.part_next),
    SEEK_FORWARD(R.string.media_seek_forward),
    AGENT_LINE(R.string.part_agent_line),
}

/**
 * The six things drawn on the trackpad surface. Each wraps the [SurfaceWidget] or the [MediaPiece] that holds its
 * position. The names are stored in settings keys, so never rename one. [hideable] is append-only: its order is the
 * stored bit order. [keepOne] lists parts of which at least one must stay shown.
 */
enum class Overlay(
    val nameRes: Int,
    val widget: SurfaceWidget?,
    val piece: MediaPiece?,
    val styles: Int,
    val stylesRes: Int,
    val hideable: List<OverlayPart>,
    val keepOne: Set<OverlayPart>,
) {
    CLOCK(
        R.string.widget_clock,
        SurfaceWidget.CLOCK,
        null,
        11,
        R.array.overlay_styles_clock,
        listOf(OverlayPart.DAY, OverlayPart.DATE),
        emptySet(),
    ),
    STATS(
        R.string.overlay_stats,
        SurfaceWidget.SYSTEM,
        null,
        21,
        R.array.overlay_styles_sn,
        listOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM, OverlayPart.GRAPH),
        setOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM),
    ),
    NETWORK(
        R.string.overlay_network,
        SurfaceWidget.NETWORK,
        null,
        21,
        R.array.overlay_styles_sn,
        listOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD),
        setOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD),
    ),
    NOW_PLAYING(
        R.string.piece_now_playing,
        null,
        MediaPiece.NOW_PLAYING,
        11,
        R.array.overlay_styles_now_playing,
        listOf(OverlayPart.APP_ICON, OverlayPart.APP_LINE, OverlayPart.PROGRESS),
        emptySet(),
    ),
    TRANSPORT(
        R.string.overlay_media_buttons,
        null,
        MediaPiece.TRANSPORT,
        13,
        R.array.overlay_styles_media,
        listOf(OverlayPart.SEEK_BACK, OverlayPart.PREVIOUS, OverlayPart.NEXT, OverlayPart.SEEK_FORWARD),
        emptySet(),
    ),
    AI(
        R.string.widget_ai,
        SurfaceWidget.AI,
        null,
        12,
        R.array.overlay_styles_ai,
        listOf(OverlayPart.AGENT_LINE),
        emptySet(),
    ),
    ;

    companion object {
        /** Every overlay, except the AI usage one unless developer mode is on. */
        fun shown(developer: Boolean): List<Overlay> = entries.filter { developer || it != AI }

        fun of(widget: SurfaceWidget): Overlay = entries.first { it.widget == widget }

        fun of(piece: MediaPiece): Overlay = entries.first { it.piece == piece }
    }
}

/** The rules for styles, hidden parts and size. Pure, so they are tested without a device. */
object OverlayRules {
    const val MIN_SCALE = 0.25f
    const val MAX_SCALE = 4f
    const val DEFAULT_SCALE = 1f

    // The size slider rests in the middle on 1: steps of 0.05 down to a quarter, of 0.2 up to four times.
    const val SIZE_STEPS = 30
    private const val SIZE_MIDDLE = SIZE_STEPS / 2
    private const val STEP_DOWN = (DEFAULT_SCALE - MIN_SCALE) / SIZE_MIDDLE
    private const val STEP_UP = (MAX_SCALE - DEFAULT_SCALE) / SIZE_MIDDLE

    /** The size the slider's [step] stands for. */
    fun scaleAt(step: Int): Float =
        DEFAULT_SCALE + (step - SIZE_MIDDLE) * if (step < SIZE_MIDDLE) STEP_DOWN else STEP_UP

    /** The slider's step nearest [scale]; a size between two steps stays stored as it is until the slider moves. */
    fun sizeStep(scale: Float): Int {
        val off = scale(scale) - DEFAULT_SCALE
        return SIZE_MIDDLE + (off / if (off < 0f) STEP_DOWN else STEP_UP).roundToInt()
    }

    /** [scale], made smaller where a box [boxW] by [boxH] px at size 1 would not fit on [w] by [h] px. */
    fun fitted(
        scale: Float,
        boxW: Float,
        boxH: Float,
        w: Float,
        h: Float,
    ): Float = if (boxW <= 0f || boxH <= 0f || w <= 0f || h <= 0f) scale else minOf(scale, w / boxW, h / boxH)

    const val MIN_FONT_SIZE = 0.6f
    const val MAX_FONT_SIZE = 1.4f

    /** [raw] as a style index of [o]; anything out of range is the overlay's default style. */
    fun style(
        o: Overlay,
        raw: Int,
    ): Int = if (raw in 0 until OverlayCatalogue.count(o)) raw else OverlayCatalogue.defaultStyle(o)

    fun fontSize(raw: Float): Float = raw.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)

    /** The bit [part] has in [o]'s hidden set, or 0 when it cannot be hidden. */
    fun bit(
        o: Overlay,
        part: OverlayPart,
    ): Int {
        val index = o.hideable.indexOf(part)
        return if (index < 0) 0 else 1 shl index
    }

    fun shows(
        o: Overlay,
        hidden: Int,
        part: OverlayPart,
    ): Boolean = part == OverlayPart.PROGRESS || hidden and bit(o, part) == 0

    /** [raw] without bits outside [Overlay.hideable]; 0 when it would hide every [Overlay.keepOne] part. */
    fun clean(
        o: Overlay,
        raw: Int,
    ): Int {
        val valid = raw and ((1 shl o.hideable.size) - 1)
        val keep = o.keepOne.fold(0) { acc, part -> acc or bit(o, part) }
        return if (keep != 0 && valid and keep == keep) 0 else valid
    }

    /** Whether hiding [part] is allowed: it can be hidden and some [Overlay.keepOne] part stays shown. */
    fun canHide(
        o: Overlay,
        hidden: Int,
        part: OverlayPart,
    ): Boolean {
        val bit = bit(o, part)
        if (bit == 0) return false
        val keep = o.keepOne.fold(0) { acc, p -> acc or bit(o, p) }
        return keep == 0 || (hidden or bit) and keep != keep
    }

    /** [hidden] with [part] shown or hidden; an illegal hide leaves it as it was. */
    fun setShown(
        o: Overlay,
        hidden: Int,
        part: OverlayPart,
        shown: Boolean,
    ): Int =
        when {
            shown -> hidden and bit(o, part).inv()
            canHide(o, hidden, part) -> hidden or bit(o, part)
            else -> hidden
        }

    /** [hidden] of the media buttons, where the old Seek buttons switch was stored as [on]: off hides both skips. */
    fun seekUpgrade(
        hidden: Int,
        on: Boolean,
    ): Int {
        val skips = bit(Overlay.TRANSPORT, OverlayPart.SEEK_BACK) or bit(Overlay.TRANSPORT, OverlayPart.SEEK_FORWARD)
        return if (on) hidden else hidden or skips
    }

    fun scale(raw: Float): Float = raw.coerceIn(MIN_SCALE, MAX_SCALE)

    /**
     * The new per-piece size keys that carry the old shared media size over: for each orientation prefix, a piece
     * with no size of its own takes the old `mediaScale`. The old keys are never removed.
     */
    fun migratedScales(
        has: (String) -> Boolean,
        read: (String) -> Float,
    ): Map<String, Float> {
        val out = LinkedHashMap<String, Float>()
        for (prefix in listOf("", "landscape.")) {
            val old = prefix + "mediaScale"
            if (!has(old)) continue
            for (piece in MediaPiece.entries) {
                val key = prefix + "piece.${piece.name}.scale"
                if (!has(key)) out[key] = scale(read(old))
            }
        }
        return out
    }
}

/** The one rule that keeps an overlay's box on the screen: the surface, the editor's drawing and its drags use it. */
object OverlayPlacement {
    /** Writes the centre, in px, of a box of half size [halfW] x [halfH] wanted at ([fx], [fy]), into [out]. */
    fun clampCentre(
        fx: Float,
        fy: Float,
        halfW: Float,
        halfH: Float,
        w: Float,
        h: Float,
        out: FloatArray,
    ) {
        out[0] = (fx * w).coerceIn(halfW, maxOf(w - halfW, halfW))
        out[1] = (fy * h).coerceIn(halfH, maxOf(h - halfH, halfH))
    }

    /**
     * The centre's height for a row centred at ([x], [y]) that keeps off the two bottom corners' words: when its
     * ends reach within [side] of either edge, its bottom stays [tall] above the surface's.
     */
    fun aboveCorners(
        x: Float,
        y: Float,
        halfW: Float,
        halfH: Float,
        w: Float,
        h: Float,
        side: Float,
        tall: Float,
    ): Float = if (x - halfW >= side && x + halfW <= w - side) y else minOf(y, h - tall - halfH)

    /** As [clampCentre], written as fractions of the surface, for a drag or a nudge to store. */
    fun clampFractions(
        fx: Float,
        fy: Float,
        halfW: Float,
        halfH: Float,
        w: Float,
        h: Float,
        out: FloatArray,
    ) {
        clampCentre(fx, fy, halfW, halfH, w, h, out)
        out[0] /= w
        out[1] /= h
    }
}

/** The settings keys of an overlay's own look. Positions keep their old `widget.<N>.x` and `piece.<N>.x` keys. */
object OverlayKeys {
    fun style(o: Overlay): String = "overlay.${o.name}.style"

    fun hidden(o: Overlay): String = "overlay.${o.name}.hidden"

    /** The prefix of every look key of [o]. */
    fun prefix(o: Overlay): String = "overlay.${o.name}."

    fun font(o: Overlay): String = prefix(o) + "font"

    fun fontSize(o: Overlay): String = prefix(o) + "fontSize"

    fun layout(o: Overlay): String = prefix(o) + "layout"

    fun hours(o: Overlay): String = prefix(o) + "hours"

    /** The key of the colour stored under [key], a [PartColour.key]. */
    fun colour(
        o: Overlay,
        key: String,
    ): String = prefix(o) + "col." + key

    /** The portrait key; the landscape layout adds its prefix. */
    fun scale(o: Overlay): String =
        o.widget?.let { "widget.${it.name}.scale" } ?: "piece.${checkNotNull(o.piece).name}.scale"
}
