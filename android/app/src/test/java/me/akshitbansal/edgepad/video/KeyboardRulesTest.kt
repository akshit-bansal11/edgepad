package me.akshitbansal.edgepad.video

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardRulesTest {
    private fun key(
        key: LaptopKey,
        shift: Boolean = false,
    ) = ControlInput.Key(key, shift = shift, ctrl = false)

    @Test
    fun onlyAChosenKeyboardWithAFieldTypesAndOnlyBelow13() {
        assertTrue(throughKeyboard(28, chosen = true, field = true))
        assertTrue(throughKeyboard(32, chosen = true, field = true))
        assertFalse(throughKeyboard(33, chosen = true, field = true))
        assertFalse(throughKeyboard(30, chosen = false, field = true))
        assertFalse(throughKeyboard(30, chosen = true, field = false))
    }

    @Test
    fun theKeyboardIsTakenAsControlStartsAndLeftWhenItEnds() {
        assertEquals(KeyboardMove.TAKE, keyboardMove(was = false, live = true))
        assertEquals(KeyboardMove.NOTHING, keyboardMove(was = true, live = true))
        assertEquals(KeyboardMove.LEAVE, keyboardMove(was = true, live = false))
        assertEquals(KeyboardMove.LEAVE, keyboardMove(was = false, live = false))
    }

    @Test
    fun enterIsTheFieldsActionAndShiftAlwaysANewLine() {
        val search = EditorInfo.IME_ACTION_SEARCH
        assertEquals(Stroke.Action(search), strokeFor(key(LaptopKey.ENTER), search))
        assertEquals(Stroke.Commit("\n"), strokeFor(key(LaptopKey.ENTER, shift = true), search))
        assertEquals(Stroke.Commit("\n"), strokeFor(key(LaptopKey.ENTER), null))
    }

    @Test
    fun otherKeysArePressesAndTheNavigationKeysAreNotAFields() {
        assertEquals(Stroke.Press(KeyEvent.KEYCODE_TAB, 0), strokeFor(key(LaptopKey.TAB), null))
        assertEquals(Stroke.Menu(android.R.id.copy), strokeFor(key(LaptopKey.COPY), null))
        assertNull(strokeFor(key(LaptopKey.BACK), null))
    }
}
