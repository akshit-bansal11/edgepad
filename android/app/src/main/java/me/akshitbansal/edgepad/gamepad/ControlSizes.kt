package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.surface.OverlayRules

/** The gamepad editor's size slider: the overlays' steps, with a control's own default size in the middle. */
internal object ControlSizes {
    /** No control is sized under a touch target. */
    private const val MIN_DP = 48f

    /** What [control] is sized at when it is added. */
    fun default(control: Control): Float = if (control.tall) Control.RULER_SIZE_DP else Control.sizeOf(control.kind)

    /** The slider's step nearest to [control]'s size. */
    fun step(control: Control): Int = OverlayRules.sizeStep(control.size / default(control))

    /** The size in dp at [step], never under a touch target nor over [ceiling], the largest the canvas holds. */
    fun at(
        control: Control,
        step: Int,
        ceiling: Float,
    ): Float = (default(control) * OverlayRules.scaleAt(step)).coerceIn(MIN_DP, maxOf(MIN_DP, ceiling))
}
