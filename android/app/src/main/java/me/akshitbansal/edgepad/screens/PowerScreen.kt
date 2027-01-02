package me.akshitbansal.edgepad.screens

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.PowerState
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.PowerStateToken

/**
 * What the laptop does about its power when asked from here: lock, sleep and hibernate on a tap, and restart and
 * shut down by starting the laptop's own 60 s countdown, after one question so a stray tap starts nothing. The
 * countdown is the undo: while one runs the page says so and offers Cancel. Each row is drawn only for what the laptop
 * named. The seconds tick on a loop this view owns, started when it is attached and stopped when it is not, so
 * nothing runs while another page is showing. A tick changes only the seconds text: rebuilding the rows would cancel
 * a tap on Cancel
 * that spans it, and move TalkBack's focus. [onRedraw] is handed the function that redraws the page, for the activity
 * to call when the laptop's state or features change, since rebuilding would throw the scroll position back to the top.
 */
object PowerScreen {
    private const val TICK_MS = 1000L

    fun build(
        ui: Ui,
        features: () -> Set<Feature>,
        power: () -> PowerState?,
        laptopName: () -> String,
        send: (ActionId) -> Unit,
        onBack: () -> Unit,
        onRedraw: (redraw: () -> Unit) -> Unit,
    ): View {
        val body = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        var countdown: TextView? = null
        val redraw = {
            body.removeAllViews()
            countdown = Column(ui, body).fill(ui, features(), power(), laptopName(), send)
        }
        redraw()
        val page =
            ui.page(
                ui.bar("", onBack, backLabel = ui.string(R.string.back_to_surface)),
                title = ui.string(R.string.controls_power),
            ) {
                add(body)
            }
        val ticker =
            object : Runnable {
                override fun run() {
                    val up = power()
                    val line = countdown
                    if (up != null && line != null) line.text = countdownText(ui, up, laptopName())
                    page.postDelayed(this, TICK_MS)
                }
            }
        page.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.postDelayed(ticker, TICK_MS)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    v.removeCallbacks(ticker)
                }
            },
        )
        onRedraw(redraw)
        return page
    }

    private fun Column.fill(
        ui: Ui,
        features: Set<Feature>,
        power: PowerState?,
        laptopName: String,
        send: (ActionId) -> Unit,
    ): TextView? {
        val countdown = power?.let { ui.secondary(countdownText(ui, it, laptopName), Type.BODY, ui.palette.ink) }
        if (countdown != null) {
            add(countdown)
            add(ui.button(ui.string(R.string.power_cancel), Ui.Style.OUTLINED) { send(ActionId.POWER_CANCEL) }, Space.M)
        }
        card(if (power != null) Space.XL else 0f) {
            action(ui, R.string.power_lock, Tiles.POWER_LOCK) { send(ActionId.LOCK) }
            if (Feature.SLEEP in features) {
                hairline()
                action(ui, R.string.power_sleep, Tiles.POWER_SLEEP) { send(ActionId.SLEEP) }
            }
            if (Feature.HIBERNATE in features) {
                hairline()
                action(ui, R.string.power_hibernate, Tiles.POWER_SLEEP) { send(ActionId.HIBERNATE) }
            }
        }
        val restart = Feature.RESTART in features
        val shutDown = Feature.SHUT_DOWN in features
        if (restart || shutDown) {
            // A gap, so a tap that means "sleep" cannot land on a row that ends the session.
            card(Space.XL) {
                if (restart) {
                    asked(ui, R.string.power_restart, Tiles.POWER_RESTART, laptopName) { send(ActionId.RESTART) }
                }
                if (restart && shutDown) hairline()
                if (shutDown) {
                    asked(ui, R.string.power_shut_down, Tiles.POWER_SHUT_DOWN, laptopName) { send(ActionId.SHUT_DOWN) }
                }
            }
        }
        return countdown
    }

    private fun countdownText(
        ui: Ui,
        power: PowerState,
        laptopName: String,
    ): String {
        val line =
            if (power.kind == PowerStateToken.RESTART) R.string.power_restarting else R.string.power_shutting_down
        return ui.string(line, laptopName, power.secondsLeft(PowerState.now()))
    }

    /** A row that asks once, in the danger colour, before it runs [onTap]. */
    private fun Column.asked(
        ui: Ui,
        label: Int,
        tile: Tile,
        laptopName: String,
        onTap: () -> Unit,
    ) {
        val words = ui.tiledLabel(ui.string(label), tile)
        (words.getChildAt(1) as TextView).setTextColor(ui.palette.danger)
        val row = ui.row(words)
        ui.tappable(row) {
            val name = ui.string(label)
            ui.confirm(row, name, ui.string(R.string.power_confirm, laptopName), name, onConfirm = onTap)
        }
        add(row)
    }

    private fun Column.action(
        ui: Ui,
        label: Int,
        tile: Tile,
        onTap: () -> Unit,
    ) {
        val row = ui.row(ui.tiledLabel(ui.string(label), tile))
        ui.tappable(row, onTap)
        add(row)
    }
}
