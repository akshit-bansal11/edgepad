package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space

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
        12,
        R.array.overlay_styles_clock,
        listOf(OverlayPart.DAY, OverlayPart.DATE),
        emptySet(),
    ),
    STATS(
        R.string.overlay_stats,
        SurfaceWidget.SYSTEM,
        null,
        12,
        R.array.overlay_styles_stats,
        listOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM, OverlayPart.GRAPH),
        setOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM),
    ),
    NETWORK(
        R.string.overlay_network,
        SurfaceWidget.NETWORK,
        null,
        10,
        R.array.overlay_styles_network,
        listOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD),
        setOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD),
    ),
    NOW_PLAYING(
        R.string.piece_now_playing,
        null,
        MediaPiece.NOW_PLAYING,
        10,
        R.array.overlay_styles_now_playing,
        listOf(OverlayPart.APP_ICON, OverlayPart.APP_LINE, OverlayPart.PROGRESS),
        emptySet(),
    ),
    TRANSPORT(
        R.string.overlay_media_buttons,
        null,
        MediaPiece.TRANSPORT,
        10,
        R.array.overlay_styles_media,
        listOf(OverlayPart.SEEK_BACK, OverlayPart.PREVIOUS, OverlayPart.NEXT, OverlayPart.SEEK_FORWARD),
        emptySet(),
    ),
    AI(
        R.string.widget_ai,
        SurfaceWidget.AI,
        null,
        10,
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

/** What one overlay looks like now: its [style], which parts are [hidden] (a bit set) and its [scale]. */
class OverlayLook(
    val overlay: Overlay,
    val style: Int,
    val hidden: Int,
    val scale: Float,
) {
    fun shows(part: OverlayPart): Boolean = OverlayRules.shows(overlay, hidden, part)
}

/** The rules for styles, hidden parts and size. Pure, so they are tested without a device. */
object OverlayRules {
    const val MIN_SCALE = 0.5f
    const val MAX_SCALE = 1.5f
    const val SCALE_STEP = 0.05f
    const val DEFAULT_SCALE = 1f

    /** [raw] as a style index of [o]; anything out of range is the first style. */
    fun style(
        o: Overlay,
        raw: Int,
    ): Int = if (raw in 0 until o.styles) raw else 0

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
    ): Boolean = hidden and bit(o, part) == 0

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
    /** The floor under the bottom navigation bar, in px. */
    fun bottomInsetPx(
        navigationBottom: Int,
        density: Float,
    ): Float = navigationBottom + Space.M * density

    /** Writes the centre, in px, of a box of half size [halfW] x [halfH] wanted at ([fx], [fy]), into [out]. */
    fun clampCentre(
        fx: Float,
        fy: Float,
        halfW: Float,
        halfH: Float,
        w: Float,
        h: Float,
        bottomInset: Float,
        out: FloatArray,
    ) {
        out[0] = (fx * w).coerceIn(halfW, maxOf(w - halfW, halfW))
        out[1] = (fy * h).coerceIn(halfH, maxOf(h - halfH - bottomInset, halfH))
    }

    /** As [clampCentre], written as fractions of the surface, for a drag or a nudge to store. */
    fun clampFractions(
        fx: Float,
        fy: Float,
        halfW: Float,
        halfH: Float,
        w: Float,
        h: Float,
        bottomInset: Float,
        out: FloatArray,
    ) {
        clampCentre(fx, fy, halfW, halfH, w, h, bottomInset, out)
        out[0] /= w
        out[1] /= h
    }
}

/** The settings keys of an overlay's own look. Positions keep their old `widget.<N>.x` and `piece.<N>.x` keys. */
object OverlayKeys {
    fun style(o: Overlay): String = "overlay.${o.name}.style"

    fun hidden(o: Overlay): String = "overlay.${o.name}.hidden"

    /** The portrait key; the landscape layout adds its prefix. */
    fun scale(o: Overlay): String =
        o.widget?.let { "widget.${it.name}.scale" } ?: "piece.${checkNotNull(o.piece).name}.scale"
}
