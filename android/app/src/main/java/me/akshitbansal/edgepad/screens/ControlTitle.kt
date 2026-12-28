package me.akshitbansal.edgepad.screens

/** The name over a gamepad control's options. */
internal object ControlTitle {
    /**
     * [label] once when it already says what the control drives ([binding]), as a Y bound to Y does; else both,
     * in [both], a format of the two.
     */
    fun of(
        label: String,
        binding: String,
        both: String,
    ): String = if (label.trim().equals(binding.trim(), ignoreCase = true)) label else both.format(label, binding)
}
