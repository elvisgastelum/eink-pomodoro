package com.elvisgastelum.einkpomodoro.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.portability.DataTransfer
import com.elvisgastelum.einkpomodoro.data.portability.ExportResult
import com.elvisgastelum.einkpomodoro.data.portability.ImportResult
import com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence
import com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoiceGroup
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoiceOption
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkListRow
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkListRowStyle
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayoutScope
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedScaffold
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkStepper
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkToggle
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import com.elvisgastelum.einkpomodoro.ui.navigation.openScreensAction
import java.io.IOException
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val MAX_WORK_MINUTES = 180
private const val MAX_BREAK_MINUTES = 60
private const val MAX_INTERVAL = 12

/**
 * The settings screen body: edits [store], shows [permissionStatus] and opens its system screens.
 * The screen is paged: each section starts a page. The banners stay fixed above the pages while
 * they take at most half of the height; otherwise they are the first rows of the first page.
 */
@Composable
internal fun SettingsContent(
    store: SettingsStore,
    permissionStatus: PermissionStatus,
    hasVibrator: Boolean,
    navigate: (String) -> Unit,
    dataTransfer: DataTransfer? = null,
    onOpenScreens: (() -> Unit)? = null,
) {
    val settingsFlow = remember(store) { store.settings }
    val settings by settingsFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var writeFailed by remember { mutableStateOf(false) }
    var openFailed by remember { mutableStateOf(false) }
    var transferMessage by remember { mutableStateOf<String?>(null) }

    /** Runs one write off the click; a failure shows the banner and never propagates. */
    fun write(block: suspend SettingsStore.() -> Unit) {
        scope.launch {
            try {
                store.block()
            } catch (e: IOException) {
                writeFailed = true
            } catch (e: IllegalArgumentException) {
                writeFailed = true
            }
        }
    }

    // The paged layout's content lambdas are not composable, so composable state is hoisted here.
    val context = LocalContext.current
    val permissionStates by permissionStatus.states.collectAsState()

    // Returning from system settings changes a permission outside the app.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permissionStatus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionStatus.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val dataRows = if (dataTransfer != null) {
        rememberDataTransferRows(dataTransfer, onMessage = { transferMessage = it })
    } else {
        null
    }

    // The banners sit fixed above the pages so a failure stays visible on every page, unless they
    // would take more than half of the height; then each is its own row at the top of the first
    // page, so they never crowd out the settings. They are composed twice, so they stay stateless.
    EinkPagedScaffold(
        modifier = Modifier.fillMaxSize().padding(EinkSpacing.lg),
        rowSpacing = EinkSpacing.md,
        // The double-tap options are the only selectable rows directly on the pages (the cadence and
        // theme groups are groups of their own), so this one group reads them as one set of choices.
        pagesModifier = Modifier.selectableGroup(),
        notices = {
            if (writeFailed) {
                row("writeFailed") {
                    SettingsBanner(stringResource(R.string.settings_error_write), onDismiss = { writeFailed = false })
                }
            }
            if (openFailed) {
                row("openFailed") {
                    SettingsBanner(stringResource(R.string.settings_error_open), onDismiss = { openFailed = false })
                }
            }
            transferMessage?.let { message ->
                row("transfer") {
                    SettingsBanner(
                        message = message,
                        dismissLabel = stringResource(R.string.portability_dismiss),
                        onDismiss = { transferMessage = null },
                    )
                }
            }
        },
    ) {
        val current = settings
        timerSection(current, navigate, ::write, onOpenScreens)
        if (current != null) {
            displaySection(current, ::write, onOpenScreens)
            doubleTapSection(current, ::write, onOpenScreens)
            alertsSection(current, hasVibrator, ::write, onOpenScreens)
            permissionsSection(
                permissionStatus,
                permissionStates,
                context,
                onOpenFailed = { openFailed = true },
                onOpenScreens = onOpenScreens,
            )
            if (dataRows != null) dataSection(dataRows, onOpenScreens)
        }
    }
}

/** A dismissible banner; its bottom padding is the gap to the next banner or to the pages. */
@Composable
private fun SettingsBanner(
    message: String,
    dismissLabel: String = stringResource(R.string.settings_dismiss),
    onDismiss: () -> Unit,
) {
    EinkBanner(
        message = message,
        modifier = Modifier.padding(bottom = EinkSpacing.lg),
        actionLabel = dismissLabel,
        onAction = onDismiss,
    )
}

private fun EinkPagedLayoutScope.timerSection(
    settings: Settings?,
    navigate: (String) -> Unit,
    write: (suspend SettingsStore.() -> Unit) -> Unit,
    onOpenScreens: (() -> Unit)?,
) {
    section("timer") {
        row("title") {
            BasicText(
                text = stringResource(R.string.nav_title_settings),
                modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() }
                    .openScreensAction(stringResource(R.string.nav_panel_title), onOpenScreens),
                style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
            )
        }
        row("back") {
            EinkButton(
                text = stringResource(R.string.nav_back_to_timer),
                onClick = { navigate(Routes.TIMER) },
            )
        }
        row("note") {
            BasicText(
                text = stringResource(R.string.settings_note),
                style = EinkTheme.typography.body.copy(color = EinkTheme.colors.content),
            )
        }
        if (settings != null) {
            row("heading") { Heading(stringResource(R.string.settings_timer_heading), onOpenScreens) }
            row("work") {
                DurationStepper(R.string.settings_work_label, settings.workMinutes, MAX_WORK_MINUTES) {
                    write { setWorkMinutes(it) }
                }
            }
            row("shortBreak") {
                DurationStepper(R.string.settings_short_break_label, settings.shortBreakMinutes, MAX_BREAK_MINUTES) {
                    write { setShortBreakMinutes(it) }
                }
            }
            row("longBreak") {
                DurationStepper(R.string.settings_long_break_label, settings.longBreakMinutes, MAX_BREAK_MINUTES) {
                    write { setLongBreakMinutes(it) }
                }
            }
            row("interval") {
                EinkStepper(
                    value = settings.longBreakInterval,
                    onValueChange = { write { setLongBreakInterval(it) } },
                    label = stringResource(R.string.settings_interval_label),
                    range = 1..maxOf(MAX_INTERVAL, settings.longBreakInterval),
                )
            }
        }
    }
}

/** A minutes stepper whose upper bound widens to [value] so a larger stored value is never clamped. */
@Composable
private fun DurationStepper(labelRes: Int, value: Int, max: Int, onValueChange: (Int) -> Unit) {
    val resources = LocalResources.current
    EinkStepper(
        value = value,
        onValueChange = onValueChange,
        label = stringResource(labelRes),
        range = 1..maxOf(max, value),
        valueText = { resources.getString(R.string.settings_minutes_value, it) },
    )
}

private fun EinkPagedLayoutScope.displaySection(
    settings: Settings,
    write: (suspend SettingsStore.() -> Unit) -> Unit,
    onOpenScreens: (() -> Unit)?,
) {
    section("display") {
        row("heading") { Heading(stringResource(R.string.settings_display_heading), onOpenScreens) }
        row("cadence") {
            EinkChoiceGroup(
                options = listOf(
                    EinkChoice(DisplayCadence.PerMinute, stringResource(R.string.settings_cadence_per_minute)),
                    EinkChoice(DisplayCadence.PerSecond, stringResource(R.string.settings_cadence_per_second)),
                ),
                selected = settings.displayCadence,
                onSelect = { write { setDisplayCadence(it) } },
                label = stringResource(R.string.settings_cadence_label),
            )
        }
        row("theme") {
            EinkChoiceGroup(
                options = listOf(
                    EinkChoice(ThemeMode.Light, stringResource(R.string.settings_theme_light)),
                    EinkChoice(ThemeMode.Dark, stringResource(R.string.settings_theme_dark)),
                    EinkChoice(ThemeMode.FollowSystem, stringResource(R.string.settings_theme_follow_system)),
                ),
                selected = settings.theme,
                onSelect = { write { setTheme(it) } },
                label = stringResource(R.string.settings_theme_label),
            )
        }
        row("keepScreenOn") {
            EinkToggle(
                checked = settings.keepScreenOn,
                onCheckedChange = { write { setKeepScreenOn(it) } },
                label = stringResource(R.string.settings_keep_screen_on),
            )
        }
    }
}

private fun EinkPagedLayoutScope.doubleTapSection(
    settings: Settings,
    write: (suspend SettingsStore.() -> Unit) -> Unit,
    onOpenScreens: (() -> Unit)?,
) {
    section("doubleTap") {
        row("heading") { Heading(stringResource(R.string.settings_double_tap_heading), onOpenScreens) }
        // One paged row per choice, so at large font sizes the choices flow onto the next page
        // instead of one tall group being clipped. The pages hold their selectable group.
        rows(DoubleTapAction.entries, key = { it.key }) { action ->
            EinkChoiceOption(
                option = EinkChoice(action, stringResource(doubleTapLabel(action))),
                selected = action == settings.doubleTapAction,
                onSelect = { write { setDoubleTapAction(it) } },
            )
        }
    }
}

private fun doubleTapLabel(action: DoubleTapAction): Int = when (action) {
    DoubleTapAction.RefreshScreen -> R.string.settings_double_tap_refresh_screen
    DoubleTapAction.StartPauseTimer -> R.string.settings_double_tap_start_pause_timer
    DoubleTapAction.SkipToNextSession -> R.string.settings_double_tap_skip_to_next_session
    DoubleTapAction.OpenStats -> R.string.settings_double_tap_open_stats
    DoubleTapAction.OpenLabels -> R.string.settings_double_tap_open_labels
    DoubleTapAction.OpenSettings -> R.string.settings_double_tap_open_settings
    DoubleTapAction.Off -> R.string.settings_double_tap_off
}

private fun EinkPagedLayoutScope.alertsSection(
    settings: Settings,
    hasVibrator: Boolean,
    write: (suspend SettingsStore.() -> Unit) -> Unit,
    onOpenScreens: (() -> Unit)?,
) {
    section("alerts") {
        row("heading") { Heading(stringResource(R.string.settings_alerts_heading), onOpenScreens) }
        row("sound") {
            EinkToggle(
                checked = settings.soundEnabled,
                onCheckedChange = { write { setSoundEnabled(it) } },
                label = stringResource(R.string.settings_sound),
            )
        }
        if (hasVibrator) {
            row("vibration") {
                EinkToggle(
                    checked = settings.vibrationEnabled,
                    onCheckedChange = { write { setVibrationEnabled(it) } },
                    label = stringResource(R.string.settings_vibration),
                )
            }
        }
        row("fullScreenAlert") {
            EinkToggle(
                checked = settings.fullScreenAlertEnabled,
                onCheckedChange = { write { setFullScreenAlertEnabled(it) } },
                label = stringResource(R.string.settings_full_screen_alert),
            )
        }
        row("autoStart") {
            EinkToggle(
                checked = settings.autoStartEnabled,
                onCheckedChange = { write { setAutoStartEnabled(it) } },
                label = stringResource(R.string.settings_auto_start),
            )
        }
    }
}

private fun EinkPagedLayoutScope.permissionsSection(
    permissionStatus: PermissionStatus,
    states: Map<AppPermission, PermissionState>,
    context: Context,
    onOpenFailed: () -> Unit,
    onOpenScreens: (() -> Unit)?,
) {
    section("permissions") {
        row("heading") { Heading(stringResource(R.string.settings_permissions_heading), onOpenScreens) }
        rows(AppPermission.entries.filter { permissionStatus.isApplicable(it) }, key = { it.name }) { permission ->
            EinkListRow(
                title = stringResource(permissionName(permission)),
                supportingText = stringResource(
                    if (states[permission] == PermissionState.GRANTED) {
                        R.string.settings_permission_allowed
                    } else {
                        R.string.settings_permission_denied
                    },
                ),
                onClick = { openSystemSettings(context, permissionStatus, permission, onOpenFailed) },
                style = EinkListRowStyle.Plain,
            )
        }
    }
}

private fun EinkPagedLayoutScope.dataSection(dataRows: DataTransferRows, onOpenScreens: (() -> Unit)?) {
    section("data") {
        row("heading") { Heading(stringResource(R.string.portability_heading), onOpenScreens) }
        row("export") {
            val busy = dataRows.busy
            EinkListRow(
                title = stringResource(R.string.portability_export_title),
                supportingText = stringResource(
                    if (busy == R.string.portability_exporting) {
                        R.string.portability_exporting
                    } else {
                        R.string.portability_export_supporting
                    },
                ),
                enabled = busy == null,
                onClick = dataRows.export,
                style = EinkListRowStyle.Plain,
            )
        }
        row("import") {
            val busy = dataRows.busy
            EinkListRow(
                title = stringResource(R.string.portability_import_title),
                supportingText = stringResource(
                    if (busy == R.string.portability_importing) {
                        R.string.portability_importing
                    } else {
                        R.string.portability_import_supporting
                    },
                ),
                enabled = busy == null,
                onClick = dataRows.import,
                style = EinkListRowStyle.Plain,
            )
        }
    }
}

/** What the export and import rows need: whether a transfer runs ([busy]) and how to start each. */
private class DataTransferRows(
    private val busyState: State<Int?>,
    val export: () -> Unit,
    val import: () -> Unit,
) {
    /** The supporting-text string of the running transfer, or null when idle. */
    val busy: Int? get() = busyState.value
}

/** Export and import launchers that hand a picked document to [dataTransfer] and report through [onMessage]. */
@Composable
private fun rememberDataTransferRows(dataTransfer: DataTransfer, onMessage: (String) -> Unit): DataTransferRows {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val busyState = remember { mutableStateOf<Int?>(null) }
    var busy by busyState

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null && busy == null) {
            busy = R.string.portability_exporting
            scope.launch {
                val message = try {
                    when (val result = dataTransfer.exportTo(uri)) {
                        is ExportResult.Exported -> resources.getString(
                            R.string.portability_export_success,
                            result.labelCount,
                            result.sessionCount,
                        )
                        ExportResult.Failed -> resources.getString(R.string.portability_export_failed)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    resources.getString(R.string.portability_export_failed)
                } finally {
                    busy = null
                }
                onMessage(message)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && busy == null) {
            busy = R.string.portability_importing
            scope.launch {
                val message = try {
                    importMessage(resources, dataTransfer.importFrom(uri))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    resources.getString(R.string.portability_import_read_failed)
                } finally {
                    busy = null
                }
                onMessage(message)
            }
        }
    }

    return DataTransferRows(
        busyState = busyState,
        export = { if (busy == null) exportLauncher.launch("eink-pomodoro-${LocalDate.now()}.json") },
        import = {
            if (busy == null) {
                importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            }
        },
    )
}

private fun importMessage(resources: android.content.res.Resources, result: ImportResult): String = when (result) {
    is ImportResult.Imported -> resources.getString(
        R.string.portability_import_success,
        result.sessionsAdded,
        result.labelsAdded,
        result.sessionsSkipped,
    )
    is ImportResult.UnsupportedVersion ->
        resources.getString(R.string.portability_import_unsupported_version, result.version)
    ImportResult.Invalid -> resources.getString(R.string.portability_import_invalid)
    ImportResult.TooLarge -> resources.getString(R.string.portability_import_too_large)
    ImportResult.ReadFailed -> resources.getString(R.string.portability_import_read_failed)
    ImportResult.WriteFailed -> resources.getString(R.string.portability_import_write_failed)
}

private fun openSystemSettings(
    context: Context,
    permissionStatus: PermissionStatus,
    permission: AppPermission,
    onOpenFailed: () -> Unit,
) {
    try {
        context.startActivity(permissionStatus.settingsIntent(permission))
    } catch (e: ActivityNotFoundException) {
        onOpenFailed()
    } catch (e: SecurityException) {
        onOpenFailed()
    }
}

private fun permissionName(permission: AppPermission): Int = when (permission) {
    AppPermission.NOTIFICATIONS -> R.string.settings_permission_notifications
    AppPermission.FULL_SCREEN_INTENT -> R.string.settings_permission_full_screen
    AppPermission.BATTERY_OPTIMIZATION -> R.string.settings_permission_battery
}

/**
 * A section heading. Each section starts a page, so the heading also carries the screens panel's
 * "Go to" accessibility action (see [openScreensAction]): TalkBack can open the panel from every
 * section, not only from the screen title on the first page.
 */
@Composable
private fun Heading(text: String, onOpenScreens: (() -> Unit)?) {
    BasicText(
        text = text,
        modifier = Modifier.semantics { heading() }
            .openScreensAction(stringResource(R.string.nav_panel_title), onOpenScreens),
        style = EinkTheme.typography.title.copy(color = EinkTheme.colors.content),
    )
}
