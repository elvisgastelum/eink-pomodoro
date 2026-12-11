package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.app.Dialog as PlatformDialog
import android.view.KeyEvent
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkBorder
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme

/**
 * Bordered modal dialog with a title, optional [content] and dismiss / confirm buttons.
 *
 * The dialog window should appear and disappear without motion. Compose's dialog window uses a
 * theme that inherits the activity's `windowAnimationStyle`, so the platform would otherwise play
 * its enter/exit animation. The window animations are cleared with `setWindowAnimations(0)` from
 * a [SideEffect] in the dialog content, which runs when the content first composes. That removes
 * the exit animation and, on platforms where the content composes before the window's first
 * frame, the enter animation too; the app theme (MVP-39) disabling window animations covers the
 * remaining case. The dim behind the dialog is left at its default because it is not motion.
 *
 * Text wraps and is never truncated; the buttons flow onto a second line when they do not fit.
 * The confirm button is the dialog's [EinkButtonStyle.Main] action and the dismiss button is
 * [EinkButtonStyle.Plain]; both are as wide as their text.
 *
 * The volume keys page an [EinkPagedLayout] in [content] the same way they page a screen; see
 * [rememberDialogPageKeyRouter].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EinkDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String = stringResource(R.string.designsystem_dialog_dismiss),
    onDismiss: () -> Unit = onDismissRequest,
    content: (@Composable () -> Unit)? = null,
) {
    EinkDialogFrame(onDismissRequest = onDismissRequest, title = title, modifier = modifier) {
        EinkDialogTitle(title)
        content?.invoke()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
            verticalArrangement = Arrangement.spacedBy(EinkSpacing.md),
        ) {
            EinkButton(text = dismissText, onClick = onDismiss)
            EinkButton(text = confirmText, onClick = onConfirm, style = EinkButtonStyle.Main)
        }
    }
}

/**
 * One action of an [EinkActionDialog]: a button reading [label] that runs [onClick]. When set,
 * [contentDescription] replaces [label] for screen readers, for example to name what it acts on.
 */
class EinkDialogAction(
    val label: String,
    val contentDescription: String? = null,
    val onClick: () -> Unit,
)

/**
 * Bordered modal dialog that offers [actions] under its [title] and one [dismissText] button that
 * closes it, for more choices than [EinkDialog]'s dismiss / confirm pair. The actions and the
 * dismiss button are all [EinkButtonStyle.Plain] [EinkButton]s, as wide as their text: none of
 * the actions is the dialog's main one.
 * An action does not close the dialog by itself; its [EinkDialogAction.onClick] decides.
 *
 * The title and the actions sit in an [EinkPagedLayout], so when they don't fit the window (a long
 * title at a large font, say) they flow onto pages that the volume keys and the page rail turn,
 * while the dismiss button stays under the pages. A title taller than a whole page is clipped on a
 * page of its own and the actions follow on the next. When everything fits, the dialog is only as
 * tall as its content. The window and the lack of motion work as in [EinkDialog].
 */
@Composable
fun EinkActionDialog(
    onDismissRequest: () -> Unit,
    title: String,
    actions: List<EinkDialogAction>,
    modifier: Modifier = Modifier,
    dismissText: String = stringResource(R.string.designsystem_dialog_dismiss),
) {
    EinkDialogFrame(onDismissRequest = onDismissRequest, title = title, modifier = modifier) {
        EinkPagedLayout(
            // Not filled: a body that fits one page keeps the dialog as short as its content.
            modifier = Modifier.weight(1f, fill = false),
            rowSpacing = EinkSpacing.sm,
        ) {
            section {
                row {
                    // The title keeps the frame's larger gap above the first action.
                    EinkDialogTitle(title, Modifier.padding(bottom = EinkSpacing.lg - EinkSpacing.sm))
                }
                rows(actions) { action ->
                    val description = action.contentDescription
                    EinkButton(
                        text = action.label,
                        onClick = action.onClick,
                        modifier = if (description != null) {
                            Modifier.semantics { contentDescription = description }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
        EinkButton(text = dismissText, onClick = onDismissRequest, style = EinkButtonStyle.Plain)
    }
}

/** The heading [title] of a dialog. */
@Composable
private fun EinkDialogTitle(title: String, modifier: Modifier = Modifier) {
    BasicText(
        text = title,
        modifier = modifier.semantics { heading() },
        style = EinkTheme.typography.title.copy(color = EinkTheme.colors.content),
    )
}

/**
 * The dialog window and its bordered surface, whose [body] lays out its children, the title
 * included, [EinkSpacing.lg] apart. See [EinkDialog].
 */
@Composable
private fun EinkDialogFrame(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier,
    body: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setWindowAnimations(0) }
        CompositionLocalProvider(LocalEinkPageKeyRouter provides rememberDialogPageKeyRouter(window)) {
            Column(
                modifier = modifier
                    .semantics { paneTitle = title }
                    .background(EinkTheme.colors.background)
                    .border(EinkBorder.thin, EinkTheme.colors.border)
                    .padding(EinkSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(EinkSpacing.lg),
                content = body,
            )
        }
    }
}

/**
 * The page key router for the content of a dialog shown in [window].
 *
 * A dialog opens its own window, so the keys pressed while it is open never reach the Activity
 * that forwards them to its [EinkPageKeyRouter]. When the app routes the volume keys (a router is
 * provided), the dialog gets a router of its own: a paged layout in the dialog registers with it,
 * and the dialog window hands it each key before anything else. The screen behind stays registered
 * with the Activity's router, so it never changes page while the dialog is open and gets the keys
 * back once the dialog closes. A dialog with no paged list, or with one that fits on one page,
 * consumes no key, so the volume keys still change the volume there.
 *
 * Returns null, meaning no routing, when the app provides no router or [window] is not a dialog's.
 */
@Composable
private fun rememberDialogPageKeyRouter(window: Window?): EinkPageKeyRouter? {
    // The platform makes each dialog the callback of its own window.
    val dialog = window?.callback as? PlatformDialog
    if (LocalEinkPageKeyRouter.current == null || dialog == null) return null
    val router = remember { EinkPageKeyRouter() }
    DisposableEffect(dialog, router) {
        dialog.setOnKeyListener { _, keyCode, event ->
            when (event.action) {
                KeyEvent.ACTION_DOWN -> router.onKeyDown(keyCode, event)
                KeyEvent.ACTION_UP -> router.onKeyUp(keyCode)
                else -> false
            }
        }
        onDispose { dialog.setOnKeyListener(null) }
    }
    return router
}
