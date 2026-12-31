package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.AgentToken
import me.akshitbansal.edgepad.protocol.AppKindToken
import me.akshitbansal.edgepad.protocol.CaptureStateToken
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.PadStatus
import me.akshitbansal.edgepad.protocol.PowerStateToken
import me.akshitbansal.edgepad.protocol.SignStatus
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.protocol.UnavailableReason
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LaptopStateTest {
    @Test
    fun featuresAreBothFramesTogetherAndTheSecondReplacesTheLast() {
        val state = LaptopState()

        fun named(
            more: String,
            first: String,
        ): Set<Feature> {
            state.take(Frame.Text(TextKind.FEATURES_MORE.id, more))
            state.take(Frame.Text(TextKind.FEATURES.id, first))
            return state.features
        }

        assertEquals(setOf(Feature.CAPTURE, Feature.APPS), named("apps", "capture"))
        assertEquals(setOf(Feature.CAPTURE, Feature.SEEK), named("seek", "capture"))
        assertEquals(setOf(Feature.CAPTURE), named("", "capture"))

        state.take(Frame.Text(TextKind.FEATURES_MORE.id, "apps"))
        state.forgetFeatures()
        state.take(Frame.Text(TextKind.FEATURES.id, "capture"))
        assertEquals(setOf(Feature.CAPTURE), state.features)
    }

    private val state = LaptopState(clock = { 1_000L })

    @Test
    fun keepsTheLatestLevelAndFlagPerControl() {
        assertNull(state.level(ControlId.VOLUME))
        assertTrue(state.take(Frame.StateReport(ControlId.VOLUME.id, 42, 1)))
        assertEquals(42, state.level(ControlId.VOLUME))
        assertTrue(state.flag(ControlId.VOLUME))
        state.take(Frame.StateReport(ControlId.VOLUME.id, 43, 0))
        assertEquals(43, state.level(ControlId.VOLUME))
        assertFalse(state.flag(ControlId.VOLUME))
    }

    @Test
    fun tellsAnEmptyMacroListFromOneNotYetSent() {
        assertFalse(state.macrosHeard)
        state.take(Frame.Text(TextKind.MACROS.id, ""))
        assertTrue(state.macrosHeard)
    }

    @Test
    fun keepsTheLaptopsLastWordOnItsController() {
        assertNull(state.padStatus)
        assertTrue(state.take(Frame.Text(TextKind.PAD_STATUS.id, PadStatus.READY.token)))
        assertEquals(PadStatus.READY, state.padStatus)
        // A token this build does not know means the pad is unusable and the phone cannot say why, which
        // is exactly what NO_DRIVER already means to the screen.
        state.take(Frame.Text(TextKind.PAD_STATUS.id, "unplugged-by-the-cat"))
        assertEquals(PadStatus.NO_DRIVER, state.padStatus)
    }

    @Test
    fun readsTheFeaturesTheLaptopNames() {
        assertEquals(emptySet<Feature>(), state.features)
        assertTrue(state.take(Frame.Text(TextKind.FEATURES.id, "annotate/capture")))
        assertEquals(setOf(Feature.ANNOTATE, Feature.CAPTURE), state.features)
        state.take(Frame.Text(TextKind.FEATURES.id, "capture"))
        assertEquals(setOf(Feature.CAPTURE), state.features)
        // Nothing named means nothing on, and a token this build does not know is ignored, not an error.
        state.take(Frame.Text(TextKind.FEATURES.id, ""))
        assertEquals(emptySet<Feature>(), state.features)
        state.take(Frame.Text(TextKind.FEATURES.id, "junk"))
        assertEquals(emptySet<Feature>(), state.features)
        state.take(Frame.Text(TextKind.FEATURES.id, "junk/capture"))
        assertEquals(setOf(Feature.CAPTURE), state.features)
    }

    @Test
    fun readsTheScreenSizeAndKeepsTheLastGoodOne() {
        assertNull(state.screenSize)
        assertTrue(state.take(Frame.Text(TextKind.SCREEN_SIZE.id, "1920/1080")))
        assertEquals(1920 to 1080, state.screenSize)
        // A size that cannot be a screen is not taken, and the last good one stays rather than going to zero.
        for (bad in listOf("", "1920", "0/1080", "1920/-1", "a/b", "1/2/3")) {
            assertFalse(bad, state.take(Frame.Text(TextKind.SCREEN_SIZE.id, bad)))
        }
        assertEquals(1920 to 1080, state.screenSize)
    }

    @Test
    fun keepsHowTheLastSignatureSaveEnded() {
        assertNull(state.signStatus)
        assertTrue(state.take(Frame.Text(TextKind.SIGN_STATUS.id, "saved")))
        assertEquals(SignStatus.SAVED, state.signStatus)
        state.take(Frame.Text(TextKind.SIGN_STATUS.id, "empty"))
        assertEquals(SignStatus.EMPTY, state.signStatus)
        // A token this build does not know must not look like a success.
        state.take(Frame.Text(TextKind.SIGN_STATUS.id, "uploaded"))
        assertEquals(SignStatus.FAILED, state.signStatus)
    }

    @Test
    fun anUnknownControlIsNotKept() {
        assertFalse(state.take(Frame.StateReport(99, 1, 0)))
    }

    @Test
    fun readsWhatIsPlayingAndWhere() {
        state.take(Frame.Text(TextKind.NOW_PLAYING.id, "Polygon Window · Aphex Twin"))
        state.take(Frame.Text(TextKind.APP.id, "Spotify"))
        state.take(Frame.Text(TextKind.TIMELINE.id, "84/227"))
        assertEquals("Polygon Window · Aphex Twin", state.nowPlaying)
        assertEquals("Spotify", state.app)
        assertEquals(84, state.position)
        assertEquals(227, state.duration)
    }

    @Test
    fun aTimelineThatDoesNotParseMeansNone() {
        state.take(Frame.Text(TextKind.TIMELINE.id, "84/227"))
        state.take(Frame.Text(TextKind.TIMELINE.id, ""))
        assertEquals(-1, state.position)
        assertEquals(0, state.duration)
        state.take(Frame.Text(TextKind.TIMELINE.id, "5/0"))
        assertEquals(0, state.duration)
    }

    @Test
    fun readsTheRefreshRatesTheLaptopOffers() {
        assertTrue(state.take(Frame.Text(TextKind.REFRESH_RATES.id, "60/120/144")))
        assertEquals(listOf(60, 120, 144), state.refreshRates)
    }

    @Test
    fun aRateListWithAnUnreadableEntryIsNoList() {
        state.take(Frame.Text(TextKind.REFRESH_RATES.id, "60/120/144"))
        // Dropping the bad entry would slide every index after it onto the wrong rate.
        state.take(Frame.Text(TextKind.REFRESH_RATES.id, "60//144"))
        assertEquals(emptyList<Int>(), state.refreshRates)
    }

    @Test
    fun readsTheMacroNamesTheLaptopOffers() {
        assertTrue(state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Spotify/ Notes ")))
        assertEquals(listOf("Chrome", "Spotify", "Notes"), state.macros)
    }

    @Test
    fun aBlankMacroNameKeepsItsSlot() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome//Notes"))
        // Dropping the empty name would send index 1 for Notes, and the laptop would launch slot 1 instead.
        assertEquals(listOf("Chrome", "", "Notes"), state.macros)
        assertEquals(2, state.macros.indexOf("Notes"))
    }

    @Test
    fun noMacrosAtAllIsAnEmptyList() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Spotify"))
        state.take(Frame.Text(TextKind.MACROS.id, ""))
        assertEquals(emptyList<String>(), state.macros)
    }

    @Test
    fun namesPastTheReservedBlockAreDropped() {
        // The grid holds fifteen, so a sixteenth name has no button to sit on. The reserved action block is
        // wider than that on purpose, but the laptop never fills past the grid. Fifteen is written out
        // rather than read from LaptopState: the number is what this test exists to pin down, and a test
        // that asks the code what it does agrees with it whatever it does.
        state.take(Frame.Text(TextKind.MACROS.id, (1..40).joinToString("/") { "M$it" }))
        assertEquals(15, state.macros.size)
        assertEquals("M15", state.macros.last())
    }

    @Test
    fun readsWhichMacroAppsAreOpen() {
        assertTrue(state.take(Frame.Text(TextKind.MACRO_OPEN.id, "-012")))
        assertEquals(listOf(OpenState.UNTRACKED, OpenState.CLOSED, OpenState.OPEN, OpenState.FRONT), state.macroOpen)
        assertEquals(listOf(false, false, true, true), (0..3).map(state::isOpen))
        assertFalse("a slot past the list is not open", state.isOpen(4))
    }

    @Test
    fun macrosPastTheFirstFrameKeepTheirOwnPart() {
        state.take(Frame.Text(TextKind.MACRO_OPEN.id, "0".repeat(255)))
        assertTrue(state.take(Frame.Text(TextKind.MACRO_OPEN_MORE.id, "255/" + "0".repeat(249) + "1")))
        assertTrue(state.take(Frame.Text(TextKind.MACRO_OPEN_MORE.id, "505/02")))
        assertEquals(listOf(504, 506), (0..600).filter(state::isOpen))

        // Only the first part changed, so the others are not sent again and must stay.
        state.take(Frame.Text(TextKind.MACRO_OPEN.id, "1" + "0".repeat(254)))
        assertEquals(listOf(0, 504, 506), (0..600).filter(state::isOpen))

        // A short part is the end of the list.
        state.take(Frame.Text(TextKind.MACRO_OPEN_MORE.id, "255/1"))
        assertEquals(256, state.macroOpen.size)
    }

    @Test
    fun aBadOpenPartIsDropped() {
        for (bad in listOf("", "255", "x/1", "0/1", "1000/1", "-5/1")) {
            assertFalse(bad, state.take(Frame.Text(TextKind.MACRO_OPEN_MORE.id, bad)))
        }
        assertEquals(emptyList<OpenState>(), state.macroOpen)
    }

    @Test
    fun anUnknownOpenCharacterReadsAsUntracked() {
        state.take(Frame.Text(TextKind.MACRO_OPEN.id, "1x"))
        assertEquals(listOf(OpenState.OPEN, OpenState.UNTRACKED), state.macroOpen)
        assertFalse(state.isOpen(1))
    }

    @Test
    fun nothingIsOpenUntilTheLaptopSays() {
        assertEquals(emptyList<OpenState>(), state.macroOpen)
        assertFalse(state.isOpen(0))
    }

    @Test
    fun aChangedMacroListForgetsWhatWasOpen() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))
        state.take(Frame.Text(TextKind.MACRO_OPEN.id, "12"))

        // The same list sent again moves no slot, and the laptop would not say the same state twice.
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))
        assertTrue(state.isOpen(0))

        state.take(Frame.Text(TextKind.MACROS.id, "Notes/Chrome"))
        assertEquals(emptyList<OpenState>(), state.macroOpen)
    }

    @Test
    fun forgettingWhatWasOpenLeavesNothingOpen() {
        state.take(Frame.Text(TextKind.MACRO_OPEN.id, "2"))
        state.forgetMacroOpen()
        assertFalse(state.isOpen(0))
    }

    @Test
    fun readsTheInputStateAndTreatsNothingAsOk() {
        val kind = TextKind.INPUT_STATE.id
        assertEquals(18, kind)
        assertFalse(state.inputBlocked)
        assertTrue(state.take(Frame.Text(kind, "blocked")))
        assertTrue(state.inputBlocked)
        // Saying the same again changes nothing, so the banner is not announced twice.
        assertFalse(state.take(Frame.Text(kind, "blocked")))
        // Unknown words leave the last word standing.
        assertFalse(state.take(Frame.Text(kind, "maybe")))
        assertTrue(state.inputBlocked)
        assertTrue(state.take(Frame.Text(kind, "ok")))
        assertFalse(state.inputBlocked)
    }

    @Test
    fun aNewLinkForgetsTheInputState() {
        state.take(Frame.Text(TextKind.INPUT_STATE.id, "blocked"))
        state.forgetInputBlocked()
        assertFalse(state.inputBlocked)
        assertFalse(state.blockedCardDue)
    }

    @Test
    fun aClosedBlockedCardStaysClosedUntilTheNextRefusal() {
        val kind = TextKind.INPUT_STATE.id
        assertFalse(state.blockedCardDue)
        state.take(Frame.Text(kind, "blocked"))
        assertTrue(state.blockedCardDue)
        state.dismissBlockedCard()
        state.take(Frame.Text(kind, "blocked"))
        assertFalse(state.blockedCardDue)
        state.take(Frame.Text(kind, "ok"))
        assertFalse(state.blockedCardDue)
        state.take(Frame.Text(kind, "blocked"))
        assertTrue(state.blockedCardDue)
    }

    @Test
    fun keepsAndForgetsBatteriesAndOutput() {
        assertTrue(state.take(Frame.Text(TextKind.BATTERIES.id, "laptop:87:1:-:-:Desk")))
        assertTrue(state.take(Frame.Text(TextKind.OUTPUT.id, "speaker/Speakers")))
        assertEquals(87, state.batteries.single().level)
        assertEquals("Speakers", state.output?.name)
        // A snapshot: an empty one replaces the list.
        assertTrue(state.take(Frame.Text(TextKind.BATTERIES.id, "")))
        assertTrue(state.batteries.isEmpty())
        state.take(Frame.Text(TextKind.BATTERIES.id, "laptop:87:1:-:-:Desk"))
        state.forgetPower()
        assertTrue(state.batteries.isEmpty())
        assertNull(state.output)
    }

    @Test
    fun framesThatAreNotStateAreNotKept() {
        assertFalse(state.take(Frame.Pong(1)))
        // A kind no build knows, and one this end never receives: WANT_ICONS only ever goes the other way.
        assertFalse(state.take(Frame.Text(99, "x")))
        assertFalse(state.take(Frame.Text(TextKind.WANT_ICONS.id, "")))
    }

    @Test
    fun joinsAnIconFromItsChunks() {
        // The other half of this format is MacroIconChunks.Chunks on the laptop, and the two are only held
        // together by the C# suite and this one agreeing about it. Both are written out by hand for that
        // reason: a helper shared with the code would agree with the code whatever the code did.
        val png = bytes(600)

        val pieces = chunks(slot = 2, png = png)
        val kept = pieces.map { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        assertTrue("600 bytes should not fit one chunk", pieces.size > 1)
        // Only the last piece is state worth redrawing for; the rest would repaint the same grid.
        assertEquals(List(pieces.size - 1) { false } + true, kept)
        assertArrayEquals(png, state.macroIcon(2))
        // What lets an open grid redraw the one button this finished instead of every button it has.
        assertEquals(2, state.lastIcon)
    }

    @Test
    fun anIconIsNotThereUntilItIsWhole() {
        val png = bytes(600)
        val pieces = chunks(slot = 0, png = png)

        pieces.dropLast(1).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        assertNull("a half-arrived icon must not draw", state.macroIcon(0))
        assertEquals("a half-arrived icon finished nothing", -1, state.lastIcon)
    }

    @Test
    fun oneChunkIsAWholeIconWhenItFits() {
        val png = bytes(30)

        val pieces = chunks(slot = 4, png = png)

        assertEquals(1, pieces.size)
        assertTrue(state.take(Frame.Text(TextKind.MACRO_ICON.id, pieces[0])))
        assertArrayEquals(png, state.macroIcon(4))
    }

    @Test
    fun aChunkThatDoesNotParseIsDropped() {
        val nonsense =
            listOf(
                "",
                "2",
                "2/0/1",
                "x/0/1/QUFB",
                "2/x/1/QUFB",
                "2/0/x/QUFB",
                // A slot past the grid, a count of none, and a piece numbered past its own count.
                "1000/0/1/QUFB",
                "2/0/0/QUFB",
                "2/5/2/QUFB",
                // A count no icon could need. The guard is what stops a corrupted number sizing an array.
                "2/0/9999999/QUFB",
            )

        nonsense.forEach { assertFalse(it, state.take(Frame.Text(TextKind.MACRO_ICON.id, it))) }
        assertNull(state.macroIcon(2))
    }

    @Test
    fun aChunkThatIsNotBase64IsDroppedRatherThanThrown() {
        assertFalse(state.take(Frame.Text(TextKind.MACRO_ICON.id, "1/0/1/not base64 at all")))
        assertNull(state.macroIcon(1))
    }

    @Test
    fun aNewListRetiresTheIconsThatWentWithIt() {
        // A slot number means a different macro once the list changes, so an icon kept against one would end
        // up on whatever moved into it — the failure that looks like the laptop launching the wrong thing.
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))
        chunks(slot = 1, png = bytes(30)).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }
        assertNull(state.macroIcon(0))
        assertTrue(state.macroIcon(1) != null)

        state.take(Frame.Text(TextKind.MACROS.id, "Notes/Chrome"))

        assertNull(state.macroIcon(1))
    }

    @Test
    fun anUnchangedMacroKeepsItsIconWhenTheListIsSentAgain() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))
        val png = bytes(30)
        chunks(slot = 0, png = png).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        // A third macro was added: the first two have not changed, so the cache still holds the first one.
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes/Spotify"))

        assertArrayEquals(png, state.macroIcon(0))
    }

    @Test
    fun aDeletedMacroLosesItsIconAndTheOthersKeepTheirs() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes/Spotify"))
        val png = bytes(30)
        chunks(slot = 0, png = png).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }
        chunks(slot = 2, png = png).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        // Spotify is gone from the list.
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))

        assertArrayEquals(png, state.macroIcon(0))
        assertNull(state.macroIcon(2))
    }

    @Test
    fun aMacroBlankedInTheListLosesItsIcon() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/Notes"))
        chunks(slot = 1, png = bytes(30)).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        state.take(Frame.Text(TextKind.MACROS.id, "Chrome/"))

        assertNull(state.macroIcon(1))
    }

    @Test
    fun anEmptyListEmptiesTheCache() {
        state.take(Frame.Text(TextKind.MACROS.id, "Chrome"))
        chunks(slot = 0, png = bytes(30)).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        state.take(Frame.Text(TextKind.MACROS.id, ""))

        assertNull(state.macroIcon(0))
    }

    @Test
    fun anIconSentAgainReplacesTheOneBeforeIt() {
        val first = bytes(30)
        val second = bytes(600)
        chunks(slot = 3, png = first).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        chunks(slot = 3, png = second).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        assertArrayEquals(second, state.macroIcon(3))
    }

    @Test
    fun aFullSizeIconOfNinetySixKilobytesIsAccepted() {
        val png = bytes(96 * 1024)
        val pieces = chunks(slot = 1, png = png)

        pieces.forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        assertEquals(547, pieces.size)
        assertArrayEquals(png, state.macroIcon(1))
    }

    @Test
    fun thePagedListsIconsReachSlot999() {
        val png = bytes(30)

        chunks(slot = 999, png = png).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }

        assertArrayEquals(png, state.macroIcon(999))
    }

    @Test
    fun pastNinetyIconsThePagedListsOldestGoesAndTheFirstFifteenStay() {
        val png = bytes(30)
        (0 until 91).forEach { slot ->
            chunks(slot = slot, png = png).forEach { state.take(Frame.Text(TextKind.MACRO_ICON.id, it)) }
        }

        assertArrayEquals(png, state.macroIcon(0))
        assertArrayEquals(png, state.macroIcon(14))
        assertNull("the oldest of the paged list's went", state.macroIcon(15))
        assertArrayEquals(png, state.macroIcon(90))
    }

    /** Bytes that do not repeat, so a wrongly joined icon cannot happen to equal the right one. */
    private fun bytes(size: Int): ByteArray = ByteArray(size) { (it * 31 % 251).toByte() }

    /**
     * What MacroIconChunks.Chunks produces on the laptop, written out again here rather than shared: 240 bytes
     * of base64 per frame behind a "slot/chunk/chunks/" header.
     */
    private fun chunks(
        slot: Int,
        png: ByteArray,
    ): List<String> {
        val encoded = Base64.getEncoder().encodeToString(png)
        val count = (encoded.length + CHUNK_BYTES - 1) / CHUNK_BYTES
        return (0 until count).map { i ->
            val start = i * CHUNK_BYTES
            "$slot/$i/$count/" + encoded.substring(start, minOf(start + CHUNK_BYTES, encoded.length))
        }
    }

    @Test
    fun readsTheLaptopsIdentityFromDevice() {
        val id = "0123456789abcdef0123456789abcdef"
        assertTrue(state.take(Frame.Text(TextKind.DEVICE.id, "$id/windows/Office/PC")))
        assertEquals(id, state.laptopId)
        assertEquals(DeviceOs.WINDOWS, state.os)
        assertEquals("Office/PC", state.laptopName)
    }

    @Test
    fun aDeviceTokenThisBuildDoesNotKnowLeavesOsNull() {
        val id = "0123456789abcdef0123456789abcdef"
        assertTrue(state.take(Frame.Text(TextKind.DEVICE.id, "$id/haiku/Desk")))
        assertEquals(null, state.os)
        assertEquals("Desk", state.laptopName)
    }

    @Test
    fun malformedDeviceTextIsIgnored() {
        val id = "0123456789abcdef0123456789abcdef"
        assertTrue(state.take(Frame.Text(TextKind.DEVICE.id, "$id/linux/Good")))
        for (bad in listOf("$id", "$id/linux", "$id/linux/", "0123/linux/Short", "$id-x/linux/Name")) {
            assertFalse(bad, state.take(Frame.Text(TextKind.DEVICE.id, bad)))
        }
        assertEquals(id, state.laptopId)
        assertEquals("Good", state.laptopName)
        assertEquals(DeviceOs.LINUX, state.os)
    }

    @Test
    fun anUnknownTextKindIsCountedAndAKnownOneIsNot() {
        assertFalse(state.take(Frame.Text(250, "from a newer laptop")))
        assertEquals(1, state.droppedText)

        state.take(Frame.Text(TextKind.APP.id, "Editor"))
        assertTrue(state.take(Frame.Text(TextKind.INPUT_STATE.id, "blocked")))

        assertEquals(1, state.droppedText)
        assertTrue(state.inputBlocked)
    }

    @Test
    fun takesTheFiveBatchATextKinds() {
        assertEquals(LaptopState.MACRO_SLOTS, state.macroCap)
        state.take(Frame.Text(TextKind.MACRO_CAP.id, "5000"))
        assertEquals(LaptopState.MACRO_SLOTS_MAX, state.macroCap)
        state.take(Frame.Text(TextKind.MACRO_CAP.id, "0"))
        assertEquals(1, state.macroCap)
        assertFalse(state.take(Frame.Text(TextKind.MACRO_CAP.id, "x")))
        state.take(Frame.Text(TextKind.CAPTURE_STATE.id, "recording"))
        assertEquals(CaptureStateToken.RECORDING, state.captureState)
        state.take(Frame.Text(TextKind.UNAVAILABLE.id, "notify:off/capture:no-tool"))
        assertEquals(UnavailableReason.OFF, state.unavailable["notify"])
        assertEquals(UnavailableReason.NO_TOOL, state.unavailable["capture"])
        state.take(Frame.Text(TextKind.POWER_STATE.id, "shutdown/60"))
        assertEquals(PowerStateToken.SHUT_DOWN, state.power?.kind)
        state.take(Frame.Text(TextKind.NOW_PLAYING_FULL.id, "Song (Remastered)"))
        assertEquals("Song (Remastered)", state.nowPlayingFull)
        state.forgetFeatures()
        assertEquals(LaptopState.MACRO_SLOTS, state.macroCap)
        assertNull(state.power)
    }

    @Test
    fun theGuestRoleLastsUntilTheNextConnection() {
        assertFalse(state.guest)
        state.take(Frame.Text(TextKind.ROLE.id, "owner"))
        assertFalse(state.guest)
        state.take(Frame.Text(TextKind.ROLE.id, "guest"))
        assertTrue(state.guest)
        state.forgetFeatures()
        assertFalse(state.guest)
    }

    @Test
    fun aNewTitleClearsTheFullTitle() {
        state.take(Frame.Text(TextKind.NOW_PLAYING_FULL.id, "Song (Remastered)"))
        state.take(Frame.Text(TextKind.NOW_PLAYING.id, "Next"))
        assertEquals("", state.nowPlayingFull)
    }

    @Test
    fun theForegroundKindIsKeptAndForgotten() {
        state.take(Frame.Text(TextKind.FOREGROUND_KIND.id, "timeline"))
        assertEquals(AppKindToken.TIMELINE, state.foregroundKind)
        state.take(Frame.Text(TextKind.FOREGROUND_KIND.id, "unheard"))
        assertNull(state.foregroundKind)
        state.take(Frame.Text(TextKind.FOREGROUND_KIND.id, "media"))
        state.forgetFeatures()
        assertNull(state.foregroundKind)
    }

    @Test
    fun theForegroundAppIsKeptAndForgotten() {
        state.take(Frame.Text(TextKind.FOREGROUND_APP.id, "chrome.exe/Chrome"))
        assertEquals(ForegroundApp("chrome.exe", "Chrome"), state.foreground)
        state.take(Frame.Text(TextKind.FOREGROUND_APP.id, ""))
        assertNull(state.foreground)
        state.take(Frame.Text(TextKind.FOREGROUND_APP.id, "code.exe/Code"))
        state.forgetFeatures()
        assertNull(state.foreground)
    }

    @Test
    fun keepsTheDashboardNumbersAndForgetsThemWithTheLink() {
        assertTrue(state.take(Frame.Text(TextKind.STATS.id, "12/48/-1/-1/1200/340/9/0/55/-1/-1")))
        assertEquals(12, state.stats.latest(StatsRing.CPU))
        assertFalse(state.take(Frame.Text(TextKind.STATS.id, "1/2/3")))
        state.take(Frame.Text(TextKind.SESSIONS.id, "claude:busy:42:Fix"))
        state.take(Frame.Text(TextKind.LIMITS.id, "claude:300:42:1:2|claude:5h:1:1:1"))
        assertEquals(1, state.sessions.size)
        assertEquals(1, state.limits.size)
        state.forgetFeatures()
        assertEquals(0, state.stats.size)
        assertTrue(state.sessions.isEmpty() && state.limits.isEmpty() && state.permAsks.isEmpty())
    }

    @Test
    fun forgetsEveryDashboardKindWithTheLink() {
        state.take(Frame.Text(TextKind.STATS_INFO.id, "Ryzen 5 5600|16384|RTX 3060|12288|Intel Wi-Fi"))
        state.take(Frame.Text(TextKind.DISKS.id, "C:70:476:143|D:10:931:838"))
        state.take(
            Frame.Text(TextKind.SPEND.id, "claude/29499900/120000/310/800000/2100/3000000/9000/0"),
        )
        state.addPermAsk(PermAsk("a1b2c3d4e5f6", true, AgentToken.CODEX, "Bash", "ls"))
        assertEquals(2, state.disks.size)
        assertEquals(1, state.spend.size)
        assertEquals(1, state.permAsks.size)
        state.forgetFeatures()
        assertNull(state.statsInfo)
        assertTrue(state.disks.isEmpty() && state.spend.isEmpty())
        assertTrue(state.permAsks.isEmpty())
    }

    @Test
    fun theRemovedWeatherAndGitIdsAreDroppedNotErrors() {
        // 5.2.5 removed TEXT 35, the git and weather FEATURES tokens and BLOB 7; an older laptop may still send them.
        assertFalse(state.take(Frame.Text(35, "185/3/Oslo")))
        assertEquals(1, state.droppedText)
        state.take(Frame.Text(TextKind.FEATURES.id, "weather/github/gitlab/claude"))
        assertEquals(setOf(Feature.CLAUDE), state.features)
        assertNull(BlobRoutes.Lane.of(7))
    }

    @Test
    fun holdsAtMostFourApprovalsAndDropsOneTheLaptopSaysIsGone() {
        for (i in 1..5) state.addPermAsk(PermAsk("00000000000$i", true, AgentToken.CLAUDE, "Bash", "ls"))
        assertEquals(LaptopState.MAX_ASKS, state.permAsks.size)
        assertEquals("000000000002", state.permAsks.first().id)
        state.take(Frame.Text(TextKind.PERM_GONE.id, "000000000003"))
        assertEquals(listOf("000000000002", "000000000004", "000000000005"), state.permAsks.map { it.id })
    }

    @Test
    fun anApprovalWhoseGoneCameFirstIsDroppedForTheLastSixteenIds() {
        for (i in 0..LaptopState.MAX_GONE) state.take(Frame.Text(TextKind.PERM_GONE.id, gone(i)))
        state.addPermAsk(PermAsk(gone(LaptopState.MAX_GONE), true, AgentToken.CLAUDE, "Bash", "ls"))
        assertTrue(state.permAsks.isEmpty())

        // The oldest id fell out of the sixteen remembered, so it is shown again.
        state.addPermAsk(PermAsk(gone(0), true, AgentToken.CLAUDE, "Bash", "ls"))
        assertEquals(listOf("a00000000000"), state.permAsks.map { it.id })
    }

    private fun gone(i: Int) = "a" + i.toString().padStart(11, '0')

    private companion object {
        /** MacroIconChunks.ChunkBytes on the laptop. Written out, because agreeing with it is the point. */
        const val CHUNK_BYTES = 240
    }
}
