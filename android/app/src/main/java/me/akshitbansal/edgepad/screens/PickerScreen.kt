package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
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
 * however many ways a laptop was seen. Every row has the same columns: the laptop, its name and state, how it is
 * reached (with the active one's live round trip), one button and three dots for the rest. Tapping a row connects to
 * it, opens the controls when it is connected, or raises the prompt it is waiting on. Under the list are the other
 * ways to add or find one. Refresh and Settings sit in the nav bar.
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
    private val onOpenControls: () -> Unit,
    private val onBluetoothSettings: () -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    private val onRefresh: () -> Unit,
    private val onShowAll: (Boolean) -> Unit,
    private val onAddAddress: () -> Unit,
    private val onScanQr: () -> Unit,
    private val onUsbHelp: () -> Unit,
    private val hidOffered: () -> Boolean,
    private val onHid: () -> Unit,
    private val onDisconnectAll: () -> Unit,
    onUpdate: () -> Unit,
    onSkip: () -> Unit = {},
    onLater: () -> Unit = {},
) {
    /** What a row's tile draws: a computer, an audio device, or another paired Bluetooth device. */
    enum class Kind {
        LAPTOP,
        AUDIO,
        OTHER,
    }

    /** One row. [active] says it is the laptop the screens and every frame go to. */
    class Device(
        val row: LaptopRow,
        val active: Boolean,
        val kind: Kind = Kind.LAPTOP,
    )

    private var devices: List<Device> = emptyList()
    private var hidden = 0
    private var showingAll = false
    private var messageAction: (() -> Unit)? = null
    private var messageDismiss: (() -> Unit)? = null
    private var rtt = Double.NaN
    private var rttTag: TextView? = null
    private var rttVia = Transport.WIFI
    private var scanning = false

    /** What the rows on screen were built from, and the status each showed, so a change can be told from a repeat. */
    private var built: List<String> = emptyList()
    private var statuses: Map<String, String> = emptyMap()

    private val refresh = ui.icon(Glyph.Shape.REFRESH, ui.string(R.string.refresh)) { spinAndRefresh() }
    private lateinit var updateCard: LinearLayout
    private lateinit var updateVersion: TextView
    private lateinit var cableNote: View
    private lateinit var skeleton: View
    private lateinit var list: LinearLayout
    private lateinit var sweepLine: TextView
    private lateinit var message: TextView
    private lateinit var messageButton: TextView
    private lateinit var dismissButton: TextView
    private lateinit var filter: View
    private lateinit var filterLine: View
    private lateinit var filterName: TextView
    private lateinit var disconnectAll: TextView

    private val bar =
        ui.bar(
            "",
            onBack,
            refresh,
            ui.icon(Glyph.Shape.GEAR, ui.string(R.string.settings_title), onSettings),
            backLabel = ui.string(R.string.settings_title),
        )

    val view: View =
        ui.page(bar, title = ui.string(R.string.pairing_title), mark = MarkView(ui.context)) {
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
            cableNote = add(cableLine(), Space.S).apply { visibility = View.GONE }
            skeleton =
                card(Space.S) {
                    add(ui.skeletonRows(SKELETON_ROWS, ROW_DP, TILE_DP))
                }.apply { visibility = View.GONE }
            // Clipped to its round corners, so the active row's accent edge stays inside them.
            list =
                add(
                    LinearLayout(ui.context).apply {
                        orientation = LinearLayout.VERTICAL
                        background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
                        clipToOutline = true
                    },
                    Space.S,
                )
            sweepLine = footnote("")
            message =
                body("", Space.L).apply {
                    visibility = View.GONE
                    // A failure or a prompt arrives here with nobody touching the screen, so it is announced.
                    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                }
            messageButton =
                add(ui.button("", Ui.Style.QUIET) { messageAction?.invoke() }).apply { visibility = View.GONE }
            dismissButton =
                add(ui.button(ui.string(R.string.not_now), Ui.Style.QUIET) { messageDismiss?.invoke() })
                    .apply { visibility = View.GONE }
            section(ui.string(R.string.device_add_or_find))
            card {
                val showAll = ui.link("", null, { onShowAll(!showingAll) })
                filterName = showAll.getChildAt(0) as TextView
                filter = add(showAll)
                filterLine = add(ui.hairline(), height = ui.dp(Space.HAIR))
                add(ui.link(ui.string(R.string.more_ways), null, { showMoreWays() }))
            }
            val all = ui.button(ui.string(R.string.device_disconnect_all), Ui.Style.QUIET, onDisconnectAll)
            all.setTextColor(ui.palette.danger)
            all.background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
            disconnectAll = add(all, Space.L)
        }

    init {
        render()
    }

    /**
     * [devices] is what the list shows. [hidden] counts the paired devices the computer filter kept out of it, and
     * [showingAll] says the filter is off; between them they decide what the filter row offers.
     */
    fun showDevices(
        devices: List<Device>,
        hidden: Int,
        showingAll: Boolean,
    ) {
        this.devices = devices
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

    /** The note over the list that a cable is in and tethering is not on. */
    fun setCable(shown: Boolean) {
        cableNote.visibility = if (shown) View.VISIBLE else View.GONE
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
        rttTag?.text = SettingsScreen.detail(ui, rttVia, ms)
    }

    /** The back link shows only while the list was opened from Settings; as the home screen it has nowhere to go. */
    fun showBack(shown: Boolean) {
        (bar as? NavBar)?.ends?.firstOrNull()?.visibility = if (shown) View.VISIBLE else View.GONE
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
        filterLine.visibility = filter.visibility
        filterName.text =
            if (showingAll) {
                ui.string(R.string.show_laptops_only)
            } else {
                ui.string(R.string.show_all_paired)
            }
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
            device.kind,
            laptops,
            row.saved != null,
        ).joinToString("|")
    }

    /** The row now showing for [device], which a callback made for an earlier render may be standing for. */
    private fun fresh(device: Device): Device =
        devices.firstOrNull { now -> now.row.keys.any { it in device.row.keys } } ?: device

    /** The one line over the list: what is wrong with the cable, and the way to put it right. */
    private fun cableLine(): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = ui.rounded(ui.palette.accentSoft, Space.CARD_RADIUS)
            // The action ends where the rows' buttons do: short of the dots sideways, at the row's edge upright.
            val end = if (ui.landscape) Space.S + Space.TOUCH + Space.L else Space.L
            setPaddingRelative(ui.dp(Space.L), 0, ui.dp(end), 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            addView(
                ui.text(ui.string(R.string.usb_cable_tether_off), Type.VALUE, ui.palette.ink),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            val action = ui.button(ui.string(R.string.usb_tether_on), Ui.Style.QUIET, onUsbHelp)
            action.setPadding(ui.dp(Space.S), 0, 0, 0)
            action.gravity = Gravity.CENTER_VERTICAL or Gravity.END
            action.maxWidth = ui.dp(ACTION_MAX_DP)
            addView(action)
        }

    /**
     * One laptop, in the columns every row has. Sideways they are all on one line; upright the connection and the
     * button go under the name.
     */
    private fun row(
        device: Device,
        before: Map<String, String>,
    ): View {
        val row = device.row
        val status = row.status
        val connected = status == RowStatus.CONNECTED
        val active = connected && device.active
        val notPaired = row.laptops.any { it.lastCause == LaptopLink.Cause.NOT_PAIRED }
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val match = ViewGroup.LayoutParams.MATCH_PARENT

        val tile =
            FrameLayout(ui.context).apply {
                background = ui.rounded(if (connected) ui.palette.accent else ui.palette.faint, Space.TILE_RADIUS)
                val ink = if (connected) ui.palette.onAccent else ui.palette.dim
                when (device.kind) {
                    Kind.LAPTOP -> {
                        addView(Glyph(ui.context, Glyph.Shape.LAPTOP, ink))
                    }

                    Kind.AUDIO -> {
                        val icon = ui.dp(GLYPH_DP)
                        val view =
                            ImageView(ui.context).apply {
                                setImageResource(R.drawable.ic_battery_headphones)
                                setColorFilter(ink)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }
                        addView(view, FrameLayout.LayoutParams(icon, icon, Gravity.CENTER))
                    }

                    Kind.OTHER -> {
                        addView(Glyph(ui.context, Glyph.Shape.BLUETOOTH, ink))
                    }
                }
            }
        val name =
            ui.text(row.name, Type.BODY, ui.palette.ink, face = Type.bold).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                onLayoutSide()
            }
        val who =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(name)
                addView(state(row, device.active, before))
            }
        val link =
            ui.secondary(connectionText(row, active), Type.SMALL, ui.palette.ink).apply { onLayoutSide() }
        if (active) {
            rttTag = link
            rttVia = row.via ?: rttVia
        }

        val button = DeviceRows.button(status, device.active, notPaired, row.via != null)
        val slot = FrameLayout(ui.context)
        button?.let { slot.addView(rowButton(it, device), match, wrap) }
        val entries =
            DeviceRows.menu(
                button,
                row.reach,
                row.via,
                busy = row.laptops.any { !it.idle },
                known = row.laptops.isNotEmpty() || row.saved != null,
            )
        val dots = ImageView(ui.context)
        dots.setImageResource(R.drawable.ic_more)
        dots.setColorFilter(ui.palette.ink)
        dots.scaleType = ImageView.ScaleType.CENTER
        dots.contentDescription = ui.string(R.string.device_more_named, row.name)
        ui.tappable(dots, Space.TOUCH / 2) { showActions(dots, device, entries) }
        // Kept in its column when there is nothing behind it.
        if (entries.isEmpty()) dots.visibility = View.INVISIBLE

        val gap = ui.dp(Space.L)
        val tileSide = ui.dp(TILE_DP)
        val touch = ui.dp(Space.TOUCH)
        val top = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(tile, LinearLayout.LayoutParams(tileSide, tileSide).apply { marginEnd = gap })
        val content =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(ROW_DP)
                setPaddingRelative(gap, ui.dp(Space.S), ui.dp(Space.S), ui.dp(Space.S))
                addView(top, match, wrap)
            }
        if (ui.landscape) {
            top.addView(who, LinearLayout.LayoutParams(0, wrap, 1f))
            top.addView(link, LinearLayout.LayoutParams(ui.dp(LINK_DP), wrap).apply { marginStart = gap })
            top.addView(slot, LinearLayout.LayoutParams(ui.dp(BUTTON_DP), wrap).apply { marginStart = gap })
            top.addView(dots, LinearLayout.LayoutParams(touch, touch).apply { marginStart = gap })
        } else {
            who.addView(link)
            top.addView(who, LinearLayout.LayoutParams(0, wrap, 1f))
            top.addView(dots, LinearLayout.LayoutParams(touch, touch))
            content.addView(
                slot,
                LinearLayout.LayoutParams(match, wrap).apply {
                    marginStart = tileSide + gap
                    marginEnd = ui.dp(Space.S)
                },
            )
        }
        // Part of the row's own background: a match-height child would take all the room a tall screen offers.
        if (active) content.background = accentEdge()
        ui.tappable(content) { onTap(fresh(device)) }
        return content
    }

    /** A bar down the start side of the active laptop's row, inside the card's round corner. */
    private fun accentEdge(): Drawable =
        LayerDrawable(arrayOf(ColorDrawable(ui.palette.accent))).apply {
            setLayerWidth(0, ui.dp(Space.XS))
            setLayerGravity(0, Gravity.START or Gravity.FILL_VERTICAL)
        }

    /** The line under a name: a dot while a link is up or being made, and the state in words. */
    private fun state(
        row: LaptopRow,
        isActive: Boolean,
        before: Map<String, String>,
    ): View {
        val status = row.status
        val connected = status == RowStatus.CONNECTED
        val live = status !in setOf(RowStatus.NONE, RowStatus.REMEMBERED, RowStatus.FAILED)
        val words = if (connected && isActive) ui.string(R.string.device_active_connected) else statusText(row)
        return LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            if (live) {
                val dot = Pulse(ui.context, ui.palette.accent).apply { pulsing = !connected }
                addView(dot, LinearLayout.LayoutParams(ui.dp(PULSE_DP), ui.dp(PULSE_DP)))
            }
            val face = if (connected && isActive) Type.bold else Type.face
            val colour = if (live) ui.palette.accent else ui.palette.dim
            addView(
                ui.text(words, Type.SMALL, colour, face = face).apply {
                    // A row that changed since the last drawing is announced; a first drawing is not news.
                    val previous = before[row.name]
                    if (previous != null && previous != statusText(row)) {
                        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                    }
                },
            )
        }
    }

    /** The connection column: the transport in use and the active one's round trip, else every way to reach it. */
    private fun connectionText(
        row: LaptopRow,
        active: Boolean,
    ): String {
        val via = row.via ?: return row.detail
        return when {
            active -> SettingsScreen.detail(ui, via, rtt)
            row.status == RowStatus.CONNECTED -> transportName(via)
            else -> reachText(row)
        }
    }

    /** The row's one button, saying whose it is to a screen reader. */
    private fun rowButton(
        button: RowButton,
        device: Device,
    ): View {
        val row = device.row
        val label =
            ui.string(
                when (button) {
                    RowButton.OPEN_CONTROLS -> R.string.open_controls
                    RowButton.MAKE_ACTIVE -> R.string.device_make_active
                    RowButton.CONNECT -> R.string.device_connect
                    RowButton.PAIR_AGAIN -> R.string.pair_again
                    RowButton.ANSWER -> R.string.device_answer
                    RowButton.CANCEL -> android.R.string.cancel
                },
            )
        val spoken =
            when (button) {
                RowButton.CONNECT -> ui.string(R.string.device_connect_named, row.name)
                RowButton.MAKE_ACTIVE -> ui.string(R.string.device_make_active_named, row.name)
                RowButton.PAIR_AGAIN -> ui.string(R.string.pair_again_named, row.name)
                else -> ui.string(R.string.settings_status_join, label, row.name)
            }
        return ui.chip(label, false, button == RowButton.OPEN_CONTROLS) { press(button, device) }.apply {
            contentDescription = spoken
        }
    }

    private fun press(
        button: RowButton,
        device: Device,
    ) {
        val now = fresh(device)
        when (button) {
            RowButton.OPEN_CONTROLS -> onOpenControls()
            RowButton.MAKE_ACTIVE -> onMakeActive(now)
            RowButton.CONNECT -> now.row.via?.let { onVia(now, it) }
            RowButton.PAIR_AGAIN -> onPairAgain(now)
            RowButton.ANSWER -> onTap(now)
            RowButton.CANCEL -> onDisconnect(now)
        }
    }

    private fun showActions(
        anchor: View,
        device: Device,
        entries: List<RowEntry>,
    ) {
        val name = device.row.name
        val lines =
            entries.map { entry ->
                val over = entry.transport
                val label =
                    when (entry.action) {
                        RowAction.CONNECT -> ui.string(R.string.device_connect)
                        RowAction.USE -> ui.string(R.string.device_use, over?.let(::transportName).orEmpty())
                        RowAction.DISCONNECT -> ui.string(R.string.device_disconnect)
                        RowAction.FORGET -> ui.string(R.string.forget)
                    }
                MenuLine(label, danger = entry.action == RowAction.FORGET) {
                    when (entry.action) {
                        RowAction.CONNECT, RowAction.USE -> {
                            over?.let { onVia(fresh(device), it) }
                        }

                        RowAction.DISCONNECT -> {
                            onDisconnect(fresh(device))
                        }

                        // Over the list and not the dots: a rescan rebuilds the rows, and the question would go.
                        RowAction.FORGET -> {
                            ui.confirm(
                                list,
                                ui.string(R.string.forget_laptop_title, name),
                                ui.string(R.string.forget_laptop_body),
                                ui.string(R.string.forget),
                            ) { onForget(fresh(device)) }
                        }
                    }
                }
            }
        ui.showMenu(anchor, lines)
    }

    private fun statusText(row: LaptopRow): String =
        when (row.status) {
            RowStatus.NONE -> ui.string(R.string.tile_subtitle_off)
            RowStatus.REMEMBERED -> ui.string(R.string.device_remembered)
            RowStatus.CONNECTING -> ui.string(R.string.device_connecting)
            RowStatus.AWAITING -> ui.string(R.string.status_accept_on_laptop)
            RowStatus.ASKING -> ui.string(R.string.device_asking)
            RowStatus.RECONNECTING -> ui.string(R.string.device_reconnecting)
            RowStatus.CONNECTED -> ui.string(R.string.device_connected)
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
     * Add by address, USB tethering and Bluetooth settings, which most people never need, behind one button; and the
     * phone as a Bluetooth keyboard and mouse, offered only once this phone has shown it can be one.
     */
    private fun showMoreWays() {
        val choices =
            mutableListOf(
                Choice(ui.string(R.string.scan_qr), icon = Glyph.Shape.SCAN_QR) { onScanQr() },
                Choice(ui.string(R.string.add_by_address), icon = Glyph.Shape.LAPTOP) { onAddAddress() },
                Choice(ui.string(R.string.usb_tethering), icon = Glyph.Shape.PHONE) { onUsbHelp() },
                Choice(
                    ui.string(R.string.open_bluetooth_settings),
                    icon = Glyph.Shape.BLUETOOTH,
                ) { onBluetoothSettings() },
            )
        if (hidOffered()) choices += Choice(ui.string(R.string.hid_entry), icon = Glyph.Shape.KEYBOARD) { onHid() }
        showChoices(ui.string(R.string.more_ways), view, choices)
    }

    /** One line of a [showChoices] dialog: its name and an icon. */
    private class Choice(
        val label: String,
        val icon: Glyph.Shape,
        val pick: () -> Unit,
    )

    /** The choices as rows in a dialog with a Cancel. */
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
            if (i > 0) body.addView(ui.hairline(), match, ui.dp(Space.HAIR))
            val row =
                LinearLayout(ui.context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = ui.dp(Space.ROW)
                    val side = ui.dp(Space.XL)
                    addView(
                        Glyph(ui.context, choice.icon, ui.palette.accent),
                        LinearLayout.LayoutParams(side, side).apply { marginEnd = ui.dp(Space.M) },
                    )
                    val lines = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
                    lines.addView(ui.text(choice.label, Type.BODY, ui.palette.ink))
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

    private fun transportName(transport: Transport): String = ui.string(transport.label)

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
        const val SKELETON_ROWS = 2

        /** The height and tile of a laptop row, as [Ui.laptop] draws it. */
        const val ROW_DP = 64f
        const val TILE_DP = 36f
        const val GLYPH_DP = 24f

        /** The sideways row's connection and button columns. */
        const val LINK_DP = 160f
        const val ACTION_MAX_DP = 200f
        const val BUTTON_DP = 144f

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
