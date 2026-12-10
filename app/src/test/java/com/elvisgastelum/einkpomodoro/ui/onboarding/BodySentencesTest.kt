package com.elvisgastelum.einkpomodoro.ui.onboarding

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class BodySentencesTest {
    @Test
    fun splitsABatteryLikeBodyIntoTrimmedSentences() {
        val text = "This opens the list. Choose All apps, then App, then Don't optimize " +
            "(or Unrestricted), so timers keep running."
        assertEquals(
            listOf(
                "This opens the list.",
                "Choose All apps, then App, then Don't optimize (or Unrestricted), so timers keep running.",
            ),
            bodySentences(text, Locale.ENGLISH),
        )
    }

    @Test
    fun aSingleSentenceReturnsOneItem() {
        val text = "Allow notifications so the timer can alert you."
        assertEquals(listOf(text), bodySentences(text, Locale.ENGLISH))
    }
}
