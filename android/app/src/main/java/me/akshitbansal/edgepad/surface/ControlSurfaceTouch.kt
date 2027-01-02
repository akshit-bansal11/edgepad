package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.ALPHA_OPAQUE
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.HOLD_RING_WIDTH_DP
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.MAX_POINTERS
import me.akshitbansal.edgepad.surface.ControlSurface.Companion.TRAIL
import me.akshitbansal.edgepad.video.LaptopControlService
import kotlin.math.abs
import kotlin.math.roundToInt

/** How long a grip's ring shows: feedback to be seen, not a move, so not Motion's faster reveal. */
private const val BURST_MS = 300L

/** The ring a hold leaves (#104): its radius, and how much wider the second ring of a stroke is. */
private const val BURST_RING_DP = 34f
private const val BURST_STEP_DP = 14f

/** A finger went down on a drag button: that mouse button is held and the tilt moves the pointer (#75). */
internal fun ControlSurface.pressDrag(side: Int) {
    dragSide = side
    send(Frame.PointerButton(side, true))
    haptic()
    air()?.clutchDown()
}

/** Lets go of a held drag button: the finger lifted, or something took the touch away first. */
internal fun ControlSurface.releaseDrag() {
    if (dragSide < 0) return
    send(Frame.PointerButton(dragSide, false))
    dragSide = -1
}

internal fun ControlSurface.down(event: MotionEvent) {
    val x = event.x
    val y = event.y
    val media = mediaShown()
    // A media piece may be placed over a dial; it sits behind it, so the dial takes the touch.
    val dial = dialAt(x, y)
    val button = if (media && transportOn && dial < 0) transportAt(x, y) else null
    val seek = if (media && transportOn && dial < 0) seekAt(x, y) else 0
    // Air mouse hides the top row and the strip, so they take no touch either.
    val top = if (airMode) null else topButtons.firstOrNull { it.hit.contains(x, y) }
    // The pad would move the very cursor that is dragging here.
    val laptop = LaptopControlService.live?.touching == true
    when {
        top != null -> {
            pressedTop = top
        }

        airMode && pillHit.contains(x, y) -> {
            pressedPill = true
        }

        captionUndoable() && captionHit.contains(x, y) -> {
            pressedCaption = true
        }

        airMode && laptop && !locked && (leftHit.contains(x, y) || rightHit.contains(x, y)) -> {
            laptopOnPad = true
        }

        // Only a finger on a button holds it, and only on an unlocked pad: a resting finger elsewhere just aims.
        airMode && !locked && leftHit.contains(x, y) -> {
            pressDrag(TrackpadRecognizer.LEFT)
        }

        airMode && !locked && rightHit.contains(x, y) -> {
            pressDrag(TrackpadRecognizer.RIGHT)
        }

        // Empty when there are no chips, so a hidden strip takes no touch.
        !airMode && strip.hit.contains(x, y) -> {
            pressedStrip = true
        }

        button != null -> {
            buttonDown = button
            transportMotion.press(TransportMotion.buttonOf(button), SystemClock.uptimeMillis())
            haptic()
            Sounds.click(context)
            send(button.frame())
        }

        seek != 0 -> {
            seekDown = seek
            transportMotion.press(if (seek < 0) 0 else TransportTiles.BUTTONS - 1, SystemClock.uptimeMillis())
            haptic()
            Sounds.click(context)
            send(Seek.frame(if (seek < 0) -settings.seekBack else settings.seekForward))
        }

        // Only the dot on the progress line seeks: the rest of the line is the card, so a swipe never seeks.
        media && nowPlayingOn && dial < 0 && !scrubOnADial && state.duration > 0 && onThumb(x, y) -> {
            scrubbing = true
            scrubTo(x)
        }

        // The card itself, off its buttons and its dot, with another player to go to: a slide sideways switches.
        // With one player the card takes no touch, and the trackpad under it works as it always did.
        media && nowPlayingOn && dial < 0 && swipeable() && nowPlayingBox.contains(x, y) -> {
            swipingCard = true
            // Caught mid-slide, the card goes on from where it is.
            cardSlide.cancel()
            removeCallbacks(switchUnanswered)
            outgoing = null
            swipeX = x - cardShift
            swipeY = y
        }

        else -> {
            activeDial = dial
            when {
                activeDial >= 0 -> {
                    dials[activeDial].down()
                    dials[activeDial].sign =
                        dialSign(settings, perimeter, dials[activeDial].kind, centres[activeDial])
                    hintIfUnreported(dials[activeDial])
                    lastS = hit[0]
                    if (canChangeDials()) {
                        holdX = x
                        holdY = y
                        postDelayed(dialHeld, holdTimeout())
                    }
                }

                // A locked pad refuses the touch here too, not only on the samples that follow: the
                // finger never reaches the recogniser and no dot is drawn for it, so the surface does
                // not spend the gesture pretending to listen.
                onTrackpad() && laptop -> {
                    laptopOnPad = true
                }

                onTrackpad() -> {
                    feed(TrackpadRecognizer.Action.DOWN, event, exclude = -1)
                    trailLength = 0
                    fingers(event, exclude = -1)
                    timeHold()
                }
            }
        }
    }
}

internal fun ControlSurface.move(event: MotionEvent) {
    when {
        scrubbing -> {
            scrubTo(event.x)
        }

        swipingCard -> {
            cardShift = pageShift(event.x - swipeX)
        }

        activeDial >= 0 -> {
            // A finger that has left its place is sliding: no hold comes of it, even if it comes back.
            if (Dial.leftItsPlace(event.x - holdX, event.y - holdY, holdSlop)) removeCallbacks(dialHeld)
            for (h in 0 until event.historySize) slideTo(event.getHistoricalX(h), event.getHistoricalY(h))
            slideTo(event.x, event.y)
        }

        onTrackpad() -> {
            for (h in 0 until event.historySize) feedHistorical(event, h)
            feed(TrackpadRecognizer.Action.MOVE, event, exclude = -1)
            fingers(event, exclude = -1)
            holdFeedback()
        }
    }
}

/**
 * The tick that tells the finger its hold has become a drag or a stroke, and the flag [drawFingers]
 * draws the trail solid on. The recogniser owns the decision; this only notices the moment it changes,
 * so one hold ticks once rather than once per touch sample.
 */
internal fun ControlSurface.holdFeedback() {
    drawingShape = trackpad.shaping
    if (trackpad.held == holdTicked) return
    holdTicked = trackpad.held
    if (!holdTicked) return
    haptic()
    Sounds.hold(context)
    startBurst()
}

/**
 * #104: one ring where a held finger has gripped the button, two where two fingers have armed a stroke. The ring
 * fades over [BURST_MS]; with animations removed it shows whole for that long, then goes.
 */
internal fun ControlSurface.startBurst() {
    if (fingerCount == 0) return
    val two = trackpad.shaping && fingerCount >= 2
    burstRings = if (two) 2 else 1
    burstX = if (two) (fingerXs[0] + fingerXs[1]) / 2 else fingerXs[0]
    burstY = if (two) (fingerYs[0] + fingerYs[1]) / 2 else fingerYs[0]
    burstAt = SystemClock.uptimeMillis()
    burstStill = !Motion.enabled()
}

internal fun ControlSurface.drawBurst(canvas: Canvas) {
    if (burstRings == 0) return
    val age = SystemClock.uptimeMillis() - burstAt
    if (age >= BURST_MS) {
        burstRings = 0
        return
    }
    val alpha = if (burstStill) 1f else 1f - age.toFloat() / BURST_MS
    stroke.strokeWidth = dp(HOLD_RING_WIDTH_DP)
    stroke.color = accent and RGB_MASK or ((alpha * ALPHA_OPAQUE).roundToInt() shl ALPHA_SHIFT)
    for (ring in 0 until burstRings) {
        canvas.drawCircle(burstX, burstY, dp(BURST_RING_DP + ring * BURST_STEP_DP), stroke)
    }
    stroke.strokeWidth = dp(Space.HAIR)
    postInvalidateOnAnimation()
}

/** Asks the recogniser to settle a hold when it falls due, even if the finger sends nothing meanwhile. */
internal fun ControlSurface.timeHold() {
    removeCallbacks(holdDue)
    postDelayed(holdDue, TrackpadRecognizer.HOLD_MS)
}

/**
 * The finger lifted after drawing something. Recognise it, and run whatever it was bound to — or, more
 * often than not, nothing at all. Silence is the right answer for a stroke that matched nothing: the
 * alternative is the nearest binding firing on a scrawl that was never meant to be one.
 */
internal fun ControlSurface.runShape(
    xs: FloatArray,
    ys: FloatArray,
    count: Int,
) {
    drawingShape = false
    val points = Shapes.normalise(xs, ys, count, density) ?: return
    val shape = Shapes.match(points, shapes) ?: return
    haptic()
    when (val target = shape.target) {
        is ShapeTarget.Run -> {
            trackpad.oneShot(target.action)
        }

        is ShapeTarget.Macro -> {
            // The index and nothing else, exactly as the macro grid sends it: the laptop's own list
            // decides what a slot launches, and that is the whole security model behind macros.
            send(Frame.RunAction(ActionId.MACRO_BASE.id + target.slot))
        }

        is ShapeTarget.Pad -> {
            // Phone-local: nothing crosses the link. The lock button's own live region carries it,
            // because a surface that rearranges itself under a finger is otherwise silent.
            when (target.mode) {
                PadMode.FOCUS -> {
                    dialsHidden = true
                    // Focus hides the pill too, and gives it back with the dials unless Hide media had it already.
                    mediaFromFocus = mediaFromFocus || !mediaHidden
                    mediaHidden = true
                    userHidden = true
                    onHiddenChanged?.invoke()
                }

                PadMode.PAD_LOCKED -> {
                    locked = true
                    releaseDrag()
                }

                PadMode.NORMAL -> {
                    Unit
                }
            }
            enterMode()
        }
    }
}

// Along the progress line itself, which in most styles is narrower than the card.
internal fun ControlSurface.scrubTo(x: Float) {
    scrubFraction = ((x - progressHit.left) / progressHit.width()).coerceIn(0f, 1f)
}

/** Whether ([x], [y]) is on the progress line's dot: a touch target round where the track has played to. */
internal fun ControlSurface.onThumb(
    x: Float,
    y: Float,
): Boolean {
    if (progressHit.isEmpty) return false
    val thumbX = progressHit.left + progressHit.width() * playedFraction()
    return abs(x - thumbX) <= dp(Space.TOUCH) / 2 && y >= progressHit.top && y <= progressHit.bottom
}

internal fun ControlSurface.slideTo(
    x: Float,
    y: Float,
) {
    lastS = DialSlide.slide(dials[activeDial], perimeter, x, y, hit, lastS, density, TrackpadRecognizer.SLOP_DP)
}

/** Whether a dial may be changed by holding it: not on a locked pad, with the air mouse, or on a bare trackpad. */
internal fun ControlSurface.canChangeDials(): Boolean = !locked && !airMode && !trackpadOnly

/** The finger stayed on a dial for the hold: the value stays as it is, and the rest of the touch does nothing. */
internal fun ControlSurface.onDialHeld() {
    val i = activeDial
    if (i < 0 || dials[i].armed || !canChangeDials()) return
    dials[i].cancel()
    activeDial = -1
    laptopOnPad = true
    haptic()
    Sounds.hold(context)
    invalidate()
    onDialHold(i)
}

/** A new height for the dial at [i] alone, drawn at once. */
internal fun ControlSurface.setDialHeight(
    i: Int,
    height: Float,
) {
    settings.setDialHeightOf(dials[i].corner, dials[i].slot, height)
    heights[i] = height
    painter.forgetSpeakers()
    layoutSurface(width, this.height)
    invalidate()
}

/** Ends the touch and says whether it tapped a dial; a top button is settled in [onTouchEvent]. */
internal fun ControlSurface.up(event: MotionEvent): Boolean {
    when {
        dragSide >= 0 -> {
            releaseDrag()
        }

        buttonDown != null -> {
            buttonDown = null
            transportMotion.release()
        }

        seekDown != 0 -> {
            seekDown = 0
            transportMotion.release()
        }

        scrubbing -> {
            scrubbing = false
            send(ControlId.MEDIA_POSITION.set((scrubFraction * Dial.MAX_LEVEL).roundToInt()))
        }

        swipingCard -> {
            swipingCard = false
            val step = playerSwipe(cardShift, event.getY(event.actionIndex) - swipeY, dp(Space.TOUCH))
            if (step == null) {
                slideCard(0f)
            } else {
                haptic()
                send(TextKind.MEDIA_SWITCH.frame(step))
                // On to where the other card stands; the laptop's answer puts it in the middle (followPlayers).
                slideCard(if (step == NEXT_PLAYER) -nowPlayingBox.width() else nowPlayingBox.width())
            }
        }

        activeDial >= 0 -> {
            removeCallbacks(dialHeld)
            val dial = dials[activeDial]
            activeDial = -1
            return dial.up()
        }

        else -> {
            feed(TrackpadRecognizer.Action.UP, event, exclude = event.actionIndex)
            fingerCount = 0
            if (showHints) learnHints()
            trailLength = 0
            drawingShape = false
            holdTicked = false
            removeCallbacks(holdDue)
        }
    }
    return false
}

/**
 * Drops everything in flight: the gesture the recogniser is holding, the dial being slid, the button
 * under the finger. The system calls this when it takes the touch away, and [tapLock] calls it when the
 * mode changes underneath one. That second caller is the one that matters — going to a locked pad
 * means [onTrackpad] is about to refuse every further sample, so a tap-and-hold drag with the left
 * button down would never see its UP and the laptop would be left holding the button forever.
 */
internal fun ControlSurface.cancelTouches(time: Long) {
    if (activeDial >= 0) dials[activeDial].cancel()
    activeDial = -1
    removeCallbacks(dialHeld)
    buttonDown = null
    seekDown = 0
    transportMotion.release()
    pressedTop = null
    pressedStrip = false
    pressedPill = false
    pressedCaption = false
    scrubbing = false
    swipingCard = false
    slideCard(0f)
    fingerCount = 0
    trailLength = 0
    drawingShape = false
    holdTicked = false
    // A touch the system took away teaches no hint, and must not count its fingers into the next one.
    peakFingers = 0
    removeCallbacks(holdDue)
    releaseDrag()
    trackpad.handle(TrackpadRecognizer.Action.CANCEL, touchXs, touchYs, time, count = 0)
}

internal fun ControlSurface.onTrackpad(): Boolean =
    !locked && activeDial < 0 && buttonDown == null && seekDown == 0 && pressedTop == null && !pressedStrip &&
        !scrubbing && dragSide < 0 && !pressedPill &&
        !pressedCaption && !swipingCard

/** Whether this laptop switches players at a swipe of the card (FEATURE mediaswitch). */
internal fun ControlSurface.switching(): Boolean = !trackpadOnly && Feature.MEDIA_SWITCH in state.features

/** Whether the card takes a sideways slide: only when there is another player to slide to. */
internal fun ControlSurface.swipeable(): Boolean = switching() && state.mediaCount > 1

/** What plays slides to [target] px over a reveal's time, from wherever it is. */
internal fun ControlSurface.slideCard(target: Float) {
    // Cancelling ends the slide, which may post the wait for the laptop; it is taken off again here.
    cardSlide.cancel()
    removeCallbacks(switchUnanswered)
    if (cardShift == target) {
        if (target == 0f) outgoing = null
        return
    }
    slideFrom = cardShift
    slideTo = target
    cardSlide.duration = Motion.ms(Motion.REVEAL)
    cardSlide.start()
}

/**
 * [dx] as far as there is a card to show: up to one card's width toward the next player or the previous one, and
 * none past the first or the last.
 */
internal fun ControlSurface.pageShift(dx: Float): Float {
    val width = nowPlayingBox.width()
    val toNext = if (state.mediaIndex < state.mediaCount - 1) width else 0f
    val toPrevious = if (state.mediaIndex > 0) width else 0f
    return dx.coerceIn(-toNext, toPrevious)
}

/** A tap on the pill: a locked pad unlocks, and hidden dials come back. */
internal fun ControlSurface.undoCaption() {
    if (locked) {
        tapLock()
    } else {
        setDialsHidden(false)
        onHiddenChanged?.invoke()
    }
}

/** A tap on the lock button, by finger or accessibility action: it locks the trackpad and nothing else. */
internal fun ControlSurface.tapLock() {
    locked = !locked
    enterMode()
    cancelTouches(SystemClock.uptimeMillis())
    haptic()
    invalidate()
}

/** Records where every finger still down is, and extends the tail when there is just one. */
internal fun ControlSurface.fingers(
    event: MotionEvent,
    exclude: Int,
) {
    val before = fingerCount
    var n = 0
    for (i in 0 until event.pointerCount) {
        if (i == exclude || n == MAX_POINTERS) continue
        fingerXs[n] = event.getX(i)
        fingerYs[n] = event.getY(i)
        n++
    }
    if (n > peakFingers) peakFingers = n
    fingerCount = n
    // The pen finger takes over from the pair's midpoint: no line from there to it.
    if (n == 1 && trackpad.drawingAlone && before == 2) trailLength = 0
    // A stroke is drawn with two fingers, so its tail follows their midpoint.
    val midpoint = n == 2 && drawingShape
    if (n != 1 && !midpoint) {
        trailLength = 0
        return
    }
    trailHead = (trailHead + 1) % TRAIL
    trail[trailHead * 2] = if (midpoint) (fingerXs[0] + fingerXs[1]) / 2 else fingerXs[0]
    trail[trailHead * 2 + 1] = if (midpoint) (fingerYs[0] + fingerYs[1]) / 2 else fingerYs[0]
    trailLength = minOf(trailLength + 1, TRAIL)
}

/** Whether the two seek buttons show: on in Media layout, the laptop seeks, and the track has a timeline. */
internal fun ControlSurface.seeking(): Boolean =
    Seek.active(settings.seekBySeconds, Feature.SEEK in state.features, state.duration > 0)

/** The seek button under ([x], [y]): -1 back, 1 forward, 0 none, and 0 while they are not shown. */
internal fun ControlSurface.seekAt(
    x: Float,
    y: Float,
): Int =
    when {
        !seeking() -> 0
        transportLook.shows(OverlayPart.SEEK_BACK) && seekBackHit.contains(x, y) -> -1
        transportLook.shows(OverlayPart.SEEK_FORWARD) && seekForwardHit.contains(x, y) -> 1
        else -> 0
    }

internal fun ControlSurface.seekName(
    plural: Int,
    seconds: Int,
): String = context.resources.getQuantityString(plural, seconds, seconds)

internal fun ControlSurface.transportAt(
    x: Float,
    y: Float,
): ActionId? =
    when {
        prevHit.contains(x, y) -> ActionId.PREVIOUS_TRACK
        playHit.contains(x, y) -> ActionId.PLAY_PAUSE
        nextHit.contains(x, y) -> ActionId.NEXT_TRACK
        else -> null
    }

/**
 * How far from its centre a dial takes a touch, on one side: the room its ruler could have ([room]), cut to the
 * notches actually drawn for a level dial, which stops at level 0 and at its maximum. A stepper's ruler has no ends.
 */
private fun ControlSurface.reachOf(
    dial: Dial,
    clockwise: Boolean,
    room: Float,
): Float {
    if (dial.control == null) return room
    val mirror = dial.sign < 0
    val run =
        if (clockwise) {
            RulerGeometry.runAfter(dial.rulerDp, dial.rulerLengthDp, mirror)
        } else {
            RulerGeometry.runBefore(dial.rulerDp, dial.rulerLengthDp, mirror)
        }
    return minOf(room, dp(run))
}

/** The dial under ([x], [y]), or -1. Leaves the nearest point on the edge in [hit]. */
internal fun ControlSurface.dialAt(
    x: Float,
    y: Float,
): Int {
    // Focus does not draw them, so nothing here may claim a touch for them either.
    if (dialsHidden) return -1
    perimeter.project(x, y, hit)
    return DialHit.pick(perimeter, hit[0], hit[1], centres, if (onMedia(x, y)) dialOwn else dialWide) { i, clockwise ->
        reachOf(dials[i], clockwise, if (clockwise) after[i] else before[i])
    }
}

/** Whether ([x], [y]) is on a media control, which a dial's margin never takes a touch from. */
private fun ControlSurface.onMedia(
    x: Float,
    y: Float,
): Boolean {
    if (!mediaShown()) return false
    if (transportOn && (transportAt(x, y) != null || seekAt(x, y) != 0)) return true
    if (!nowPlayingOn) return false
    if (swipeable() && nowPlayingBox.contains(x, y)) return true
    return !scrubOnADial && state.duration > 0 && onThumb(x, y)
}

/** Fills [touchXs]/[touchYs] with every finger but [exclude], capped as [fingers] already caps. */
internal fun ControlSurface.feed(
    action: TrackpadRecognizer.Action,
    event: MotionEvent,
    exclude: Int,
) {
    var n = 0
    for (i in 0 until event.pointerCount) {
        if (i == exclude || n == MAX_POINTERS) continue
        touchXs[n] = event.getX(i)
        touchYs[n] = event.getY(i)
        n++
    }
    trackpad.handle(action, touchXs, touchYs, event.eventTime, count = n)
}

internal fun ControlSurface.feedHistorical(
    event: MotionEvent,
    h: Int,
) {
    val n = minOf(event.pointerCount, MAX_POINTERS)
    for (i in 0 until n) {
        touchXs[i] = event.getHistoricalX(i, h)
        touchYs[i] = event.getHistoricalY(i, h)
    }
    trackpad.handle(TrackpadRecognizer.Action.MOVE, touchXs, touchYs, event.getHistoricalEventTime(h), count = n)
}
