package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/** Test tag of the rail; the rail exists only while the layout has 2+ pages. */
const val EINK_PAGE_RAIL_TAG = "eink_page_rail"

private val DotSize = 10.dp

/**
 * Vertical dot rail of [EinkPagedLayout]: one 48 dp touch target per page in [visiblePages], the
 * dot of [currentPage] filled and the others outlined. The column is a polite live region whose
 * description is "Page x of y", so accessibility services announce every page change. Tapping a
 * dot calls [onPageSelected] with its zero-based page. Focus is drawn as a thick circle border;
 * there is no ripple and no animation.
 */
@Composable
internal fun EinkPageRail(
    pageCount: Int,
    currentPage: Int,
    visiblePages: IntRange,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageOf = stringResource(R.string.designsystem_paged_page_of, currentPage + 1, pageCount)
    Column(
        modifier = modifier
            .testTag(EINK_PAGE_RAIL_TAG)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = pageOf
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (page in visiblePages) {
            EinkPageDot(
                page = page,
                selected = page == currentPage,
                onClick = { onPageSelected(page) },
            )
        }
    }
}

@Composable
private fun EinkPageDot(page: Int, selected: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val goToPage = stringResource(R.string.designsystem_paged_go_to_page, page + 1)
    val colors = EinkTheme.colors
    Box(
        modifier = Modifier
            .size(EinkSize.minTouchTarget)
            .then(
                if (focused) Modifier.border(EinkBorder.thick, colors.border, CircleShape) else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = goToPage
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DotSize)
                .then(
                    if (selected) {
                        Modifier.background(colors.content, CircleShape)
                    } else {
                        Modifier.border(EinkBorder.thin, colors.border, CircleShape)
                    },
                ),
        )
    }
}
