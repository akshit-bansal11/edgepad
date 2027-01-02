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
import android.text.TextPaint
import android.util.Log
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import me.akshitbansal.edgepad.DIM_ALPHA
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.blackOrWhite
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.Output
import me.akshitbansal.edgepad.overlayLook
import me.akshitbansal.edgepad.overlayOn
import me.akshitbansal.edgepad.piece
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.readsOn
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.askText
import me.akshitbansal.edgepad.screens.scaledBy
import me.akshitbansal.edgepad.screens.topRowScale
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.video.Quiet
import java.util.IdentityHashMap

private val dialCancelled = Quiet { SystemClock.uptimeMillis() }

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
    internal val settings: Settings,
    internal val state: LaptopState,
    internal val send: (Frame) -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenControls: () -> Unit,
    /** The connected laptops, for a Devices dial; a surface with none has no such dial to serve. */
    internal val devices: DeviceSwitch = DeviceSwitch.None,
    /** What the battery strip shows; read again on every [refreshBatteries]. */
    private val batteries: BatterySource = BatterySource.None,
    /** A tap on the battery strip, or its accessibility action. */
    internal val onOpenBatteries: () -> Unit = {},
    /** A dial was held still, or TalkBack asked to change it; given its place in [dials]. */
    internal val onDialHold: (Int) -> Unit = {},
    /**
     * Only the trackpad: no dials, buttons, media, hints or caption. The Capture screen wants a pointer and
     * nothing else, and the recogniser, the trail and the unbuffered dispatch are the surface's own, so this
     * is a mode of the one view rather than a second recogniser.
     */
    internal val trackpadOnly: Boolean = false,
) : View(context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(context, Settings(context), LaptopState(), {}, {}, {})

    internal val density = resources.displayMetrics.density
    private val palette = Palette.of(context)
    internal val backdrop =
        Backdrop(settings, density, palette.background).also { it.load(this) { (context as? Activity)?.recreate() } }

    // What the controls are drawn in over that background: see [SurfaceInks].
    private val inks = SurfaceInks(palette, backdrop, settings.controlColor)
    internal val ink = inks.ink
    internal val accent = inks.accent
    internal val onAccent = inks.onAccent
    internal val dim = inks.dim
    internal val faint = inks.faint

    /**
     * The shapes the user has drawn, decoded once here rather than on every touch. A stored set that
     * failed to decode is no set at all, which is [Shapes.decode]'s whole contract, and leaves the
     * trackpad exactly as it was before the feature existed.
     */
    internal val shapes = Shapes.decode(settings.shapes).orEmpty()

    // The recogniser is handed a shape sink only when there is something to recognise: with nothing
    // bound, a press and hold does nothing, and the pointer need not wait to see whether a shape arms.
    internal val trackpad =
        TrackpadRecognizer(
            density,
            settings.naturalScroll,
            settings.pointerSpeed,
            settings.scrollSpeed,
            settings::gesture,
            if (shapes.isEmpty()) null else this::runShape,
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
    internal var airMouse: AirMouse? = null

    internal fun air(): AirMouse? {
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
    internal var airMode = false

    /** What Hide dials was set to by the user, so turning Air mouse off puts it back as it was. */
    internal var userHidden = false

    /** The mouse button the finger on a drag button holds down (TrackpadRecognizer.LEFT or RIGHT), or -1. */
    internal var dragSide = -1
    internal var pressedPill = false

    /** The rest of this touch does nothing: the laptop's mouse holds the pad, or a dial's hold opened its popup. */
    internal var laptopOnPad = false

    /** The "hidden" or "locked" pill as a tap target, and a finger down on it: a tap puts the pad back (#23). */
    internal val captionHit = RectF()
    internal var pressedCaption = false

    /** Told when the Focus gesture or a tap on the pill hid or showed things, so the activity's switches match. */
    var onHiddenChanged: (() -> Unit)? = null

    /** How much of the dials, top row and media shows: easing from 0 to 1 when Air mouse ends. */
    internal var chromeAlpha = 1f
    private val chromeFade =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.REVEAL
            addUpdateListener {
                chromeAlpha = it.animatedFraction
                invalidate()
            }
        }
    internal val pillHit = RectF()
    internal val leftHit = RectF()
    internal val rightHit = RectF()
    internal val leftText = context.getString(R.string.air_left)
    internal val rightText = context.getString(R.string.air_right)
    internal val leftDescription = context.getString(R.string.air_left_desc)
    internal val rightDescription = context.getString(R.string.air_right_desc)
    internal var pillLine = ""
    internal var pillHalfWidth = 0f
    internal var pillMiddle = 0f

    /** The pill's tap, by finger or accessibility action: Air mouse goes off and the whole surface comes back. */
    internal fun airOff() {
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

    internal val showHints = settings.hints && !trackpadOnly
    internal val hintFade = HintFade(settings.hintsSeen) { settings.hintsSeen = it }

    /** Issue #56: drawn all black, with the window dimmed, until the next finger comes down. */
    internal var dark = false
    private val goDark = Runnable { blackOut() }
    internal var peakFingers = 0
    internal val dials: List<Dial> =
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
            settings.placedDials().map { build(it.kind, it.corner, it.slot) }
        }

    /** Each dial's own height, as [RulerPainter.height] takes it; read once and set again by [setDialHeight]. */
    internal val heights = FloatArray(dials.size) { settings.dialHeightOf(dials[it].corner, dials[it].slot) }

    // Derived from what was built, so the progress line goes away exactly when a Scrub dial is drawn.
    internal val scrubOnADial = dials.any { it.kind == DialKind.MEDIA }
    internal val painter =
        RulerPainter(resources.displayMetrics, settings.dialLength, settings.dialHeight)
    internal val pieces = MediaPiece.entries.associateWith { settings.piece(it) }
    internal val nowPlayingOn = settings.overlayOn(Overlay.NOW_PLAYING)
    internal val transportOn = settings.overlayOn(Overlay.TRANSPORT)

    // Drawn behind the trackpad; none are on until the user switches them on, and a pad that is only a pad has none.
    internal val widgets =
        WidgetPainter(context, settings, ink, accent, !trackpadOnly, backdrop.isDark, backdrop.grounds)

    // Each media piece's own size, style and hidden parts, read once.
    internal val storedNowLook = settings.overlayLook(Overlay.NOW_PLAYING)
    internal val storedTransportLook = settings.overlayLook(Overlay.TRANSPORT)

    // As drawn: [layoutPieces] holds each size to what the surface has room for.
    internal var nowLook = storedNowLook
    internal var transportLook = storedTransportLook

    // Everything drawn but the fingers, hints and widgets lives in one painter, so the layout editors draw the same.
    internal val surfacePainter =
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
        ).also { it.judgeOn(backdrop.grounds) }

    // Icons tinted once: the buttons in the dim ink. The painter holds the lock's accent copy, drawn on a
    // round accent tint whenever the pad is out of normal. Focus announces itself — the dials and the media are
    // simply gone — but a locked pad looks exactly like a working one, and a surface that silently swallows every
    // touch reads as a crash rather than as a mode. Tinted once because onDraw may not make a Drawable.

    // AND-A-16: hiding the dials wears its own icon, so the one lock button no longer looks the same in both modes.
    internal val focusIconOn = icon(R.drawable.ic_eye_off, accent)
    internal val lockButton = TopButton(icon(R.drawable.ic_lock, dim), side = 1.5f, open = { tapLock() })
    internal val topButtons =
        if (trackpadOnly) {
            emptyList()
        } else {
            listOf(
                TopButton(icon(R.drawable.ic_controls, dim), side = -1.5f, open = onOpenControls),
                TopButton(icon(R.drawable.ic_set_keyboard, dim), side = -0.5f, open = ::typeText),
                // The gear next to the keyboard and the lock last, away from it: a reach for Settings no longer locks.
                TopButton(icon(R.drawable.ic_settings, dim), side = 0.5f, open = onOpenSettings),
                lockButton,
            )
        }
    internal val speakerIcon = icon(R.drawable.ic_battery_speaker, accent)
    internal val headphonesIcon = icon(R.drawable.ic_battery_headphones, accent)
    internal val otherOutputIcon = icon(R.drawable.ic_battery_other, accent)

    // The volume dial's output line, cut and chosen in rebuildText so onDraw only reads them.
    internal var shownOutput: Output? = null
    internal var outputName: String? = null
    internal var outputIcon: Drawable? = null

    internal val muteText = context.getString(R.string.surface_mute)
    internal val unknownText = context.getString(R.string.surface_unknown)
    internal val unavailableText = context.getString(R.string.surface_unavailable)
    internal val dialTexts = IdentityHashMap<Dial, DialText>()
    internal val openedAt = SystemClock.elapsedRealtime()
    internal val nothingPlaying = context.getString(R.string.surface_nothing_playing)
    internal var hintLines = hintsToShow()
    internal val accessibilityActions: Map<AccessibilityNodeInfo.AccessibilityAction, () -> Unit> =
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
    internal var perimeter = Perimeter(1f, 1f, 1f)
    internal val centres = FloatArray(dials.size)
    internal var dialOwn = emptyList<DialHit.Area>()
    internal var dialWide = emptyList<DialHit.Area>()
    internal val after = FloatArray(dials.size)
    internal val before = FloatArray(dials.size)

    // How far each ruler is drawn: short of [after] and [before] where a widget lies over one a finger still slides.
    internal val shownAfter = FloatArray(dials.size)
    internal val shownBefore = FloatArray(dials.size)
    internal val sideOrigin = IntArray(2)
    private val nowOrigin = IntArray(2)
    internal val keepOut = FloatArray(2)
    internal val exclusions = List(dials.size) { Rect() }

    // Vertical and Horizontal only: what their rulers and text keep clear of, and where each text stands.
    internal var sideBlocks = FloatArray(0)
    internal val sideSpots = arrayOfNulls<LabelSpot>(dials.size)
    internal val nowPlayingBox = RectF()

    /** How many tile units the now-playing card is wider than designed, for a long title; see [layoutNowPlaying]. */
    internal var nowExtra = 0f

    // A finger down on the now-playing card with a laptop that switches players: where it went down, and how far
    // sideways what plays follows it, the next or previous player's card coming in beside it. Each player is a card
    // of its own: the first has none before it and the last none after, so a swipe there does not move.
    internal var swipingCard = false
    internal var swipeX = 0f
    internal var swipeY = 0f
    internal var cardShift = 0f
    internal var slideFrom = 0f
    internal var slideTo = 0f
    internal val cardSlide =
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
    internal val faces = HashMap<Int, CardFace>()
    internal var facesCount = 0
    internal var shownIndex = -1
    internal var faceKey = ""

    // The card sliding out while the laptop's switch to another player slides the new one in.
    internal var outgoing: CardFace? = null
    internal val rememberFace = Runnable { keepFace() }
    internal val switchUnanswered = Runnable { slideCard(0f) }

    /** The surface's spoken description without the title, and the title last put after it (null: not yet). */
    internal var baseDescription = ""
    internal var describedTitle: String? = null
    internal val progressHit = RectF()
    internal val prevHit = RectF()
    internal val playHit = RectF()
    internal val nextHit = RectF()
    internal val seekBackHit = RectF()
    internal val seekForwardHit = RectF()
    internal val transportRects = FloatArray(PieceGeometry.TRANSPORT_RECTS)

    /** A centre [OverlayPlacement] writes. */
    internal val placed = FloatArray(2)
    internal var titleLine = ""
    internal var titleSize = 0f
    internal var subLine = ""
    internal var playedText = ""
    internal var lengthText = ""

    /**
     * The line that says which mode the surface is in, empty in normal because a normal surface
     * has nothing to explain. Held here rather than built while drawing: both halves of making it — the
     * string lookup and the ellipsis — allocate, and onDraw may not. [rebuildCaption] is what fills it.
     */
    internal var captionLine = ""

    /** Half the caption pill's width, measured with [captionLine] because measuring is not free. */
    internal var captionHalfWidth = 0f

    /**
     * What the surface is showing and answering, and when the lock button last took a tap.
     *
     * The mode lives in the view and nowhere else: it is not written to [Settings] and it is not offered on
     * the settings screen. The surface is pinned to one orientation, so it is never rebuilt underneath the
     * user while they are standing on it, and a mode that only has to outlive the view needs no storage. It
     * must not outlive it either: a phone that came back up silently locked, with the user having no memory
     * of locking it, would read as broken rather than as obedient.
     */
    internal var locked = false

    /** AND-A-16: the dials and media are hidden. Set from the Controls popup, or by a shape bound to it. */
    internal var dialsHidden = false

    /** The user's own Hide media switch: the now-playing pill and its scrub bar, apart from the dials. */
    internal var mediaHidden = false

    /** The Focus shape hid the now-playing pill, so showing the dials again shows it too. */
    internal var mediaFromFocus = false

    // The touch in progress.

    /** Where the finger went down on a dial, while its hold may still come. */
    internal var holdX = 0f
    internal var holdY = 0f
    internal val holdSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    internal val dialHeld = Runnable { onDialHeld() }

    /** The down time of the newest touch, so that a press of the laptop's can tell a finger has taken over. */
    internal var touchDownTime = 0L

    /** The pointer the touch began with: it alone holds a dial or a button. */
    internal var leader = 0

    /** A finger is on the surface, so a laptop press on a dial is not given to it. */
    internal var fingerDown = false
    internal var activeDial = -1
    internal var lastS = 0f
    internal var buttonDown: ActionId? = null

    /** The held seek button: -1 back, 1 forward, 0 none. */
    internal var seekDown = 0

    /** The transport buttons' press and play-state motion. */
    internal val transportMotion = TransportMotion()

    /** The top button the finger went down on, until it lifts or the touch is cancelled. */
    internal var pressedTop: TopButton? = null
    private val originRect = RectF()
    private val originAt = IntArray(2)
    internal var scrubbing = false
    internal var scrubFraction = 0f

    /** What the surface last saw of [TrackpadRecognizer.shaping]: the trail is drawn solid while it is set. */
    internal var drawingShape = false

    /** What the surface last saw of [TrackpadRecognizer.held]; the tick fires on the change, not on the state. */
    internal var holdTicked = false

    /** The ring a hold leaves under the finger (#104): rings drawn (0 for none), where, since when, and still. */
    internal var burstRings = 0
    internal var burstX = 0f
    internal var burstY = 0f
    internal var burstAt = 0L
    internal var burstStill = false
    internal val holdBox = RectF()
    internal val holdDue =
        Runnable {
            trackpad.tick(SystemClock.uptimeMillis())
            holdFeedback()
            invalidate()
        }

    // The fingers on the trackpad, drawn as dots, with a tail behind a single finger and a ring between two.
    internal var fingerCount = 0
    internal val fingerXs = FloatArray(MAX_POINTERS)
    internal val fingerYs = FloatArray(MAX_POINTERS)

    // Handed to the recogniser with a count, and refilled per sample. Separate from fingerXs/fingerYs,
    // which hold what onDraw paints: feedHistorical walks positions the finger has already left, and
    // those must not reach the screen. requestUnbufferedDispatch means samples arrive as fast as the
    // digitiser makes them, so a fresh pair of arrays here is garbage on the one path built to be fast.
    internal val touchXs = FloatArray(MAX_POINTERS)
    internal val touchYs = FloatArray(MAX_POINTERS)
    internal val trail = FloatArray(TRAIL * 2)
    internal var trailHead = 0
    internal var trailLength = 0
    internal val hit = FloatArray(2)
    internal val pt = FloatArray(4)

    internal val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(Space.HAIR)
        }
    internal val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    // The now-playing lines are measured and cut here in the very paints the painter draws them with.
    internal val titlePaint = surfacePainter.titlePaint
    internal val subPaint = surfacePainter.subPaint
    internal val hintPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.face
            textAlign = Paint.Align.CENTER
            textSize = sp(Type.MICRO)
            color = dim
        }
    internal val captionPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.CENTER
            textSize = sp(Type.SMALL)
            color = accent
        }
    internal val captionTint = SurfacePainter.withAlpha(accent, CAPTION_TINT_ALPHA)

    // The two drag buttons' label, in the ink while at rest and the accent's own contrast colour while held.
    internal val dragPaint = TextPaint(captionPaint).apply { color = ink }

    /** The battery strip and the top buttons are this much larger on a tablet; see [surfaceScale]. */
    internal val rowScale = context.topRowScale()

    // Low is red even under a control colour the user chose, the red made for the background it is on.
    internal val strip =
        BatteryStrip(
            context.scaledBy(rowScale),
            ink,
            accent,
            dim,
            if (backdrop.isDark) ThemeColours.DARK_DANGER else ThemeColours.LIGHT_DANGER,
        )

    /** The colour behind the navigation bar, when it is kept: the background's, black in blackout. */
    internal val edgeColour: Int get() = if (dark) Color.BLACK else backdrop.edgeColour

    /** [edgeColour] changed: blackout began or ended. */
    internal var onEdgeChanged: (() -> Unit)? = null

    /** While the battery list is open the strip is in it, not here. */
    internal var stripHidden = false
        set(value) {
            field = value
            invalidate()
        }

    /** How far a display cutout pushed the battery strip and the button row down, in px; set in onSizeChanged. */
    internal var topShift = 0f

    /** The finger went down on the battery strip, until it lifts or the touch is cancelled. */
    internal var pressedStrip = false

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

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutSurface(w, h)
    }

    // The cutout is placed by where this view is in the window, which can change while its size does not.
    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        if (!changed || width == 0) return
        getLocationInWindow(nowOrigin)
        if (!nowOrigin.contentEquals(sideOrigin)) layoutSurface(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawSurface(canvas)
    }

    override fun performClick(): Boolean {
        super.performClick()
        Sounds.click(context)
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> fingerDown = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> fingerDown = false
        }
        if (laptopOnPad && event.actionMasked != MotionEvent.ACTION_DOWN) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                laptopOnPad = false
                idleLater()
            }
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownTime = event.downTime
                leader = event.getPointerId(0)
                // A blacked-out surface wakes on this touch and still acts on it, so a dial or gesture works blind.
                wake()
                requestUnbufferedDispatch(event)
                // With the air mouse on, a resting finger is its clutch and must not also drag or draw.
                trackpad.clutching = air()?.works == true
                trackpad.shapeHold = settings.shapeHold && !trackpadOnly
                laptopOnPad = false
                down(event)
                if (!laptopOnPad && onTrackpad()) air()?.clutchDown()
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

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) {
                    if (onTrackpad()) {
                        feed(TrackpadRecognizer.Action.UP, event, exclude = index)
                        fingers(event, exclude = index)
                    }
                    // A dial or a button ends with the finger that began it; the rest of the touch does nothing.
                    if (onTrackpad() || event.getPointerId(index) != leader) {
                        invalidate()
                        return true
                    }
                    laptopOnPad = true
                }
                val x = event.getX(index)
                val y = event.getY(index)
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
                        if (captionHit.contains(x, y)) {
                            performClick()
                            undoCaption()
                        }
                    }

                    onPill -> {
                        if (pillHit.contains(x, y)) {
                            performClick()
                            airOff()
                        }
                    }

                    onStrip -> {
                        if (strip.hit.contains(x, y)) {
                            performClick()
                            markOrigin(strip.hit)
                            onOpenBatteries()
                        }
                    }

                    // performClick() is called from here rather than from up(): Android lint wants it
                    // lexically inside onTouchEvent. A finger that slid off a button opens nothing.
                    top != null -> {
                        if (top.hit.contains(x, y)) {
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
                // Something took the touch away mid-slide: an edge swipe of Android's, or the screen going.
                if (activeDial >= 0 && dialCancelled.due("dial")) Log.w("Edgepad", "Surface: dial cancelled")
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
    internal fun idleLater() {
        removeCallbacks(goDark)
        if (settings.blackout && !trackpadOnly) postDelayed(goDark, IDLE_MS)
    }

    private fun blackOut() {
        // The Controls popup holds the focus while it is open; going dark under it would dim what is being read.
        if (!hasWindowFocus()) return
        dark = true
        onEdgeChanged?.invoke()
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF)
        invalidate()
    }

    internal fun wake() {
        removeCallbacks(goDark)
        if (!dark) return
        dark = false
        onEdgeChanged?.invoke()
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
        // A hold or a region select still pending would otherwise fire on a detached view and press the button again.
        removeCallbacks(holdDue)
        removeCallbacks(dialHeld)
        removeCallbacks(selectExpired)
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
    internal fun enterMode() {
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

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        // super fills the node's state description from the view's own, which [tapLock] keeps current: a
        // screen reader landing on a locked surface is told why the pad will not answer before it tries.
        super.onInitializeAccessibilityNodeInfo(info)
        describeSurface(info)
    }

    override fun performAccessibilityAction(
        action: Int,
        arguments: Bundle?,
    ): Boolean = surfaceAction(action) ?: super.performAccessibilityAction(action, arguments)

    /**
     * One of the buttons floating at the top of the surface. [side] places it across the centre of the top
     * edge in steps of [topButtonOffsetDp]: -1 one step left of it, 0 on it, 1 one step right. The
     * row of four is centred on the top edge: Controls and Type text left of centre, the lock and settings right.
     */
    internal class TopButton(
        val icon: Drawable,
        val side: Float,
        val open: () -> Unit,
    ) {
        val hit = RectF()
    }

    /** Tells [Carry] which drawn button is about to open something, so that it grows from there (UX-32). */
    internal fun markOrigin(hit: RectF) {
        getLocationOnScreen(originAt)
        originRect.set(hit)
        originRect.offset(originAt[0].toFloat(), originAt[1].toFloat())
        Carry.mark(originRect)
    }

    /** #65: the Type text dialog of the keyboard screen, reachable without leaving the surface. */
    private fun typeText() {
        settings.typesOnPhoneKeyboard = true
        askText(context, this, send)
    }

    internal fun holdTimeout(): Long = ViewConfiguration.getLongPressTimeout().toLong()

    internal fun haptic() {
        if (hapticsOn) buzz(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A dial step: the haptic tick, and the sound tick when sounds are on. */
    private fun dialStep() {
        haptic()
        Sounds.tick(context)
    }

    internal fun dp(value: Float): Float = value * density

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        /** How long a dial may stay unreported before it reads as never reported. */
        internal const val REPORT_WAIT_MS = 4000L

        /** Issue #56: how long the surface waits with no finger down before it blacks out. */
        private const val IDLE_MS = 10_000L

        /** How long a swiped card waits for the laptop to switch before the old one slides back. */
        private const val SWITCH_WAIT_MS = 1500L

        /** The pieces' sizes in dp; the layout screen draws them at these too. */
        const val PLAY_DP = 52f
        const val SKIP_GAP_DP = 52f
        const val NOW_PLAYING_WIDTH_DP = 280f
        const val NOW_PLAYING_HEIGHT_DP = 52f

        /** The caption pill's fill and padding. */
        private const val CAPTION_TINT_ALPHA = 0.04f
        internal const val CAPTION_PAD_X_DP = 14f

        /** How long region select waits for its drag before the pad goes back to clicking on taps. */
        private const val SELECT_MS = 30_000L

        /** A selecting drag that covers 2/3 of the pad crosses the laptop's whole screen. */
        private const val SELECT_REACH = 1.5f

        /** The hold ring (#75): radius and line, round the finger dot, clear of a fingertip's edge. */
        internal const val HOLD_RING_WIDTH_DP = 3f

        internal const val MAX_POINTERS = 10
        internal const val TRAIL = 18
        internal const val ALPHA_OPAQUE = 255f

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

/**
 * The colour the controls are drawn in over [backdrop], its dimmed forms, and the accent for what is live. On the
 * theme's own background they are the theme's; on a colour, gradient or image, whichever of white or black and of the
 * two themes' accents reads on it. A control colour the user chose is both ink and accent, unless it is under 3:1
 * against the background: then the automatic colours are drawn and the choice stays stored.
 */
internal class SurfaceInks(
    palette: Palette,
    backdrop: Backdrop,
    control: Int?,
) {
    private val chosen = control?.takeIf { readsOn(it, backdrop.grounds) }

    /** Whether the user's own control colour is what is drawn. */
    val custom = chosen != null
    val ink =
        chosen ?: if (backdrop.themed) palette.ink else blackOrWhite(backdrop.grounds)
    private val automatic =
        when {
            backdrop.themed -> palette.accent

            // The palette holds only the theme in use; a colour, gradient or image picks by its own lightness.
            backdrop.isDark -> ThemeColours.DARK_ACCENT

            else -> ThemeColours.LIGHT_ACCENT
        }

    // The theme's accent falls back to the ink where it is under 3:1.
    val accent = chosen ?: automatic.takeIf { readsOn(it, backdrop.grounds) } ?: ink
    val onAccent =
        when {
            accent != automatic -> blackOrWhite(intArrayOf(accent))
            backdrop.themed -> palette.onAccent
            backdrop.isDark -> ThemeColours.DARK_ON_ACCENT
            else -> Color.WHITE
        }
    val dim = ink and RGB_MASK or DIM_ALPHA
    val faint = ink and RGB_MASK or FAINT_ALPHA

    private companion object {
        const val FAINT_ALPHA = 0x40000000
    }
}
