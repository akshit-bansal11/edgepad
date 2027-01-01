package me.akshitbansal.edgepad.video

import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSoundRulesTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun nothingPlaysUntilTheTargetIsHeld() {
        val buffer = JitterBuffer(target = 4, most = 8, capacity = 16)
        val out = ByteArray(2)
        buffer.offer(bytes(1, 2))
        assertEquals(0, buffer.take(out))
        buffer.offer(bytes(3, 4))
        assertEquals(2, buffer.take(out))
        assertArrayEquals(bytes(1, 2), out)
        // Once going it gives what it has.
        assertEquals(2, buffer.take(out))
        assertArrayEquals(bytes(3, 4), out)
    }

    @Test
    fun tooMuchDropsTheOldestDownToTheTarget() {
        val buffer = JitterBuffer(target = 4, most = 8, capacity = 16)
        buffer.offer(bytes(1, 2, 3, 4, 5, 6, 7, 8))
        assertEquals(8, buffer.size)
        buffer.offer(bytes(9, 10))
        assertEquals(4, buffer.size)
        val out = ByteArray(4)
        buffer.take(out)
        assertArrayEquals(bytes(7, 8, 9, 10), out)
    }

    @Test
    fun runningDryFillsAgain() {
        val buffer = JitterBuffer(target = 4, most = 8, capacity = 16)
        buffer.offer(bytes(1, 2, 3, 4))
        buffer.take(ByteArray(4))
        buffer.dry()
        buffer.offer(bytes(5, 6))
        assertEquals(0, buffer.take(ByteArray(4)))
    }

    @Test
    fun theRingWraps() {
        val buffer = JitterBuffer(target = 2, most = 6, capacity = 6)
        val out = ByteArray(4)
        buffer.offer(bytes(1, 2, 3, 4))
        buffer.take(out)
        buffer.offer(bytes(5, 6, 7, 8))
        assertEquals(4, buffer.take(out))
        assertArrayEquals(bytes(5, 6, 7, 8), out)
    }

    @Test
    fun theQueueDropsTheOldestAndReusesItsBuffers() {
        var made = 0
        val queue = SoundQueue(most = 2) { ByteArray(1).also { made++ } }
        for (value in 1..5) {
            val record = queue.claim()
            record[0] = value.toByte()
            queue.commit(record)
        }
        val first = queue.poll()!!
        assertEquals(4, first[0].toInt())
        queue.recycle(first)
        assertEquals(5, queue.poll()!![0].toInt())
        assertNull(queue.poll())
        assertEquals(4, made)
    }

    /** A switch over a share that is [whole] and [permitted], noting what it does. */
    private class Share(
        var whole: Boolean?,
        var permitted: Boolean = true,
        var captures: Boolean = true,
    ) {
        val did = mutableListOf<String>()
        val sound =
            SoundSwitch(
                allowed = { soundMayBeSent(whole, permitted) },
                say = { did += "say $it" },
                start = {
                    did += "start"
                    captures
                },
                stop = { did += "stop" },
            )

        fun asked() =
            apply {
                sound.announce()
                sound.want(true)
            }
    }

    @Test
    fun theWholeScreenSendsItsSound() {
        assertEquals(listOf("say true", "start"), Share(whole = true).asked().did)
    }

    @Test
    fun oneAppSendsNoSound() {
        assertEquals(listOf("say false"), Share(whole = false).asked().did)
    }

    @Test
    fun anUnknownScopeSendsNoSound() {
        assertEquals(listOf("say false"), Share(whole = null).asked().did)
    }

    @Test
    fun aRefusedPermissionSendsNoSound() {
        assertEquals(listOf("say false"), Share(whole = true, permitted = false).asked().did)
    }

    @Test
    fun aPermissionTakenAwayEndsTheCapture() {
        val share = Share(whole = true).asked()
        share.permitted = false
        share.sound.announce()
        assertEquals(listOf("say true", "start", "stop", "say false"), share.did)
        assertFalse(share.sound.running)
    }

    @Test
    fun theScopeIsAskedAgainAsCaptureStarts() {
        val share = Share(whole = true)
        share.sound.announce()
        share.whole = false
        share.sound.want(true)
        assertEquals(listOf("say true"), share.did)
    }

    @Test
    fun outOfSightStopsTheCaptureAndBackStartsIt() {
        val share = Share(whole = true).asked()
        share.sound.hide(true)
        share.sound.hide(false)
        share.sound.end()
        assertEquals(listOf("say true", "start", "stop", "start", "stop"), share.did)
    }

    @Test
    fun aCaptureThatWillNotStartIsWithdrawn() {
        val share = Share(whole = true, captures = false).asked()
        assertEquals(listOf("say true", "start", "say false"), share.did)
    }

    @Test
    fun onlyALastingLossSwitchesSoundOff() {
        assertEquals(FocusSays.OFF, focusSays(-1))
        assertEquals(FocusSays.SILENT, focusSays(-2))
        assertEquals(FocusSays.NOTHING, focusSays(-3))
        assertEquals(FocusSays.PLAY, focusSays(1))
    }

    @Test
    fun theButtonNeedsAnnouncedSoundAndTheScreen() {
        assertTrue(soundButtonShown(announced = true, camera = false))
        assertFalse(soundButtonShown(announced = false, camera = false))
        assertFalse(soundButtonShown(announced = true, camera = true))
    }

    @Test
    fun aPhoneThatCannotCaptureSaysWhereItsSoundCanBeHad() {
        assertEquals(1.toByte(), soundWord(may = true, elsewhere = true))
        assertEquals(2.toByte(), soundWord(may = false, elsewhere = true))
        assertEquals(0.toByte(), soundWord(may = false, elsewhere = false))
    }

    @Test
    fun aLaptopFromBefore6IsNotToldOfBluetoothSound() {
        assertTrue(takesPhoneSound(DeviceOs.WINDOWS, setOf(Feature.TEXT_BOX)))
        assertFalse(takesPhoneSound(DeviceOs.WINDOWS, emptySet()))
        assertFalse(takesPhoneSound(DeviceOs.LINUX, setOf(Feature.TEXT_BOX)))
        assertFalse(takesPhoneSound(null, setOf(Feature.TEXT_BOX)))
    }
}
