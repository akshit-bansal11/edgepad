package me.akshitbansal.edgepad.gamepad

/** How big a control is, in dp, the same for the layout editor and the live surface. */
internal object ControlGeometry {
    private const val SHOULDER_ASPECT = 0.42f

    /** A standing ruler's width against its height, never narrower than a touch target. */
    private const val RULER_ASPECT = 0.192f
    private const val MIN_WIDTH = 48f

    fun width(control: Control): Float =
        if (control.kind == ControlKind.SHOULDER && control.tall) {
            maxOf(control.size * RULER_ASPECT, MIN_WIDTH)
        } else {
            control.size
        }

    /** Shoulders are flattened or stood up as rulers, everything else is square. */
    fun height(control: Control): Float =
        when {
            control.kind != ControlKind.SHOULDER -> control.size
            control.tall -> maxOf(control.size, width(control))
            else -> control.size * SHOULDER_ASPECT
        }
}
