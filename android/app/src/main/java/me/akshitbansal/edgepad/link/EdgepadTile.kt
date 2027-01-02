package me.akshitbansal.edgepad.link

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.res.Resources
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import me.akshitbansal.edgepad.LanguageResources
import me.akshitbansal.edgepad.MainActivity
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.SendCopiedActivity
import me.akshitbansal.edgepad.protocol.ActionId

/** What the tile shows for [status]: lit with the laptop's name, or dark when nothing is connected. */
internal data class TileModel(
    val active: Boolean,
    val name: String?,
) {
    companion object {
        fun of(status: TileStatus?): TileModel =
            if (status == null) {
                TileModel(false, null)
            } else {
                TileModel(true, status.laptopName.takeIf { it.isNotEmpty() })
            }
    }
}

/**
 * The Quick Settings tile: tap plays or pauses on the selected laptop, or opens the app when none is connected.
 * Bound by the system only while the shade shows it; it reads the state when it appears and again on a tap, and
 * runs nothing in between. It works without the notification permission.
 */
class EdgepadTile : TileService() {
    private val language = LanguageResources(this)

    override fun getResources(): Resources = language.of(super.getResources())

    override fun onStartListening() {
        val tile = qsTile ?: return
        val model = TileModel.of(LinkHooks.tileStatus?.invoke())
        tile.state = if (model.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // Android 9 has no second line under a tile, so there the laptop's name takes the tile's own.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = model.name ?: getString(R.string.tile_subtitle_off)
        } else {
            tile.label = model.name ?: getString(R.string.tile_label)
        }
        tile.updateTile()
    }

    override fun onClick() {
        if (LinkHooks.sendToSelected?.invoke(ActionId.PLAY_PAUSE.frame()) == true) return
        collapseInto(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * The second Quick Settings tile: the notification's Send copied, through the same see-through screen. A locked phone
 * asks to unlock first. Bound only while the shade shows it, like [EdgepadTile].
 */
class SendCopiedTile : TileService() {
    private val language = LanguageResources(this)

    override fun getResources(): Resources = language.of(super.getResources())

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = if (LinkHooks.tileStatus?.invoke() != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
        val send = Intent(this, SendCopiedActivity::class.java).addFlags(flags)
        if (isLocked) unlockAndRun { collapseInto(send) } else collapseInto(send)
    }
}

/** Closes the shade and opens [open]. */
private fun TileService.collapseInto(open: Intent) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startActivityAndCollapse(
            PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE),
        )
    } else {
        // NOTE: the PendingIntent overload exists only from API 34; minSdk is 28, so lint flags this genuine split
        @SuppressLint("StartActivityAndCollapseDeprecated")
        @Suppress("DEPRECATION")
        startActivityAndCollapse(open)
    }
}
