package com.elvisgastelum.einkpomodoro.ui.labels

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.labels.LabelRepository
import com.elvisgastelum.einkpomodoro.data.labels.LabelWriteResult
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkActionDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButtonStyle
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialogAction
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkLetterRailEntry
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkLetterRailWidth
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkMonogram
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedRailWidth
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkTextField
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.rememberEinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSize
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import com.elvisgastelum.einkpomodoro.ui.navigation.openScreensAction
import kotlinx.coroutines.launch

/**
 * The labels screen body: create, rename, archive and restore labels through [repository].
 *
 * The new-label field with Add always stays fixed on screen, and the screen shrinks with the
 * keyboard through `imePadding`. The title, back button and banner stay fixed above the field while
 * the list below them still fits a whole label row; otherwise (a large font with the keyboard open)
 * they join the first page. Active and archived labels are separate paged sections, each A–Z
 * ([sortedByName]), with one paged row per label: its monogram and name, which open a dialog with
 * the label's actions. A letter rail beside the page rail jumps to the first active label of a letter.
 */
@Composable
internal fun LabelsContent(
    repository: LabelRepository,
    navigate: (String) -> Unit,
    onOpenScreens: (() -> Unit)? = null,
) {
    val labelsFlow = remember(repository) { repository.observeAll() }
    val labels by labelsFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    var newName by remember { mutableStateOf("") }
    var newError by remember { mutableStateOf<LabelWriteResult?>(null) }
    var writeFailed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var actionsForId by remember { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<LabelEntity?>(null) }
    var renameName by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<LabelWriteResult?>(null) }
    val pagedState = rememberEinkPagedState()
    // Counts failed writes. The body reads it, so each failure lays the screen out again, and that
    // layout shows the banner's page if needed; the layout keeps the last count it handled.
    var failedWrites by remember { mutableIntStateOf(0) }
    val revealedWrites = remember { mutableIntStateOf(0) }

    /** Runs one write at a time; a call while another is in flight is ignored and returns false. */
    fun write(block: suspend () -> LabelWriteResult, onResult: (LabelWriteResult) -> Unit): Boolean {
        if (busy) return false
        busy = true
        scope.launch {
            try {
                val result = block()
                if (result == LabelWriteResult.WriteFailed) {
                    writeFailed = true
                    failedWrites++
                }
                onResult(result)
            } finally {
                busy = false
            }
        }
        return true
    }

    fun submitNew() {
        val submitted = newName
        write({ repository.create(submitted) }) { result ->
            if (result is LabelWriteResult.Saved) {
                // Keep text the user typed while the write was in flight.
                if (newName == submitted) {
                    newName = ""
                    newError = null
                }
                writeFailed = false
            } else {
                newError = result
            }
        }
    }

    fun submitRename() {
        val target = renaming ?: return
        write({ repository.rename(target.id, renameName) }) { result ->
            when (result) {
                is LabelWriteResult.Saved, LabelWriteResult.NotFound -> {
                    writeFailed = false
                    renaming = null
                    renameError = null
                }
                else -> renameError = result
            }
        }
    }

    fun simpleWrite(block: suspend () -> LabelWriteResult) =
        write(block) { if (it !is LabelWriteResult.WriteFailed) writeFailed = false }

    // A–Z on this screen only: the label pick and the timer keep the repository's creation order.
    val sorted = remember(labels) { labels?.let(::sortedByName) }
    val active = sorted?.filter { !it.archived }
    val archived = sorted?.filter { it.archived }
    val failures = failedWrites

    val title: @Composable () -> Unit = {
        BasicText(
            text = stringResource(R.string.nav_title_labels),
            modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() }
                .openScreensAction(stringResource(R.string.nav_panel_title), onOpenScreens),
            style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
        )
    }
    val back: @Composable () -> Unit = {
        EinkButton(
            text = stringResource(R.string.nav_back_to_timer),
            onClick = { navigate(Routes.TIMER) },
        )
    }
    val banner: @Composable () -> Unit = {
        EinkBanner(
            message = stringResource(R.string.labels_error_write),
            actionLabel = stringResource(R.string.labels_dismiss),
            onAction = { writeFailed = false },
        )
    }
    val headerColumn: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(EinkSpacing.md)) {
            title()
            back()
            if (writeFailed) banner()
        }
    }
    // One list row per part when the header joins the first page; the banner leads so it shows there.
    val headerRows = listOfNotNull(if (writeFailed) banner else null, title, back)
    val field: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
        ) {
            EinkTextField(
                value = newName,
                onValueChange = {
                    newName = it
                    newError = null
                },
                label = stringResource(R.string.labels_new_label),
                errorMessage = errorMessage(newError),
                imeAction = ImeAction.Done,
                onImeAction = { submitNew() },
                modifier = Modifier.weight(1f),
            )
            EinkButton(
                text = stringResource(R.string.labels_add),
                onClick = { submitNew() },
                enabled = !busy,
                style = EinkButtonStyle.Main,
            )
        }
    }

    // One layout pass, like EinkPagedScaffold's notices: probes measure first, then the header either
    // sits fixed above the field or joins the first page. The scaffold does not fit here: the field
    // stays fixed between the header and the pages, and the header follows a row-fit rule, not half
    // the height. The field keeps the same slot and place in the order, so it keeps focus.
    SubcomposeLayout(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(EinkSpacing.lg),
    ) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = Constraints(maxWidth = width)
        val gap = EinkSpacing.md.roundToPx()
        val fieldRow = subcompose("field", field).map { it.measure(loose) }
        val fieldHeight = fieldRow.sumOf { it.height }
        val belowField = (height - fieldHeight - gap).coerceAtLeast(0)
        // The probes only measure: they are never placed and hidden from semantics.
        val headerHeight = subcompose("header_probe") { headerColumn(Modifier.clearAndSetSemantics { }) }
            .sumOf { it.measure(loose).height }
        // A label row with a wide two-letter monogram and a one-line name, as narrow as the list's
        // rows get: EinkPagedLayout keeps its rail's width beside them, and its letter rail's while
        // that shows. A long name that wraps can still make a row taller.
        val rowWidth = (width - EinkPagedRailWidth.roundToPx() - EinkLetterRailWidth.roundToPx()).coerceAtLeast(0)
        val rowHeight = subcompose("row_probe") {
            Box(Modifier.clearAndSetSemantics { }) { LabelRow(name = "Wm", onClick = {}) }
        }.sumOf { it.measure(Constraints(maxWidth = rowWidth)).height }
        val fixed = belowField - headerHeight - gap >= rowHeight
        val fixedHeader = if (fixed) {
            subcompose("header") { headerColumn(Modifier) }.map { it.measure(loose) }
        } else {
            emptyList()
        }
        // The placed copy's height, so the field stays on screen even if it ever differs from the probe.
        val fieldTop = if (fixed) fixedHeader.sumOf { it.height } + gap else 0
        val pagesTop = fieldTop + fieldHeight + gap
        val loaded = active != null && archived != null
        val pages = if (loaded || !fixed) {
            subcompose("pages") {
                LabelPages(
                    state = pagedState,
                    header = if (fixed) emptyList() else headerRows,
                    active = active,
                    archived = archived,
                    onOpen = { label -> actionsForId = label.id },
                )
            }.map { it.measure(Constraints.fixed(width, (height - pagesTop).coerceAtLeast(0))) }
        } else {
            emptyList()
        }
        // After a failed write, show the first page when the banner leads it (the banner itself can
        // move the header there). Done after the pages are measured, so their anchor, which keeps
        // the row the user was on, cannot move the page away from it; unobserved, so later page
        // changes do not re-measure this layout.
        Snapshot.withoutReadObservation {
            if (revealedWrites.intValue != failures) {
                revealedWrites.intValue = failures
                if (!fixed) pagedState.goToPage(0)
            }
        }
        layout(width, height) {
            fixedHeader.forEach { it.placeRelative(0, 0) }
            fieldRow.forEach { it.placeRelative(0, fieldTop) }
            pages.forEach { it.placeRelative(0, pagesTop) }
        }
    }

    // Looked up by id, so the dialog shows the label as it is now, for example once an archive lands.
    labels?.firstOrNull { it.id == actionsForId }?.let { label ->
        LabelActionsDialog(
            label = label,
            onDismiss = { actionsForId = null },
            onRename = {
                actionsForId = null
                renameName = label.name
                renameError = null
                renaming = label
            },
            // A write tapped while another is in flight is ignored, so the dialog stays to try again.
            onArchive = { if (simpleWrite { repository.archive(label.id) }) actionsForId = null },
            onRestore = { if (simpleWrite { repository.restore(label.id) }) actionsForId = null },
        )
    }

    if (renaming != null) {
        EinkDialog(
            onDismissRequest = { renaming = null },
            title = stringResource(R.string.labels_rename_title),
            confirmText = stringResource(R.string.labels_save),
            onConfirm = { submitRename() },
        ) {
            EinkTextField(
                value = renameName,
                onValueChange = {
                    renameName = it
                    renameError = null
                },
                label = stringResource(R.string.labels_name),
                errorMessage = errorMessage(renameError),
                imeAction = ImeAction.Done,
                onImeAction = { submitRename() },
            )
        }
    }
}

/**
 * The paged list: the [header] rows, when they joined the first page, then the active labels and,
 * when there are any, the archived ones. The label sections show only once [active] and [archived]
 * are loaded. Tapping a label's row calls [onOpen] with it.
 *
 * Both lists arrive in A–Z order. The letter rail beside the page rail holds one letter per letter
 * an active label starts with ([labelLetter]) and jumps to the first such label; archived labels get
 * no letters.
 */
@Composable
private fun LabelPages(
    state: EinkPagedState,
    header: List<@Composable () -> Unit>,
    active: List<LabelEntity>?,
    archived: List<LabelEntity>?,
    onOpen: (LabelEntity) -> Unit,
) {
    val activeHeading = stringResource(R.string.labels_active_heading)
    val archivedHeading = stringResource(R.string.labels_archived_heading)
    val letters = firstLabelPerLetter(active.orEmpty()).map { (letter, label) ->
        EinkLetterRailEntry(
            text = letter,
            contentDescription = if (letter == OTHER_LABELS_LETTER) {
                stringResource(R.string.labels_letter_other_cd)
            } else {
                stringResource(R.string.labels_letter_cd, letter)
            },
            section = ACTIVE_SECTION,
            row = activeRowKey(label),
        )
    }
    EinkPagedLayout(
        modifier = Modifier.fillMaxSize(),
        state = state,
        rowSpacing = EinkSpacing.md,
        letters = letters,
    ) {
        section(ACTIVE_SECTION) {
            // Keyed by position, so the first page keeps starting with the header's first row: a
            // banner that appears there takes that key, and the page stays on it.
            header.forEachIndexed { index, part -> row("header_$index") { part() } }
            if (active == null || archived == null) return@section
            row("active_heading") { SectionHeading(activeHeading) }
            if (active.isEmpty()) {
                row("active_empty") {
                    BasicText(
                        text = stringResource(R.string.labels_empty),
                        style = EinkTheme.typography.body.copy(color = EinkTheme.colors.content),
                    )
                }
            }
            rows(active, key = ::activeRowKey) { label -> LabelRow(label.name) { onOpen(label) } }
        }
        if (!archived.isNullOrEmpty()) {
            section("archived") {
                row("archived_heading") { SectionHeading(archivedHeading) }
                rows(archived, key = { "archived_${it.id}" }) { label -> LabelRow(label.name) { onOpen(label) } }
            }
        }
    }
}

private const val ACTIVE_SECTION = "active"

/** Row key of an active label's row in [LabelPages], which its letter on the letter rail targets. */
private fun activeRowKey(label: LabelEntity): Any = "active_${label.id}"

/**
 * A label's row: its monogram next to its name in large list text. The whole row is one button that
 * opens the label's actions, and focus thickens the monogram's ring. The name wraps, never truncates.
 */
@Composable
private fun LabelRow(name: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(R.string.labels_actions_cd, name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = EinkSize.minTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
    ) {
        EinkMonogram(label = name, interactionSource = interactionSource)
        BasicText(
            text = name,
            modifier = Modifier.weight(1f),
            style = EinkTheme.typography.listItem.copy(color = EinkTheme.colors.content),
        )
    }
}

/** The actions of [label], titled with its name: Rename and Archive, or Restore once archived. */
@Composable
private fun LabelActionsDialog(
    label: LabelEntity,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    val name = label.name
    val actions = if (label.archived) {
        listOf(
            EinkDialogAction(
                label = stringResource(R.string.labels_restore),
                contentDescription = stringResource(R.string.labels_restore_cd, name),
                onClick = onRestore,
            ),
        )
    } else {
        listOf(
            EinkDialogAction(
                label = stringResource(R.string.labels_rename),
                contentDescription = stringResource(R.string.labels_rename_cd, name),
                onClick = onRename,
            ),
            EinkDialogAction(
                label = stringResource(R.string.labels_archive),
                contentDescription = stringResource(R.string.labels_archive_cd, name),
                onClick = onArchive,
            ),
        )
    }
    EinkActionDialog(onDismissRequest = onDismiss, title = name, actions = actions)
}

/** Uppercased section header; the semantics keep the natural-case text for screen readers. */
@Composable
private fun SectionHeading(text: String) {
    BasicText(
        text = text.uppercase(),
        modifier = Modifier.clearAndSetSemantics {
            heading()
            this.text = AnnotatedString(text)
        },
        style = EinkTheme.typography.sectionHeader.copy(color = EinkTheme.colors.content),
    )
}

/** The field error for a rejected write, or null when [result] is not a field error. */
@Composable
private fun errorMessage(result: LabelWriteResult?): String? = when (result) {
    LabelWriteResult.EmptyName -> stringResource(R.string.labels_error_empty)
    is LabelWriteResult.DuplicateName -> if (result.archived) {
        stringResource(R.string.labels_error_duplicate_archived, result.existingName)
    } else {
        stringResource(R.string.labels_error_duplicate, result.existingName)
    }
    else -> null
}
