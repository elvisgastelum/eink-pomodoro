package com.elvisgastelum.einkpomodoro.ui.labels

import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelOrderTest {

    private fun label(id: Long, name: String) = LabelEntity(id = id, uuid = "u$id", name = name, createdAt = id)

    /** Labels created in the order of [names], as the repository lists them. */
    private fun created(vararg names: String): List<LabelEntity> =
        names.mapIndexed { index, name -> label(index + 1L, name) }

    private fun sortedNames(vararg names: String): List<String> =
        sortedByName(created(*names)).map { it.name }

    @Test
    fun sortsAToZIgnoringCase() {
        assertEquals(
            listOf("apple", "banana", "Cherry", "Date"),
            sortedNames("banana", "Cherry", "apple", "Date"),
        )
    }

    @Test
    fun accentedLettersSortWithTheirBaseLetter() {
        assertEquals(
            listOf("Ábaco", "Ant", "Eat", "Éclair"),
            sortedNames("Eat", "Éclair", "Ant", "Ábaco"),
        )
        assertEquals("E", labelLetter("Éclair"))
        assertEquals("A", labelLetter("ábaco"))
    }

    @Test
    fun nTildeIsItsOwnLetterRightAfterN() {
        assertEquals(
            listOf("Anz", "año", "Nube", "Ñandú", "Oro"),
            sortedNames("Ñandú", "Oro", "Nube", "año", "Anz"),
        )
        assertEquals("Ñ", labelLetter("ñandú"))
        assertEquals("N", labelLetter("Nube"))
    }

    @Test
    fun digitsSymbolsAndOtherScriptsComeAfterZUnderHash() {
        assertEquals(
            listOf("Alpha", "Zen", "#focus", "25 min", "Ωmega", "📚 Reading"),
            sortedNames("25 min", "Zen", "#focus", "Alpha", "Ωmega", "📚 Reading"),
        )
        listOf("25 min", "#focus", "Ωmega", "📚 Reading").forEach { name ->
            assertEquals(name, OTHER_LABELS_LETTER, labelLetter(name))
        }
        assertEquals("Z", labelLetter("  zen"))
    }

    @Test
    fun namesThatCompareEqualKeepCreationOrder() {
        val inOrder = listOf(label(1, "Cafe"), label(2, "café"), label(3, "CAFE"))
        assertEquals(listOf(1L, 2L, 3L), sortedByName(inOrder).map { it.id })
        val reversed = listOf(label(3, "CAFE"), label(2, "café"), label(1, "Cafe"))
        assertEquals(listOf(3L, 2L, 1L), sortedByName(reversed).map { it.id })
    }

    @Test
    fun firstLabelPerLetterPairsEachLetterWithItsFirstLabel() {
        val sorted = sortedByName(created("Echo", "apple", "Bravo", "éclair", "Alpha", "Ñu", "25"))
        val firsts = firstLabelPerLetter(sorted)
        assertEquals(listOf("A", "B", "E", "Ñ", "#"), firsts.map { it.first })
        assertEquals(listOf("Alpha", "Bravo", "Echo", "Ñu", "25"), firsts.map { it.second.name })
    }
}
