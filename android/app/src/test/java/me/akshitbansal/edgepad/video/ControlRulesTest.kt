package me.akshitbansal.edgepad.video

import android.view.Surface
import android.view.inputmethod.EditorInfo
import me.akshitbansal.edgepad.protocol.MediaWire
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.StreamCorruptedException

class ControlRulesTest {
    private val gate =
        ControlGate(
            switchOn = true,
            shareLive = true,
            ownSocket = true,
            trusted = true,
            unlocked = true,
            wholeScreen = true,
            visible = true,
            noQuestion = true,
            settingShown = false,
            alive = true,
            configured = true,
        )

    private val inputs =
        listOf(
            ControlInput.Pointer(Press.DOWN, 0, 0),
            ControlInput.Scroll(0, 0, 0, 120),
            ControlInput.Text("a"),
            ControlInput.Key(LaptopKey.ENTER, shift = false, ctrl = false),
        )

    @Test
    fun theGateNeedsEveryCondition() {
        val closed =
            listOf(
                gate.copy(switchOn = false),
                gate.copy(shareLive = false),
                gate.copy(ownSocket = false),
                gate.copy(trusted = false),
                gate.copy(unlocked = false),
                gate.copy(wholeScreen = false),
                gate.copy(visible = false),
                gate.copy(alive = false),
                gate.copy(configured = false),
            )
        for (input in inputs) {
            assertTrue(gate.allows(input))
            closed.forEach { assertFalse("$it $input", it.allows(input)) }
        }
    }

    @Test
    fun aQuestionLeavesOnlyTheKeysThatGoAway() {
        val asking = gate.copy(noQuestion = false)
        val away = listOf(LaptopKey.BACK, LaptopKey.HOME, LaptopKey.RECENTS, LaptopKey.NOTIFICATIONS)
        for (key in LaptopKey.entries) {
            assertEquals(key in away, asking.allows(ControlInput.Key(key, shift = false, ctrl = false)))
        }
        val others = inputs.filterNot { it is ControlInput.Key }
        others.forEach { assertFalse(asking.allows(it)) }
    }

    @Test
    fun aShownSettingLeavesTouchesTextAndTheKeysThatOnlyEdit() {
        val shown = gate.copy(settingShown = true)
        inputs.forEach { assertTrue("$it", shown.allows(it)) }
        val kept =
            listOf(
                LaptopKey.BACK,
                LaptopKey.HOME,
                LaptopKey.RECENTS,
                LaptopKey.NOTIFICATIONS,
                LaptopKey.ENTER,
                LaptopKey.BACKSPACE,
            )
        for (key in LaptopKey.entries) {
            assertEquals("$key", key in kept, shown.allows(ControlInput.Key(key, shift = false, ctrl = false)))
        }
        // A question on top still stops everything.
        assertFalse(shown.copy(noQuestion = false).allows(ControlInput.Pointer(Press.DOWN, 0, 0)))
        assertEquals("locked", shown.copy(unlocked = false).closedBy(ControlInput.Text("a")))
    }

    @Test
    fun aBoxIsCrossedFromInsideOnItsEdgeAndThroughIt() {
        val box = Box(100f, 100f, 200f, 200f)

        fun at(
            x: Float,
            y: Float,
        ) = box.crosses(Dot(x, y), Dot(x, y))
        assertTrue(at(150f, 150f))
        assertTrue(at(100f, 200f))
        assertFalse(at(99f, 150f))
        assertFalse(at(150f, 201f))
        assertTrue(box.crosses(Dot(0f, 150f), Dot(300f, 150f)))
        assertFalse(box.crosses(Dot(0f, 0f), Dot(300f, 0f)))
        assertFalse(box.crosses(Dot(0f, 150f), Dot(90f, 150f)))
    }

    @Test
    fun aMagnifierAboveOneOrNotToldIsMagnified() {
        assertFalse(magnified(1f))
        assertTrue(magnified(1.1f))
        assertTrue(magnified(8f))
        assertTrue(magnified(null))
    }

    @Test
    fun aReasonIsLoggedOnceASecond() {
        var now = 0L
        val quiet = Quiet { now }
        assertTrue(quiet.due("a"))
        assertFalse(quiet.due("a"))
        assertTrue(quiet.due("b"))
        now = 1000
        assertTrue(quiet.due("a"))
    }

    @Test
    fun aShareStartedBeforeTheSwitchIsNeverControllable() {
        assertFalse(asksWholeScreen(34, controlOn = false))
        assertTrue(asksWholeScreen(34, controlOn = true))
        assertTrue(asksWholeScreen(33, controlOn = false))
    }

    @Test
    fun losingThePictureInTheMiddleOfADragLiftsTheFinger() {
        val lifts = mutableListOf<Boolean>()
        var cancelled = 0
        val finger =
            Finger(cancel = { ++cancelled > 0 }) { _, _, _, _, last ->
                lifts.add(last)
                true
            }
        val act = { input: ControlInput ->
            val pointer = input as ControlInput.Pointer
            finger.pointer(pointer.press, Dot(pointer.x.toFloat(), pointer.y.toFloat()))
        }
        gate.pass(ControlInput.Pointer(Press.DOWN, 1, 1), act, finger::release)
        finger.done()
        gate.copy(visible = false).pass(ControlInput.Pointer(Press.MOVE, 9, 9), act, finger::release)
        // Cancelled, never lifted: a lift in place would click.
        assertEquals(listOf(false), lifts)
        assertEquals(1, cancelled)
    }

    @Test
    fun theSwitchShowsOnOnlyWithBothSwitches() {
        assertTrue(controlSwitchShown(wanted = true, granted = true))
        assertFalse(controlSwitchShown(wanted = true, granted = false))
        assertFalse(controlSwitchShown(wanted = false, granted = true))
    }

    @Test
    fun findsItsServiceInAndroidsList() {
        val name = "a.b.video.Service"
        assertTrue(serviceListed("x.y/.Z:a.b/a.b.video.Service", "a.b", name))
        assertTrue(serviceListed("a.b/.video.Service", "a.b", name))
        assertFalse(serviceListed("other/a.b.video.Service", "a.b", name))
        assertFalse(serviceListed(null, "a.b", name))
    }

    @Test
    fun readsTheInputRecords() {
        assertEquals(ControlInput.Pointer(Press.DOWN, 32768, 65535), read(8, 1, 0x00, 0x80, 0xff, 0xff))
        assertEquals(ControlInput.Scroll(100, 200, 0, -120), read(9, 100, 0, 200, 0, 0, 0, 0x88, 0xff))
        assertEquals(ControlInput.Text("hi"), read(10, 0x68, 0x69))
        assertEquals(ControlInput.Key(LaptopKey.BACKSPACE, shift = false, ctrl = true), read(11, 5, 2))
        assertEquals(ControlInput.Key(LaptopKey.CUT, shift = true, ctrl = false), read(11, 16, 1))
        assertArrayEquals(byteArrayOf(12, 1, 0, 0, 0, 1), MediaWire.encode(MediaWire.CONTROL, byteArrayOf(1)))
    }

    @Test
    fun refusesValuesOutOfRangeAndTheWrongEnd() {
        refused(8, 4, 0, 0, 0, 0)
        refused(8, 1, 0, 0, 0)
        refused(10)
        refused(10, *IntArray(MediaWire.MAX_TEXT + 1) { 'a'.code })
        refused(10, 0xc3)
        refused(10, 0x07)
        refused(11, 0, 0)
        refused(11, 18, 0)
        refused(11, 1, 4)
        refused(12, 1)
        refused(12, 2, fromSink = false)
        refused(8, 0, 0, 0, 0, 0, fromSink = false)
    }

    @Test
    fun mapsThePictureOntoTheTurnedDisplay() {
        for (rotation in listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)) {
            val sideways = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            val (width, height) = turned(1080, 2400, rotation)
            assertEquals(if (sideways) 2400 else 1080, width)
            assertEquals(Dot(0f, 0f), screenDot(0, 0, width, height))
            assertEquals(Dot(width - 1f, height - 1f), screenDot(65535, 65535, width, height))
        }
    }

    @Test
    fun aPictureOfOneAppInAnotherShapeIsNotPointedInto() {
        assertTrue(samePicture(720 to 1600, 1080 to 2400))
        assertFalse(samePicture(1080 to 1200, 1080 to 2400))
        assertFalse(samePicture(0 to 0, 1080 to 2400))
    }

    @Test
    fun enterUsesTheFieldsActionUnlessItRefusesOne() {
        assertEquals(EditorInfo.IME_ACTION_SEARCH, enterAction(EditorInfo.IME_ACTION_SEARCH))
        assertNull(enterAction(EditorInfo.IME_ACTION_NONE))
        assertNull(enterAction(EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION))
    }

    @Test
    fun editsAFieldsText() {
        assertEquals(Field("aXd", 2, 2), Field("abcd", 3, 1).type("X"))
        assertEquals(Field("a", 1, 1), Field("a😀", 3, 3).erase(forward = false))
        assertEquals(Field("b", 0, 0), Field("ab", 0, 0).erase(forward = true))
        assertNull(Field("ab", 0, 0).erase(forward = false))
        assertEquals(Field("ab\ncd", 3, 3), Field("ab\ncd", 4, 4).lineEdge(toEnd = false, extend = false))
        assertEquals(Field("ab\ncd", 1, 2), Field("ab\ncd", 1, 1).lineEdge(toEnd = true, extend = true))
        assertEquals(Field("\nab", 0, 0), Field("\nab", 0, 0).lineEdge(toEnd = false, extend = false))
    }

    private fun read(
        type: Int,
        vararg payload: Int,
    ): ControlInput = ControlInput.of(record(type, payload, fromSink = true))

    private fun refused(
        type: Int,
        vararg payload: Int,
        fromSink: Boolean = true,
    ) {
        assertThrows(StreamCorruptedException::class.java) { record(type, payload, fromSink) }
    }

    private fun record(
        type: Int,
        payload: IntArray,
        fromSink: Boolean,
    ): MediaWire.Record {
        val bytes = MediaWire.encode(type, ByteArray(payload.size) { payload[it].toByte() })
        return MediaWire.read(DataInputStream(ByteArrayInputStream(bytes)), fromSink)
    }
}
