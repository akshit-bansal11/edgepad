package me.akshitbansal.edgepad.link

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import me.akshitbansal.edgepad.wifiAwakeMode

private const val TAG = "WifiAwake"

/**
 * Keeps Wi-Fi from dozing between small messages, which made the trackpad answer late. Android honours the low-latency
 * lock only while the screen is on and the app is in front. A phone that refuses it goes on without.
 */
class WifiAwake(
    context: Context,
) : (Boolean) -> Unit {
    private val lock =
        context.applicationContext
            .getSystemService(WifiManager::class.java)
            ?.createWifiLock(wifiAwakeMode, "edgepad:link")
            ?.apply { setReferenceCounted(false) }
    private var refused = false

    override fun invoke(hold: Boolean) {
        val wifi = lock ?: return
        if (!hold) {
            if (wifi.isHeld) wifi.release()
            return
        }
        if (refused) return
        try {
            wifi.acquire()
        } catch (e: SecurityException) {
            refuse(e)
        } catch (e: UnsupportedOperationException) {
            refuse(e)
        }
    }

    private fun refuse(e: RuntimeException) {
        refused = true
        Log.w(TAG, "Wi-Fi cannot be kept awake: ${e.javaClass.simpleName}")
    }
}
