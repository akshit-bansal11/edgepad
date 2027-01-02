package me.akshitbansal.edgepad.surface

private const val STATS_CARDS = 0
private const val STATS_LINES = 6
private const val CLOCK_WEEK = 9
private const val NOW_BIG_TITLE = 3
private const val NOW_STRIP = 5
private const val NOW_WORDS = 7
private const val NOW_MINI_PILL = 9
private const val NOW_TIMELINE = 10

/**
 * The parts of [Overlay.hideable] that [style] really draws, in [Overlay.hideable]'s order; a switch for any other
 * would do nothing. Read from each style's painter: change it with the painter.
 */
fun OverlayCatalogue.drawn(
    o: Overlay,
    style: Int,
): List<OverlayPart> {
    val missing: Set<OverlayPart> =
        when (o) {
            Overlay.CLOCK -> {
                if (style == CLOCK_WEEK) setOf(OverlayPart.DATE) else emptySet()
            }

            // Only Cards and Lines can drop their history; Graph and Mirror graph are the history.
            Overlay.STATS -> {
                if (style == STATS_CARDS || style == STATS_LINES) emptySet() else setOf(OverlayPart.GRAPH)
            }

            Overlay.NETWORK -> {
                emptySet()
            }

            // The progress line has no switch: a Scrub dial takes its place, else it shows.
            Overlay.NOW_PLAYING -> {
                setOf(OverlayPart.PROGRESS) +
                    when (style) {
                        NOW_BIG_TITLE, NOW_STRIP, NOW_WORDS, NOW_TIMELINE -> setOf(OverlayPart.APP_ICON)
                        NOW_MINI_PILL -> setOf(OverlayPart.APP_LINE)
                        else -> emptySet()
                    }
            }

            Overlay.TRANSPORT -> {
                if (style == TransportTiles.JUST_THREE) {
                    setOf(OverlayPart.SEEK_BACK, OverlayPart.SEEK_FORWARD)
                } else {
                    emptySet()
                }
            }

            Overlay.AI -> {
                if (style == AiTiles.RINGS || style == AiTiles.FIRST) setOf(OverlayPart.AGENT_LINE) else emptySet()
            }
        }
    return o.hideable - missing
}
