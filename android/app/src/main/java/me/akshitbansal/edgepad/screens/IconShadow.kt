package me.akshitbansal.edgepad.screens

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import me.akshitbansal.edgepad.Space

private const val SHADOW_CENTRE = 0xA6000000.toInt()
private const val SHADOW_MID = 0x99000000.toInt()

/** Soft dark glow sized to half a touch target so a white icon stays readable on a white picture. */
internal fun iconShadow(ui: Ui): GradientDrawable =
    GradientDrawable().apply {
        gradientType = GradientDrawable.RADIAL_GRADIENT
        colors = intArrayOf(SHADOW_CENTRE, SHADOW_MID, Color.TRANSPARENT)
        gradientRadius = ui.dp(Space.TOUCH / 2).toFloat()
    }
