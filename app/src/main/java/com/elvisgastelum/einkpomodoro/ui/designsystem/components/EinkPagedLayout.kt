package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize

/**
 * Width [EinkPagedLayout] keeps for the page rail at the end of its rows, whether the rail shows or
 * not; a layout that measures rows for it ahead of time uses the same width.
 */
internal val EinkPagedRailWidth: Dp = EinkSize.minTouchTarget

/** Marks the paged layout DSL so inner scopes cannot call outer scope functions. */
@DslMarker
annotation class EinkPagedLayoutDsl

/** Scope of [EinkPagedLayout] content: a list of sections. */
@EinkPagedLayoutDsl
interface EinkPagedLayoutScope {
    /**
     * Adds a section. Every section starts on a new page; rows that don't fit flow onto extra
     * pages. Empty sections add no page. [key] identifies the section and must be unique.
     */
    fun section(key: Any? = null, content: EinkPageSectionScope.() -> Unit)
}

/** Scope of one section of [EinkPagedLayout]: a list of rows. */
@EinkPagedLayoutDsl
interface EinkPageSectionScope {
    /** Adds one row. A row is never split across pages. [key] must be unique within the section. */
    fun row(key: Any? = null, content: @Composable () -> Unit)

    /** Adds one row per item. [key] maps an item to its unique row key. */
    fun <T> rows(items: List<T>, key: ((T) -> Any)? = null, content: @Composable (T) -> Unit)
}

/**
 * Container that paginates instead of scrolling: it splits its content into pages that fit the
 * available height and shows one page at a time. Fits onboarding steps, labels (pages re-measure
 * when the keyboard shrinks the height) and stats sections; settings and the timer home use it
 * through [EinkPagedScaffold], which adds notices above the pages and a footer under them.
 *
 * Rules:
 * - Every [EinkPagedLayoutScope.section] starts a new page; rows of a section that don't fit flow
 *   onto extra pages.
 * - Rows are separate composables and a page break never cuts a row in half. A row taller than the
 *   page gets a page of its own and is clipped.
 * - Pages change by rail taps, vertical swipes (finger up shows the next page), the volume keys
 *   (through [LocalEinkPageKeyRouter]) and the page up/down accessibility actions, always
 *   instantly: no animation, fling or transition.
 * - A dot rail shows on the end side only when there are 2+ pages. Its 48 dp gutter is always
 *   reserved, so page breaks don't move when the rail appears.
 * - With [letters], a letter rail (48 dp wide, one 48 dp button per letter) shows just inside the
 *   dot rail; tapping a letter jumps instantly to the page holding its row. It shows only when the
 *   rows need 2+ pages without it, at least three letters (or all, when fewer) fit the height, and
 *   moving the rows over for it cuts no row that fit a page before; otherwise the rows keep its
 *   width. When more letters exist than fit, the rail shows a window of them that always holds the
 *   letters just before and just after the current page, so taps on its ends reach every letter.
 * - When the available height changes (for example the keyboard opens), the page that holds the
 *   previous page's first row is shown, found again by its key so rows added before it do not
 *   move the user. While a row holds focus (a text field, say) the page holding it stays on screen
 *   instead.
 * - The layout shrinks for the on-screen keyboard only if the caller applies `Modifier.imePadding()`
 *   above it (the app is edge-to-edge, so the window does not resize by itself).
 *
 * Constraints: the layout needs a bounded width and height. Give it `Modifier.weight(1f)` under
 * fixed content or `Modifier.fillMaxSize()`, and never place it inside `verticalScroll`; otherwise
 * it throws. Section and row keys must be unique, like in a lazy list; without a key the position
 * is used. The layout is as wide as the maximum width. With two or more pages it is as tall as
 * the maximum height; with one page it is only as tall as its rows when the minimum height
 * allows (for example `Modifier.weight(1f, fill = false)` in a dialog that wraps its content).
 *
 * ```
 * Column(Modifier.fillMaxSize()) {
 *     EinkBanner(...) // fixed content above the pages
 *     EinkPagedLayout(Modifier.weight(1f)) {
 *         section("today") {
 *             row { BasicText("Today") }
 *             rows(items, key = { it.id }) { item -> ItemRow(item) }
 *         }
 *         section("week") { row { WeekSummary() } }
 *     }
 * }
 * ```
 *
 * @param state current page; hoist it to observe or control the page.
 * @param rowSpacing space between two rows on the same page.
 * @param horizontalAlignment placement of rows narrower than the content area.
 * @param letters entries of the letter rail, in order; letters whose row does not exist are left
 *   out. Rows need intrinsic measurements while letters are given (no `SubcomposeLayout` inside).
 *   Whether the rail shows is decided again only when the content recomposes or the size, density
 *   or font scale changes (page turns reuse the answer), so a row that changes its own height from
 *   inner state, without the content recomposing, can leave that answer stale until then.
 */
@Composable
fun EinkPagedLayout(
    modifier: Modifier = Modifier,
    state: EinkPagedState = rememberEinkPagedState(),
    rowSpacing: Dp = 0.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    letters: List<EinkLetterRailEntry> = emptyList(),
    content: EinkPagedLayoutScope.() -> Unit,
) {
    val rows = buildRows(content, state, horizontalAlignment)
    val router = LocalEinkPageKeyRouter.current
    if (router != null) {
        DisposableEffect(router, state) {
            router.register(state)
            onDispose { router.unregister(state) }
        }
    }
    val multiPage = state.pageCount > 1
    val lettersFitCache = remember { LettersFitCache() }
    SubcomposeLayout(
        modifier = modifier
            .clipToBounds()
            .pointerInput(state) {
                val threshold = EinkSize.minTouchTarget.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total <= -threshold) {
                            state.nextPage()
                        } else if (total >= threshold) {
                            state.previousPage()
                        }
                        total = 0f
                    },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        total += dy
                    },
                )
            }
            .semantics {
                if (multiPage) {
                    pageUp {
                        state.previousPage()
                        true
                    }
                    pageDown {
                        state.nextPage()
                        true
                    }
                }
            },
    ) { constraints ->
        check(constraints.hasBoundedHeight && constraints.hasBoundedWidth) {
            "EinkPagedLayout needs a bounded size: give it Modifier.weight(1f) or fillMaxSize(), " +
                "and never put it inside verticalScroll"
        }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val railWidth = EinkPagedRailWidth.roundToPx()
        val letterWidth = EinkLetterRailWidth.roundToPx()
        val spacing = rowSpacing.roundToPx()
        val fullWidth = (width - railWidth).coerceAtLeast(0)
        val starts = BooleanArray(rows.size) { i -> rows[i].sectionStart }
        val measurables = rows.map { row -> subcompose(row.slot, row.wrapped) }

        // Letters whose row exists, with that row's index.
        val rowIndex = rows.withIndex().associate { (index, row) -> row.slot to index }
        val railLetters = letters.mapNotNull { letter ->
            rowIndex[RowSlot(letter.section, letter.row)]?.let { letter to it }
        }
        val showLetters = railLetters.isNotEmpty() &&
            lettersFitCache.get(rows, railLetters.size, width, height, density, fontScale) {
                lettersFit(
                    letterCount = railLetters.size,
                    measurables = measurables,
                    starts = starts,
                    fullWidth = fullWidth,
                    narrowWidth = (fullWidth - letterWidth).coerceAtLeast(0),
                    height = height,
                    spacing = spacing,
                    letterHeight = letterWidth,
                )
            }
        val contentWidth = if (showLetters) (fullWidth - letterWidth).coerceAtLeast(0) else fullWidth
        val rowConstraints = Constraints(maxWidth = contentWidth)

        val measured = measurables.map { parts -> parts.map { it.measure(rowConstraints) } }
        val heights = IntArray(rows.size) { i -> measured[i].sumOf { it.height } }
        val pageStarts = paginate(heights, starts, height, spacing)
        val page = state.applyPagination(pageStarts, rows.map { it.slot })

        val rail: Placeable? = if (pageStarts.size > 1) {
            subcompose(RailSlot) {
                EinkPageRail(
                    pageCount = pageStarts.size,
                    currentPage = page,
                    visiblePages = railWindow(pageStarts.size, page, height / railWidth),
                    onPageSelected = state::goToPage,
                )
            }.first().measure(Constraints(maxWidth = railWidth, maxHeight = height))
        } else {
            null
        }

        val letterRail: Placeable? = if (showLetters && rail != null) {
            val letterPages = IntArray(railLetters.size) { i -> pageContaining(pageStarts, railLetters[i].second) }
            val window = letterWindow(letterPages, page, height / letterWidth)
            subcompose(LetterRailSlot) {
                EinkLetterRail(
                    letters = window.map { railLetters[it].first },
                    onLetterSelected = { index -> state.goToPage(letterPages[window[index]]) },
                )
            }.first().measure(Constraints(maxWidth = letterWidth, maxHeight = height))
        } else {
            null
        }

        // Two or more pages take the whole height, so the rail and page breaks stay put. One page
        // is as tall as its rows when the minimum height allows it, so a dialog can wrap it.
        val layoutHeight =
            if (pageStarts.size > 1) height else constraints.constrainHeight(onePageHeight(heights, spacing))

        layout(width, layoutHeight) {
            val first = pageStarts[page]
            val end = if (page + 1 < pageStarts.size) pageStarts[page + 1] else rows.size
            var y = 0
            var pageEmpty = true
            for (i in first until end) {
                // Zero-height rows are still placed (a Popup needs a placed parent) but add no spacing.
                if (heights[i] > 0) {
                    if (!pageEmpty) y += spacing
                    pageEmpty = false
                }
                // placeRelative mirrors for RTL, so align in LTR terms to avoid mirroring twice.
                val x = horizontalAlignment.align(
                    measured[i].maxOfOrNull { it.width } ?: 0,
                    contentWidth,
                    LayoutDirection.Ltr,
                )
                for (placeable in measured[i]) {
                    placeable.placeRelative(x, y)
                    y += placeable.height
                }
            }
            rail?.placeRelative(width - railWidth, (height - rail.height) / 2)
            letterRail?.placeRelative(width - railWidth - letterWidth, (height - letterRail.height) / 2)
        }
    }
}

/**
 * The height of rows of [heights] placed on one page [spacing] apart. Zero-height rows add no
 * spacing, the same as when they are placed.
 */
private fun onePageHeight(heights: IntArray, spacing: Int): Int {
    val shown = heights.filter { it > 0 }
    return shown.sum() + spacing * (shown.size - 1).coerceAtLeast(0)
}

/**
 * Whether the letter rail shows (see [EinkPagedLayout]): at least [EINK_LETTER_RAIL_MIN_LETTERS] of
 * the [letterCount] letters (or all, when fewer) fit [height], the rows need 2+ pages at
 * [fullWidth], and no row that fits a page at [fullWidth] outgrows it at [narrowWidth], beside the
 * letters. Row heights come from intrinsic measurements, since a row is measured once per pass.
 */
private fun lettersFit(
    letterCount: Int,
    measurables: List<List<Measurable>>,
    starts: BooleanArray,
    fullWidth: Int,
    narrowWidth: Int,
    height: Int,
    spacing: Int,
    letterHeight: Int,
): Boolean {
    if (letterHeight <= 0 || height / letterHeight < minOf(letterCount, EINK_LETTER_RAIL_MIN_LETTERS)) return false
    val full = IntArray(measurables.size) { i -> measurables[i].sumOf { it.maxIntrinsicHeight(fullWidth) } }
    if (paginate(full, starts, height, spacing).size < 2) return false
    return measurables.indices.none { i ->
        full[i] <= height && measurables[i].sumOf { it.maxIntrinsicHeight(narrowWidth) } > height
    }
}

/**
 * The last [lettersFit] answer with its inputs. A page turn measures again with the same rows and
 * size, so it reuses the answer instead of laying out every row's text at two more widths. New rows
 * come with a recomposition, which builds a new rows list. A plain holder, not snapshot state: it is
 * only read and written while measuring.
 */
private class LettersFitCache {
    private var rows: List<PagedRow>? = null
    private var letterCount = -1
    private var width = -1
    private var height = -1
    private var density = Float.NaN
    private var fontScale = Float.NaN
    private var fits = false

    fun get(
        rows: List<PagedRow>,
        letterCount: Int,
        width: Int,
        height: Int,
        density: Float,
        fontScale: Float,
        compute: () -> Boolean,
    ): Boolean {
        val same = rows === this.rows && letterCount == this.letterCount && width == this.width &&
            height == this.height && density == this.density && fontScale == this.fontScale
        if (!same) {
            fits = compute()
            this.rows = rows
            this.letterCount = letterCount
            this.width = width
            this.height = height
            this.density = density
            this.fontScale = fontScale
        }
        return fits
    }
}

private object RailSlot

private object LetterRailSlot

private data class RowSlot(val section: Any, val row: Any)

/** Default key by position; a private type so it can never equal a caller key. */
private data class PositionKey(val index: Int)

private class PagedRow(
    val slot: RowSlot,
    val sectionStart: Boolean,
    val wrapped: @Composable () -> Unit,
)

/** Flattens the DSL into rows; empty sections add nothing. */
private fun buildRows(
    content: EinkPagedLayoutScope.() -> Unit,
    state: EinkPagedState,
    horizontalAlignment: Alignment.Horizontal,
): List<PagedRow> {
    val rows = mutableListOf<PagedRow>()
    var sectionIndex = 0
    val scope = object : EinkPagedLayoutScope {
        override fun section(key: Any?, content: EinkPageSectionScope.() -> Unit) {
            val sectionKey: Any = key ?: PositionKey(sectionIndex)
            sectionIndex++
            var rowIndex = 0
            var first = true
            val sectionScope = object : EinkPageSectionScope {
                override fun row(key: Any?, content: @Composable () -> Unit) {
                    val slot = RowSlot(sectionKey, key ?: PositionKey(rowIndex))
                    // Built once per row: SubcomposeLayout recomposes a slot whenever its content changes identity.
                    val wrapped: @Composable () -> Unit = {
                        Column(
                            Modifier.onFocusChanged {
                                if (it.hasFocus) {
                                    state.focusedRowKey = slot
                                } else if (state.focusedRowKey == slot) {
                                    state.focusedRowKey = null
                                }
                            },
                            horizontalAlignment = horizontalAlignment,
                        ) { content() }
                    }
                    rows += PagedRow(slot, first, wrapped)
                    rowIndex++
                    first = false
                }

                override fun <T> rows(
                    items: List<T>,
                    key: ((T) -> Any)?,
                    content: @Composable (T) -> Unit,
                ) {
                    items.forEach { item ->
                        row(key?.invoke(item)) { content(item) }
                    }
                }
            }
            sectionScope.content()
        }
    }
    scope.content()
    return rows
}
