package me.akshitbansal.edgepad.link

/** What the speed line under the System page's network speeds shows for the laptop's last [SpeedResult]. */
enum class StripKind { IDLE, RUNNING, FAILED, STOPPED, DONE }

/** Pure choices behind the speed line, kept off the View so they can be tested. */
object SpeedStrip {
    /** Which face the line shows; a capped test counts as done. */
    fun kind(speed: SpeedResult?): StripKind =
        when (speed?.state) {
            null -> StripKind.IDLE
            SpeedState.RUNNING -> StripKind.RUNNING
            SpeedState.FAILED -> StripKind.FAILED
            SpeedState.CANCELLED -> StripKind.STOPPED
            SpeedState.DONE, SpeedState.CAPPED -> StripKind.DONE
        }

    /** The button reads Stop while a test runs, and Test speed otherwise. */
    fun running(speed: SpeedResult?): Boolean = kind(speed) == StripKind.RUNNING
}
