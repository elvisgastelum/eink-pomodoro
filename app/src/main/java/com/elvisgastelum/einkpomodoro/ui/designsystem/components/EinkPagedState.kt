package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * State of an [EinkPagedLayout]: the page on screen and how many pages the last layout produced.
 * Page changes are always instant, so the state holds plain integers and nothing animates.
 *
 * The layout reports its pagination through [applyPagination] during measurement. Only
 * [currentPage] survives configuration changes and process death, see [Saver].
 */
@Stable
class EinkPagedState(initialPage: Int = 0) {

    /** Zero-based page on screen. */
    var currentPage: Int by mutableIntStateOf(initialPage.coerceAtLeast(0))
        private set

    /** Pages in the last layout; 1 before the first layout and when everything fits. */
    var pageCount: Int by mutableIntStateOf(1)
        private set

    private var previousStarts: IntArray? = null

    /** Jumps instantly to [page], clamped to 0 until [pageCount]. */
    fun goToPage(page: Int) {
        val target = page.coerceIn(0, pageCount - 1)
        if (target != currentPage) currentPage = target
    }

    /** Moves to the next page; returns false (and does nothing) on the last page. */
    fun nextPage(): Boolean {
        if (currentPage >= pageCount - 1) return false
        currentPage += 1
        return true
    }

    /** Moves to the previous page; returns false (and does nothing) on the first page. */
    fun previousPage(): Boolean {
        if (currentPage <= 0) return false
        currentPage -= 1
        return true
    }

    /**
     * Called by [EinkPagedLayout] from its measure pass with the first row index of every page.
     * Returns the page to show and stores [pageCount] and [currentPage], writing each only when
     * its value changes.
     *
     * On the first layout and when the starts are unchanged, the current page is clamped into
     * range. When the starts differ (the keyboard opened, rows were added or removed, the font
     * changed), the first row of the previous page stays on screen.
     */
    internal fun applyPagination(pageStarts: IntArray): Int {
        val previous = previousStarts
        val page = if (previous == null || previous.contentEquals(pageStarts)) {
            currentPage.coerceIn(0, pageStarts.lastIndex)
        } else {
            val anchor = previous[currentPage.coerceIn(0, previous.lastIndex)]
            pageContaining(pageStarts, anchor)
        }
        previousStarts = pageStarts
        if (pageCount != pageStarts.size) pageCount = pageStarts.size
        if (currentPage != page) currentPage = page
        return page
    }

    companion object {
        /** Saves only [currentPage]. */
        val Saver: Saver<EinkPagedState, Int> = Saver(
            save = { it.currentPage },
            restore = { EinkPagedState(it) },
        )
    }
}

/** Remembers an [EinkPagedState] across configuration changes and process death. */
@Composable
fun rememberEinkPagedState(initialPage: Int = 0): EinkPagedState =
    rememberSaveable(saver = EinkPagedState.Saver) { EinkPagedState(initialPage) }

/**
 * Greedy pagination. Returns the first row index of each page; there is always at least one page,
 * so the result is `[0]` when there are no rows.
 *
 * A row flagged in [sectionStarts] begins a new page unless the current page is still empty.
 * Otherwise a row moves to a new page when it does not fit in what is left of [pageHeight] and the
 * page already holds a row. A row taller than [pageHeight] gets a page of its own. [spacing] is
 * counted only between two rows on the same page.
 */
internal fun paginate(
    rowHeights: IntArray,
    sectionStarts: BooleanArray,
    pageHeight: Int,
    spacing: Int,
): IntArray {
    val starts = mutableListOf(0)
    var rowsOnPage = 0
    var used = 0
    for (row in rowHeights.indices) {
        val height = rowHeights[row]
        val newPage = rowsOnPage > 0 &&
            (sectionStarts[row] || used + spacing + height > pageHeight)
        if (newPage) {
            starts += row
            rowsOnPage = 1
            used = height
        } else {
            used += if (rowsOnPage > 0) spacing + height else height
            rowsOnPage += 1
        }
    }
    return starts.toIntArray()
}

/** Index of the last page whose first row is at or before [row]; 0 when [row] is negative. */
internal fun pageContaining(pageStarts: IntArray, row: Int): Int {
    var page = 0
    for (index in pageStarts.indices) {
        if (pageStarts[index] <= row) page = index else break
    }
    return page
}

/**
 * Which page dots fit on the rail: all pages when [pageCount] is at most [maxDots], otherwise a
 * window of [maxDots] pages that contains [currentPage], centred on it where possible and clamped
 * to the page range. [maxDots] is coerced to at least 1.
 */
internal fun railWindow(pageCount: Int, currentPage: Int, maxDots: Int): IntRange {
    val dots = maxDots.coerceAtLeast(1)
    if (pageCount <= dots) return 0 until pageCount
    val first = (currentPage - dots / 2).coerceIn(0, pageCount - dots)
    return first until first + dots
}
