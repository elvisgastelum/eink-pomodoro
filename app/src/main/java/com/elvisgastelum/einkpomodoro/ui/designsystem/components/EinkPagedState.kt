package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * State of an [EinkPagedLayout]: the page on screen and how many pages the last layout produced.
 * Page changes are always instant, so the state holds plain integers and nothing animates.
 *
 * The layout reports its pagination through [applyPagination] during measurement. The current page
 * survives configuration changes and process death as the row it starts with, see [Saver].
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
    private var previousKeys: List<Any>? = null

    /**
     * Row index restored from [Saver] that has not been resolved to a page yet, or -1. It waits
     * until enough rows exist, because screens often load their rows after the first layout.
     */
    private var restoredAnchorRow = -1

    /**
     * Row key of the row holding focus, kept by [EinkPagedLayout]. A plain field, not snapshot
     * state: it is only read while re-paginating.
     */
    internal var focusedRowKey: Any? = null

    /** Jumps instantly to [page], clamped to 0 until [pageCount]. */
    fun goToPage(page: Int) {
        restoredAnchorRow = -1
        val target = page.coerceIn(0, pageCount - 1)
        if (target != currentPage) currentPage = target
    }

    /** Moves to the next page; returns false (and does nothing) on the last page. */
    fun nextPage(): Boolean {
        restoredAnchorRow = -1
        if (currentPage >= pageCount - 1) return false
        currentPage += 1
        return true
    }

    /** Moves to the previous page; returns false (and does nothing) on the first page. */
    fun previousPage(): Boolean {
        restoredAnchorRow = -1
        if (currentPage <= 0) return false
        currentPage -= 1
        return true
    }

    /**
     * Called by [EinkPagedLayout] from its measure pass with the first row index of every page and
     * the key of every row in order. Returns the page to show and stores [pageCount] and
     * [currentPage], writing each only when its value changes.
     *
     * On the first layout and when neither the starts nor the keys changed, the current page is
     * clamped into range. Otherwise (the keyboard opened, rows were added or removed, the font
     * changed) the anchor row stays on screen, found again by its key so rows inserted before it
     * do not move the user. The anchor is the focused row when it was on the current page, else
     * the first row of the current page; when its key is gone its previous index is used.
     *
     * A row restored by [Saver] is resolved once [rowKeys] has more rows than its index; until
     * then page 0 shows and the restore stays pending. A user page change cancels it.
     */
    internal fun applyPagination(pageStarts: IntArray, rowKeys: List<Any>): Int {
        val previous = previousStarts
        val keys = previousKeys
        val page = if (restoredAnchorRow >= 0) {
            if (rowKeys.size > restoredAnchorRow) {
                val resolved = pageContaining(pageStarts, restoredAnchorRow)
                restoredAnchorRow = -1
                resolved
            } else {
                0
            }
        } else if (previous == null || keys == null ||
            (previous.contentEquals(pageStarts) && keys == rowKeys)
        ) {
            currentPage.coerceIn(0, pageStarts.lastIndex)
        } else {
            val shown = currentPage.coerceIn(0, previous.lastIndex)
            val first = previous[shown]
            val end = if (shown + 1 < previous.size) previous[shown + 1] else keys.size
            val focused = focusedRowKey?.let { keys.indexOf(it) } ?: -1
            val oldIndex = if (focused in first until end) focused else first
            val anchorKey = keys.getOrNull(oldIndex)
            val newIndex = anchorKey?.let { rowKeys.indexOf(it) }?.takeIf { it >= 0 } ?: oldIndex
            pageContaining(pageStarts, newIndex)
        }
        previousStarts = pageStarts
        previousKeys = rowKeys
        if (pageCount != pageStarts.size) pageCount = pageStarts.size
        if (currentPage != page) currentPage = page
        return page
    }

    /** First row of the current page in the last layout, the pending restored row, or -1. */
    private fun anchorRowToSave(): Int {
        if (restoredAnchorRow >= 0) return restoredAnchorRow
        val starts = previousStarts ?: return -1
        return starts[currentPage.coerceIn(0, starts.lastIndex)]
    }

    companion object {
        /**
         * Saves the current page and the row it starts with. The row is saved so that a restore
         * after a rotation or font change, when the pages differ, still shows the same content.
         */
        val Saver: Saver<EinkPagedState, Any> = listSaver(
            save = { listOf(it.currentPage, it.anchorRowToSave()) },
            restore = { saved ->
                val anchorRow = saved[1]
                if (anchorRow >= 0) {
                    EinkPagedState(saved[0]).also { it.restoredAnchorRow = anchorRow }
                } else {
                    EinkPagedState(saved[0])
                }
            },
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
 * A page is empty until it holds a row with a height above 0. A row flagged in [sectionStarts]
 * sets a pending break at its own index, so the break starts at the section's first row even when
 * that row has no height. It applies to the section's first row with a height above 0, and only
 * when the current page is not empty; the new page then starts at the flagged row, which keeps
 * the section's leading rows with it. Otherwise a row moves to a new page when it does not fit in
 * what is left of [pageHeight] and the page is not empty. A row taller than [pageHeight] gets a
 * page of its own. [spacing] is counted only between two rows with a height above 0 on the same
 * page. Rows with no height never break a page and take no spacing, so a section that draws
 * nothing adds no blank page.
 */
internal fun paginate(
    rowHeights: IntArray,
    sectionStarts: BooleanArray,
    pageHeight: Int,
    spacing: Int,
): IntArray {
    val starts = mutableListOf(0)
    var pageEmpty = true
    var pendingBreakRow = -1
    var used = 0
    for (row in rowHeights.indices) {
        if (sectionStarts[row]) pendingBreakRow = row
        val height = rowHeights[row]
        if (height <= 0) continue
        if (!pageEmpty && pendingBreakRow >= 0) {
            starts += pendingBreakRow
            used = height
        } else if (!pageEmpty && used + spacing + height > pageHeight) {
            starts += row
            used = height
        } else {
            used += if (pageEmpty) height else spacing + height
        }
        pageEmpty = false
        pendingBreakRow = -1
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
