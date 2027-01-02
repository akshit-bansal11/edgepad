package me.akshitbansal.edgepad.screens

import android.content.Context
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.TABLET_DP

/** Whether the screen is wide enough for this device to be called and drawn as a tablet. */
private fun Context.isTablet(): Boolean = resources.configuration.smallestScreenWidthDp >= TABLET_DP

/** The icon that stands for this device, and never for another phone. */
internal fun Context.thisDeviceIcon(): Int = if (isTablet()) R.drawable.ic_tablet else R.drawable.ic_smartphone

/** [thisDeviceIcon] as a [Glyph] shape. */
internal fun Context.thisDeviceShape(): Glyph.Shape = if (isTablet()) Glyph.Shape.TABLET else Glyph.Shape.PHONE
