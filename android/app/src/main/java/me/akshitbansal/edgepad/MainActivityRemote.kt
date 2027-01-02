package me.akshitbansal.edgepad

import android.app.AlertDialog
import android.net.ConnectivityManager
import android.util.Log
import android.view.View
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.ManagedLink
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.net.KeystoreDeviceKeys
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.link.net.RemoteAccount
import me.akshitbansal.edgepad.link.net.RemoteCrypto
import me.akshitbansal.edgepad.link.net.RemoteJoinAction
import me.akshitbansal.edgepad.link.net.RemoteUiRules
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.screens.DisplayScreen
import me.akshitbansal.edgepad.screens.openOver
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import java.io.IOException
import java.security.GeneralSecurityException
import kotlin.concurrent.thread

// Remote access UI: join consent, header banner, metered-network screen warning, and one-tap disconnect.

internal fun MainActivity.refreshAwayBanner() {
    val shown =
        RemoteUiRules.remoteHeaderLabel(
            enabled = resources.getBoolean(R.bool.remote_enabled),
            isRemote = selected?.connected == true && selected?.isRemote == true,
        )
    awayBanner.show(shown)
}

internal fun MainActivity.disconnectAway() {
    val laptop = selected ?: return
    saved = saved.map { if (it.id == laptop.id) it.copy(autoConnect = false) else it }
    manager.disconnect(laptop.id)
    syncService()
    refreshDevices()
    refreshAwayBanner()
}

internal fun MainActivity.linkRemoteJoin(
    laptop: Laptop,
    accountId: String,
    laptopDev: String,
) {
    if (!resources.getBoolean(R.bool.remote_enabled) || laptop.state.guest) return
    val link = laptop.link ?: return
    val target = laptop.target as? Target.Network ?: return
    val store = LinkKeys.open(applicationContext)
    thread(name = "edgepad-remote-check") {
        val existing = store.remoteAccount(target.laptopId)
        handler.post {
            if (isFinishing || isDestroyed || !started || laptop.link !== link || !link.connected) return@post
            when (
                RemoteUiRules.remoteJoinAction(
                    enabled = true,
                    guest = laptop.state.guest,
                    existing = existing,
                    accountId = accountId,
                )
            ) {
                RemoteJoinAction.IGNORE -> {
                    Unit
                }

                RemoteJoinAction.ANSWER_EXISTING -> {
                    sendExistingRemoteJoined(target.laptopId, checkNotNull(existing), link)
                }

                RemoteJoinAction.ASK -> {
                    showRemoteJoinDialog(laptop, link, target.laptopId, accountId, laptopDev)
                }
            }
        }
    }
}

private fun MainActivity.showRemoteJoinDialog(
    laptop: Laptop,
    link: ManagedLink,
    laptopId: ByteArray,
    accountId: String,
    laptopDev: String,
) {
    remoteJoinDialog?.dismiss()
    val name = laptop.state.laptopName?.takeIf { it.isNotEmpty() } ?: laptop.name
    var answered = false
    remoteJoinDialog =
        AlertDialog
            .Builder(this)
            .setTitle(getString(R.string.remote_join_title, name))
            .setMessage(R.string.remote_join_body)
            .setPositiveButton(R.string.remote_join_allow) { _, _ ->
                answered = true
                remoteJoinDialog = null
                allowRemoteJoin(laptopId, accountId, laptopDev, link)
            }.setNegativeButton(R.string.not_now) { _, _ ->
                answered = true
                remoteJoinDialog = null
                sendRemoteJoinNo(link, accountId)
            }.setOnCancelListener {
                remoteJoinDialog = null
                if (!answered) sendRemoteJoinNo(link, accountId)
            }.openOver(findViewById<View>(android.R.id.content))
            .also { Consents.guard(it, Consent.REMOTE_JOIN) }
}

private fun MainActivity.allowRemoteJoin(
    laptopId: ByteArray,
    accountId: String,
    laptopDev: String,
    link: ManagedLink,
) {
    val store = LinkKeys.open(applicationContext)
    val deviceKeys = KeystoreDeviceKeys()
    thread(name = "edgepad-remote-join") {
        try {
            val myDev = RemoteCrypto.newId()
            val publicKey = deviceKeys.publicKey(laptopId)
            store.saveRemote(laptopId, RemoteAccount(accountId, laptopDev, myDev))
            val text = RemoteUiRules.remoteJoinedText(accountId, myDev, publicKey)
            handler.post {
                if (link.connected) link.send(TextKind.REMOTE_JOINED.frame(text))
            }
        } catch (e: IOException) {
            Log.w("Edgepad", "Could not save remote access (${e::class.java.simpleName})")
        } catch (e: GeneralSecurityException) {
            Log.w("Edgepad", "Could not create remote key (${e::class.java.simpleName})")
        }
    }
}

private fun MainActivity.sendExistingRemoteJoined(
    laptopId: ByteArray,
    existing: RemoteAccount,
    link: ManagedLink,
) {
    val deviceKeys = KeystoreDeviceKeys()
    thread(name = "edgepad-remote-reply") {
        try {
            val publicKey = deviceKeys.publicKey(laptopId)
            val text = RemoteUiRules.remoteJoinedText(existing.accountId, existing.myDev, publicKey)
            handler.post {
                if (link.connected) link.send(TextKind.REMOTE_JOINED.frame(text))
            }
        } catch (e: GeneralSecurityException) {
            Log.w("Edgepad", "Could not read remote key (${e::class.java.simpleName})")
        }
    }
}

private fun sendRemoteJoinNo(
    link: ManagedLink,
    accountId: String,
) {
    if (link.connected) link.send(TextKind.REMOTE_JOINED.frame(RemoteUiRules.remoteJoinNoText(accountId)))
}

internal fun MainActivity.isNetworkMetered(): Boolean =
    getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true

internal fun MainActivity.waitingMeteredConsent(): Boolean =
    screen == Screen.DISPLAY &&
        RemoteUiRules.shouldAskMeteredRemote(
            enabled = resources.getBoolean(R.bool.remote_enabled),
            isRemote = selected?.isRemote == true,
            metered = isNetworkMetered(),
            warned = settings.remoteMeteredWarned,
        )

internal fun MainActivity.startDisplayOrWarn(page: DisplayScreen) {
    if (!waitingMeteredConsent()) {
        page.start()
        return
    }
    meteredDialog?.dismiss()
    var continued = false
    meteredDialog =
        AlertDialog
            .Builder(this)
            .setMessage(R.string.remote_metered_body)
            .setPositiveButton(R.string.remote_metered_continue) { _, _ ->
                continued = true
                settings.remoteMeteredWarned = true
                meteredDialog = null
                if (displayPage === page && started) page.start()
            }.setNegativeButton(android.R.string.cancel) { _, _ ->
                meteredDialog = null
                if (screen == Screen.DISPLAY) navigateBack()
            }.setOnCancelListener {
                meteredDialog = null
                if (!continued && screen == Screen.DISPLAY) navigateBack()
            }.openOver(findViewById<View>(android.R.id.content))
}
