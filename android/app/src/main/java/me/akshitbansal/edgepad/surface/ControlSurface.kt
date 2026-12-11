package me.akshitbansal.edgepad.surface

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import me.akshitbansal.edgepad.CornerPosition
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.cornerRadius
import me.akshitbansal.edgepad.drawFitted
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.Output
import me.akshitbansal.edgepad.link.OutputName
import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.OutputKind
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.askText
import me.akshitbansal.edgepad.stateDescriptionCompat
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The control surface: a ruler at each corner that holds a dial, the media pieces wherever the user put
 * them, gear, lock and Controls buttons at the top, and everything else is the trackpad. A
 * touch that starts inside a corner's zone is that dial's; one that starts on a media piece or a button is
 * a button press; any other is the trackpad. The lock button locks the trackpad and the Controls popup hides the
 * dials, which is the only thing that can take a piece of it away — and which a drawn shape can walk too, since a
 * locked pad is one of the things a shape may be bound to.
 *
 * Two fingers held still on the trackpad become a stroke; [TrackpadRecognizer] decides that, [Shapes]
 * reads it, and [runShape] runs whatever it matched. A locked pad refuses shapes the way it refuses
 * everything else, because the touch never reaches the recogniser at all.
 *
 * Everything is drawn here rather than built from child views: a touch reaches the recogniser with no view
 * hierarchy in between, dispatch is unbuffered so samples arrive as they happen, and every historical
 * sample in a MOVE is fed through. What the laptop reported lives in [state], which outlives this view.
 */
class ControlSurface(
    context: Context,
    private val settings: Settings,
    private val state: LaptopState,
    private val send: (Frame) -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenControls: () -> Unit,
    /** The connected laptops, for a Devices dial; a surface with none has no such dial to serve. */
    private val devices: DeviceSwitch = DeviceSwitch.None,
    /** What the battery strip shows; read again on every [refreshBatteries]. */
    private val batteries: BatterySource = BatterySource.None,
    /** A tap on the battery strip, or its accessibility action. */
    private val onOpenBatteries: () -> Unit = {},
    /**
     * Only the trackpad: no dials, buttons, media, hints or caption. The Capture screen wants a pointer and
     * nothing else, and the recogniser, the trail and the unbuffered dispatch are the surface's own, so this
     * is a mode of the one view rather than a second recogniser.
     */
    private val trackpadOnly: Boolean = false,
) : View(context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(context, Settings(context), LaptopState(), {}, {}, {})

    private val density = resources.displayMetrics.density
    private val palette = Palette.of(context)
    private val backdrop =
        Backdrop(settings, density, palette.background).also { it.load(this) { (context as? Activity)?.recreate() } }

    // The colour the controls are drawn in, its dimmed forms, and the accent for what is live. On the theme's
    // own background they are the theme's; on a colour, gradient or image, whichever of white or black and of
    // the two themes' accents reads on it. A control colour the user chose is both ink and accent.
    private val controlColor = settings.controlColor
    private val ink =
        controlColor ?: when {
            backdrop.themed -> palette.ink
            backdrop.isDark -> Color.WHITE
            else -> Color.BLACK
        }
    private val accent =
        controlColor ?: when {
            backdrop.themed -> palette.accent
            backdrop.isDark -> DARK_ACCENT
            else -> LIGHT_ACCENT
        }
    private val onAccent =
        when {
            controlColor != null -> if (backdrop.isDark) Color.BLACK else Color.WHITE
            backdrop.themed -> palette.onAccent
            backdrop.isDark -> DARK_ON_ACCENT
            else -> Color.WHITE
        }
    private val dim = ink and RGB_MASK or DIM_ALPHA
    private val faint = ink and RGB_MASK or FAINT_ALPHA

    /**
     * The shapes the user has drawn, decoded once here rather than on every touch. A stored set that
     * failed to decode is no set at all, which is [Shapes.decode]'s whole contract, and leaves the
     * trackpad exactly as it was before the feature existed.
     */
    private val shapes = Shapes.decode(settings.shapes).orEmpty()

    // The recogniser is handed a shape sink only when there is something to recognise: with nothing
    // bound, a press and hold must stay the nothing it has always been rather than quietly stop the
    // pointer for a third of a second on a phone whose owner never drew a shape.
    private val trackpad =
        TrackpadRecognizer(
            density,
            settings.naturalScroll,
            settings.pointerSpeed,
            settings.scrollSpeed,
            settings::gesture,
            if (shapes.isEmpty()) null else ::runShape,
            // Capture keeps hold-still as its only drag.
            tapDrag = !trackpadOnly,
            // Back and Forward bound on a laptop that had NAV_KEYS go nowhere on one that does not.
            sink = { frame ->
                val navKey =
                    frame is Frame.RunAction &&
                        (frame.id == ActionId.NAV_BACK.id || frame.id == ActionId.NAV_FORWARD.id)
                if (!navKey || Feature.NAV_KEYS in state.features) send(frame)
            },
        )
    private val hapticsOn = settings.haptics

    /** Built on the first touch after the setting turns on, and let go when it turns off; never for [trackpadOnly]. */
    private var airMouse: AirMouse? = null

    private fun air(): AirMouse? {
        if (trackpadOnly || !settings.airMouse) {
            airMouse?.release()
            airMouse = null
            releaseDrag()
            return null
        }
        return airMouse
            ?: AirMouse(
                context,
                send,
                sensitivity = { settings.airSensitivity },
                deadZone = { settings.airDeadZone },
                rotation = { display?.rotation ?: Surface.ROTATION_0 },
            ).also { airMouse = it }
    }

    /**
     * Air mouse is on and this phone has a gyroscope (issue #75): the surface shows only the pad, the pill and
     * the two drag buttons. Decided once when the surface is built; the pill ([airOff]) is the only thing that
     * changes it while the surface is up, because the setting itself lives on another screen.
     */
    private var airMode = false

    /** What Hide dials was set to by the user, so turning Air mouse off puts it back as it was. */
    private var userHidden = false

    /** The mouse button the finger on a drag button holds down (TrackpadRecognizer.LEFT or RIGHT), or -1. */
    private var dragSide = -1
    private var pressedPill = false

    /** The "hidden" or "locked" pill as a tap target, and a finger down on it: a tap puts the pad back (#23). */
    private val captionHit = RectF()
    private var pressedCaption = false

    /** Told when a tap on the pill brought the dials back, so the Controls switch that hid them reads off. */
    var onDialsRestored: (() -> Unit)? = null

    /** How much of the dials, top row and media shows: easing from 0 to 1 when Air mouse ends. */
    private var chromeAlpha = 1f
    private val chromeFade =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.REVEAL
            addUpdateListener {
                chromeAlpha = it.animatedFraction
                invalidate()
            }
        }
    private val pillHit = RectF()
    private val leftHit = RectF()
    private val rightHit = RectF()
    private val leftText = context.getString(R.string.air_left)
    private val rightText = context.getString(R.string.air_right)
    private val leftDescription = context.getString(R.string.air_left_desc)
    private val rightDescription = context.getString(R.string.air_right_desc)
    private var pillLine = ""
    private var pillHalfWidth = 0f
    private var pillMiddle = 0f

    /** A finger went down on a drag button: that mouse button is held and the tilt moves the pointer (#75). */
    private fun pressDrag(side: Int) {
        dragSide = side
        send(Frame.PointerButton(side, true))
        haptic()
        air()?.clutchDown()
    }

    /** Lets go of a held drag button: the finger lifted, or something took the touch away first. */
    private fun releaseDrag() {
        if (dragSide < 0) return
        send(Frame.PointerButton(dragSide, false))
        dragSide = -1
    }

    /** The pill's tap, by finger or accessibility action: Air mouse goes off and the whole surface comes back. */
    private fun airOff() {
        if (!airMode) return
        settings.airMouse = false
        // The setting is off now, so this lets go of the sensors and any held button.
        air()
        airMode = false
        dialsHidden = userHidden
        enterMode()
        cancelTouches(SystemClock.uptimeMillis())
        if (Motion.enabled()) {
            chromeAlpha = 0f
            chromeFade.start()
        } else {
            chromeAlpha = 1f
        }
        invalidate()
    }

    private val showHints = settings.hints && !trackpadOnly
    private val hintFade = HintFade(settings.hintsSeen) { settings.hintsSeen = it }

    /** Issue #56: drawn all black, with the window dimmed, until the next finger comes down. */
    private var dark = false
    private val goDark = Runnable { blackOut() }
    private var peakFingers = 0
    private var touchStart = 0L
    private val dials: List<Dial> =
        run {
            if (trackpadOnly) return@run emptyList()

            fun build(
                kind: DialKind,
                corner: Int,
                slot: Int,
            ) = kind.dial(
                corner,
                context.getString(kind.shortRes),
                Dial.BASE_UNITS_PER_DP * settings.sensitivityOf(kind),
                settings.snap,
                send,
                ::dialStep,
                slot,
                devices,
            )
            if (settings.splitCorners) {
                (0 until Perimeter.SLOTS).mapNotNull { slot ->
                    settings.slot(slot)?.let { build(it, CornerSlots.corner(slot), slot) }
                }
            } else {
                (0 until Perimeter.CORNERS).mapNotNull { corner ->
                    settings.corner(corner)?.let { build(it, corner, Dial.WHOLE) }
                }
            }
        }

    // Derived from what was built, so the progress line goes away exactly when a Scrub dial is drawn.
    private val scrubOnADial = dials.any { it.kind == DialKind.MEDIA }
    private val painter =
        RulerPainter(resources.displayMetrics, settings.dialLength, settings.dialHeight)
    private val pieces = MediaPiece.entries.associateWith { settings.piece(it) }
    private val nowPlayingOn = settings.overlayOn(Overlay.NOW_PLAYING)
    private val transportOn = settings.overlayOn(Overlay.TRANSPORT)

    // Drawn behind the trackpad; none are on until the user switches them on, and a pad that is only a pad has none.
    private val widgets = WidgetPainter(context, settings, ink, accent, !trackpadOnly)

    // Each media piece's own size, style and hidden parts, read once.
    private val nowLook = settings.overlayLook(Overlay.NOW_PLAYING)
    private val transportLook = settings.overlayLook(Overlay.TRANSPORT)

    // Everything drawn but the fingers, hints and widgets lives in one painter, so the layout editors draw the same.
    private val surfacePainter =
        SurfacePainter(
            context,
            ink,
            accent,
            dim,
            faint,
            onAccent,
            backdrop.isDark,
            nowLook.scale,
            transportLook.scale,
            painter,
        )

    // Lucide icons, tinted once: the buttons in the dim ink. The painter holds the lock's accent copy, drawn on a
    // round accent tint whenever the pad is out of normal. Focus announces itself — the dials and the media are
    // simply gone — but a locked pad looks exactly like a working one, and a surface that silently swallows every
    // touch reads as a crash rather than as a mode. Tinted once because onDraw may not make a Drawable.

    // AND-A-16: hiding the dials wears its own icon, so the one lock button no longer looks the same in both modes.
    private val focusIconOn = icon(R.drawable.ic_eye_off, accent)
    private val lockButton = TopButton(icon(R.drawable.ic_lock, dim), side = 1.5f, open = { tapLock() })
    private val topButtons =
        if (trackpadOnly) {
            emptyList()
        } else {
            listOf(
                TopButton(icon(R.drawable.ic_controls, dim), side = -1.5f, open = onOpenControls),
                TopButton(icon(R.drawable.ic_battery_keyboard, dim), side = -0.5f, open = ::typeText),
                // The gear next to the keyboard and the lock last, away from it: a reach for Settings no longer locks.
                TopButton(icon(R.drawable.ic_settings, dim), side = 0.5f, open = onOpenSettings),
                lockButton,
            )
        }
    private val speakerIcon = icon(R.drawable.ic_battery_speaker, accent)
    private val headphonesIcon = icon(R.drawable.ic_battery_headphones, accent)
    private val otherOutputIcon = icon(R.drawable.ic_battery_other, accent)

    // The volume dial's output line, cut and chosen in rebuildText so onDraw only reads them.
    private var shownOutput: Output? = null
    private var outputName: String? = null
    private var outputIcon: Drawable? = null

    private val muteText = context.getString(R.string.surface_mute)
    private val unknownText = context.getString(R.string.surface_unknown)
    private val unavailableText = context.getString(R.string.surface_unavailable)
    private val openedAt = SystemClock.elapsedRealtime()
    private val nothingPlaying = context.getString(R.string.surface_nothing_playing)
    private var hintLines = hintsToShow()
    private var blockedLayout: StaticLayout? = null
    private var blockedName = ""
    private var blockedWidth = 0
    private val accessibilityActions: Map<AccessibilityNodeInfo.AccessibilityAction, () -> Unit> =
        if (trackpadOnly) {
            emptyMap()
        } else {
            mapOf(
                action(R.id.action_play_pause, R.string.surface_play_pause) to { send(ActionId.PLAY_PAUSE.frame()) },
                action(R.id.action_next_track, R.string.surface_next) to { send(ActionId.NEXT_TRACK.frame()) },
                action(R.id.action_previous_track, R.string.surface_previous) to {
                    send(ActionId.PREVIOUS_TRACK.frame())
                },
                action(R.id.action_controls, R.string.surface_controls) to onOpenControls,
                action(R.id.action_type_text, R.string.keyboard_type_text) to ::typeText,
                action(R.id.action_pad_lock, R.string.surface_lock) to { tapLock() },
                action(R.id.action_open_settings, R.string.surface_open_settings) to onOpenSettings,
                // AND-A-8: the two levels a dial sets are reachable without sliding one.
                action(R.id.action_volume_up, R.string.surface_volume_up) to { nudge(ControlId.VOLUME, LEVEL_STEP) },
                action(R.id.action_volume_down, R.string.surface_volume_down) to {
                    nudge(ControlId.VOLUME, -LEVEL_STEP)
                },
                action(R.id.action_brightness_up, R.string.surface_brightness_up) to {
                    nudge(ControlId.BRIGHTNESS, LEVEL_STEP)
                },
                action(R.id.action_brightness_down, R.string.surface_brightness_down) to {
                    nudge(ControlId.BRIGHTNESS, -LEVEL_STEP)
                },
                action(R.id.action_mute, R.string.surface_mute_toggle) to { send(ActionId.MUTE_TOGGLE.frame()) },
            )
        }

    // Geometry, all set in onSizeChanged so nothing is measured or allocated while drawing.
    private var perimeter = Perimeter(1f, 1f, 1f)
    private val centres = FloatArray(dials.size)
    private val depths = FloatArray(dials.size)
    private val after = FloatArray(dials.size)
    private val before = FloatArray(dials.size)
    private val keepOut = FloatArray(2)
    private val exclusions = List(dials.size) { Rect() }
    private val nowPlayingBox = RectF()

    // A finger down on the now-playing card with a laptop that switches players: where it went down, and how far
    // sideways what plays follows it, the next or previous player's card coming in beside it. Each player is a card
    // of its own: the first has none before it and the last none after, so a swipe there does not move.
    private var swipingCard = false
    private var swipeX = 0f
    private var swipeY = 0f
    private var cardShift = 0f
    private var slideFrom = 0f
    private var slideTo = 0f
    private val cardSlide =
        ValueAnimator.ofFloat(0f, 1f).apply {
            addUpdateListener {
                cardShift = slideFrom + (slideTo - slideFrom) * it.animatedFraction
                invalidate()
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (cardShift == 0f) outgoing = null
                        // Slid all the way for a swipe: the laptop sends the new card, or the old one comes back.
                        if (cardShift != 0f && !swipingCard) postDelayed(switchUnanswered, SWITCH_WAIT_MS)
                    }
                },
            )
        }

    // Each open player's card as it last stood still, by its place among them, to slide in beside the one playing
    // now. The places move when a player opens or closes, so the cards are forgotten when the count changes.
    private val faces = HashMap<Int, CardFace>()
    private var facesCount = 0
    private var shownIndex = -1
    private var faceKey = ""

    // The card sliding out while the laptop's switch to another player slides the new one in.
    private var outgoing: CardFace? = null
    private val rememberFace = Runnable { keepFace() }
    private val switchUnanswered = Runnable { slideCard(0f) }

    /** The surface's spoken description without the title, and the title last put after it (null: not yet). */
    private var baseDescription = ""
    private var describedTitle: String? = null
    private val progressHit = RectF()
    private val prevHit = RectF()
    private val playHit = RectF()
    private val nextHit = RectF()
    private val seekBackHit = RectF()
    private val seekForwardHit = RectF()
    private val transportRects = FloatArray(PieceGeometry.TRANSPORT_RECTS)

    /** A centre [OverlayPlacement] writes. */
    private val placed = FloatArray(2)
    private var titleLine = ""
    private var titleSize = 0f
    private var subLine = ""

    /**
     * The line that says which mode the surface is in, empty in normal because a normal surface
     * has nothing to explain. Held here rather than built while drawing: both halves of making it — the
     * string lookup and the ellipsis — allocate, and onDraw may not. [rebuildCaption] is what fills it.
     */
    private var captionLine = ""

    /** Half the caption pill's width, measured with [captionLine] because measuring is not free. */
    private var captionHalfWidth = 0f

    /**
     * What the surface is showing and answering, and when the lock button last took a tap.
     *
     * The mode lives in the view and nowhere else: it is not written to [Settings] and it is not offered on
     * the settings screen. The surface is pinned to one orientation, so it is never rebuilt underneath the
     * user while they are standing on it, and a mode that only has to outlive the view needs no storage. It
     * must not outlive it either: a phone that came back up silently locked, with the user having no memory
     * of locking it, would read as broken rather than as obedient.
     */
    private var locked = false

    /** AND-A-16: the dials and media are hidden. Set from the Controls popup, or by a shape bound to it. */
    private var dialsHidden = false

    /** The user's own Hide media switch: the now-playing pill and its scrub bar, apart from the dials. */
    private var mediaHidden = false

    /** The Focus shape hid the now-playing pill, so showing the dials again shows it too. */
    private var mediaFromFocus = false

    // The touch in progress.
    private var activeDial = -1
    private var lastS = 0f
    private var buttonDown: ActionId? = null

    /** The held seek button: -1 back, 1 forward, 0 none. */
    private var seekDown = 0

    /** The top button the finger went down on, until it lifts or the touch is cancelled. */
    private var pressedTop: TopButton? = null
    private val originRect = RectF()
    private val originAt = IntArray(2)
    private var scrubbing = false
    private var scrubFraction = 0f

    /** What the surface last saw of [TrackpadRecognizer.shaping]: the trail is drawn solid while it is set. */
    private var drawingShape = false

    /** What the surface last saw of [TrackpadRecognizer.held]; the tick fires on the change, not on the state. */
    private var holdTicked = false

    /** The ring a hold leaves under the finger (#104): rings drawn (0 for none), where, since when, and still. */
    private var burstRings = 0
    private var burstX = 0f
    private var burstY = 0f
    private var burstAt = 0L
    private var burstStill = false
    private val holdBox = RectF()
    private val holdDue =
        Runnable {
            trackpad.tick(SystemClock.uptimeMillis())
            holdFeedback()
            invalidate()
        }

    // The fingers on the trackpad, drawn as dots, with a tail behind a single finger and a ring between two.
    private var fingerCount = 0
    private val fingerXs = FloatArray(MAX_POINTERS)
    private val fingerYs = FloatArray(MAX_POINTERS)

    // Handed to the recogniser with a count, and refilled per sample. Separate from fingerXs/fingerYs,
    // which hold what onDraw paints: feedHistorical walks positions the finger has already left, and
    // those must not reach the screen. requestUnbufferedDispatch means samples arrive as fast as the
    // digitiser makes them, so a fresh pair of arrays here is garbage on the one path built to be fast.
    private val touchXs = FloatArray(MAX_POINTERS)
    private val touchYs = FloatArray(MAX_POINTERS)
    private val trail = FloatArray(TRAIL * 2)
    private var trailHead = 0
    private var trailLength = 0
    private val hit = FloatArray(2)
    private val pt = FloatArray(4)

    private val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(Space.HAIR)
        }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    // The now-playing lines are measured and cut here in the very paints the painter draws them with.
    private val titlePaint = surfacePainter.titlePaint
    private val subPaint = surfacePainter.subPaint
    private val hintPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.face
            textAlign = Paint.Align.CENTER
            textSize = sp(Type.MICRO)
            color = dim
        }
    private val blockedPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.face
            textSize = sp(Type.MICRO)
            color = accent
        }
    private val captionPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.CENTER
            textSize = sp(Type.SMALL)
            color = accent
        }
    private val captionTint = SurfacePainter.withAlpha(accent, CAPTION_TINT_ALPHA)

    // The two drag buttons' label, in the ink while at rest and the accent's own contrast colour while held.
    private val dragPaint = TextPaint(captionPaint).apply { color = ink }

    // Low is the theme's red even under a control colour the user chose, so it is never tinted through it.
    private val strip = BatteryStrip(context, ink, accent, dim, palette.danger)

    /** How far a display cutout pushed the battery strip and the button row down, in px; set in onSizeChanged. */
    private var topShift = 0f

    /** The finger went down on the battery strip, until it lifts or the touch is cancelled. */
    private var pressedStrip = false

    /** Ends region select when nothing was dragged: an overlay closed from the laptop's keyboard sends no word. */
    private val selectExpired = Runnable { selectRegion(false, swallowTaps = false) }

    /**
     * Region select on the Capture pad (#75): the next drag draws the laptop's selection box, and with
     * [swallowTaps] taps send nothing until it has. See [TrackpadRecognizer.selecting].
     */
    fun selectRegion(
        on: Boolean,
        swallowTaps: Boolean,
    ) {
        trackpad.selecting = on
        trackpad.swallowTaps = swallowTaps
        // The larger of the two ratios, so a drag edge to edge on the pad reaches edge to edge on the laptop either
        // way; [SELECT_REACH] leaves room for a drag that starts away from the pad's edge.
        trackpad.selectGain =
            state.screenSize?.let { (w, h) ->
                if (width == 0 || height == 0) 0f else maxOf(w.toFloat() / width, h.toFloat() / height) * SELECT_REACH
            } ?: 0f
        removeCallbacks(selectExpired)
        if (on) postDelayed(selectExpired, SELECT_MS)
        rebuildCaption()
        invalidate()
    }

    init {
        // The platform's own click would play whenever the phone's touch sounds are on; the Sounds switch decides.
        isSoundEffectsEnabled = false
        trackpad.onClicked = { Sounds.click(context) }
        trackpad.onSelected = {
            removeCallbacks(selectExpired)
            rebuildCaption()
        }
        keepScreenOn = true
        contentDescription = context.getString(R.string.surface_description)
        // The mode rides on the state description rather than on announceForAccessibility, which API 36
        // deprecated and which an app targeting 36 or later has ignored ever since. A polite live region
        // is the replacement Android points at: setting stateDescription raises a state-changed event and
        // the screen reader reads it. Nothing else on this view ever changes it, so nothing else speaks.
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        if (!trackpadOnly) strip.refresh(BatteryModel.chips(batteries.groups()))
        // Air mouse hides the dials through the same switch as Hide dials, so every gate on it already holds.
        airMode = air()?.works == true
        if (airMode) {
            dialsHidden = true
            chromeAlpha = 0f
        }
        stateDescriptionCompat = modeLabel()
        applyState()
        widgets.update(state)
        postDelayed({ invalidate() }, REPORT_WAIT_MS)
    }

    /**
     * A battery changed somewhere: a laptop's list, the laptop in use, or this phone. The activity calls this;
     * the strip remakes its labels and summary here, where allocating is legal.
     */
    fun refreshBatteries() {
        if (trackpadOnly) return
        // Not on the state description: that is a polite live region, and a level ticking down is not news.
        // The summary is the strip's action label instead, read when the user looks for it.
        strip.refresh(BatteryModel.chips(batteries.groups()))
        invalidate()
    }

    /** The laptop reported something new; [state] already holds it. */
    fun stateChanged() {
        applyState()
        rebuildText()
        followPlayers()
        widgets.update(state)
        invalidate()
    }

    /**
     * Another player came to the card, by a swipe or because it started playing: it slides in from its side, the
     * one before it sliding out the other way, so the cards are seen to move rather than swap. Also remembers the
     * card once it has stood still, for the next slide.
     */
    private fun followPlayers() {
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
    private fun besideFace(): CardFace? =
        when {
            cardShift == 0f -> null
            outgoing != null -> outgoing
            cardShift < 0f -> faces[state.mediaIndex + 1]
            else -> faces[state.mediaIndex - 1]
        }

    private fun keepFace() {
        if (state.mediaCount < 2 || state.app.isEmpty()) return
        val icons = state.mediaIcons
        // The app's name under the title: the time it showed would only be stale beside the card playing now.
        faces[state.mediaIndex] =
            CardFace(state.app, titleLine, state.app, titleSize, icons.forApp(state.app), icons.playingKey)
    }

    private fun applyState() {
        for (dial in dials) {
            // The refresh dial's range is the laptop's list of rates, which only arrives once it connects.
            if (dial.kind == DialKind.REFRESH) {
                dial.maxLevel = (state.refreshRates.size - 1).coerceAtLeast(0).toFloat()
            }
            val control = dial.control ?: continue
            state.level(control)?.let { dial.fromLaptop(it, state.flag(control)) }
        }
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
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
            // Upright, only the top corners have the screen to themselves and keep the deep zone: the
            // bottom ones sit near the media pieces, an edge midpoint sits where the thumb swipes, and
            // sideways every slot is near the middle. The rest grab less of the trackpad.
            val roomy = dial.corner < FIRST_BOTTOM_CORNER
            depths[i] = dp(if (w > h || !roomy) CORNER_HIT_NEAR_DP else CORNER_HIT_DP)
        }
        backdrop.resize(w, h)
        // A punch-hole or notch over the middle of the top edge pushes the strip below it, and the button row
        // the same distance with it, so neither sits under the camera.
        val topReach = (topButtons.maxOfOrNull { abs(it.side) } ?: 0f) * topButtonOffsetDp(w.toFloat(), h.toFloat())
        // The battery strip is never wider than the button row, so the row's keep-out zone covers it too.
        val stripRoom = BatteryStrip.roomDp(topReach)
        // The window's insets can come without the cutout, as they did on a Galaxy M42 on Android 13 (5.2.3's pages
        // read 0 too), so the display's own cutout stands in; it is the physical one and rotates with the screen.
        var cutouts = insets?.displayCutout?.boundingRects.orEmpty()
        if (cutouts.isEmpty()) cutouts = display?.cutout?.boundingRects.orEmpty()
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
        excludeBackGesture()
        rebuildText()
        // The caption is cut to the width it has to fit in, so a new width is a new cut.
        rebuildCaption()
        layoutAir(w.toFloat(), h.toFloat())
    }

    /**
     * The pill and the two drag buttons. Upright, the buttons sit side by side along the bottom edge, about
     * 40% of the width each; sideways, they are a strip down the right edge with Left the taller. All of it is
     * made here so drawing allocates nothing.
     */
    private fun layoutAir(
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
    private fun topButtonOffsetDp(
        w: Float,
        h: Float,
    ): Float = if (w > h) TOP_BUTTON_OFFSET_LANDSCAPE_DP else TOP_BUTTON_OFFSET_PORTRAIT_DP

    private fun layoutPieces(
        w: Float,
        h: Float,
    ) {
        val touch = dp(Space.TOUCH) / 2
        val (tx, ty) = pieces.getValue(MediaPiece.TRANSPORT)
        val scale = transportLook.scale
        val style = transportLook.style
        // The drawn box first (into the rects, overwritten below), so its centre keeps above the floor.
        val box = transportRects
        PieceGeometry.transportBox(
            w,
            h,
            tx,
            ty,
            density,
            scale,
            Space.TOUCH,
            box,
            seek = true,
            style = style,
            hidden = transportLook.hidden,
        )
        OverlayPlacement.clampFractions(tx, ty, (box[2] - box[0]) / 2, (box[3] - box[1]) / 2, w, h, placed)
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
            style = style,
            hidden = transportLook.hidden,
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
    }

    /** Keeps Android's back gesture off each dial; the bottom edge (home) cannot be claimed. */
    private fun excludeBackGesture() {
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
            val depth = depths[i].toInt()
            rect.inset(-depth, -depth)
        }
        systemGestureExclusionRects = exclusions
    }

    /**
     * The now-playing box is as wide as its text needs, centred on the piece's position, and no wider than
     * the screen minus the corner dials' reach; longer text is cut with an ellipsis.
     */
    private fun layoutNowPlaying(
        w: Float,
        h: Float,
    ) {
        val (nx, ny) = pieces.getValue(MediaPiece.NOW_PLAYING)
        val style = nowLook.style
        val bounds = NowPlayingTiles.bounds(style, nowLook.hidden)
        val unit = NowPlayingTiles.UNIT_DP * density * nowLook.scale
        val half: Float
        val tall: Float
        if (bounds == null) {
            val fixed = logoRoom()
            // On a narrow screen the dials leave less than the minimum; the minimum wins and the box overlaps them.
            val roomMax = maxOf(w - 2 * dp(painter.halfLengthDp + Space.L) - fixed, nowPx(NOW_PLAYING_MIN_TEXT_DP))
            val text = maxOf(titlePaint.measureText(titleLine), subPaint.measureText(subLine))
            // And a strip at each side for the arrow to the player before or after.
            val content = fixed + text.coerceIn(nowPx(NOW_PLAYING_MIN_TEXT_DP), roomMax)
            half = content / 2 + nowPx(NowPlayingTiles.ARROW_SIDE)
            // A larger system font drops the sub-line's baseline by the growth; the box's half grows by as much,
            // so the gap to the progress line stays what it was.
            val growth = subLineGrowth(subPaint.textSize, dp(Type.MICRO) * nowLook.scale)
            tall = nowPx(NOW_PLAYING_HEIGHT_DP) / 2 + growth
        } else {
            half = bounds.width * unit / 2
            tall = bounds.height * unit / 2
        }
        OverlayPlacement.clampCentre(nx, ny, half, tall, w, h, placed)
        nowPlayingBox.set(placed[0] - half, placed[1] - tall, placed[0] + half, placed[1] + tall)
        val touch = dp(Space.TOUCH) / 2
        val line = NowPlayingTiles.progressLine(style, nowLook.hidden)
        when {
            !nowLook.shows(OverlayPart.PROGRESS) -> {
                progressHit.setEmpty()
            }

            // The line runs along the box's bottom, between the arrows' strips.
            bounds == null -> {
                val y = nowPlayingBox.bottom
                val side = nowPx(NowPlayingTiles.ARROW_SIDE)
                progressHit.set(nowPlayingBox.left + side, y - touch, nowPlayingBox.right - side, y + touch)
            }

            line == null -> {
                progressHit.setEmpty()
            }

            else -> {
                val y = nowPlayingBox.top + (line.top - bounds.top) * unit
                progressHit.set(
                    nowPlayingBox.left + (line.left - bounds.left) * unit,
                    y - touch,
                    nowPlayingBox.left + (line.right - bounds.left) * unit,
                    y + touch,
                )
            }
        }
    }

    /** The logo's width and its gap before the text, or nothing when the now-playing piece hides its app icon. */
    private fun logoRoom(): Float = if (nowLook.shows(OverlayPart.APP_ICON)) nowPx(LOGO_DP) + dp(Space.M) else 0f

    private fun rebuildText() {
        val output = state.output
        if (output != shownOutput) {
            shownOutput = output
            outputName = output?.let { OutputName.short(it.name) }
            outputIcon =
                output?.let {
                    when (it.kind) {
                        OutputKind.SPEAKER -> speakerIcon
                        OutputKind.HEADPHONES -> headphonesIcon
                        else -> otherOutputIcon
                    }
                }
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
        val room =
            maxOf(
                width - 2 * dp(painter.halfLengthDp + Space.L) - logoRoom(),
                nowPx(NOW_PLAYING_MIN_TEXT_DP),
            )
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
        rebuildBlocked()
        if (width > 0) layoutNowPlaying(width.toFloat(), height.toFloat())
    }

    /** TEXT 18: the laptop discards our input, so say so on the surface. Built here, where allocating is legal. */
    private fun rebuildBlocked() {
        val name =
            if (state.inputBlocked && !trackpadOnly) {
                state.laptopName?.takeIf { it.isNotEmpty() } ?: context.getString(R.string.capture_save_laptop)
            } else {
                ""
            }
        // Called on every frame the laptop sends; the layout is remade only when its name or the width changed.
        if (name == blockedName && width == blockedWidth) return
        blockedName = name
        blockedWidth = width
        blockedLayout = null
        if (name.isEmpty() || width == 0) return
        val room = (width - 2 * dp(Space.L)).toInt()
        val text = context.getString(R.string.input_blocked, name)
        blockedLayout =
            StaticLayout
                .Builder
                .obtain(text, 0, text.length, blockedPaint, room)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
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
                )
            }
            if (transportOn) {
                val seek = seeking()
                if (seek) surfacePainter.setSeekSeconds(settings.seekBack, settings.seekForward)
                surfacePainter.drawTransport(
                    canvas,
                    prevHit,
                    playHit,
                    nextHit,
                    state.flag(ControlId.MEDIA_POSITION),
                    buttonDown,
                    if (seek) seekBackHit else null,
                    if (seek) seekForwardHit else null,
                    seekDown,
                    transportLook,
                )
            }
        }
        if (!airMode) {
            for (button in topButtons) {
                // Both tints were made in the constructor; picking between them here allocates nothing.
                val lit = button === lockButton && locked
                surfacePainter.drawTopButton(canvas, button.hit, button.icon, button === pressedTop, lit)
            }
            surfacePainter.drawBatteryStrip(canvas, strip, pressedStrip)
        }
        // AND-A-16: the eye-off mark sits in the middle of the surface while the dials or the media are hidden.
        // Not while the hint lines show: they are drawn about the middle of the surface, where this mark would land on them.
        if ((dialsHidden || mediaHidden) && !trackpadOnly && !airMode && !showHints) {
            surfacePainter.drawIcon(canvas, focusIconOn, width / 2f, height / 2f, dp(EYE_DP))
        }
        if (fading) canvas.restore()
        if (airMode) drawAirControls(canvas)
        if (showHints && !airMode) drawHints(canvas)
        // Non-modal and drawn from a layout made when the laptop's word arrived, so the frame allocates nothing.
        blockedLayout?.let {
            canvas.save()
            canvas.translate(dp(Space.L), hintTop() + hintLines.size * dp(HINT_GAP_DP) + dp(Space.M))
            it.draw(canvas)
            canvas.restore()
        }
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
    private fun drawAirControls(canvas: Canvas) {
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

    private fun fadeLayer(canvas: Canvas) {
        canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (chromeAlpha * ALPHA_OPAQUE).toInt())
    }

    private fun pillHalfHeight(): Float = captionPaint.textSize / 2 + dp(CAPTION_PAD_Y_DP)

    /**
     * Held, it is filled with the accent and outlined heavier, so the state does not ride on colour alone.
     */
    private fun drawDragButton(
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
    private fun drawFingers(canvas: Canvas) {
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
     * The hold, made visible (#75): a ring round the finger fills while it stays still, and turns the accent
     * once the button is gripped, so "keep still" and "you are dragging" can be seen, not only felt. Hidden
     * for the first part of the hold, or every tap would flash a ring. It asks for frames only while filling.
     */
    private fun drawHold(canvas: Canvas) {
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

    private fun trailX(back: Int): Float = trail[((trailHead - back + TRAIL) % TRAIL) * 2]

    private fun trailY(back: Int): Float = trail[((trailHead - back + TRAIL) % TRAIL) * 2 + 1]

    /**
     * The media pieces exist only while the laptop has a player open; otherwise their room is trackpad.
     * Focus takes them away as well, and because this is the one gate [down] hit-tests through, they stop
     * answering the finger at the same moment they stop being drawn.
     */
    private fun mediaShown(): Boolean =
        !trackpadOnly && !mediaHidden && !airMode && (state.app.isNotEmpty() || state.nowPlaying.isNotEmpty())

    private fun playedFraction(): Float =
        if (state.duration > 0) {
            state.position.coerceAtLeast(0).toFloat() / state.duration
        } else {
            (state.level(ControlId.MEDIA_POSITION) ?: 0) / Dial.MAX_LEVEL
        }

    /** AND-A-17: one line per gesture not yet used; a three or four finger line goes when its swipes are remapped. */
    private fun hintsToShow(): List<String> {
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
                R.string.surface_hint_hold,
            )
        return slots.mapIndexedNotNull { slot, res -> res?.takeIf { hintFade.visible(slot) }?.let(context::getString) }
    }

    private fun drawHints(canvas: Canvas) {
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
    private fun drawCaption(canvas: Canvas) {
        val halfHeight = captionPaint.textSize / 2 + dp(CAPTION_PAD_Y_DP)
        // Owner, 2026-12-03: Show dials sits just under the top buttons, clear of the widgets and the media. With the
        // dials hidden no corner label is drawn there; a locked pad still draws them, so its caption stays below.
        val underButtons = dialsHidden && !locked && !trackpad.selecting
        val middle =
            if (underButtons) {
                dp(TOP_DP) + topShift + dp(Space.TOUCH) / 2 + dp(Space.S) + halfHeight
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
    private fun captionUndoable(): Boolean = captionLine.isNotEmpty() && !airMode && (locked || dialsHidden)

    /** The touch ended on the trackpad: the gestures it used no longer need their hint. */
    private fun learnHints(event: MotionEvent) {
        val held = peakFingers == 1 && event.eventTime - touchStart >= HOLD_HINT_MS
        val changed = hintFade.used(peakFingers - 1) or (held && hintFade.used(HintFade.HOLD))
        peakFingers = 0
        if (changed) hintLines = hintsToShow()
    }

    /** Where the first hint line sits; the caption is placed off it, so the two move together. */
    private fun hintTop(): Float = height / 2f - (hintLines.size - 1) * dp(HINT_GAP_DP) / 2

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
    private fun rebuildCaption() {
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

    private fun icon(
        id: Int,
        color: Int,
    ): Drawable = checkNotNull(context.getDrawable(id)).mutate().apply { setTint(color) }

    private fun drawDial(
        canvas: Canvas,
        i: Int,
    ) {
        val dial = dials[i]
        surfacePainter.drawDial(
            canvas,
            perimeter,
            dial,
            centres[i],
            after[i],
            before[i],
            valueText(dial),
            pt,
            outputName,
            outputIcon,
        )
    }

    /** AND-A-26: unreported after [REPORT_WAIT_MS] means never, so a dash replaces the loading ellipsis. */
    private fun blank(): String =
        if (SystemClock.elapsedRealtime() - openedAt > REPORT_WAIT_MS) unavailableText else unknownText

    /** AND-A-3 / AND-A-26: a level dial with no report ignores the slide, so say why when it is touched. */
    private fun hintIfUnreported(dial: Dial) {
        if (dial.control == null || dial.known) return
        val text = if (blank() === unavailableText) R.string.surface_not_reported else R.string.surface_waiting
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private fun valueText(dial: Dial): String =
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
                if (rate != null) context.getString(R.string.dial_refresh_value, rate) else blank()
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

    override fun performClick(): Boolean {
        super.performClick()
        Sounds.click(context)
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // A blacked-out surface wakes on this touch and still acts on it, so a dial or gesture works blind.
                wake()
                requestUnbufferedDispatch(event)
                // With the air mouse on, a resting finger is its clutch and must not also grip the button.
                trackpad.holdGrips = air()?.works != true
                trackpad.shapeHold = settings.shapeHold && !trackpadOnly
                down(event)
                if (onTrackpad()) air()?.clutchDown()
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (onTrackpad()) {
                    feed(TrackpadRecognizer.Action.DOWN, event, exclude = -1)
                    fingers(event, exclude = -1)
                    timeHold()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                move(event)
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (onTrackpad()) {
                    feed(TrackpadRecognizer.Action.UP, event, exclude = event.actionIndex)
                    fingers(event, exclude = event.actionIndex)
                }
            }

            MotionEvent.ACTION_UP -> {
                idleLater()
                airMouse?.clutchUp()
                val top = pressedTop
                pressedTop = null
                val onStrip = pressedStrip
                pressedStrip = false
                val onPill = pressedPill
                pressedPill = false
                val onCaption = pressedCaption
                pressedCaption = false
                when {
                    onCaption -> {
                        if (captionHit.contains(event.x, event.y)) {
                            performClick()
                            undoCaption()
                        }
                    }

                    onPill -> {
                        if (pillHit.contains(event.x, event.y)) {
                            performClick()
                            airOff()
                        }
                    }

                    onStrip -> {
                        if (strip.hit.contains(event.x, event.y)) {
                            performClick()
                            markOrigin(strip.hit)
                            onOpenBatteries()
                        }
                    }

                    // performClick() is called from here rather than from up(): Android lint wants it
                    // lexically inside onTouchEvent. A finger that slid off a button opens nothing.
                    top != null -> {
                        if (top.hit.contains(event.x, event.y)) {
                            performClick()
                            markOrigin(top.hit)
                            top.open()
                        }
                    }

                    up(event) -> {
                        performClick()
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                idleLater()
                airMouse?.clutchUp()
                cancelTouches(event.eventTime)
            }

            else -> {
                return super.onTouchEvent(event)
            }
        }
        invalidate()
        return true
    }

    private fun down(event: MotionEvent) {
        touchStart = event.eventTime
        val x = event.x
        val y = event.y
        val media = mediaShown()
        // A media piece may be placed over a dial; it sits behind it, so the dial takes the touch.
        val dial = dialAt(x, y)
        val button = if (media && transportOn && dial < 0) transportAt(x, y) else null
        val seek = if (media && transportOn && dial < 0) seekAt(x, y) else 0
        // Air mouse hides the top row and the strip, so they take no touch either.
        val top = if (airMode) null else topButtons.firstOrNull { it.hit.contains(x, y) }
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
                haptic()
                Sounds.click(context)
                send(button.frame())
            }

            seek != 0 -> {
                seekDown = seek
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
                    }

                    // A locked pad refuses the touch here too, not only on the samples that follow: the
                    // finger never reaches the recogniser and no dot is drawn for it, so the surface does
                    // not spend the gesture pretending to listen.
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

    private fun move(event: MotionEvent) {
        when {
            scrubbing -> {
                scrubTo(event.x)
            }

            swipingCard -> {
                cardShift = pageShift(event.x - swipeX)
            }

            activeDial >= 0 -> {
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
    private fun holdFeedback() {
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
     * fades over [Motion.REVEAL]; with animations removed it shows whole for that long, then goes.
     */
    private fun startBurst() {
        if (fingerCount == 0) return
        val two = trackpad.shaping && fingerCount >= 2
        burstRings = if (two) 2 else 1
        burstX = if (two) (fingerXs[0] + fingerXs[1]) / 2 else fingerXs[0]
        burstY = if (two) (fingerYs[0] + fingerYs[1]) / 2 else fingerYs[0]
        burstAt = SystemClock.uptimeMillis()
        burstStill = !Motion.enabled()
    }

    private fun drawBurst(canvas: Canvas) {
        if (burstRings == 0) return
        val age = SystemClock.uptimeMillis() - burstAt
        if (age >= Motion.REVEAL) {
            burstRings = 0
            return
        }
        val alpha = if (burstStill) 1f else 1f - age.toFloat() / Motion.REVEAL
        stroke.strokeWidth = dp(HOLD_RING_WIDTH_DP)
        stroke.color = accent and RGB_MASK or ((alpha * ALPHA_OPAQUE).roundToInt() shl ALPHA_SHIFT)
        for (ring in 0 until burstRings) {
            canvas.drawCircle(burstX, burstY, dp(BURST_RING_DP + ring * BURST_STEP_DP), stroke)
        }
        stroke.strokeWidth = dp(Space.HAIR)
        postInvalidateOnAnimation()
    }

    /** Asks the recogniser to settle a hold when it falls due, even if the finger sends nothing meanwhile. */
    private fun timeHold() {
        removeCallbacks(holdDue)
        postDelayed(holdDue, TrackpadRecognizer.HOLD_MS)
    }

    /**
     * The finger lifted after drawing something. Recognise it, and run whatever it was bound to — or, more
     * often than not, nothing at all. Silence is the right answer for a stroke that matched nothing: the
     * alternative is the nearest binding firing on a scrawl that was never meant to be one.
     */
    private fun runShape(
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
    private fun scrubTo(x: Float) {
        scrubFraction = ((x - progressHit.left) / progressHit.width()).coerceIn(0f, 1f)
    }

    /** Whether ([x], [y]) is on the progress line's dot: a touch target round where the track has played to. */
    private fun onThumb(
        x: Float,
        y: Float,
    ): Boolean {
        if (progressHit.isEmpty) return false
        val thumbX = progressHit.left + progressHit.width() * playedFraction()
        return abs(x - thumbX) <= dp(Space.TOUCH) / 2 && y >= progressHit.top && y <= progressHit.bottom
    }

    private fun slideTo(
        x: Float,
        y: Float,
    ) {
        lastS = DialSlide.slide(dials[activeDial], perimeter, x, y, hit, lastS, density, TrackpadRecognizer.SLOP_DP)
    }

    /** Ends the touch and says whether it tapped a dial; a top button is settled in [onTouchEvent]. */
    private fun up(event: MotionEvent): Boolean {
        when {
            dragSide >= 0 -> {
                releaseDrag()
            }

            buttonDown != null -> {
                buttonDown = null
            }

            seekDown != 0 -> {
                seekDown = 0
            }

            scrubbing -> {
                scrubbing = false
                send(ControlId.MEDIA_POSITION.set((scrubFraction * Dial.MAX_LEVEL).roundToInt()))
            }

            swipingCard -> {
                swipingCard = false
                val step = playerSwipe(cardShift, event.y - swipeY, dp(Space.TOUCH))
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
                val dial = dials[activeDial]
                activeDial = -1
                return dial.up()
            }

            else -> {
                feed(TrackpadRecognizer.Action.UP, event, exclude = event.actionIndex)
                fingerCount = 0
                if (showHints) learnHints(event)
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
    private fun cancelTouches(time: Long) {
        if (activeDial >= 0) dials[activeDial].cancel()
        activeDial = -1
        buttonDown = null
        seekDown = 0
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
        removeCallbacks(holdDue)
        releaseDrag()
        trackpad.handle(TrackpadRecognizer.Action.CANCEL, touchXs, touchYs, time, count = 0)
    }

    private fun onTrackpad(): Boolean =
        !locked && activeDial < 0 && buttonDown == null && seekDown == 0 && pressedTop == null && !pressedStrip &&
            !scrubbing && dragSide < 0 && !pressedPill &&
            !pressedCaption && !swipingCard

    /** Whether this laptop switches players at a swipe of the card (FEATURE mediaswitch). */
    private fun switching(): Boolean = !trackpadOnly && Feature.MEDIA_SWITCH in state.features

    /** Whether the card takes a sideways slide: only when there is another player to slide to. */
    private fun swipeable(): Boolean = switching() && state.mediaCount > 1

    /** What plays slides to [target] px over a reveal's time, from wherever it is. */
    private fun slideCard(target: Float) {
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
    private fun pageShift(dx: Float): Float {
        val width = nowPlayingBox.width()
        val toNext = if (state.mediaIndex < state.mediaCount - 1) width else 0f
        val toPrevious = if (state.mediaIndex > 0) width else 0f
        return dx.coerceIn(-toNext, toPrevious)
    }

    /** A tap on the pill: a locked pad unlocks, and hidden dials come back. */
    private fun undoCaption() {
        if (locked) {
            tapLock()
        } else {
            setDialsHidden(false)
            onDialsRestored?.invoke()
        }
    }

    /** A tap on the lock button, by finger or accessibility action: it locks the trackpad and nothing else. */
    private fun tapLock() {
        locked = !locked
        enterMode()
        cancelTouches(SystemClock.uptimeMillis())
        haptic()
        invalidate()
    }

    /** The Hide media switch: the now-playing pill goes, the dials stay. */
    fun setMediaHidden(hidden: Boolean) {
        mediaFromFocus = false
        if (mediaHidden == hidden) return
        mediaHidden = hidden
        cancelTouches(SystemClock.uptimeMillis())
        invalidate()
    }

    /** AND-A-16: the Controls popup's Hide dials switch. */
    fun setDialsHidden(hidden: Boolean) {
        userHidden = hidden
        if (!hidden && mediaFromFocus) {
            mediaFromFocus = false
            mediaHidden = false
        }
        // Air mouse keeps them hidden whatever this says; [airOff] brings back what the user chose.
        val shown = hidden || airMode
        if (dialsHidden == shown) return
        dialsHidden = shown
        enterMode()
        cancelTouches(SystemClock.uptimeMillis())
        invalidate()
    }

    /** Issue #56: with Black out when idle on, the surface goes dark [IDLE_MS] after the last finger lifts. */
    private fun idleLater() {
        removeCallbacks(goDark)
        if (settings.blackout && !trackpadOnly) postDelayed(goDark, IDLE_MS)
    }

    private fun blackOut() {
        // The Controls popup holds the focus while it is open; going dark under it would dim what is being read.
        if (!hasWindowFocus()) return
        dark = true
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF)
        invalidate()
    }

    private fun wake() {
        removeCallbacks(goDark)
        if (!dark) return
        dark = false
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        invalidate()
    }

    /** The override is the activity window's, so it outlives this view unless [wake] puts it back. */
    private fun brightness(level: Float) {
        val window = (context as? Activity)?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = level }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        widgets.attach(this)
        idleLater()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        // Back from the Controls popup, whose switch may have just changed, the idle count starts over.
        if (hasWindowFocus) {
            idleLater()
        } else {
            removeCallbacks(goDark)
            airMouse?.release()
            releaseDrag()
        }
    }

    override fun onDetachedFromWindow() {
        widgets.detach()
        cardSlide.cancel()
        removeCallbacks(switchUnanswered)
        removeCallbacks(rememberFace)
        wake()
        airMouse?.release()
        releaseDrag()
        super.onDetachedFromWindow()
    }

    /**
     * The one place the mode is written. Three things follow it — what the surface draws, what a screen
     * reader is told, and the caption saying so — and a writer that moved the mode and forgot one of them
     * is exactly how a locked pad came to look identical to a working one.
     */
    private fun enterMode() {
        stateDescriptionCompat = modeLabel()
        rebuildCaption()
    }

    private fun modeLabel(): String =
        context.getString(
            when {
                airMode && !locked -> R.string.air_how
                locked && dialsHidden -> R.string.surface_mode_both
                locked -> R.string.surface_mode_locked
                dialsHidden -> R.string.surface_mode_focus
                else -> R.string.surface_mode_normal
            },
        )

    /** Records where every finger still down is, and extends the tail when there is just one. */
    private fun fingers(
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
    private fun seeking(): Boolean =
        Seek.active(settings.seekBySeconds, Feature.SEEK in state.features, state.duration > 0)

    /** The seek button under ([x], [y]): -1 back, 1 forward, 0 none, and 0 while they are not shown. */
    private fun seekAt(
        x: Float,
        y: Float,
    ): Int =
        when {
            !seeking() -> 0
            transportLook.shows(OverlayPart.SEEK_BACK) && seekBackHit.contains(x, y) -> -1
            transportLook.shows(OverlayPart.SEEK_FORWARD) && seekForwardHit.contains(x, y) -> 1
            else -> 0
        }

    private fun seekName(
        plural: Int,
        seconds: Int,
    ): String = context.resources.getQuantityString(plural, seconds, seconds)

    private fun transportAt(
        x: Float,
        y: Float,
    ): ActionId? =
        when {
            prevHit.contains(x, y) -> ActionId.PREVIOUS_TRACK
            playHit.contains(x, y) -> ActionId.PLAY_PAUSE
            nextHit.contains(x, y) -> ActionId.NEXT_TRACK
            else -> null
        }

    /** The dial under ([x], [y]), or -1. Leaves the nearest point on the edge in [hit]. */
    private fun dialAt(
        x: Float,
        y: Float,
    ): Int {
        // Focus does not draw them, so nothing here may claim a touch for them either.
        if (dialsHidden) return -1
        perimeter.project(x, y, hit)
        var best = -1
        var bestGap = Float.MAX_VALUE
        for (i in dials.indices) {
            if (hit[1] > depths[i]) continue
            val delta = perimeter.delta(centres[i], hit[0])
            val reach = if (delta >= 0) after[i] else before[i]
            val gap = abs(delta)
            if (gap < reach + dp(HIT_SLACK_DP) && gap < bestGap) {
                best = i
                bestGap = gap
            }
        }
        return best
    }

    /** Fills [touchXs]/[touchYs] with every finger but [exclude], capped as [fingers] already caps. */
    private fun feed(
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

    private fun feedHistorical(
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

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        // super fills the node's state description from the view's own, which [tapLock] keeps current: a
        // screen reader landing on a locked surface is told why the pad will not answer before it tries.
        super.onInitializeAccessibilityNodeInfo(info)
        if (airMode) {
            // The buttons are drawn, not views, so what they do is read with the surface, and the pill is an action.
            info.contentDescription = "${info.contentDescription}. $leftDescription. $rightDescription"
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_air_off, pillLine))
        }
        for (action in accessibilityActions.keys) info.addAction(action)
        if (seeking()) {
            // The seek buttons say their seconds, as set in Media layout.
            val back = seekName(R.plurals.surface_seek_back, settings.seekBack)
            val forward = seekName(R.plurals.surface_seek_forward, settings.seekForward)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_seek_back, back))
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_seek_forward, forward))
        }
        // The swipe on the card, for a finger that cannot slide one.
        if (switching()) {
            if (state.mediaIndex < state.mediaCount - 1) {
                info.addAction(action(R.id.action_next_player, R.string.surface_next_player))
            }
            if (state.mediaIndex > 0) {
                info.addAction(action(R.id.action_previous_player, R.string.surface_previous_player))
            }
        }
        // Labelled with what the strip shows, so the levels are read when the user looks, never announced.
        if (!trackpadOnly) {
            val label = strip.summary.ifEmpty { context.getString(R.string.battery_title) }
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_batteries, label))
        }
    }

    override fun performAccessibilityAction(
        action: Int,
        arguments: Bundle?,
    ): Boolean {
        if (action == R.id.action_batteries && !trackpadOnly) {
            onOpenBatteries()
            return true
        }
        if (action == R.id.action_air_off && airMode) {
            airOff()
            return true
        }
        if (action == R.id.action_seek_back || action == R.id.action_seek_forward) {
            if (!seeking()) return false
            val back = action == R.id.action_seek_back
            send(Seek.frame(if (back) -settings.seekBack else settings.seekForward))
            return true
        }
        if (action == R.id.action_next_player || action == R.id.action_previous_player) {
            val next = action == R.id.action_next_player
            val there = if (next) state.mediaIndex < state.mediaCount - 1 else state.mediaIndex > 0
            if (!switching() || !there) return false
            send(TextKind.MEDIA_SWITCH.frame(if (next) NEXT_PLAYER else PREVIOUS_PLAYER))
            return true
        }
        val run = accessibilityActions.entries.firstOrNull { it.key.id == action }?.value
        if (run == null) return super.performAccessibilityAction(action, arguments)
        run()
        return true
    }

    /** Moves [control] by [step] percent from what the laptop last said, and does nothing while it has said nothing. */
    private fun nudge(
        control: ControlId,
        step: Int,
    ) {
        val level = state.level(control) ?: return
        send(control.set((level + step).coerceIn(0, Dial.MAX_LEVEL.toInt())))
    }

    private fun action(
        id: Int,
        labelRes: Int,
    ) = AccessibilityNodeInfo.AccessibilityAction(id, context.getString(labelRes))

    /**
     * One of the buttons floating at the top of the surface. [side] places it across the centre of the top
     * edge in steps of [topButtonOffsetDp]: -1 one step left of it, 0 on it, 1 one step right. The
     * row of four is centred on the top edge: Controls and Type text left of centre, the lock and settings right.
     */
    private class TopButton(
        val icon: Drawable,
        val side: Float,
        val open: () -> Unit,
    ) {
        val hit = RectF()
    }

    /** Tells [Carry] which drawn button is about to open something, so that it grows from there (UX-32). */
    private fun markOrigin(hit: RectF) {
        getLocationOnScreen(originAt)
        originRect.set(hit)
        originRect.offset(originAt[0].toFloat(), originAt[1].toFloat())
        Carry.mark(originRect)
    }

    /** #65: the Type text dialog of the keyboard screen, reachable without leaving the surface. */
    private fun typeText() = askText(context, this, send)

    private fun haptic() {
        if (hapticsOn) buzz(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A dial step: the haptic tick, and the sound tick when sounds are on. */
    private fun dialStep() {
        haptic()
        Sounds.tick(context)
    }

    private fun dp(value: Float): Float = value * density

    /** A now-playing dp, at that piece's size. */
    private fun nowPx(value: Float): Float = value * density * nowLook.scale

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        /** How long a dial may stay unreported before it reads as never reported. */
        private const val REPORT_WAIT_MS = 4000L

        /** Issue #56: how long the surface waits with no finger down before it blacks out. */
        private const val IDLE_MS = 10_000L

        /** How long a player's card must stand still before it is kept to slide in beside another. */
        private const val FACE_SETTLE_MS = 500L

        /** How long a swiped card waits for the laptop to switch before the old one slides back. */
        private const val SWITCH_WAIT_MS = 1500L

        /** A one-finger touch this long counts as having tried press and hold. */
        private const val HOLD_HINT_MS = TrackpadRecognizer.HOLD_MS

        /** The pieces' sizes in dp; the layout screen draws them at these too. */
        const val PLAY_DP = 52f
        const val SKIP_GAP_DP = 52f
        const val NOW_PLAYING_WIDTH_DP = 280f
        const val NOW_PLAYING_HEIGHT_DP = 52f
        const val LOGO_DP = 40f
        private const val NOW_PLAYING_MIN_TEXT_DP = 120f

        /** How far a long now-playing title shrinks, as a share of its size, before it is cut short. */
        private const val TITLE_FLOOR = 0.8f

        private val CORNER_POSITIONS =
            intArrayOf(
                CornerPosition.TOP_LEFT,
                CornerPosition.TOP_RIGHT,
                CornerPosition.BOTTOM_RIGHT,
                CornerPosition.BOTTOM_LEFT,
            )

        /**
         * The dark and light themes' accents, and the dark one's colour on it. The palette holds only the theme
         * in use, and a colour, gradient or image background picks by its own lightness, not the theme's.
         */
        private const val DARK_ACCENT = 0xFF4DA3FF.toInt()
        private const val LIGHT_ACCENT = 0xFF0068D6.toInt()
        private const val DARK_ON_ACCENT = 0xFF0B1A2E.toInt()

        /** The caption pill's fill and padding. */
        private const val CAPTION_TINT_ALPHA = 0.14f
        private const val CAPTION_PAD_X_DP = 14f
        private const val CAPTION_PAD_Y_DP = 7f

        private const val DIM_ALPHA = 0x8C000000.toInt()
        private const val FAINT_ALPHA = 0x40000000
        private const val CORNER_HIT_DP = 96f
        private const val CORNER_HIT_NEAR_DP = 56f

        /** Corners 0 and 1 are the top two, where the hit zone may reach further down the screen. */
        private const val FIRST_BOTTOM_CORNER = 2

        private const val EYE_DP = 16f
        private const val HIT_SLACK_DP = 12f
        private const val SAMPLE_DP = 8f
        private const val HINT_GAP_DP = 16f

        /**
         * How far above the first hint line the mode caption sits. Wider than [HINT_GAP_DP] so the caption
         * reads as its own sentence rather than as a fifth hint, and wide enough that the two do not touch
         * when the user's font scale grows both of them.
         */
        private const val CAPTION_GAP_DP = 28f
        private const val FINGER_DP = 10f

        /** How long region select waits for its drag before the pad goes back to clicking on taps. */
        private const val SELECT_MS = 30_000L

        /** A selecting drag that covers 2/3 of the pad crosses the laptop's whole screen. */
        private const val SELECT_REACH = 1.5f

        /** The hold ring (#75): radius and line, round the finger dot, clear of a fingertip's edge. */
        private const val HOLD_RING_DP = 22f
        private const val HOLD_RING_WIDTH_DP = 3f

        /** The ring a hold leaves (#104): its radius, and how much wider the second ring of a stroke is. */
        private const val BURST_RING_DP = 34f
        private const val BURST_STEP_DP = 14f

        /** The share of the hold (100 ms) that passes before the ring shows, so a quick tap never flashes it. */
        private const val HOLD_RING_FROM = 0.25f
        private const val RING_START_DEG = -90f
        private const val FULL_TURN_DEG = 360f
        private const val MAX_POINTERS = 10
        private const val TRAIL = 18
        private const val TRAIL_ALPHA = 200f
        private const val ALPHA_SHIFT = 24
        private const val ALPHA_OPAQUE = 255f

        /** The air mouse pill and the two drag buttons: where they sit, in dp, or as a share of the screen. */
        private const val PILL_MIDDLE_DP = 36f
        private const val DRAG_RADIUS_DP = 20f
        private const val DRAG_STROKE_DP = 2f
        private const val DRAG_HELD_STROKE_DP = 4f
        private const val DRAG_HEIGHT_DP = 88f
        private const val DRAG_BOTTOM_DP = 32f
        private const val DRAG_WIDE_DP = 104f
        private const val DRAG_EDGE_DP = 24f
        private const val DRAG_SIDE_SHARE = 0.07f
        private const val DRAG_WIDTH_SHARE = 0.4f
        private const val DRAG_LEFT_SHARE = 0.6f
        private const val DRAG_TOP_SHARE = 0.14f

        /**
         * The button row's centre. 60dp rather than 40 so the battery strip's shapes, which end by
         * [BatteryStrip.CENTRE_DP] plus half of [BatteryStrip.HEIGHT_DP], stop where the row's own rects begin.
         * The strip's tap rect is [BatteryStrip.HIT_BOTTOM_DP] tall to meet the touch target, so it runs into the
         * row's top; [down] tries the buttons first, so the row keeps its taps.
         */
        const val TOP_DP = 60f

        /** AND-A-8: how far one accessibility volume or brightness action moves the level, in percent. */
        private const val LEVEL_STEP = 10

        /**
         * The step between neighbouring top buttons, and not only spacing: [onSizeChanged] multiplies the
         * outermost button's side by it to work out how much of the top edge the row keeps to itself, so
         * this number and the number of buttons move together. Five buttons at the old 64dp would have
         * reserved 164dp either side of the centre — a 360dp phone's whole top edge and then some — and
         * pushed both top dials off it. Sideways, [TOP_BUTTON_OFFSET_LANDSCAPE_DP] brings that back to
         * 148dp; upright there is less edge to share, so the row closes up to 48dp and 132dp, which is
         * 16dp of top edge handed back to each of the top corner dials.
         *
         * 48dp is the floor, and the reason is the hit rect rather than the look: [Space.TOUCH] is 48, so
         * each button's rect is 48dp wide and a step of 48 leaves neighbours exactly touching. A tighter
         * step would have two rects claim the same pixels, and a tap in the overlap would open whichever
         * of the two [down] tests first rather than the one the finger is on.
         */
        const val TOP_BUTTON_OFFSET_PORTRAIT_DP = 48f
        const val TOP_BUTTON_OFFSET_LANDSCAPE_DP = 56f
        private const val TOP_CENTRE = 0.5f
        private const val DIAL_GAP_DP = 16f
    }
}

/**
 * What a shape bound to the surface can do to it. Two independent switches on the surface itself (the lock button
 * and the Controls popup's Hide dials); this names them for [ShapeTarget.Pad] and for what is stored, by name.
 */
enum class PadMode {
    /** Neither switch; never stored as a target. */
    NORMAL,

    /** Dials and media are neither drawn nor hit-tested; the trackpad and the four top buttons remain. */
    FOCUS,

    /** The trackpad refuses every touch, so a palm or a pocket does nothing. Dials and media stay live. */
    PAD_LOCKED,
}
