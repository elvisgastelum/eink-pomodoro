package com.elvisgastelum.einkpomodoro.ui.timer

import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelSelectionTest {

    private val active = listOf(
        LabelEntity(id = 1, uuid = "a", name = "A", createdAt = 1L),
        LabelEntity(id = 2, uuid = "b", name = "B", createdAt = 2L),
    )

    @Test
    fun defaultIsUsedWhenItIsActive() {
        assertEquals(2L, resolveSelection(picked = PICK_UNSET, defaultLabelId = 2L, active = active))
    }

    @Test
    fun archivedOrMissingDefaultFallsBackToNone() {
        assertNull(resolveSelection(PICK_UNSET, defaultLabelId = 9L, active = active))
        assertNull(resolveSelection(PICK_UNSET, defaultLabelId = null, active = active))
    }

    @Test
    fun userPickOverridesTheDefault() {
        assertEquals(1L, resolveSelection(picked = 1L, defaultLabelId = 2L, active = active))
        assertNull(resolveSelection(picked = PICK_NONE, defaultLabelId = 2L, active = active))
    }

    @Test
    fun pickedLabelThatDisappearsFallsBackToNone() {
        assertNull(resolveSelection(picked = 1L, defaultLabelId = 2L, active = active.drop(1)))
    }

    @Test
    fun choiceMapsNullToNone() {
        assertEquals(LabelChoice.None, choiceFor(null))
        assertEquals(LabelChoice.Chosen(3L), choiceFor(3L))
    }
}
