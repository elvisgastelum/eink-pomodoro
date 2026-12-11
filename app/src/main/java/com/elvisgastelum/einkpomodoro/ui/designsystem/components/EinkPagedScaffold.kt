package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A screen of [EinkPagedLayout] pages with [notices] above them and an optional fixed [footer]
 * under them. The notices sit fixed above the pages, visible on every page, while they take at most
 * half of the height left for notices and pages; otherwise they become the first rows of the first
 * section, so they never crowd out the pages and every notice and row stays reachable by paging.
 * The footer is never paged.
 *
 * One layout pass: the footer and the notices are measured first, then the notices either sit
 * fixed above the pages or join the first section, so the pages keep their height and nothing
 * re-lays out.
 *
 * The notices are composed twice (a hidden copy that is never placed measures them), so their
 * content must be stateless and safe to run twice: no dialogs or one-shot effects. Fixed notices
 * stack with no space between them, so each notice carries its own gap (a bottom padding, say); on
 * the pages each notice row is a row like any other, [rowSpacing] apart, and a page break never
 * cuts it in half.
 *
 * ```
 * EinkPagedScaffold(
 *     modifier = Modifier.fillMaxSize(),
 *     notices = { if (failed) row("failed") { EinkBanner(message, Modifier.padding(bottom = EinkSpacing.lg)) } },
 * ) {
 *     section("general") { row("title") { BasicText("General") } }
 * }
 * ```
 *
 * @param notices notice rows, declared like the rows of a section. Their keys only need to be
 *   unique among the notices.
 * @param state current page; hoist it to observe or control the page.
 * @param rowSpacing space between two rows on the same page.
 * @param footer fixed content under the pages; null for none.
 * @param content the sections, as in [EinkPagedLayout].
 */
@Composable
fun EinkPagedScaffold(
    notices: EinkPageSectionScope.() -> Unit,
    modifier: Modifier = Modifier,
    state: EinkPagedState = rememberEinkPagedState(),
    rowSpacing: Dp = 0.dp,
    footer: (@Composable () -> Unit)? = null,
    content: EinkPagedLayoutScope.() -> Unit,
) {
    val noticeRows = buildNoticeRows(notices)
    val allNotices: @Composable () -> Unit = { noticeRows.forEach { it.content() } }
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val anyHeight = Constraints(maxWidth = width)
        val footerPlaceables = if (footer != null) {
            subcompose(ScaffoldSlot.Footer) { Box { footer() } }.map { it.measure(anyHeight) }
        } else {
            emptyList()
        }
        val available = (constraints.maxHeight - footerPlaceables.sumOf { it.height }).coerceAtLeast(0)
        // The probe only measures: it is never placed and hidden from semantics.
        val noticesHeight = subcompose(ScaffoldSlot.NoticesProbe) {
            Column(Modifier.clearAndSetSemantics { }) { allNotices() }
        }.sumOf { it.measure(anyHeight).height }
        val fixed = noticesHeight * 2 <= available
        val fixedNotices = if (fixed && noticesHeight > 0) {
            subcompose(ScaffoldSlot.Notices) { Column { allNotices() } }.map { it.measure(anyHeight) }
        } else {
            emptyList()
        }
        val pagedNotices = if (fixed) emptyList() else noticeRows
        // The placed copy's height, so the footer stays on screen even if it ever differs from the
        // probe; never below 0.
        val pagesHeight = (available - fixedNotices.sumOf { it.height }).coerceAtLeast(0)
        val pages = subcompose(ScaffoldSlot.Pages) {
            EinkPagedLayout(modifier = Modifier.fillMaxSize(), state = state, rowSpacing = rowSpacing) {
                val scope = NoticesFirstScope(this, pagedNotices)
                scope.content()
                scope.addPendingNotices()
            }
        }.map { it.measure(Constraints.fixed(width, pagesHeight)) }
        layout(width, constraints.maxHeight) {
            var y = 0
            fixedNotices.forEach { it.placeRelative(0, y); y += it.height }
            pages.forEach { it.placeRelative(0, y); y += it.height }
            footerPlaceables.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}

private enum class ScaffoldSlot { Footer, NoticesProbe, Notices, Pages }

/** A notice row's key; a private type so it can never equal a key of the section it joins. */
private data class NoticeKey(val key: Any)

/** Default notice key by position; a private type so it can never equal a caller key. */
private data class NoticePosition(val index: Int)

/** Section key of the notices when the content declares no section of its own. */
private object NoticesSectionKey

private class NoticeRow(val key: NoticeKey, val content: @Composable () -> Unit)

/** Collects the notice rows the way a section collects its rows; keys default to the position. */
private fun buildNoticeRows(notices: EinkPageSectionScope.() -> Unit): List<NoticeRow> {
    val rows = mutableListOf<NoticeRow>()
    val scope = object : EinkPageSectionScope {
        override fun row(key: Any?, content: @Composable () -> Unit) {
            rows += NoticeRow(NoticeKey(key ?: NoticePosition(rows.size)), content)
        }

        override fun <T> rows(items: List<T>, key: ((T) -> Any)?, content: @Composable (T) -> Unit) {
            items.forEach { item -> row(key?.invoke(item)) { content(item) } }
        }
    }
    scope.notices()
    return rows
}

/** Passes sections through to [pages], putting [notices] first in the first one. */
private class NoticesFirstScope(
    private val pages: EinkPagedLayoutScope,
    private var notices: List<NoticeRow>,
) : EinkPagedLayoutScope {
    override fun section(key: Any?, content: EinkPageSectionScope.() -> Unit) {
        val first = notices
        notices = emptyList()
        pages.section(key) {
            first.forEach { notice -> row(notice.key, notice.content) }
            content()
        }
    }

    /** Gives the notices a section of their own when the content declared none. */
    fun addPendingNotices() {
        if (notices.isNotEmpty()) section(NoticesSectionKey) {}
    }
}
