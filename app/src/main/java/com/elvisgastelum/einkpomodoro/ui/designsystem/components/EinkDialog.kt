package com.elvisgastelum.einkpomodoro.ui.designsystem.components

import android.app.Dialog as PlatformDialog
import android.view.KeyEvent
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
            ) {
                BasicText(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = EinkTheme.typography.title.copy(color = EinkTheme.colors.content),
                )
                content?.invoke()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(EinkSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(EinkSpacing.md),
                ) {
                    EinkButton(text = dismissText, onClick = onDismiss)
                    EinkButton(text = confirmText, onClick = onConfirm)
                }
            }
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
