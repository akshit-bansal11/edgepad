package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.protocol.PadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadLayoutTest {
    @Test
    fun everyPresetRoundTripsThroughEncodeAndDecode() {
        for (preset in GamepadLayout.presets) {
            val decoded = GamepadLayout.decode(preset.encode())
            assertEquals(preset, decoded)
        }
    }

    @Test
    fun garbageDecodesToNull() {
        assertNull(GamepadLayout.decode("garbage"))
    }

    @Test
    fun emptyTextDecodesToNull() {
        assertNull(GamepadLayout.decode(""))
    }

    @Test
    fun idsAreUniquePerPreset() {
        for (preset in GamepadLayout.presets) {
            val ids = preset.controls.map { it.id }
            assertEquals(ids.size, ids.toSet().size)
        }
    }

    @Test
    fun everyBindingFitsTheControlItIsOn() {
        for (preset in GamepadLayout.presets) {
            for (control in preset.controls) {
                assertTrue("${preset.name}.${control.id}", control.binding.fits(control.kind))
            }
        }
    }

    @Test
    fun presetsExistAndAreNonEmpty() {
        assertTrue(GamepadLayout.presets.isNotEmpty())
        for (preset in GamepadLayout.presets) assertNotNull(GamepadLayout.decode(preset.encode()))
    }

    @Test
    fun everyBindingRoundTripsThroughItsStoredForm() {
        val bindings =
            listOf(
                Binding.Keys(listOf(0x41)),
                Binding.Keys(listOf(0x57, 0x53, 0x41, 0x44)),
                Binding.Button(PadButton.A),
                Binding.Dpad,
                Binding.Stick(Binding.Side.RIGHT),
                Binding.Trigger(Binding.Side.LEFT),
                Binding.Mouse(Binding.Side.RIGHT),
                Binding.Look,
            )
        for (binding in bindings) assertEquals(binding, Binding.decode(binding.encode()))
    }

    @Test
    fun anUnreadableBindingIsNull() {
        assertNull(Binding.decode(""))
        assertNull(Binding.decode("K:"))
        assertNull(Binding.decode("K:32,up"))
        assertNull(Binding.decode("B:TRIANGLE"))
        assertNull(Binding.decode("S:MIDDLE"))
        assertNull(Binding.decode("Q:1"))
    }

    @Test
    fun aLayoutSavedByTwoPointXIsRefusedRatherThanHalfRead() {
        // 2.x wrote the key codes bare in the last field, with no tag in front of them. Nothing here reads
        // that as keys: the whole layout is refused and GamepadStore falls back to the first preset.
        assertNull(GamepadLayout.decode("Platformer\njump|BUTTON|Jump|0.85|0.6|72.0|32"))
        assertNull(GamepadLayout.decode("Platformer\ndpad|DPAD|D|0.18|0.6|150.0|38,40,37,39"))
    }

    @Test
    fun aBindingTheControlCannotDriveIsRefused() {
        // A stick cannot hold one button down, and a d-pad needs four keys rather than one.
        assertNull(GamepadLayout.decode("Odd\nls|STICK|L|0.13|0.46|150.0|B:A"))
        assertNull(GamepadLayout.decode("Odd\ndpad|DPAD|D|0.3|0.78|150.0|K:37"))
    }

    @Test
    fun aStoredControllerLayoutReadsBackExactlyAsItWasWritten() {
        val text = "Mine\nlt|SHOULDER|LT|0.1|0.12|110.0|T:LEFT\nls|STICK|L|0.13|0.46|150.0|S:LEFT"
        val decoded = GamepadLayout.decode(text)
        assertNotNull(decoded)
        assertEquals(text, decoded?.encode())
    }

    @Test
    fun theFirstPresetIsTheControllerAndTheRestAreKeyboards() {
        // The first preset is what a fresh install and a refused stored layout both land on, so which one
        // it is decides what the pad does out of the box.
        val xbox = GamepadLayout.presets.first()
        assertEquals("Xbox", xbox.name)
        assertTrue(xbox.controls.none { it.binding is Binding.Keys })
        for (preset in GamepadLayout.presets.drop(1)) {
            for (control in preset.controls) {
                assertTrue("${preset.name}.${control.id}", control.binding.laptopInput)
            }
        }
    }

    @Test
    fun theShooterClicksAndLooksWithTheMouseAndAGuestIsNotOfferedIt() {
        val shooter = GamepadLayout.presets.first { it.name == GamepadLayout.SHOOTER }
        val bound = shooter.controls.associate { it.id to it.binding }
        assertEquals(Binding.Mouse(Binding.Side.LEFT), bound["fire"])
        assertEquals(Binding.Mouse(Binding.Side.RIGHT), bound["aim"])
        assertEquals(Binding.Look, bound["look"])
        assertEquals(shooter, GamepadLayout.decode(shooter.encode()))
        assertTrue(GamepadLayout.SHOOTER !in GamepadLayout.offered(GamepadLayout.presets, guest = true))
        for (binding in listOf(leftClick, Binding.Look)) {
            val only = shooter.copy(controls = shooter.controls.filter { it.binding == binding })
            assertTrue(only.hasKeys)
        }
    }

    @Test
    fun theControllerPresetOffersEveryStandardButtonExactlyOnce() {
        val xbox = GamepadLayout.presets.first()
        val bound = xbox.controls.mapNotNull { (it.binding as? Binding.Button)?.button }
        // NONE is the empty mask and GUIDE is the Xbox button itself, which no game reads; the four d-pad
        // bits belong to the d-pad control rather than to buttons of their own.
        val dpad =
            setOf(PadButton.DPAD_UP, PadButton.DPAD_DOWN, PadButton.DPAD_LEFT, PadButton.DPAD_RIGHT)
        val expected =
            PadButton.entries.filter { it != PadButton.NONE && it != PadButton.GUIDE && it !in dpad }
        assertEquals(expected.toSet(), bound.toSet())
        assertEquals(expected.size, bound.size)
        assertTrue(xbox.controls.any { it.binding == Binding.Dpad })
        assertTrue(xbox.controls.any { it.binding == Binding.Stick(Binding.Side.LEFT) })
        assertTrue(xbox.controls.any { it.binding == Binding.Stick(Binding.Side.RIGHT) })
        assertTrue(xbox.controls.any { it.binding == Binding.Trigger(Binding.Side.LEFT) })
        assertTrue(xbox.controls.any { it.binding == Binding.Trigger(Binding.Side.RIGHT) })
    }

    @Test
    fun everyMismatchedKindAndBindingIsRefused() {
        // The whole cross product, written out, because [fits] is what keeps the editor from offering a
        // pairing the store would refuse and the pad could not drive.
        val fitting =
            mapOf(
                ControlKind.BUTTON to listOf(oneKey, Binding.Button(PadButton.A), leftClick),
                ControlKind.SHOULDER to listOf(oneKey, Binding.Button(PadButton.A), leftTrigger, leftClick),
                ControlKind.DPAD to listOf(fourKeys, Binding.Dpad),
                ControlKind.STICK to listOf(fourKeys, leftStick, Binding.Look),
            )
        for (kind in ControlKind.entries) {
            for (binding in everyBinding) {
                val expected = binding in fitting.getValue(kind)
                assertEquals("$kind on $binding", expected, binding.fits(kind))
            }
        }
    }

    @Test
    fun everyControllerOptionFitsTheKindItIsOfferedFor() {
        for (kind in ControlKind.entries) {
            val options = Binding.controllerOptions(kind)
            assertTrue(kind.name, options.isNotEmpty())
            for (option in options) assertTrue("$kind on $option", option.fits(kind))
        }
    }

    @Test
    fun theButtonPickerOffersEveryXInputButtonExactlyOnceAndTheEmptyMaskNever() {
        assertEquals(PadButton.entries.size - 1, Binding.buttons.size)
        assertEquals(PadButton.entries.toSet() - PadButton.NONE, Binding.buttons.toSet())
    }

    @Test
    fun theKeyTableNamesEveryCodeOnceAndNamesThemAll() {
        val codes = InputNames.keys.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
        for (key in InputNames.keys) {
            assertTrue(key.code.toString(), key.legend.isNotBlank())
            assertEquals(key.legend, InputNames.legendOf(key.code))
        }
    }

    @Test
    fun everyKeyTheBuiltInLayoutsPressCanBeFoundInThePicker() {
        // A preset bound to a code the picker does not hold would read back as a bare number on screen,
        // and could not be chosen again once it had been changed away from.
        val codes = InputNames.keys.map { it.code }.toSet()
        for (preset in GamepadLayout.presets) {
            for (control in preset.controls) {
                val binding = control.binding
                if (binding !is Binding.Keys) continue
                for (code in binding.codes) assertTrue("${preset.name}.${control.id}", code in codes)
            }
        }
    }

    @Test
    fun aCodeTheTableDoesNotHoldReadsBackAsItsOwnNumber() {
        assertEquals("255", InputNames.legendOf(0xFF))
    }

    @Test
    fun manyLayoutsRoundTripThroughTheStoredForm() {
        val decoded = GamepadLayout.decodeAll(GamepadLayout.encodeAll(GamepadLayout.presets))
        assertEquals(GamepadLayout.presets, decoded)
    }

    @Test
    fun anEmptyStoreReadsAsNoLayoutsRatherThanAsAFailure() {
        assertEquals(emptyList<GamepadLayout>(), GamepadLayout.decodeAll(""))
    }

    @Test
    fun oneUnreadableLayoutRefusesTheWholeSet() {
        val text = GamepadLayout.encodeAll(GamepadLayout.presets) + "\n\ngarbage"
        assertNull(GamepadLayout.decodeAll(text))
    }

    @Test
    fun aNamelessLayoutIsRefusedRatherThanReadAsTheGapBeforeIt() {
        assertNull(GamepadLayout.decode("\njump|BUTTON|Jump|0.85|0.6|72.0|K:32"))
    }

    @Test
    fun aNameCannotCarryTheSeparatorsTheStoredFormIsBuiltFrom() {
        assertEquals("EldenRing", GamepadLayout.clean("El|den\r\nRing", GamepadLayout.MAX_NAME))
    }

    @Test
    fun aNameMadeOfNothingUsableIsNoNameAtAll() {
        assertNull(GamepadLayout.clean("   ", GamepadLayout.MAX_NAME))
        assertNull(GamepadLayout.clean("||", GamepadLayout.MAX_NAME))
        assertNull(GamepadLayout.clean("", GamepadLayout.MAX_NAME))
    }

    @Test
    fun aNameIsCutToLengthAndNotLeftEndingInASpace() {
        assertEquals("abcde", GamepadLayout.clean("abcde fghij", 6))
    }

    @Test
    fun aTakenNameGetsTheFirstFreeNumberRatherThanOverwritingAnything() {
        assertEquals("Elden Ring", GamepadLayout.freeName("Elden Ring", listOf("Xbox")))
        assertEquals("Xbox 2", GamepadLayout.freeName("Xbox", listOf("Xbox")))
        assertEquals("Xbox 4", GamepadLayout.freeName("Xbox", listOf("Xbox", "Xbox 2", "Xbox 3")))
    }

    private companion object {
        val oneKey = Binding.Keys(listOf(0x20))
        val fourKeys = Binding.Keys(listOf(0x57, 0x53, 0x41, 0x44))
        val leftStick = Binding.Stick(Binding.Side.LEFT)
        val leftTrigger = Binding.Trigger(Binding.Side.LEFT)
        val leftClick = Binding.Mouse(Binding.Side.LEFT)
        val everyBinding =
            listOf(
                oneKey,
                fourKeys,
                Binding.Button(PadButton.A),
                Binding.Dpad,
                leftStick,
                leftTrigger,
            )
    }

    @Test
    fun aControllerOnlyLayoutGivesWayToKeysOnlyWhenTheLaptopHasNoController() {
        val xbox = GamepadLayout.presets.first()
        assertEquals(xbox, GamepadLayout.forStatus(xbox, PadStatus.READY))
        assertEquals(xbox, GamepadLayout.forStatus(xbox, null))
        for (status in listOf(PadStatus.NO_DRIVER, PadStatus.ATTACH_FAILED)) {
            assertEquals("Xbox keys", GamepadLayout.forStatus(xbox, status).name)
            assertEquals(xbox, GamepadLayout.forStatus(xbox, status, guest = true))
        }
        val platformer = GamepadLayout.presets.first { it.name == "Platformer" }
        assertEquals(platformer, GamepadLayout.forStatus(platformer, PadStatus.NO_DRIVER))
        // Player 2 is never on keys, saved or offered, whatever the driver says.
        assertEquals(xbox, GamepadLayout.forStatus(platformer, PadStatus.READY, guest = true))
        assertEquals(listOf(xbox.name), GamepadLayout.offered(GamepadLayout.presets, guest = true))
        assertEquals(GamepadLayout.presets.size, GamepadLayout.offered(GamepadLayout.presets, guest = false).size)
    }

    @Test
    fun noShoulderControlReachesTheCornerButtons() {
        // The round Back and Options buttons cover about 52 dp of a 700 dp wide screen (7 percent) on each side.
        for (preset in GamepadLayout.presets) {
            for (c in preset.controls.filter { it.kind == ControlKind.SHOULDER && it.y < 0.2f }) {
                val half = c.size / 2f / 700f
                assertTrue("${preset.name}.${c.id}", c.x - half > 0.07f && c.x + half < 0.93f)
            }
        }
    }
}
