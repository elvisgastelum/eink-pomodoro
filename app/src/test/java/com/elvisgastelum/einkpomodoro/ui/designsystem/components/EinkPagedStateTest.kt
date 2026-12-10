package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EinkPagedStateTest {

    @Test
    fun paginateWithNoRowsGivesOnePage() {
        assertArrayEquals(intArrayOf(0), paginate(intArrayOf(), booleanArrayOf(), 300, 0))
    }

    @Test
    fun paginateWhenEverythingFitsGivesOnePage() {
        val result = paginate(intArrayOf(100, 100), booleanArrayOf(true, false), 300, 0)
        assertArrayEquals(intArrayOf(0), result)
    }

    @Test
    fun paginateBreaksAtRowBoundary() {
        val result = paginate(intArrayOf(100, 100, 100), booleanArrayOf(true, false, false), 250, 0)
        assertArrayEquals(intArrayOf(0, 2), result)
    }

    @Test
    fun paginateCountsSpacingOnlyBetweenRowsOnTheSamePage() {
        val flags = booleanArrayOf(true, false)
        assertArrayEquals(intArrayOf(0), paginate(intArrayOf(100, 100), flags, 250, 50))
        assertArrayEquals(intArrayOf(0, 1), paginate(intArrayOf(100, 100), flags, 250, 60))
    }

    @Test
    fun paginateStartsNewPageAtSectionStart() {
        val result = paginate(intArrayOf(10, 10, 10), booleanArrayOf(true, false, true), 300, 0)
        assertArrayEquals(intArrayOf(0, 2), result)
    }

    @Test
    fun paginateSectionStartOnEmptyPageAddsNoBlankPage() {
        assertArrayEquals(intArrayOf(0), paginate(intArrayOf(10), booleanArrayOf(true), 300, 0))
    }

    @Test
    fun paginateGivesEveryOneRowSectionItsOwnPage() {
        val result = paginate(intArrayOf(10, 10, 10), booleanArrayOf(true, true, true), 300, 0)
        assertArrayEquals(intArrayOf(0, 1, 2), result)
    }

    @Test
    fun paginateGivesATallRowItsOwnPage() {
        val result = paginate(intArrayOf(50, 400, 50), booleanArrayOf(true, false, false), 300, 0)
        assertArrayEquals(intArrayOf(0, 1, 2), result)
    }

    @Test
    fun paginateAllZeroHeightSectionAddsNoPage() {
        val result = paginate(
            intArrayOf(10, 0, 0, 10),
            booleanArrayOf(true, true, false, true),
            300,
            0,
        )
        assertArrayEquals(intArrayOf(0, 3), result)
        val onlyZero = paginate(intArrayOf(10, 0), booleanArrayOf(true, true), 300, 0)
        assertArrayEquals(intArrayOf(0), onlyZero)
    }

    @Test
    fun paginateZeroHeightFirstRowStillLetsTheSectionStartANewPage() {
        val result = paginate(intArrayOf(10, 0, 10), booleanArrayOf(true, true, false), 300, 0)
        assertArrayEquals(intArrayOf(0, 1), result)
    }

    @Test
    fun paginateLeadingZeroHeightRowsStartTheirSectionsPage() {
        val result = paginate(
            intArrayOf(100, 0, 0, 100),
            booleanArrayOf(true, true, false, false),
            1000,
            0,
        )
        assertArrayEquals(intArrayOf(0, 1), result)
    }

    @Test
    fun paginateZeroHeightRowsAddNoSpacing() {
        val result = paginate(intArrayOf(100, 0, 100), booleanArrayOf(true, false, false), 250, 50)
        assertArrayEquals(intArrayOf(0), result)
    }

    @Test
    fun pageContainingFindsTheLastPageStartingAtOrBeforeTheRow() {
        val starts = intArrayOf(0, 3, 6)
        assertEquals(0, pageContaining(starts, -1))
        assertEquals(0, pageContaining(starts, 0))
        assertEquals(0, pageContaining(starts, 2))
        assertEquals(1, pageContaining(starts, 3))
        assertEquals(1, pageContaining(starts, 5))
        assertEquals(2, pageContaining(starts, 6))
        assertEquals(2, pageContaining(starts, 99))
    }

    @Test
    fun railWindowShowsAllPagesWhenTheyFit() {
        assertEquals(0..4, railWindow(5, 0, 10))
    }

    @Test
    fun railWindowAtTheStartAnchorsToTheFirstPage() {
        assertEquals(0..4, railWindow(20, 0, 5))
    }

    @Test
    fun railWindowIsCentredOnTheCurrentPage() {
        assertEquals(8..12, railWindow(20, 10, 5))
    }

    @Test
    fun railWindowAtTheEndAnchorsToTheLastPage() {
        assertEquals(15..19, railWindow(20, 19, 5))
    }

    @Test
    fun railWindowWithNoRoomShowsOnlyTheCurrentPage() {
        assertEquals(7..7, railWindow(20, 7, 0))
    }

    @Test
    fun firstLayoutClampsAnOutOfRangeInitialPage() {
        val state = EinkPagedState(initialPage = 5)
        assertEquals(2, state.applyPagination(intArrayOf(0, 2, 4), List(5) { it }))
        assertEquals(2, state.currentPage)
        assertEquals(3, state.pageCount)
    }

    @Test
    fun sameStartsKeepThePage() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 2, 4), List(5) { it })
        state.goToPage(1)
        assertEquals(1, state.applyPagination(intArrayOf(0, 2, 4), List(5) { it }))
        assertEquals(1, state.currentPage)
    }

    @Test
    fun shrinkingRemapsToThePageHoldingTheAnchorRow() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 4, 8), List(9) { it })
        state.goToPage(1)
        assertEquals(2, state.applyPagination(intArrayOf(0, 2, 4, 6, 8, 10), List(11) { it }))
        assertEquals(2, state.currentPage)
        assertEquals(6, state.pageCount)
    }

    @Test
    fun growingRemapsToThePageHoldingTheAnchorRow() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 2, 4, 6), List(7) { it })
        state.goToPage(3)
        assertEquals(1, state.applyPagination(intArrayOf(0, 4, 8), List(9) { it }))
        assertEquals(1, state.currentPage)
        assertEquals(3, state.pageCount)
    }

    @Test
    fun nextAndPreviousMoveByOneAndStopAtTheBounds() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 2, 4), List(5) { it })
        assertFalse(state.previousPage())
        assertEquals(0, state.currentPage)
        assertTrue(state.nextPage())
        assertTrue(state.nextPage())
        assertEquals(2, state.currentPage)
        assertFalse(state.nextPage())
        assertEquals(2, state.currentPage)
        assertTrue(state.previousPage())
        assertEquals(1, state.currentPage)
    }

    @Test
    fun goToPageClampsBothWays() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 2, 4), List(5) { it })
        state.goToPage(99)
        assertEquals(2, state.currentPage)
        state.goToPage(-3)
        assertEquals(0, state.currentPage)
    }

    @Test
    fun insertingARowBeforeTheAnchorKeepsTheAnchorRowsPage() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 3), listOf(0, 1, 2, 3, 4, 5))
        state.goToPage(1)
        val page = state.applyPagination(intArrayOf(0, 4), listOf(0, 1, 2, 99, 3, 4, 5))
        assertEquals(1, page)
        assertEquals(1, state.currentPage)
    }

    @Test
    fun removingTheAnchorRowFallsBackToItsIndex() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 3, 6), List(9) { it })
        state.goToPage(2)
        val page = state.applyPagination(intArrayOf(0, 3, 5), (0..8).filter { it != 6 })
        assertEquals(2, page)
    }

    private fun roundTrip(state: EinkPagedState): EinkPagedState {
        val saved = with(EinkPagedState.Saver) { SaverScope { true }.save(state) }
        return EinkPagedState.Saver.restore(saved!!)!!
    }

    @Test
    fun restoredStateShowsThePageHoldingTheSavedRowAfterAHeightChange() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 3, 6), List(9) { it })
        state.goToPage(2)
        val restored = roundTrip(state)
        assertEquals(3, restored.applyPagination(intArrayOf(0, 2, 4, 6, 8), List(9) { it }))
        assertEquals(3, restored.currentPage)
    }

    @Test
    fun restoredStateWaitsForRowsThatHaveNotLoadedYet() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 3, 6), List(9) { it })
        state.goToPage(2)
        val restored = roundTrip(state)
        assertEquals(0, restored.applyPagination(intArrayOf(0), emptyList()))
        assertEquals(2, restored.applyPagination(intArrayOf(0, 3, 6), List(9) { it }))
        assertEquals(2, restored.currentPage)
    }

    @Test
    fun aUserPageChangeCancelsThePendingRestoredAnchor() {
        val state = EinkPagedState()
        state.applyPagination(intArrayOf(0, 3, 6), List(9) { it })
        state.goToPage(2)
        val restored = roundTrip(state)
        restored.applyPagination(intArrayOf(0, 3), List(5) { it })
        restored.goToPage(1)
        assertEquals(1, restored.applyPagination(intArrayOf(0, 3, 6), List(9) { it }))
    }

    @Test
    fun saverRoundTripRestoresTheCurrentPage() {
        val state = EinkPagedState(initialPage = 3)
        val scope = SaverScope { true }
        val saved = with(EinkPagedState.Saver) { scope.save(state) }
        assertNotNull(saved)
        val restored = EinkPagedState.Saver.restore(saved!!)
        assertNotNull(restored)
        assertEquals(3, restored!!.currentPage)
    }
}
