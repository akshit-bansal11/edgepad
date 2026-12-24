package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTidyTest {
    @Test
    fun spokenMarksBecomeMarks() {
        assertEquals("Hello, how are you?", SpeechTidy.tidy("hello comma how are you question mark"))
    }

    @Test
    fun plainTextIsCapitalisedAndEndsInAFullStop() {
        assertEquals("This is a test.", SpeechTidy.tidy("this is a test"))
    }

    @Test
    fun newLineStartsACapitalisedLine() {
        assertEquals("One\nTwo.", SpeechTidy.tidy("one new line two"))
    }

    @Test
    fun fullStopIsReplacedEverywhere() {
        assertEquals("The. Is here.", SpeechTidy.tidy("the full stop is here"))
    }

    @Test
    fun aTextAlreadyEndingInAMarkGetsNoFullStop() {
        assertEquals("Why?", SpeechTidy.tidy("why question mark"))
    }

    @Test
    fun onlyALatinLetterGetsTheFullStop() {
        assertEquals("नमस्ते", SpeechTidy.tidy("नमस्ते"))
        assertEquals("你好。", SpeechTidy.tidy("你好。"))
        assertEquals("مرحبا؟", SpeechTidy.tidy("مرحبا؟"))
        assertEquals("Café.", SpeechTidy.tidy("café"))
    }

    @Test
    fun blankStaysBlank() {
        assertEquals("", SpeechTidy.tidy("   "))
    }

    @Test
    fun theLetterAfterASpokenFullStopIsCapitalised() {
        assertEquals("Good morning. How are you.", SpeechTidy.tidy("good morning full stop how are you"))
    }

    @Test
    fun aMarkInsideAWordIsLeftAlone() {
        assertEquals("Periodic table.", SpeechTidy.tidy("periodic table"))
    }

    @Test
    fun theWordPeriodIsNotAMark() {
        assertEquals("A period of time.", SpeechTidy.tidy("a period of time"))
    }

    @Test
    fun aTextTheRecogniserPunctuatedIsLeftAsItIs() {
        val heard = "Hello, how are you? I am fine. Great! Wait…"
        assertEquals(heard, SpeechTidy.tidy(heard))
    }

    @Test
    fun aSpokenMarkBesideAnAddedOneIsNotDoubled() {
        assertEquals("Hello, friend.", SpeechTidy.tidy("Hello, comma friend."))
        assertEquals("How are you?", SpeechTidy.tidy("How are you. Question mark."))
        assertEquals("Done.\nNext.", SpeechTidy.tidy("done. new line next"))
    }
}
