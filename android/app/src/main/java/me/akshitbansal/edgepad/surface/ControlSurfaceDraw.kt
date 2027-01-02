package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.TextUtils
import android.widget.Toast
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.drawFitted
import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.ALPHA_OPAQUE
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.CAPTION_PAD_X_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.HOLD_RING_WIDTH_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.REPORT_WAIT_MS
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TOP_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TRAIL
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val CAPTION_PAD_Y_DP = 7f
private const val EYE_DP = 16f
private const val HINT_GAP_DP = 16f

/**
 * How far above the first hint line the mode caption sits. Wider than [HINT_GAP_DP] so the caption
 * reads as its own sentence rather than as a fifth hint, and wide enough that the two do not touch
 * when the user's font scale grows both of them.
 */
private const val CAPTION_GAP_DP = 28f
private const val FINGER_DP = 10f

/** The hold ring (#75): radius and line, round the finger dot, clear of a fingertip's edge. */
private const val HOLD_RING_DP = 22f

/** The share of the hold (100 ms) that passes before the ring shows, so a quick tap never flashes it. */
private const val HOLD_RING_FROM = 0.25f
private const val RING_START_DEG = -90f
private const val FULL_TURN_DEG = 360f
private const val TRAIL_ALPHA = 200f

/** The air mouse pill and the two drag buttons: where they sit, in dp, or as a share of the screen. */
private const val DRAG_RADIUS_DP = 20f
private const val DRAG_STROKE_DP = 2f
private const val DRAG_HELD_STROKE_DP = 4f

internal fun ControlSurface.drawSurface(canvas: Canvas) {
    if (dark) {
        // Issue #56: every pixel off on an OLED panel, so nothing static is left lit to burn in.
        // Pure black on purpose: the one place DES-D21 does not apply, since off pixels are the point.
        canvas.drawColor(Color.BLACK)
        return
    }
    backdrop.draw(canvas)
    // Easing back in after Air mouse: one layer for everything that was hidden, made only while it fades.
    val fading = chromeAlpha < 1f && !airMode
    if (fading) fadeLayer(canvas)
    // Behind everything else, and gone with the dials when focus hides them.
    if (widgets.active && !dialsHidden) widgets.draw(canvas)
    if (mediaShown()) {
        if (nowPlayingOn) {
            // Sliding the volume dial changes its digits without calling rebuildText; re-lay the card if the speaker
            // moved.
            val name = outputName
            if (!dialsHidden && width > 0 && !name.isNullOrEmpty()) {
                for (i in dials.indices) {
                    val dial = dials[i]
                    if (dial.kind != DialKind.VOLUME || sideSpots[i] != null) continue
                    if (painter.speakerNeedsLayout(perimeter, centres[i], name, valueText(dial))) {
                        layoutNowPlaying(width.toFloat(), height.toFloat())
                        break
                    }
                }
            }
            val icons = state.mediaIcons
            val beside = besideFace()
            surfacePainter.drawNowPlaying(
                canvas,
                nowPlayingBox,
                state.app,
                titleLine,
                subLine,
                // No progress line without a timeline (VLC 3, a stream): nothing to show, and no thumb to grab.
                scrubOnADial || state.duration <= 0,
                scrubbing,
                if (scrubbing) scrubFraction else playedFraction(),
                icons.get(MediaIconStore.ARTWORK),
                icons.forApp(state.app),
                titleSize,
                nowLook,
                cardShift,
                hasPrevious = switching() && state.mediaIndex > 0,
                hasNext = switching() && state.mediaIndex < state.mediaCount - 1,
                beside = beside,
                besideArt = beside?.let { icons.artwork(it.artKey) },
                played = playedText,
                length = lengthText,
                extra = nowExtra,
            )
        }
        if (transportOn) {
            val seek = seeking()
            if (seek) surfacePainter.setSeekSeconds(settings.seekBack, settings.seekForward)
            transportMotion.animate = Motion.enabled()
            val now = SystemClock.uptimeMillis()
            surfacePainter.drawTransport(
                canvas,
                prevHit,
                playHit,
                nextHit,
                state.flag(ControlId.MEDIA_POSITION),
                if (seek) seekBackHit else null,
                if (seek) seekForwardHit else null,
                transportLook,
                transportMotion,
                now,
            )
            if (transportMotion.running(now)) postInvalidateOnAnimation()
        }
    }
    if (!airMode) {
        for (button in topButtons) {
            // Both tints were made in the constructor; picking between them here allocates nothing.
            val lit = button === lockButton && locked
            surfacePainter.drawTopButton(canvas, button.hit, button.icon, button === pressedTop, lit)
        }
        if (!stripHidden) surfacePainter.drawBatteryStrip(canvas, strip, pressedStrip)
    }
    // AND-A-16: the eye-off mark sits in the middle of the surface while the dials or the media are hidden.
    // Not while the hint lines show: they are drawn about the middle of the surface, where this mark would land on them.
    if ((dialsHidden || mediaHidden) && !trackpadOnly && !airMode && !showHints) {
        surfacePainter.drawIcon(canvas, focusIconOn, width / 2f, height / 2f, dp(EYE_DP))
    }
    if (fading) canvas.restore()
    if (airMode) drawAirControls(canvas)
    if (showHints && !airMode) drawHints(canvas)
    // Above the hints and before the fingers: a mode the user has just chosen is worth more of the
    // middle of the screen than the hints are, and the trail belongs over it rather than under it.
    if (captionLine.isNotEmpty()) drawCaption(canvas)
    drawFingers(canvas)
    // Focus hides the dials; [dialAt] stops answering for them in the same breath, so nothing is left
    // taking touches where there is nothing drawn.
    if (!dialsHidden) {
        if (fading) fadeLayer(canvas)
        for (i in dials.indices) drawDial(canvas, i)
        if (fading) canvas.restore()
    }
}

/** The pill that ends Air mouse, and the two drag buttons: what the surface shows besides the pad (#75). */
internal fun ControlSurface.drawAirControls(canvas: Canvas) {
    fill.color = captionTint
    canvas.drawRoundRect(
        width / 2f - pillHalfWidth,
        pillMiddle - pillHalfHeight(),
        width / 2f + pillHalfWidth,
        pillMiddle + pillHalfHeight(),
        pillHalfHeight(),
        pillHalfHeight(),
        fill,
    )
    canvas.drawText(pillLine, width / 2f, pillMiddle + captionPaint.textSize * Type.CAP_CENTRE, captionPaint)
    drawDragButton(canvas, leftHit, leftText, dragSide == TrackpadRecognizer.LEFT)
    drawDragButton(canvas, rightHit, rightText, dragSide == TrackpadRecognizer.RIGHT)
}

internal fun ControlSurface.fadeLayer(canvas: Canvas) {
    canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (chromeAlpha * ALPHA_OPAQUE).toInt())
}

internal fun ControlSurface.pillHalfHeight(): Float = captionPaint.textSize / 2 + dp(CAPTION_PAD_Y_DP)

/**
 * Held, it is filled with the accent and outlined heavier, so the state does not ride on colour alone.
 */
internal fun ControlSurface.drawDragButton(
    canvas: Canvas,
    box: RectF,
    label: String,
    held: Boolean,
) {
    val radius = dp(DRAG_RADIUS_DP)
    fill.color = if (held) accent else captionTint
    canvas.drawRoundRect(box, radius, radius, fill)
    stroke.color = if (held) accent else dim
    stroke.strokeWidth = dp(if (held) DRAG_HELD_STROKE_DP else DRAG_STROKE_DP)
    canvas.drawRoundRect(box, radius, radius, stroke)
    stroke.strokeWidth = dp(Space.HAIR)
    dragPaint.color = if (held) onAccent else ink
    dragPaint.drawFitted(
        canvas,
        label,
        box.centerX(),
        box.centerY() + dragPaint.textSize * Type.CAP_CENTRE,
        box.width() - 2 * dp(Space.M),
    )
}

/**
 * One finger: a cone-shaped tail from faint and thin at the back to solid at the finger. Two: both
 * dots, the line between them and a ring on their span, so a pinch reads as one. More: the dots.
 */
internal fun ControlSurface.drawFingers(canvas: Canvas) {
    if ((fingerCount == 1 || drawingShape) && trailLength > 1) {
        stroke.strokeCap = Paint.Cap.ROUND
        var i = 1
        while (i < trailLength) {
            // Index 0 is the newest sample; each older segment is thinner and fainter. While a shape
            // is being drawn the tail is solid instead: a stroke that fades out behind the finger
            // reads as the pointer moving, which is the one thing shape mode has just stopped doing.
            val fade = if (drawingShape) 1f else 1f - i.toFloat() / trailLength
            stroke.color = ink and RGB_MASK or ((fade * TRAIL_ALPHA).roundToInt() shl ALPHA_SHIFT)
            stroke.strokeWidth = dp(FINGER_DP) * fade
            canvas.drawLine(trailX(i - 1), trailY(i - 1), trailX(i), trailY(i), stroke)
            i++
        }
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.strokeWidth = dp(Space.HAIR)
    }
    if (fingerCount == 2) {
        val mx = (fingerXs[0] + fingerXs[1]) / 2
        val my = (fingerYs[0] + fingerYs[1]) / 2
        val span = hypot(fingerXs[1] - fingerXs[0], fingerYs[1] - fingerYs[0])
        stroke.color = faint
        canvas.drawLine(fingerXs[0], fingerYs[0], fingerXs[1], fingerYs[1], stroke)
        stroke.color = dim
        canvas.drawCircle(mx, my, span / 2, stroke)
    }
    fill.color = ink
    for (i in 0 until fingerCount) canvas.drawCircle(fingerXs[i], fingerYs[i], dp(FINGER_DP) / 2, fill)
    if (fingerCount == 1) drawHold(canvas)
    drawBurst(canvas)
}

/**
 * The hold, made visible (#75): a ring round the finger fills while it stays still and a shape can arm, and
 * a drag shows the ring whole in the accent, so "keep still" and "you are dragging" can be seen. Hidden
 * for the first part of the hold, or every tap would flash a ring. It asks for frames only while filling.
 */
internal fun ControlSurface.drawHold(canvas: Canvas) {
    val progress = if (trackpad.dragging) 1f else trackpad.holdProgress(SystemClock.uptimeMillis()) ?: return
    if (progress < 1f) postInvalidateOnAnimation()
    if (progress < HOLD_RING_FROM) return
    val r = dp(HOLD_RING_DP)
    holdBox.set(fingerXs[0] - r, fingerYs[0] - r, fingerXs[0] + r, fingerYs[0] + r)
    stroke.strokeWidth = dp(HOLD_RING_WIDTH_DP)
    stroke.color = if (trackpad.dragging) accent else dim
    canvas.drawArc(holdBox, RING_START_DEG, FULL_TURN_DEG * progress, false, stroke)
    stroke.strokeWidth = dp(Space.HAIR)
}

internal fun ControlSurface.trailX(back: Int): Float = trail[((trailHead - back + TRAIL) % TRAIL) * 2]

internal fun ControlSurface.trailY(back: Int): Float = trail[((trailHead - back + TRAIL) % TRAIL) * 2 + 1]

/**
 * The media pieces exist only while the laptop has a player open; otherwise their room is trackpad.
 * Focus takes them away as well, and because this is the one gate [down] hit-tests through, they stop
 * answering the finger at the same moment they stop being drawn.
 */
internal fun ControlSurface.mediaShown(): Boolean =
    !trackpadOnly && !mediaHidden && !airMode && (state.app.isNotEmpty() || state.nowPlaying.isNotEmpty())

internal fun ControlSurface.playedFraction(): Float =
    if (state.duration > 0) {
        state.position.coerceAtLeast(0).toFloat() / state.duration
    } else {
        (state.level(ControlId.MEDIA_POSITION) ?: 0) / Dial.MAX_LEVEL
    }

/** AND-A-17: one line per gesture not yet used; a three or four finger line goes when its swipes are remapped. */
internal fun ControlSurface.hintsToShow(): List<String> {
    fun stock(
        a: Gesture,
        b: Gesture,
    ) = settings.gesture(a) == a.default && settings.gesture(b) == b.default
    val slots =
        listOf(
            R.string.surface_hint_one,
            R.string.surface_hint_two,
            R.string.surface_hint_three.takeIf { stock(Gesture.THREE_LEFT, Gesture.THREE_RIGHT) },
            R.string.surface_hint_four.takeIf { stock(Gesture.FOUR_LEFT, Gesture.FOUR_RIGHT) },
            // Slot 4 was press and hold to drag. A new slot, so those who learned that one are shown this.
            null,
            R.string.surface_hint_drag,
        )
    return slots.mapIndexedNotNull { slot, res -> res?.takeIf { hintFade.visible(slot) }?.let(context::getString) }
}

internal fun ControlSurface.drawHints(canvas: Canvas) {
    val y = hintTop()
    val room = width - 2 * dp(Space.L)
    hintLines.forEachIndexed { i, line ->
        hintPaint.drawFitted(canvas, line, width / 2f, y + i * dp(HINT_GAP_DP), room)
    }
}

/**
 * The mode caption, a small accent pill centred one gap above where the first hint line sits — above it
 * whether or not the hints are switched on, so the caption never moves between two phones that differ
 * only in that.
 *
 * The band just above the middle is the part of the surface nothing else claims. Higher up is taken: the
 * battery strip and the button row under it end 84dp down (more under a top cutout), and a top corner
 * dial's label and number sit around 60dp in from both the top and the side at the default height, which
 * is exactly where a line under the buttons would cross them in a locked pad, where the dials are still drawn. Lower down is the media's: both pieces default
 * to the bottom fifth of the screen, and a locked pad still draws those too. The finger trail
 * has no fixed place to avoid, so it is drawn after the caption and crosses over it, which is the right
 * way round — the caption is what the surface is, the trail is what the finger is doing to it.
 */
internal fun ControlSurface.drawCaption(canvas: Canvas) {
    val halfHeight = captionPaint.textSize / 2 + dp(CAPTION_PAD_Y_DP)
    // Owner, 2026-12-03: Show dials sits just under the top buttons, clear of the widgets and the media. With the
    // dials hidden no corner label is drawn there; a locked pad still draws them, so its caption stays below.
    val underButtons = dialsHidden && !locked && !trackpad.selecting
    val middle =
        if (underButtons) {
            (dp(TOP_DP) + dp(Space.TOUCH) / 2) * rowScale + topShift + dp(Space.S) + halfHeight
        } else {
            hintTop() - dp(CAPTION_GAP_DP) - captionPaint.textSize * Type.CAP_CENTRE
        }
    val baseline = middle + captionPaint.textSize * Type.CAP_CENTRE
    val centre = width / 2f
    fill.color = captionTint
    canvas.drawRoundRect(
        centre - captionHalfWidth,
        middle - halfHeight,
        centre + captionHalfWidth,
        middle + halfHeight,
        halfHeight,
        halfHeight,
        fill,
    )
    canvas.drawText(captionLine, centre, baseline, captionPaint)
    val reachX = maxOf(captionHalfWidth, dp(Space.TOUCH) / 2)
    val reachY = maxOf(halfHeight, dp(Space.TOUCH) / 2)
    captionHit.set(centre - reachX, middle - reachY, centre + reachX, middle + reachY)
}

/** Whether the pill drawn now says "hidden" or "locked", which a tap on it undoes. */
internal fun ControlSurface.captionUndoable(): Boolean = captionLine.isNotEmpty() && !airMode && (locked || dialsHidden)

/** The touch ended on the trackpad: the gestures it used no longer need their hint. */
internal fun ControlSurface.learnHints() {
    val changed = hintFade.used(peakFingers - 1) or (trackpad.tapDragged && hintFade.used(HintFade.DRAG))
    peakFingers = 0
    if (changed) hintLines = hintsToShow()
}

/** Where the first hint line sits; the caption is placed off it, so the two move together. */
internal fun ControlSurface.hintTop(): Float = height / 2f - (hintLines.size - 1) * dp(HINT_GAP_DP) / 2

/**
 * Rebuilds [captionLine] for the mode the surface is in now. Called from [enterMode] and from
 * [onSizeChanged], which are between them every moment either half of it can change: what it says comes
 * from the mode, and how much of it fits comes from the width.
 *
 * A caption that ran off both edges would be worse than none, and 45 characters of bold text in a pill
 * is more than a narrow phone at a large font scale has room for, so it is cut here the way the
 * now-playing lines are — with the ellipsis made while it is legal to allocate one. The pill's width is
 * measured here too, for the same reason.
 */
internal fun ControlSurface.rebuildCaption() {
    val res =
        when {
            locked -> R.string.surface_locked_caption
            airMode -> null
            dialsHidden -> R.string.surface_focus_caption
            trackpad.selecting -> R.string.capture_drag_caption
            else -> null
        }
    if (res == null || width == 0) {
        captionLine = ""
        return
    }
    captionLine =
        TextUtils
            .ellipsize(
                context.getString(res),
                captionPaint,
                width - 2 * dp(Space.L + CAPTION_PAD_X_DP),
                TextUtils.TruncateAt.END,
            ).toString()
    captionHalfWidth = captionPaint.measureText(captionLine) / 2 + dp(CAPTION_PAD_X_DP)
}

internal fun ControlSurface.icon(
    id: Int,
    color: Int,
): Drawable = checkNotNull(context.getDrawable(id)).mutate().apply { setTint(color) }

internal fun ControlSurface.drawDial(
    canvas: Canvas,
    i: Int,
) {
    val dial = dials[i]
    painter.height = heights[i]
    painter.spot = sideSpots[i]
    surfacePainter.drawDial(
        canvas,
        perimeter,
        dial,
        centres[i],
        shownAfter[i],
        shownBefore[i],
        valueText(dial),
        pt,
        outputName,
        outputIcon,
    )
}

/** AND-A-26: unreported after [REPORT_WAIT_MS] means never, so a dash replaces the loading ellipsis. */
internal fun ControlSurface.blank(): String =
    if (SystemClock.elapsedRealtime() - openedAt > REPORT_WAIT_MS) unavailableText else unknownText

/** AND-A-3 / AND-A-26: a level dial with no report ignores the slide, so say why when it is touched. */
internal fun ControlSurface.hintIfUnreported(dial: Dial) {
    if (dial.control == null || dial.known) return
    val text = if (blank() === unavailableText) R.string.surface_not_reported else R.string.surface_waiting
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/** What a dial's text was last built from, and the text: drawing asks every frame and must not build it again. */
internal class DialText {
    var mode = -1
    var number = 0
    var word: String? = null
    var text = ""
}

internal fun ControlSurface.valueText(dial: Dial): String {
    val cached = dialTexts.getOrPut(dial) { DialText() }
    val timed = state.duration > 0
    val mode =
        (if (dial.known) 1 else 0) + (if (dial.flag) 2 else 0) + (if (dial.armed) 4 else 0) +
            (if (timed) 8 else 0) + (if (blank() === unavailableText) 16 else 0)
    val number =
        when {
            dial.kind == DialKind.ZOOM -> {
                dial.steps
            }

            dial.kind == DialKind.REFRESH -> {
                state.refreshRates.getOrNull(dial.value) ?: -1
            }

            dial.kind == DialKind.MEDIA && timed && dial.armed -> {
                (dial.level / Dial.MAX_LEVEL * state.duration).roundToInt()
            }

            dial.kind == DialKind.MEDIA && timed -> {
                state.position
            }

            else -> {
                dial.value
            }
        }
    val word = if (dial.kind == DialKind.DEVICES) devices.names.getOrNull(devices.activeIndex) else null
    if (cached.mode != mode || cached.number != number || cached.word != word) {
        cached.mode = mode
        cached.number = number
        cached.word = word
        cached.text = buildValueText(dial)
    }
    return cached.text
}

private fun ControlSurface.buildValueText(dial: Dial): String =
    when (dial.kind) {
        DialKind.VOLUME -> {
            when {
                !dial.known -> blank()
                dial.flag -> muteText
                else -> dial.value.toString()
            }
        }

        DialKind.BRIGHTNESS -> {
            if (dial.known) dial.value.toString() else blank()
        }

        DialKind.REFRESH -> {
            // The level is an index; the rate it stands for is only knowable from the laptop's list.
            val rate = if (dial.known) state.refreshRates.getOrNull(dial.value) else null
            if (rate != null) context.latinString(R.string.dial_refresh_value, rate) else blank()
        }

        DialKind.MEDIA -> {
            when {
                state.duration > 0 && dial.armed -> {
                    Clock.format(
                        (dial.level / Dial.MAX_LEVEL * state.duration).roundToInt(),
                    )
                }

                state.duration > 0 -> {
                    Clock.format(state.position)
                }

                dial.known -> {
                    "${dial.value}%"
                }

                else -> {
                    blank()
                }
            }
        }

        DialKind.ZOOM -> {
            if (dial.steps > 0) "+${dial.steps}" else dial.steps.toString()
        }

        DialKind.DEVICES -> {
            // Cut short: the dial is a corner wide and a laptop's name is whatever its owner typed.
            devices.names.getOrNull(devices.activeIndex)?.let { DeviceSwitch.fit(it) } ?: unknownText
        }

        DialKind.APP_SWITCHER, DialKind.SCROLL, DialKind.SCROLL_H, DialKind.DESKTOPS, DialKind.TABS -> {
            ""
        }
    }
