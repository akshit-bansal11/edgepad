package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.widget.OverlayWidgetProvider

/**
 * The Now playing overlay widget. It keeps the class name of the media widget of earlier releases, so a copy placed
 * then stays on the home screen and draws the picture too; its old media keys do nothing now (Media buttons has them).
 */
class MediaWidget : OverlayWidgetProvider(Overlay.NOW_PLAYING)
