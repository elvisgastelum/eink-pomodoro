package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A screen of [EinkPagedLayout] pages with [notices] above them and optional [footer] rows under
 * them. The notices sit fixed above the pages, visible on every page, while they take at most half
 * of the height left for notices and pages; otherwise they become the first rows of the first
 * section, so they never crowd out the pages and every notice and row stays reachable by paging.
 * The footer sits fixed under the pages, never paged, while it takes at most half of the whole
 * height and still leaves room for the notices: either fixed, or, when they join the pages, each
 * no taller than a page. Otherwise its rows become the last rows of the last section, so a large
 * font on a short screen never clips a notice. The footer is decided first, so the notices share
 * what a fixed footer leaves.
 *
 * One layout pass: the footer and the notices are measured first, then each either sits fixed or
 * joins the pages, so the pages keep their height and nothing re-lays out.
 *
 * The notices and the footer are composed more than once (hidden copies that are never placed
 * measure them), so their content must be stateless and safe to run several times: no dialogs or
 * one-shot effects.
 * Fixed notices and fixed footer rows stack with no space between them, so each carries its own gap
 * (a padding, say); on the pages each one is a row like any other, [rowSpacing] apart, and a page
 * break never cuts it in half.
 *
 * ```
 * EinkPagedScaffold(
 *     modifier = Modifier.fillMaxSize(),
 *     notices = { if (failed) row("failed") { EinkBanner(message, Modifier.padding(bottom = EinkSpacing.lg)) } },
 *     footer = { row("actions") { EinkButton("Save", onClick = save) } },
 * ) {
 *     section("general") { row("title") { BasicText("General") } }
 * }
 * ```
 *
 * @param notices notice rows, declared like the rows of a section. Their keys only need to be
 *   unique among the notices.
 * @param state current page; hoist it to observe or control the page.
 * @param rowSpacing space between two rows on the same page.
 * @param footer footer rows, declared like the rows of a section; null for none. Their keys only
 *   need to be unique among the footer rows.
 * @param pagesModifier applied to the paged area (the [EinkPagedLayout]) under the notices, for
 *   example `Modifier.selectableGroup()` so [EinkChoiceOption] rows paged one per row read as one
 *   group. That group then spans every row of the pages, not only those options.
 * @param content the sections, as in [EinkPagedLayout].
 */
@Composable
fun EinkPagedScaffold(
    notices: EinkPageSectionScope.() -> Unit,
    modifier: Modifier = Modifier,
    state: EinkPagedState = rememberEinkPagedState(),
    rowSpacing: Dp = 0.dp,
    footer: (EinkPageSectionScope.() -> Unit)? = null,
    pagesModifier: Modifier = Modifier,
    content: EinkPagedLayoutScope.() -> Unit,
) {
    val noticeRows = buildSlotRows(notices, ::NoticeKey)
    val footerRows = if (footer != null) buildSlotRows(footer, ::FooterKey) else emptyList()
    val allNotices: @Composable () -> Unit = { noticeRows.forEach { it.content() } }
    val allFooter: @Composable () -> Unit = { footerRows.forEach { it.content() } }
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val anyHeight = Constraints(maxWidth = width)
        val footerHeight = if (footerRows.isEmpty()) 0 else probe(ScaffoldSlot.FooterProbe, anyHeight, allFooter)
        val noticesHeight = probe(ScaffoldSlot.NoticesProbe, anyHeight, allNotices)
        // The tallest notice as a paged row: pages leave the rail's gutter, so rows are narrower.
        fun tallestPagedNotice(): Int {
            val rowWidth = Constraints(maxWidth = (width - EinkPagedRailWidth.roundToPx()).coerceAtLeast(0))
            return subcompose(ScaffoldSlot.PagedNoticesProbe) {
                noticeRows.forEach { notice -> Box(Modifier.clearAndSetSemantics { }) { notice.content() } }
            }.maxOfOrNull { it.measure(rowWidth).height } ?: 0
        }
        // Notices fit [space] when they sit fixed in it, or each fits a page of that height.
        fun noticesFit(space: Int) = noticesHeight * 2 <= space || tallestPagedNotice() <= space
        val footerFixed = footerRows.isEmpty() ||
            (footerHeight * 2 <= constraints.maxHeight && noticesFit(constraints.maxHeight - footerHeight))
        val fixedFooter = if (footerFixed && footerHeight > 0) {
            subcompose(ScaffoldSlot.Footer) { Column { allFooter() } }.map { it.measure(anyHeight) }
        } else {
            emptyList()
        }
        val pagedFooter = if (footerFixed) emptyList() else footerRows
        val available = (constraints.maxHeight - fixedFooter.sumOf { it.height }).coerceAtLeast(0)
        val noticesFixed = noticesHeight * 2 <= available
        val fixedNotices = if (noticesFixed && noticesHeight > 0) {
            subcompose(ScaffoldSlot.Notices) { Column { allNotices() } }.map { it.measure(anyHeight) }
        } else {
            emptyList()
        }
        val pagedNotices = if (noticesFixed) emptyList() else noticeRows
        // The placed copy's height, so the footer stays on screen even if it ever differs from the
        // probe; never below 0.
        val pagesHeight = (available - fixedNotices.sumOf { it.height }).coerceAtLeast(0)
        val pages = subcompose(ScaffoldSlot.Pages) {
            EinkPagedLayout(modifier = Modifier.fillMaxSize().then(pagesModifier), state = state, rowSpacing = rowSpacing) {
                val scope = PagedSlotsScope(pagedNotices, pagedFooter)
                scope.content()
                scope.addTo(this)
            }
        }.map { it.measure(Constraints.fixed(width, pagesHeight)) }
        layout(width, constraints.maxHeight) {
            var y = 0
            fixedNotices.forEach { it.placeRelative(0, y); y += it.height }
            pages.forEach { it.placeRelative(0, y); y += it.height }
            fixedFooter.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}

private enum class ScaffoldSlot { FooterProbe, Footer, NoticesProbe, PagedNoticesProbe, Notices, Pages }

/** Measures [content] in a copy that is never placed and hidden from semantics; returns its height. */
private fun SubcomposeMeasureScope.probe(
    slot: ScaffoldSlot,
    constraints: Constraints,
    content: @Composable () -> Unit,
): Int = subcompose(slot) { Column(Modifier.clearAndSetSemantics { }) { content() } }
    .sumOf { it.measure(constraints).height }

/** A notice row's key; a private type so it can never equal a key of the section it joins. */
private data class NoticeKey(val key: Any)

/** A footer row's key; a private type so it can never equal a key of the section it joins. */
private data class FooterKey(val key: Any)

/** Default notice or footer key by position; a private type so it can never equal a caller key. */
private data class SlotPosition(val index: Int)

/** Section key of the notices and footer when the content declares no section of its own. */
private object SlotsSectionKey

private class SlotRow(val key: Any, val content: @Composable () -> Unit)

/**
 * Collects notice or footer rows the way a section collects its rows; keys default to the position
 * and are wrapped by [wrap] so they never equal a key of the section they may join.
 */
private fun buildSlotRows(rows: EinkPageSectionScope.() -> Unit, wrap: (Any) -> Any): List<SlotRow> {
    val collected = mutableListOf<SlotRow>()
    val scope = object : EinkPageSectionScope {
        override fun row(key: Any?, content: @Composable () -> Unit) {
            collected += SlotRow(wrap(key ?: SlotPosition(collected.size)), content)
        }

        override fun <T> rows(items: List<T>, key: ((T) -> Any)?, content: @Composable (T) -> Unit) {
            items.forEach { item -> row(key?.invoke(item)) { content(item) } }
        }
    }
    scope.rows()
    return collected
}

/**
 * Records the content's sections, then passes them to the pages with [notices] first in the first
 * section and [footer] last in the last one.
 */
private class PagedSlotsScope(
    private val notices: List<SlotRow>,
    private val footer: List<SlotRow>,
) : EinkPagedLayoutScope {
    private val sections = mutableListOf<Pair<Any?, EinkPageSectionScope.() -> Unit>>()

    override fun section(key: Any?, content: EinkPageSectionScope.() -> Unit) {
        sections += key to content
    }

    /** Adds the recorded sections to [pages]; the slot rows get a section of their own when there is none. */
    fun addTo(pages: EinkPagedLayoutScope) {
        if (sections.isEmpty() && (notices.isNotEmpty() || footer.isNotEmpty())) sections += SlotsSectionKey to {}
        // Locals: the section lambdas can't reach this scope's members past the DSL marker.
        val first = notices
        val last = footer
        val lastIndex = sections.lastIndex
        sections.forEachIndexed { index, (key, content) ->
            pages.section(key) {
                if (index == 0) first.forEach { row(it.key, it.content) }
                content()
                if (index == lastIndex) last.forEach { row(it.key, it.content) }
            }
        }
    }
}
