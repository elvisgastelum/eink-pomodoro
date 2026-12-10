package com.elvisgastelum.einkpomodoro.ui.labels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import com.elvisgastelum.einkpomodoro.data.labels.LabelRepository
import com.elvisgastelum.einkpomodoro.data.labels.LabelWriteResult
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkDialog
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkMonogram
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkTextField
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import kotlinx.coroutines.launch

/**
 * The labels screen body: create, rename, archive and restore labels through [repository].
 *
 * The fixed part (title, back, banner, new-label field with Add) stays on screen and shrinks with
 * the keyboard through `imePadding`. Active and archived labels are separate paged sections, with
 * one paged row per label so a page break never separates a name from its buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabelsContent(repository: LabelRepository, navigate: (String) -> Unit) {
    val labelsFlow = remember(repository) { repository.observeAll() }
    val labels by labelsFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    var newName by remember { mutableStateOf("") }
    var newError by remember { mutableStateOf<LabelWriteResult?>(null) }
    var writeFailed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<LabelEntity?>(null) }
    var renameName by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<LabelWriteResult?>(null) }

    /** Runs one write at a time; a call while another is in flight is ignored. */
    fun write(block: suspend () -> LabelWriteResult, onResult: (LabelWriteResult) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val result = block()
                if (result == LabelWriteResult.WriteFailed) writeFailed = true
                onResult(result)
            } finally {
                busy = false
            }
        }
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

    val active = labels?.filter { !it.archived }
    val archived = labels?.filter { it.archived }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(EinkSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(EinkSpacing.md),
    ) {
        BasicText(
            text = stringResource(R.string.nav_title_labels),
            modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() },
            style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
        )
        EinkButton(
            text = stringResource(R.string.nav_back_to_timer),
            onClick = { navigate(Routes.TIMER) },
        )
        if (writeFailed) {
            EinkBanner(
                message = stringResource(R.string.labels_error_write),
                actionLabel = stringResource(R.string.labels_dismiss),
                onAction = { writeFailed = false },
            )
        }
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
            )
        }

        if (active != null && archived != null) {
            val activeHeading = stringResource(R.string.labels_active_heading)
            val archivedHeading = stringResource(R.string.labels_archived_heading)
            EinkPagedLayout(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                rowSpacing = EinkSpacing.md,
            ) {
                section("active") {
                    row("active_heading") { SectionHeading(activeHeading) }
                    if (active.isEmpty()) {
                        row("active_empty") {
                            BasicText(
                                text = stringResource(R.string.labels_empty),
                                style = EinkTheme.typography.body.copy(color = EinkTheme.colors.content),
                            )
                        }
                    }
                    rows(active, key = { "active_${it.id}" }) { label ->
                        Column(verticalArrangement = Arrangement.spacedBy(EinkSpacing.sm)) {
                            LabelIdentity(label.name)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(EinkSpacing.md),
                            ) {
                                val renameCd = stringResource(R.string.labels_rename_cd, label.name)
                                val archiveCd = stringResource(R.string.labels_archive_cd, label.name)
                                EinkButton(
                                    text = stringResource(R.string.labels_rename),
                                    onClick = {
                                        renameName = label.name
                                        renameError = null
                                        renaming = label
                                    },
                                    modifier = Modifier.semantics { contentDescription = renameCd },
                                )
                                EinkButton(
                                    text = stringResource(R.string.labels_archive),
                                    onClick = { simpleWrite { repository.archive(label.id) } },
                                    modifier = Modifier.semantics { contentDescription = archiveCd },
                                )
                            }
                        }
                    }
                }
                if (archived.isNotEmpty()) {
                    section("archived") {
                        row("archived_heading") { SectionHeading(archivedHeading) }
                        rows(archived, key = { "archived_${it.id}" }) { label ->
                            Column(verticalArrangement = Arrangement.spacedBy(EinkSpacing.sm)) {
                                LabelIdentity(label.name)
                                val restoreCd = stringResource(R.string.labels_restore_cd, label.name)
                                EinkButton(
                                    text = stringResource(R.string.labels_restore),
                                    onClick = { simpleWrite { repository.restore(label.id) } },
                                    modifier = Modifier.semantics { contentDescription = restoreCd },
                                )
                            }
                        }
                    }
                }
            }
        }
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

/** A label's monogram next to its name in large list text; the name wraps, never truncates. */
@Composable
private fun LabelIdentity(name: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
    ) {
        EinkMonogram(label = name)
        BasicText(
            text = name,
            modifier = Modifier.weight(1f),
            style = EinkTheme.typography.listItem.copy(color = EinkTheme.colors.content),
        )
    }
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
