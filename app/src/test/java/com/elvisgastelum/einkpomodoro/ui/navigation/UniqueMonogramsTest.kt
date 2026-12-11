package com.elvisgastelum.einkpomodoro.ui.navigation

import com.elvisgastelum.einkpomodoro.ui.designsystem.components.monogramLetters
import org.junit.Assert.assertEquals
import org.junit.Test

class UniqueMonogramsTest {

    @Test
    fun englishHomeLabelsGetUniqueMonograms() {
        val labels = listOf(
            "Start", "Pause", "Resume", "Skip", "Reset", "Labels", "Stats", "Settings", "Clean screen",
        )
        assertEquals(
            listOf("St", "Pa", "Re", "Sk", "Rs", "La", "Sa", "Se", monogramLetters("Clean screen")),
            uniqueMonograms(labels),
        )
    }

    @Test
    fun spanishHomeLabelsGetUniqueMonograms() {
        val labels = listOf(
            "Iniciar", "Pausar", "Reanudar", "Saltar", "Reiniciar", "Etiquetas", "Estadísticas",
            "Ajustes", "Limpiar pantalla",
        )
        val monograms = uniqueMonograms(labels)
        assertEquals(9, monograms.size)
        assertEquals(9, monograms.map { it.lowercase() }.toSet().size)
    }

    @Test
    fun labelsWithoutCollisionsKeepThePlainMonogram() {
        val labels = listOf("Asana", "Calendar", "Deep work")
        assertEquals(labels.map { monogramLetters(it) }, uniqueMonograms(labels))
    }

    @Test
    fun collisionWithNoHelpfulLaterLetterKeepsThePlainMonogram() {
        // "Aa" and "Aaa" both start as "Aa"; every later letter of "Aaa" is an "a", so none helps.
        assertEquals(listOf("Aa", "Aa"), uniqueMonograms(listOf("Aa", "Aaa")))
    }

    @Test
    fun comparisonIgnoresCase() {
        assertEquals(listOf("Ab", "Ac"), uniqueMonograms(listOf("Abe", "abc")))
    }
}
