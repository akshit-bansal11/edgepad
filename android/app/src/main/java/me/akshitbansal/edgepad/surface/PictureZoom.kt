package me.akshitbansal.edgepad.surface

/**
 * Pinch-to-zoom state for the laptop's picture inside its viewing area. Pure Kotlin, so it is tested on the JVM.
 */
class PictureZoom {
    private var baseBox: Letterbox? = null
    private var areaW = 0f
    private var areaH = 0f
    private var left = 0f
    private var top = 0f

    var scale: Float = MIN_SCALE
        private set

    var box: Letterbox? = null
        private set

    val zoomed: Boolean get() = scale > MIN_SCALE

    fun base(
        box: Letterbox?,
        areaW: Float,
        areaH: Float,
    ) {
        if (same(baseBox, box) && this.areaW == areaW && this.areaH == areaH) return
        baseBox = box
        this.areaW = areaW
        this.areaH = areaH
        reset()
    }

    fun pinch(
        factor: Float,
        focusX: Float,
        focusY: Float,
        dx: Float,
        dy: Float,
    ) {
        val base = baseBox ?: return
        val nextScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        if (nextScale == MIN_SCALE) {
            reset()
            return
        }
        val ratio = nextScale / scale
        val width = base.width * nextScale
        val height = base.height * nextScale
        val movedLeft = left + dx
        val movedTop = top + dy
        left = clampAxis(movedLeft + (focusX - movedLeft) * (1f - ratio), width, areaW)
        top = clampAxis(movedTop + (focusY - movedTop) * (1f - ratio), height, areaH)
        scale = nextScale
        box = Letterbox.of(left, top, width, height)
    }

    fun reset() {
        scale = MIN_SCALE
        val base = baseBox
        left = base?.left ?: 0f
        top = base?.top ?: 0f
        box = base
    }

    private fun clampAxis(
        pos: Float,
        size: Float,
        area: Float,
    ): Float = if (size > area) pos.coerceIn(area - size, 0f) else (area - size) / 2f

    private fun same(
        a: Letterbox?,
        b: Letterbox?,
    ): Boolean {
        if (a == null || b == null) return a === b
        return a.left == b.left && a.top == b.top && a.width == b.width && a.height == b.height
    }

    private companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 5f
    }
}
