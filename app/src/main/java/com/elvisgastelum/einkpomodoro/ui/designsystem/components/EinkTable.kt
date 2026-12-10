package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Plain, non-interactive table for stats: bold header row, a border-colored divider and body
 * rows of equal-weight columns. No shading and no charts. Cell text wraps and is never clipped;
 * columns in [endAlignedColumns] align their text to the end (for example numbers).
 */
@Composable
fun EinkTable(
    headers: List<String>,
    rows: List<List<String>>,
    modifier: Modifier = Modifier,
    endAlignedColumns: Set<Int> = emptySet(),
) {
    require(rows.all { it.size == headers.size }) {
        "Every row must have exactly ${headers.size} cells, one per header"
    }
    val colors = EinkTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .semantics {
                collectionInfo = CollectionInfo(rowCount = rows.size + 1, columnCount = headers.size)
            },
    ) {
        TableRow(
            cells = headers,
            rowIndex = 0,
            header = true,
            endAlignedColumns = endAlignedColumns,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(EinkBorder.thin)
                .background(colors.border),
        )
        rows.forEachIndexed { r, cells ->
            TableRow(
                cells = cells,
                rowIndex = r + 1,
                header = false,
                endAlignedColumns = endAlignedColumns,
            )
        }
    }
}

@Composable
private fun TableRow(
    cells: List<String>,
    rowIndex: Int,
    header: Boolean,
    endAlignedColumns: Set<Int>,
) {
    val colors = EinkTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = EinkSize.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells.forEachIndexed { c, text ->
            BasicText(
                text = text,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        if (header) heading()
                        collectionItemInfo = CollectionItemInfo(
                            rowIndex = rowIndex,
                            rowSpan = 1,
                            columnIndex = c,
                            columnSpan = 1,
                        )
                    }
                    .padding(horizontal = EinkSpacing.sm, vertical = EinkSpacing.xs),
                style = EinkTheme.typography.body.copy(
                    color = colors.content,
                    fontWeight = if (header) FontWeight.Bold else null,
                    textAlign = if (c in endAlignedColumns) TextAlign.End else TextAlign.Start,
                ),
            )
        }
    }
}
