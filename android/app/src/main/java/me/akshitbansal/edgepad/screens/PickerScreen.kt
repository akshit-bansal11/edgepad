package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.LaptopLink
import me.akshitbansal.edgepad.link.LaptopRow
import me.akshitbansal.edgepad.link.RowStatus
import me.akshitbansal.edgepad.link.Transport

/**
 * The laptops: paired over Bluetooth, found on the Wi-Fi, found over USB tethering, or added by address, one row each
 * however many ways a laptop was seen. Tapping one connects to it, opens the controls when it is connected, or raises
 * the prompt it is waiting on; under each is the rest of what can be done to it. The active one shows its live round
 * trip. Refresh and Settings sit in the nav bar, and the mark stands beside the large title.
 *
 * The list is filtered to computers, because headsets, watches and mice are paired too and none of them runs
 * the laptop app. Bluetooth's idea of a device's class is the device's own claim, though, and a laptop that
 * misreports it would be missing with no way to reach it, so [onShowAll] lifts the filter.
 *
 * The rows are rebuilt only when something a row shows has changed. A rescan every ten seconds that found the same
 * things would otherwise throw away a screen reader's place in the list and a chip row scrolled to its end.
 */
class PickerScreen(
    private val ui: Ui,
    private val onTap: (Device) -> Unit,
    private val onVia: (Device, Transport) -> Unit,
    private val onMakeActive: (Device) -> Unit,
    private val onDisconnect: (Device) -> Unit,
    private val onForget: (Device) -> Unit,
    private val onPairAgain: (Device) -> Unit,
    onOpenControls: () -> Unit,
    private val onBluetoothSettings: () -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    private val onRefresh: () -> Unit,
    private val onShowAll: (Boolean) -> Unit,
    private val onAddAddress: () -> Unit,
    private val onScanQr: () -> Unit,
    private val onUsbHelp: () -> Unit,
    private val onDisconnectAll: () -> Unit,
    onUpdate: () -> Unit,
    onSkip: () -> Unit = {},
    onLater: () -> Unit = {},
) {
    /** One row. [active] says it is the laptop the screens and every frame go to. */
    class Device(
        val row: LaptopRow,
        val active: Boolean,
    )

    private var devices: List<Device> = emptyList()
    private var canOpen = false
    private var hidden = 0
    private var showingAll = false
    private var messageAction: (() -> Unit)? = null
    private var messageDismiss: (() -> Unit)? = null
    private var rtt = Double.NaN
    private var rttTag: TextView? = null
    private var scanning = false

    /** What the rows on screen were built from, and the status each showed, so a change can be told from a repeat. */
    private var built: List<String> = emptyList()
    private var statuses: Map<String, String> = emptyMap()

    private val refresh = ui.icon(Glyph.Shape.REFRESH, ui.string(R.string.refresh)) { spinAndRefresh() }
    private lateinit var updateCard: LinearLayout
    private lateinit var updateVersion: TextView
    private lateinit var skeleton: View
    private lateinit var list: LinearLayout
    private lateinit var sweepLine: TextView
    private lateinit var message: TextView
    private lateinit var messageButton: TextView
    private lateinit var dismissButton: TextView
    private lateinit var filter: TextView
    private lateinit var disconnectAll: TextView
    private lateinit var action: TextView

    private val bar =
        ui.bar(
            "",
            onBack,
            refresh,
            ui.icon(Glyph.Shape.GEAR, ui.string(R.string.settings_title), onSettings),
            backLabel = ui.string(R.string.settings_title),
        )

    val view: View =
        ui.page(bar) {
            add(title())
            action = ui.button(ui.string(R.string.open_controls), Ui.Style.FILLED, onOpenControls)
            // A newer release is worth one line here, where every launch passes, and not only deep in Settings.
            updateCard =
                card {
                    add(ui.link(ui.string(R.string.update_available), "", onUpdate) { updateVersion = it })
                    add(
                        ButtonPair(
                            ui.context,
                            ui.button(ui.string(R.string.updates_skip), Ui.Style.QUIET, onSkip),
                            ui.button(ui.string(R.string.updates_later), Ui.Style.QUIET, onLater),
                        ),
                    )
                }.apply { visibility = View.GONE }
            columns(
                {
                    section(ui.string(R.string.paired_laptops))
                    skeleton =
                        card {
                            add(ui.skeletonRows(SKELETON_ROWS, ROW_DP, TILE_DP))
                        }.apply { visibility = View.GONE }
                    list = card {}
                    sweepLine = footnote("")
                    // Sideways the button has a column of its own; upright it comes straight after the list, above
                    // everything that is only an alternative.
                    if (!ui.landscape) add(action, Space.XL)
                    val all = ui.button(ui.string(R.string.device_disconnect_all), Ui.Style.QUIET, onDisconnectAll)
                    disconnectAll = add(all, Space.S)
                    filter = add(ui.button("", Ui.Style.QUIET) { onShowAll(!showingAll) }, Space.S)
                    add(ui.button(ui.string(R.string.more_ways), Ui.Style.QUIET) { showMoreWays() }, Space.S)
                    message =
                        body("", Space.L).apply {
                            visibility = View.GONE
                            // A failure or a prompt arrives here with nobody touching the screen, so it is announced.
                            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                        }
                    messageButton =
                        add(ui.button("", Ui.Style.QUIET) { messageAction?.invoke() }).apply {
                            visibility = View.GONE
                        }
                    dismissButton =
                        add(ui.button(ui.string(R.string.not_now), Ui.Style.QUIET) { messageDismiss?.invoke() })
                            .apply { visibility = View.GONE }
                },
                {
                    // Sideways, the button lines up with the top of the card beside it: under a copy of that
                    // card's section header, held in place but not drawn, so it is exactly as tall at any size.
                    if (ui.landscape) {
                        add(ui.section(ui.string(R.string.paired_laptops))).visibility = View.INVISIBLE
                        add(action)
                    }
                },
            )
        }

    init {
        render()
    }

    /**
     * [devices] is what the list shows, and [canOpen] says the active laptop is connected. [hidden] counts the
     * paired devices the computer filter kept out of it, and [showingAll] says the filter is off; between them
     * they decide what the filter button offers.
     */
    fun showDevices(
        devices: List<Device>,
        canOpen: Boolean,
        hidden: Int,
        showingAll: Boolean,
    ) {
        this.devices = devices
        this.canOpen = canOpen
        this.hidden = hidden
        this.showingAll = showingAll
        render()
    }

    /**
     * A reason shown under the list: Bluetooth off, nothing paired, why the last attempt failed. Empty hides
     * it. [actionLabel] and [onAction] add the one thing that gets the user past it, where there is one, so
     * a message never names a problem and leaves them to find the way out alone. [onDismiss] adds Not now, for a
     * message that is a suggestion and not a fault.
     */
    fun setMessage(
        text: CharSequence,
        actionLabel: CharSequence? = null,
        onDismiss: (() -> Unit)? = null,
        onAction: (() -> Unit)? = null,
    ) {
        // Only a change of words is written, so the live region speaks a message once when it appears and not on every refresh.
        if (message.text.toString() != text.toString()) message.text = text
        message.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        messageAction = onAction
        messageDismiss = onDismiss
        messageButton.text = actionLabel
        val offered = text.isNotEmpty() && actionLabel != null && onAction != null
        messageButton.visibility = if (offered) View.VISIBLE else View.GONE
        dismissButton.visibility = if (text.isNotEmpty() && onDismiss != null) View.VISIBLE else View.GONE
    }

    /**
     * A scan is running with nothing listed yet: rows the size of the real ones hold the place of the list (UX-D15).
     * Shown only while the list is empty, so a rescan of a list that has laptops in it draws nothing new.
     */
    fun setScanning(on: Boolean) {
        if (scanning == on) return
        scanning = on
        render()
    }

    /** The newer release to offer, shown above the list; null hides the notice. */
    fun setUpdate(version: String?) {
        updateVersion.text = version.orEmpty()
        updateCard.visibility = if (version.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    /** One line under the list about where the last network sweep looked and found nothing; empty hides it. */
    fun setStatus(text: CharSequence) {
        sweepLine.text = text
        sweepLine.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    /** The active laptop's median round trip in milliseconds; NaN before the first answer. */
    fun setRtt(ms: Double) {
        rtt = ms
        rttTag?.text = rttText()
    }

    /** The back link shows only while the list was opened from Settings; as the home screen it has nowhere to go. */
    fun showBack(shown: Boolean) {
        (bar as? NavBar)?.ends?.firstOrNull()?.visibility = if (shown) View.VISIBLE else View.GONE
    }

    /** The large title with the mark beside it, as the top of the app's first screen. */
    private fun title(): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(ui.dp(Space.XS), 0, 0, ui.dp(Space.S))
            addView(
                MarkView(ui.context),
                LinearLayout.LayoutParams(ui.dp(MARK_DP), ui.dp(MARK_DP)).apply { marginEnd = ui.dp(Space.M) },
            )
            addView(
                ui
                    .text(
                        ui.string(R.string.pairing_title),
                        Type.LARGE_TITLE,
                        ui.palette.ink,
                        Type.TRACKING_TIGHT,
                        Type.black,
                    ).apply { isAccessibilityHeading = true },
            )
        }

    private fun render() {
        val signature = devices.map(::signature)
        if (signature != built) {
            built = signature
            val before = statuses
            list.removeAllViews()
            rttTag = null
            devices.forEachIndexed { i, device ->
                if (i > 0) list.addView(ui.hairline(), ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
                list.addView(row(device, before))
            }
            statuses = devices.associate { it.row.name to statusText(it.row) }
        }
        val any = devices.isNotEmpty()
        list.visibility = if (any) View.VISIBLE else View.GONE
        skeleton.visibility = if (scanning && !any) View.VISIBLE else View.GONE
        val connected = devices.count { device -> device.row.laptops.any { it.connected } }
        disconnectAll.visibility = if (connected > 1) View.VISIBLE else View.GONE
        filter.visibility = if (showingAll || hidden > 0) View.VISIBLE else View.GONE
        filter.text =
            if (showingAll) {
                ui.string(R.string.show_laptops_only)
            } else {
                ui.string(R.string.show_all_paired)
            }
        ui.enable(action, canOpen)
    }

    /** Everything a row shows or offers, so two renders of the same signature would draw the same row. */
    private fun signature(device: Device): String {
        val row = device.row
        val laptops = row.laptops.map { listOf(it.connected, it.idle, it.lastCause, it.asking) }
        return listOf(
            row.name,
            statusText(row),
            row.via,
            row.reach,
            device.active,
            laptops,
            row.saved != null,
        ).joinToString("|")
    }

    /** The row now showing for [device], which a callback made for an earlier render may be standing for. */
    private fun fresh(device: Device): Device =
        devices.firstOrNull { now -> now.row.keys.any { it in device.row.keys } } ?: device

    private fun row(
        device: Device,
        before: Map<String, String>,
    ): View {
        val status = device.row.status
        val isConnected = status == RowStatus.CONNECTED
        val live = status !in setOf(RowStatus.NONE, RowStatus.REMEMBERED, RowStatus.FAILED)
        val text = statusText(device.row)
        val sub =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                if (live) {
                    val dot = Pulse(ui.context, ui.palette.accent).apply { pulsing = !isConnected }
                    addView(dot, LinearLayout.LayoutParams(ui.dp(PULSE_DP), ui.dp(PULSE_DP)))
                }
                addView(
                    ui
                        .secondary(text, Type.SMALL, if (live) ui.palette.accent else ui.palette.dim)
                        .apply {
                            // A row that changed since the last drawing is announced; a first drawing is not news.
                            val previous = before[device.row.name]
                            if (previous != null && previous != text) {
                                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                            }
                        },
                )
            }
        val timed = isConnected && device.active
        val tag = ui.secondary(if (timed) rttText() else "", Type.SMALL, ui.palette.dim)
        if (timed) rttTag = tag
        val end =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                device.row.via?.let { addView(transportChip(it)) }
                val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
                addView(tag, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = ui.dp(Space.S) })
            }
        val line =
            ui.laptop(device.row.name, sub, isConnected, end).apply { ui.tappable(this) { onTap(fresh(device)) } }
        return LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(line)
            actions(device)?.let { addView(it) }
        }
    }

    private fun statusText(row: LaptopRow): String =
        when (row.status) {
            RowStatus.NONE -> reachText(row)
            RowStatus.REMEMBERED -> ui.string(R.string.device_remembered)
            RowStatus.CONNECTING -> ui.string(R.string.device_connecting)
            RowStatus.AWAITING -> ui.string(R.string.status_accept_on_laptop)
            RowStatus.ASKING -> ui.string(R.string.device_asking)
            RowStatus.RECONNECTING -> ui.string(R.string.device_reconnecting)
            RowStatus.CONNECTED -> ui.string(R.string.device_connected_via, row.via?.let(::transportName).orEmpty())
            RowStatus.FAILED -> ui.string(failedText(row))
        }

    private fun failedText(row: LaptopRow): Int =
        if (unreachable(row)) R.string.device_failed_unreachable else R.string.device_failed

    /** The laptop never answered: asleep, off this network, or Edgepad not running. */
    private fun unreachable(row: LaptopRow): Boolean =
        row.laptops.any {
            it.lastCause == LaptopLink.Cause.UNREACHABLE || it.lastCause == LaptopLink.Cause.NO_ANSWER
        }

    /** How a resting row is reached, in words: Bluetooth, Wi-Fi, both. The raw address only when nothing is known. */
    private fun reachText(row: LaptopRow): String =
        if (row.reach.isEmpty()) row.detail else row.reach.joinToString(" · ") { transportName(it) }

    /**
     * The line under a row: Connect, Pair again after a laptop forgot this phone, the Active badge or Make active, any
     * other transport to connect over, Disconnect and Forget, as far as each applies. Each says whose it is to a
     * screen reader, which would otherwise hear the same two words once a laptop. It scrolls sideways on a narrow
     * phone; null when nothing applies.
     */
    private fun actions(device: Device): View? {
        val row = device.row
        val laptop = row.laptop
        val line = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }

        fun add(view: View) {
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            line.addView(view, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = ui.dp(Space.S) })
        }

        fun chip(
            label: Int,
            spoken: Int,
            accent: Boolean = false,
            onClick: () -> Unit,
        ) = ui.chip(ui.string(label), false, accent, onClick).apply { contentDescription = ui.string(spoken, row.name) }

        // The one way to connect that says so; a tap on the row does the same. Not while something is going on already.
        if (row.status in setOf(RowStatus.NONE, RowStatus.REMEMBERED, RowStatus.FAILED)) {
            row.via?.let { via ->
                // After a failure Connect is the way forward, so it wears the accent.
                val failed = row.status == RowStatus.FAILED
                add(
                    chip(R.string.device_connect, R.string.device_connect_named, failed) { onVia(fresh(device), via) },
                )
            }
        }
        if (row.laptops.any { it.lastCause == LaptopLink.Cause.NOT_PAIRED } && row.status == RowStatus.FAILED) {
            add(chip(R.string.pair_again, R.string.pair_again_named) { onPairAgain(fresh(device)) })
        }
        if (laptop?.connected == true && device.active) {
            add(activeStatus())
        } else if (laptop?.connected == true) {
            add(chip(R.string.device_make_active, R.string.device_make_active_named) { onMakeActive(fresh(device)) })
        }
        for (transport in row.reach - setOfNotNull(row.via)) {
            val name = transportName(transport)
            add(
                ui.chip(name) { onVia(fresh(device), transport) }.apply {
                    contentDescription = ui.string(R.string.connect_via, name, row.name)
                },
            )
        }
        // AND-B-29: Disconnect and Forget sit behind one More chip, so the visible line holds the primary action.
        val more = mutableListOf<Choice>()
        if (row.laptops.any { !it.idle }) {
            more += Choice(ui.string(R.string.device_disconnect)) { onDisconnect(fresh(device)) }
        }
        if (row.laptops.isNotEmpty() || row.saved != null) {
            // Red and set apart: it removes the pairing, where Disconnect only ends this session.
            more +=
                Choice(ui.string(R.string.forget), danger = true) {
                    // Over the list and not this chip: a rescan rebuilds the rows, and the question would go with it.
                    ui.confirm(
                        list,
                        ui.string(R.string.forget_laptop_title, row.name),
                        ui.string(R.string.forget_laptop_body),
                        ui.string(R.string.forget),
                    ) { onForget(fresh(device)) }
                }
        }
        if (more.isNotEmpty()) {
            add(chip(R.string.device_more, R.string.device_more_named) { showChoices(row.name, list, more) })
        }
        if (line.childCount == 0) return null
        return HorizontalScrollView(ui.context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(ui.dp(Space.L), 0, ui.dp(Space.L), ui.dp(Space.XS))
            addView(line)
        }
    }

    /** Add by address, USB tethering and Bluetooth settings, which most people never need, behind one button. */
    private fun showMoreWays() {
        showChoices(
            ui.string(R.string.more_ways),
            view,
            listOf(
                Choice(ui.string(R.string.scan_qr), icon = Glyph.Shape.SCAN_QR) { onScanQr() },
                Choice(
                    ui.string(R.string.add_by_address),
                    ui.string(R.string.more_ways_address_hint),
                    Glyph.Shape.LAPTOP,
                ) { onAddAddress() },
                Choice(
                    ui.string(R.string.usb_tethering),
                    ui.string(R.string.more_ways_usb_hint),
                    Glyph.Shape.PHONE,
                ) { onUsbHelp() },
                Choice(
                    ui.string(R.string.open_bluetooth_settings),
                    ui.string(R.string.more_ways_bluetooth_hint),
                    Glyph.Shape.BLUETOOTH,
                ) { onBluetoothSettings() },
            ),
        )
    }

    /** One line of a [showChoices] dialog: its name, an optional line under it and an optional icon. */
    private class Choice(
        val label: String,
        val hint: String? = null,
        val icon: Glyph.Shape? = null,
        val danger: Boolean = false,
        val pick: () -> Unit,
    )

    /** The choices as rows in a dialog with a Cancel; a [Choice.danger] one is red and set apart from the rest. */
    private fun showChoices(
        title: CharSequence,
        owner: View,
        choices: List<Choice>,
    ) {
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        lateinit var dialog: AlertDialog
        val body =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(ui.dp(Space.L), 0, ui.dp(Space.L), 0)
            }
        choices.forEachIndexed { i, choice ->
            if (choice.danger && i > 0) body.addView(View(ui.context), match, ui.dp(Space.L))
            if (i > 0) body.addView(ui.hairline(), match, ui.dp(Space.HAIR))
            val tint = if (choice.danger) ui.palette.danger else ui.palette.ink
            val row =
                LinearLayout(ui.context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = ui.dp(Space.ROW)
                    choice.icon?.let { icon ->
                        val side = ui.dp(Space.XL)
                        addView(
                            Glyph(ui.context, icon, ui.palette.accent),
                            LinearLayout.LayoutParams(side, side).apply { marginEnd = ui.dp(Space.M) },
                        )
                    }
                    val lines = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
                    lines.addView(ui.text(choice.label, Type.BODY, tint))
                    choice.hint?.let { lines.addView(ui.secondary(it, Type.SMALL, ui.palette.dim)) }
                    addView(lines, LinearLayout.LayoutParams(0, wrap, 1f))
                    setPadding(0, ui.dp(Space.XS), 0, ui.dp(Space.XS))
                }
            ui.tappable(row) {
                dialog.dismiss()
                choice.pick()
            }
            body.addView(row, match, wrap)
        }
        dialog =
            AlertDialog
                .Builder(ui.context)
                .setTitle(title)
                .setView(ScrollView(ui.context).apply { addView(body) })
                .setNegativeButton(android.R.string.cancel, null)
                .openOver(owner)
    }

    /** Active: the laptop every screen and frame goes to. A status, not a button, so it has no pill and no press. */
    private fun activeStatus(): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(Space.TOUCH)
            val side = ui.dp(Space.L)
            addView(
                Glyph(ui.context, Glyph.Shape.CHECK, ui.palette.accent),
                LinearLayout.LayoutParams(side, side).apply { marginEnd = ui.dp(Space.XS) },
            )
            addView(ui.text(ui.string(R.string.device_active), Type.SMALL, ui.palette.accent, face = Type.bold))
            setPaddingRelative(ui.dp(Space.XS), 0, ui.dp(Space.S), 0)
        }

    /** The small label naming how a row is reached. */
    private fun transportChip(transport: Transport): View =
        ui.secondary(transportName(transport), Type.SMALL, ui.palette.ink).apply {
            background = ui.rounded(ui.palette.faint, Space.TILE_RADIUS)
            val across = ui.dp(Space.S)
            setPadding(across, ui.dp(Space.XS), across, ui.dp(Space.XS))
        }

    private fun transportName(transport: Transport): String = ui.string(transport.label)

    private fun rttText(): String = if (rtt.isNaN()) "" else ui.string(R.string.device_rtt, rtt)

    /** A short turn of the arrow, so a list that did not change still shows it was read again. */
    private fun spinAndRefresh() {
        refresh
            .animate()
            .rotationBy(FULL_TURN)
            .setDuration(Motion.ms(Motion.PRESS))
            .withEndAction { refresh.rotation = 0f }
            .start()
        onRefresh()
    }

    private companion object {
        const val MARK_DP = 34f
        const val SKELETON_ROWS = 2

        /** The height and tile of a laptop row, as [Ui.laptop] draws it. */
        const val ROW_DP = 64f
        const val TILE_DP = 36f

        /** The dot is drawn 6 dp across; the rest of its box is room for the ring it sends out while connecting. */
        const val PULSE_DP = 14f
        const val FULL_TURN = 360f
    }
}

/** The name of how a laptop is reached, as a string resource. */
internal val Transport.label: Int
    get() =
        when (this) {
            Transport.BLUETOOTH -> R.string.transport_bluetooth
            Transport.WIFI -> R.string.transport_wifi
            Transport.USB -> R.string.transport_usb
        }

/**
 * Two buttons at the end of a row, or stacked one above the other when together they are wider than the row,
 * as a long translation of "Skip this version" is on a narrow phone. The orientation is settled in [onMeasure].
 */
private class ButtonPair(
    context: Context,
    private val first: View,
    private val second: View,
) : LinearLayout(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its buttons. */
    constructor(context: Context) : this(context, View(context), View(context))

    private var stacked = false

    init {
        gravity = Gravity.END
        addView(first)
        addView(second)
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        first.measure(free, free)
        second.measure(free, free)
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val stack = Squeeze.stacks(first.measuredWidth + second.measuredWidth, room)
        if (stack != stacked) {
            stacked = stack
            orientation = if (stack) VERTICAL else HORIZONTAL
            val across = if (stack) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
            first.layoutParams = LayoutParams(across, ViewGroup.LayoutParams.WRAP_CONTENT)
            second.layoutParams = LayoutParams(across, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
