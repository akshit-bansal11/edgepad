package me.akshitbansal.edgepad.surface

import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.text.TextUtils
import me.akshitbansal.edgepad.CornerPosition
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.cornerRadius
import me.akshitbansal.edgepad.excludeSystemGestures
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.protocol.OutputKind
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.CAPTION_PAD_X_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TOP_BUTTON_OFFSET_LANDSCAPE_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TOP_BUTTON_OFFSET_PORTRAIT_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TOP_DP
import kotlin.math.abs

/** How long a player's card must stand still before it is kept to slide in beside another. */
private const val FACE_SETTLE_MS = 500L

/** How far a long now-playing title shrinks, as a share of its size, before it is cut short. */
private const val TITLE_FLOOR = 0.8f

/** A digit of the playing time. */
private val DIGIT = Regex("[0-9]")

private val CORNER_POSITIONS =
    intArrayOf(
        CornerPosition.TOP_LEFT,
        CornerPosition.TOP_RIGHT,
        CornerPosition.BOTTOM_RIGHT,
        CornerPosition.BOTTOM_LEFT,
    )

/** How deep the system back gesture is kept off a dial, in dp: wider than the edge strip Android reads it from. */
private const val GESTURE_EXCLUDE_DEPTH_DP = 56f

private const val SAMPLE_DP = 8f

/** The air mouse pill and the two drag buttons: where they sit, in dp, or as a share of the screen. */
private const val PILL_MIDDLE_DP = 36f
private const val DRAG_HEIGHT_DP = 88f
private const val DRAG_BOTTOM_DP = 32f
private const val DRAG_WIDE_DP = 104f
private const val DRAG_EDGE_DP = 24f
private const val DRAG_SIDE_SHARE = 0.07f
private const val DRAG_WIDTH_SHARE = 0.4f
private const val DRAG_LEFT_SHARE = 0.6f
private const val DRAG_TOP_SHARE = 0.14f

private const val TOP_CENTRE = 0.5f
private const val DIAL_GAP_DP = 16f

/**
 * Another player came to the card, by a swipe or because it started playing: it slides in from its side, the
 * one before it sliding out the other way, so the cards are seen to move rather than swap. Also remembers the
 * card once it has stood still, for the next slide.
 */
internal fun ControlSurface.followPlayers() {
    val index = state.mediaIndex
    val count = state.mediaCount
    if (count != facesCount) {
        faces.clear()
        facesCount = count
    }
    val moved = shownIndex >= 0 && index != shownIndex
    if (moved && count > 1 && switching() && nowPlayingOn && !nowPlayingBox.isEmpty) {
        outgoing = faces[shownIndex]
        // The new card sits on the side its place is on; a swipe that already slid there lands where it is.
        val width = nowPlayingBox.width()
        cardShift = (cardShift + if (index > shownIndex) width else -width).coerceIn(-width, width)
        if (!swipingCard) slideCard(0f)
    }
    shownIndex = index
    // The laptop sends a new player's title before its place, so a card is only kept once it has stood still.
    val key = "$index\n${state.app}\n$titleLine"
    if (key != faceKey) {
        faceKey = key
        removeCallbacks(rememberFace)
        postDelayed(rememberFace, FACE_SETTLE_MS)
    }
}

/** The card beside the one playing: the one sliding out after a switch, else the one a swipe is uncovering. */
internal fun ControlSurface.besideFace(): CardFace? =
    when {
        cardShift == 0f -> null
        outgoing != null -> outgoing
        cardShift < 0f -> faces[state.mediaIndex + 1]
        else -> faces[state.mediaIndex - 1]
    }

internal fun ControlSurface.keepFace() {
    if (state.mediaCount < 2 || state.app.isEmpty()) return
    val icons = state.mediaIcons
    // The app's name under the title: the time it showed would only be stale beside the card playing now.
    faces[state.mediaIndex] =
        CardFace(state.app, titleLine, state.app, titleSize, icons.forApp(state.app), icons.playingKey)
}

internal fun ControlSurface.applyState() {
    for (dial in dials) {
        // The refresh dial's range is the laptop's list of rates, which only arrives once it connects.
        if (dial.kind == DialKind.REFRESH) {
            dial.maxLevel = (state.refreshRates.size - 1).coerceAtLeast(0).toFloat()
        }
        val control = dial.control ?: continue
        state.level(control)?.let { dial.fromLaptop(it, state.flag(control)) }
    }
}

internal fun ControlSurface.layoutSurface(
    w: Int,
    h: Int,
) {
    // The rulers bend round the display's own rounded corners exactly, so they sit in the phone's real
    // corners; a square display gets a small bend anyway. A dial taller than the rounding shortens its marks
    // in the corner rather than widening the bend, which is what keeps them from crossing. See [RulerGeometry].
    val insets = rootWindowInsets
    var corner = 0
    if (insets != null) {
        for (position in CORNER_POSITIONS) corner = maxOf(corner, insets.cornerRadius(position))
    }
    perimeter = Perimeter(w.toFloat(), h.toFloat(), RulerGeometry.bend(corner.toFloat(), density))
    dials.forEachIndexed { i, dial ->
        // A half of a split corner sits off the corner on its own edge, clear of the bend; [DialSpan] below
        // trims it where it would meet its neighbour.
        centres[i] =
            if (dial.slot == Dial.WHOLE) {
                perimeter.lengthAt(dial.corner.toFloat())
            } else {
                perimeter.lengthAtSlot(dial.slot, dp(painter.halfLengthDp) / 2f)
            }
        // Set here as well as on a touch, so a ruler at rest is drawn the way its dial turns.
        dial.sign = dialSign(settings, perimeter, dial.kind, centres[i])
    }
    // What a dial takes from the trackpad: as deep as its marks reach, and the margin round that.
    val thickness = heights.map { dp(RulerGeometry.indicatorEnd(it, armed = false)) }
    dialOwn = thickness.map { DialHit.own(it, density) }
    dialWide = thickness.map { DialHit.wide(it, density) }
    backdrop.resize(w, h)
    // A punch-hole or notch over the middle of the top edge pushes the strip below it, and the button row
    // the same distance with it, so neither sits under the camera.
    val topReach = (topButtons.maxOfOrNull { abs(it.side) } ?: 0f) * topButtonOffsetDp(w.toFloat(), h.toFloat())
    // The battery strip is never wider than the button row, so the row's keep-out zone covers it too.
    val stripRoom = BatteryStrip.roomDp(topReach)
    // The window's insets can come without the cutout, as they did on a Galaxy M42 on Android 13 (5.2.3's pages
    // read 0 too), so the display's own cutout stands in; it is the physical one and rotates with the screen.
    var cutouts = insets?.displayCutout?.boundingRects.orEmpty()
    // [android.view.Display.getCutout] is Android 10.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cutouts.isEmpty()) {
        cutouts = display?.cutout?.boundingRects.orEmpty()
    }
    topShift = strip.cutoutShift(w, cutouts, dp(Space.XS), dp(stripRoom))
    layoutPieces(w.toFloat(), h.toFloat())
    widgets.layout(w.toFloat(), h.toFloat())
    strip.layout(w, topShift, dp(stripRoom))
    // No ruler runs under the buttons at the top, and neighbours stop short of each other — which is
    // what keeps two dials on the same edge clear of each other.
    // A dial the user puts in the top-middle slot is the one exception: it is centred inside the
    // buttons' zone, so the cut cannot push it out of its own place, and it shares the space.
    // The zone is read off the row rather than fixed, so the spacing and the button count are tied
    // together through it: four buttons reaching ±1.5 at 64dp claimed 132dp either side of the centre,
    // and five reaching ±2 at the same spacing would claim 164dp — more than a 360dp phone has to give,
    // leaving 16dp of edge at each end and both top dials nowhere to sit. The step is per orientation,
    // so the zone is too: 148dp either side sideways, 132dp upright, where the screen is narrowest and
    // the 16dp the tighter step saves at each end goes back to the top corner dials. See
    // [TOP_BUTTON_OFFSET_PORTRAIT_DP].
    val topCentre = perimeter.lengthAt(TOP_CENTRE)
    // The battery strip above the row is centred on the same edge and never wider than the row ([stripRoom]).
    val zone = dp(maxOf(topReach + Space.TOUCH / 2, stripRoom / 2) + Space.M)
    keepOut[0] = topCentre - zone
    keepOut[1] = topCentre + zone
    // A split corner's text stays out of the same zone, which is centred on the top edge.
    painter.clearOf(w / 2f - zone, w / 2f + zone)
    DialSpan.compute(centres, dp(painter.halfLengthDp), perimeter.length, keepOut, dp(DIAL_GAP_DP), after, before)
    after.copyInto(shownAfter)
    before.copyInto(shownBefore)
    getLocationInWindow(sideOrigin)
    clearSideDials(w.toFloat(), h.toFloat(), cutouts)
    excludeBackGesture()
    rebuildText()
    // The caption is cut to the width it has to fit in, so a new width is a new cut.
    rebuildCaption()
    layoutAir(w.toFloat(), h.toFloat())
}

/**
 * Vertical and Horizontal: gathers what the surface draws besides the dials, cuts each ruler short of it and places
 * the dials' text clear of it ([SideLabels]). The camera [cutouts] come in the window's pixels, which are not this
 * view's while the navigation bar is shown.
 */
private fun ControlSurface.clearSideDials(
    w: Float,
    h: Float,
    cutouts: List<Rect>,
) {
    sideBlocks = FloatArray(0)
    sideSpots.fill(null)
    val style = settings.dialStyle
    if (style != DialStyle.VERTICAL && style != DialStyle.HORIZONTAL) return
    val blocks = drawnBlocks(w, h)
    for (cut in cutouts) {
        val x = sideOrigin[0].toFloat()
        val y = sideOrigin[1].toFloat()
        blocks.addAll(listOf(cut.left - x, cut.top - y, cut.right - x, cut.bottom - y))
    }
    sideBlocks = blocks.toFloatArray()
    for (i in dials.indices) {
        val depth = dp(RulerGeometry.indicatorEnd(heights[i], armed = true))
        val step = dp(Space.XS)
        val least = dp(Space.XL)
        shownAfter[i] = SideLabels.reach(perimeter, centres[i], 1f, after[i], depth, step, sideBlocks, pt)
        shownBefore[i] = SideLabels.reach(perimeter, centres[i], -1f, before[i], depth, step, sideBlocks, pt)
        // A dial under a widget can still be slid: the widget takes the drawing, not the touch.
        after[i] = maxOf(shownAfter[i], minOf(least, after[i]))
        before[i] = maxOf(shownBefore[i], minOf(least, before[i]))
    }
    placeSideLabels()
}

/** Each Vertical or Horizontal dial's text, placed again when the layout or the speaker's name changes. */
private fun ControlSurface.placeSideLabels() {
    val blocks = sideBlocks
    if (blocks.isEmpty()) return
    for (i in dials.indices) {
        painter.height = heights[i]
        val name = if (dials[i].kind == DialKind.VOLUME) outputName else null
        sideSpots[i] =
            painter.placeSide(perimeter, centres[i], dials[i].label, valueText(dials[i]), name, blocks)
    }
}

/**
 * The pill and the two drag buttons. Upright, the buttons sit side by side along the bottom edge, about
 * 40% of the width each; sideways, they are a strip down the right edge with Left the taller. All of it is
 * made here so drawing allocates nothing.
 */
internal fun ControlSurface.layoutAir(
    w: Float,
    h: Float,
) {
    pillLine =
        TextUtils
            .ellipsize(
                context.getString(R.string.air_pill),
                captionPaint,
                w - 2 * dp(Space.L + CAPTION_PAD_X_DP),
                TextUtils.TruncateAt.END,
            ).toString()
    pillHalfWidth = captionPaint.measureText(pillLine) / 2 + dp(CAPTION_PAD_X_DP)
    pillMiddle = topShift + dp(PILL_MIDDLE_DP)
    val reach = maxOf(pillHalfWidth, dp(Space.TOUCH) / 2)
    pillHit.set(w / 2 - reach, pillMiddle - dp(Space.TOUCH) / 2, w / 2 + reach, pillMiddle + dp(Space.TOUCH) / 2)
    if (w > h) {
        val right = w - dp(DRAG_EDGE_DP)
        val left = right - dp(DRAG_WIDE_DP)
        val top = h * DRAG_TOP_SHARE
        val room = h * (1 - 2 * DRAG_TOP_SHARE) - dp(Space.M)
        leftHit.set(left, top, right, top + room * DRAG_LEFT_SHARE)
        rightHit.set(left, leftHit.bottom + dp(Space.M), right, top + room + dp(Space.M))
    } else {
        val bottom = h - dp(DRAG_BOTTOM_DP)
        val top = bottom - dp(DRAG_HEIGHT_DP)
        val edge = w * DRAG_SIDE_SHARE
        val each = w * DRAG_WIDTH_SHARE
        leftHit.set(edge, top, edge + each, bottom)
        rightHit.set(w - edge - each, top, w - edge, bottom)
    }
}

/**
 * The step between neighbouring top buttons, which the surface's two orientations do not share. It is a
 * function of the size rather than a field because [layoutPieces] and [onSizeChanged] both need it and
 * [onSizeChanged] is the only caller of either. See [TOP_BUTTON_OFFSET_PORTRAIT_DP] for why 48 is a
 * floor rather than a preference.
 */
internal fun ControlSurface.topButtonOffsetDp(
    w: Float,
    h: Float,
): Float = if (w > h) TOP_BUTTON_OFFSET_LANDSCAPE_DP else TOP_BUTTON_OFFSET_PORTRAIT_DP

// ponytail: how far the bottom corners' words reach, as measured on a 360 dp phone; ask the painter if it varies.
private const val CORNER_WORDS_WIDE_DP = 68f
private const val CORNER_WORDS_TALL_DP = 70f

internal fun ControlSurface.layoutPieces(
    w: Float,
    h: Float,
) {
    val touch = dp(Space.TOUCH) / 2
    val (tx, ty) = pieces.getValue(MediaPiece.TRANSPORT)
    val scale = transportLook.scale
    // The drawn box first (into the rects, overwritten below), so its centre keeps above the floor.
    val box = transportRects
    PieceGeometry.transportBox(
        w,
        h,
        tx,
        ty,
        density,
        scale,
        box,
        seek = true,
        look = transportLook,
    )
    val halfW = (box[2] - box[0]) / 2
    val halfH = (box[3] - box[1]) / 2
    OverlayPlacement.clampFractions(tx, ty, halfW, halfH, w, h, placed)
    // Upright a row with five buttons cannot pass between ZOOM and TABS at 48 dp each, so it goes above them.
    if (h > w) {
        placed[1] =
            OverlayPlacement.aboveCorners(
                placed[0] * w,
                placed[1] * h,
                halfW,
                maxOf(halfH, touch),
                w,
                h,
                dp(CORNER_WORDS_WIDE_DP + Space.S),
                dp(CORNER_WORDS_TALL_DP + Space.S),
            ) / h
    }
    PieceGeometry.transport(
        w,
        h,
        placed[0],
        placed[1],
        density,
        scale,
        Space.TOUCH,
        transportRects,
        seek = true,
        look = transportLook,
    )
    playHit.set(transportRects[0], transportRects[1], transportRects[2], transportRects[3])
    prevHit.set(transportRects[4], transportRects[5], transportRects[6], transportRects[7])
    nextHit.set(transportRects[8], transportRects[9], transportRects[10], transportRects[11])
    seekBackHit.set(transportRects[12], transportRects[13], transportRects[14], transportRects[15])
    seekForwardHit.set(transportRects[16], transportRects[17], transportRects[18], transportRects[19])
    layoutNowPlaying(w, h)
    val offset = dp(topButtonOffsetDp(w, h))
    val top = dp(TOP_DP) + topShift
    for (button in topButtons) {
        val cx = w / 2 + button.side * offset
        button.hit.set(cx - touch, top - touch, cx + touch, top + touch)
    }
    keepCornerTextClear(w, top, offset)
}

/** Tells the painter where the top buttons are drawn, and the media row, for the corners' text to keep clear of. */
private fun ControlSurface.keepCornerTextClear(
    w: Float,
    top: Float,
    offset: Float,
) {
    val icon = dp(SurfacePainter.ICON_DP) / 2
    val reach = (topButtons.maxOfOrNull { abs(it.side) } ?: 0f) * offset + icon
    val buttons =
        if (topButtons.isEmpty()) null else floatArrayOf(w / 2 - reach, top - icon, w / 2 + reach, top + icon)
    val media =
        if (!transportOn) {
            null
        } else {
            val row = RectF(prevHit)
            row.union(playHit)
            row.union(nextHit)
            if (seeking()) {
                row.union(seekBackHit)
                row.union(seekForwardHit)
            }
            floatArrayOf(row.left, row.top, row.right, row.bottom)
        }
    painter.keepWholeClear(buttons, media)
}

/** Keeps Android's back gesture off each dial; the bottom edge (home) cannot be claimed. */
internal fun ControlSurface.excludeBackGesture() {
    val step = dp(SAMPLE_DP)
    for (i in dials.indices) {
        val rect = exclusions[i]
        perimeter.point(centres[i] - before[i], pt)
        rect.set(pt[0].toInt(), pt[1].toInt(), pt[0].toInt(), pt[1].toInt())
        var s = centres[i] - before[i] + step
        while (s <= centres[i] + after[i]) {
            perimeter.point(s, pt)
            rect.union(pt[0].toInt(), pt[1].toInt())
            s += step
        }
        val depth = dp(GESTURE_EXCLUDE_DEPTH_DP).toInt()
        rect.inset(-depth, -depth)
    }
    excludeSystemGestures(exclusions)
}

/**
 * The now-playing box, centred on the piece's position. It is the look's designed size, and for a long title grows
 * to both sides as far as [PlayerRoom] lets it, so its centre never moves; what still does not fit is cut with an
 * ellipsis.
 */
internal fun ControlSurface.layoutNowPlaying(
    w: Float,
    h: Float,
) {
    val (nx, ny) = pieces.getValue(MediaPiece.NOW_PLAYING)
    val bounds = NowPlayingTiles.bounds(nowLook)
    val unit = NowPlayingTiles.UNIT_DP * density * nowLook.scale
    val half = bounds.width * unit / 2
    val tall = bounds.height * unit / 2
    OverlayPlacement.clampCentre(nx, ny, half, tall, w, h, placed)
    val grown = grownHalf(placed[0], placed[1], half, tall, w, unit)
    nowExtra = (grown - half) * 2 / unit
    nowPlayingBox.set(placed[0] - grown, placed[1] - tall, placed[0] + grown, placed[1] + tall)
    val touch = dp(Space.TOUCH) / 2
    val geometry = NowPlayingTiles.geometry(nowLook, nowExtra)
    val line = geometry.track
    val drawn = geometry.bounds
    if (line == null) {
        progressHit.setEmpty()
        return
    }
    val y = nowPlayingBox.top + (line.top - drawn.top) * unit
    progressHit.set(
        nowPlayingBox.left + (line.left - drawn.left) * unit,
        y - touch,
        nowPlayingBox.left + (line.right - drawn.left) * unit,
        y + touch,
    )
}

/**
 * Tells the ruler painter what the speaker's name must stay clear of and lays it out, before the player card is
 * sized round it: the battery strip, the top buttons, the transport, the card as designed and the widgets.
 */
private fun ControlSurface.placeSpeaker(
    w: Float,
    h: Float,
) {
    painter.mutedWord = muteText
    painter.keepClear(drawnBlocks(w, h).toFloatArray())
}

/**
 * What the surface draws besides its dials, each as left, top, right, bottom: the battery strip, the top buttons,
 * the transport, the card as designed and the widgets.
 */
private fun ControlSurface.drawnBlocks(
    w: Float,
    h: Float,
): ArrayList<Float> {
    val blocks = ArrayList<Float>()

    fun block(r: RectF) {
        blocks.addAll(listOf(r.left, r.top, r.right, r.bottom))
    }
    block(strip.hit)
    for (button in topButtons) block(button.hit)
    if (transportOn) {
        block(prevHit)
        block(playHit)
        block(nextHit)
        if (seeking()) {
            block(seekBackHit)
            block(seekForwardHit)
        }
    }
    if (nowPlayingOn) {
        val (x, y) = pieces.getValue(MediaPiece.NOW_PLAYING)
        val bounds = NowPlayingTiles.bounds(nowLook)
        val unit = NowPlayingTiles.UNIT_DP * density * nowLook.scale
        val half = bounds.width * unit / 2
        val tall = bounds.height * unit / 2
        OverlayPlacement.clampCentre(x, y, half, tall, w, h, placed)
        block(RectF(placed[0] - half, placed[1] - tall, placed[0] + half, placed[1] + tall))
    }
    if (widgets.active) widgets.forEachBox(::block)
    return blocks
}

/** The speaker's name as laid out by each volume dial. */
private fun ControlSurface.speakerBoxes(): List<FloatArray> {
    val name = outputName ?: return emptyList()
    return dials.indices
        .filter { dials[it].kind == DialKind.VOLUME }
        .mapNotNull {
            painter.height = heights[it]
            painter.speaker(perimeter, centres[it], name)?.box
        }
}

/**
 * Half the now-playing box's width for the text it shows, [half] as designed: it never reaches over a dial, the
 * transport, a button, the battery strip or a widget. The time's digits are measured as noughts, so the card does
 * not move as the seconds pass.
 */
private fun ControlSurface.grownHalf(
    cx: Float,
    cy: Float,
    half: Float,
    tall: Float,
    w: Float,
    unit: Float,
): Float {
    val wanted = surfacePainter.nowPlayingWanted(nowLook, titleLine, subLine.replace(DIGIT, "0"))
    if (wanted <= 0f) return half
    val room = PlayerRoom(cx, cy - tall, cy + tall, half, w, dp(Space.S))

    fun block(r: RectF) = room.block(r.left, r.top, r.right, r.bottom)
    for (r in exclusions) room.block(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    if (transportOn) {
        block(prevHit)
        block(playHit)
        block(nextHit)
        if (seeking()) {
            block(seekBackHit)
            block(seekForwardHit)
        }
    }
    for (button in topButtons) block(button.hit)
    block(strip.hit)
    if (widgets.active) widgets.forEachBox(::block)
    for (box in speakerBoxes()) room.block(box[0], box[1], box[2], box[3])
    for (spot in sideSpots) {
        if (spot != null) room.block(spot.left, spot.top, spot.left + spot.wide, spot.top + spot.tall)
    }
    return room.half(half + wanted * unit / 2)
}

internal fun ControlSurface.rebuildText() {
    val output = state.output
    if (output != shownOutput) {
        shownOutput = output
        outputName = output?.name?.trim()
        outputIcon =
            output?.let {
                when (it.kind) {
                    OutputKind.SPEAKER -> speakerIcon
                    OutputKind.HEADPHONES -> headphonesIcon
                    else -> otherOutputIcon
                }
            }
        if (width > 0) placeSideLabels()
        // The volume dial's output is read with the surface, since the dials are not views of their own.
        baseDescription =
            if (output == null) {
                context.getString(R.string.surface_description)
            } else {
                context.getString(R.string.surface_description_output, output.name)
            }
        describedTitle = null
    }
    val playing = state.nowPlaying
    // TalkBack reads the title as the laptop first had it (TEXT 26), not the cleaned line drawn on screen.
    val spoken = state.nowPlayingFull.ifEmpty { playing }
    if (spoken != describedTitle) {
        describedTitle = spoken
        contentDescription = if (spoken.isEmpty()) baseDescription else "$baseDescription. $spoken"
    }
    titlePaint.color = if (playing.isEmpty()) dim else ink
    // Not cut to the card here: it may grow to fit, and the drawing cuts what still does not.
    val room = width.toFloat()
    // A long title shrinks a step first, so a large system font still shows the whole of a short one (#17).
    val titleBase = titlePaint.textSize
    val fitted =
        fitText(playing.ifEmpty { nothingPlaying }, room, titleBase, TITLE_FLOOR) { s, size ->
            titlePaint.textSize = size
            titlePaint.measureText(s)
        }
    titlePaint.textSize = titleBase
    titleLine = fitted.text
    titleSize = fitted.size
    // The app's name as the laptop spells it: sentence case, never shouted.
    val app = state.app
    val sub =
        when (subLine(app, state.duration, scrubOnADial)) {
            SubLine.APP_AND_TIME -> {
                // The changing time is always kept; only the app's name is cut, and only as far as it must.
                val position = Clock.format(state.position)
                val duration = Clock.format(state.duration)
                val bare = context.getString(R.string.surface_app_time, "", position, duration)
                val name =
                    TextUtils.ellipsize(
                        app,
                        subPaint,
                        appRoom(room, subPaint.measureText(bare)),
                        TextUtils.TruncateAt.END,
                    )
                context.getString(R.string.surface_app_time, name, position, duration)
            }

            SubLine.TIME -> {
                context.getString(R.string.surface_time, Clock.format(state.position), Clock.format(state.duration))
            }

            SubLine.APP -> {
                app
            }
        }
    subLine = TextUtils.ellipsize(sub, subPaint, room, TextUtils.TruncateAt.END).toString()
    // The timeline's two ends; empty without a timeline, so nothing is drawn there.
    playedText = if (state.duration > 0) Clock.format(state.position) else ""
    lengthText = if (state.duration > 0) Clock.format(state.duration) else ""
    if (width > 0) layoutNowPlaying(width.toFloat(), height.toFloat())
}
