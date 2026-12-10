package com.elvisgastelum.einkpomodoro.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.data.settings.ThemeMode
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoice
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkChoiceGroup
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkListRow
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkStepper
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkToggle
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.io.IOException
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val MAX_WORK_MINUTES = 180
private const val MAX_BREAK_MINUTES = 60
private const val MAX_INTERVAL = 12

/** The settings screen body: edits [store], shows [permissionStatus] and opens its system screens. */
@Composable
internal fun SettingsContent(
    store: SettingsStore,
    permissionStatus: PermissionStatus,
    hasVibrator: Boolean,
    navigate: (String) -> Unit,
    dataTransfer: DataTransfer? = null,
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

    Column(modifier = Modifier.fillMaxSize()) {
        // Banners stay outside the scroll so a failure is always visible.
        if (writeFailed) {
            EinkBanner(
                message = stringResource(R.string.settings_error_write),
                modifier = Modifier.padding(start = EinkSpacing.lg, top = EinkSpacing.lg, end = EinkSpacing.lg),
                actionLabel = stringResource(R.string.settings_dismiss),
                onAction = { writeFailed = false },
            )
        }
        if (openFailed) {
            EinkBanner(
                message = stringResource(R.string.settings_error_open),
                modifier = Modifier.padding(start = EinkSpacing.lg, top = EinkSpacing.lg, end = EinkSpacing.lg),
                actionLabel = stringResource(R.string.settings_dismiss),
                onAction = { openFailed = false },
            )
        }
        transferMessage?.let { message ->
            EinkBanner(
                message = message,
                modifier = Modifier.padding(start = EinkSpacing.lg, top = EinkSpacing.lg, end = EinkSpacing.lg),
                actionLabel = stringResource(R.string.portability_dismiss),
                onAction = { transferMessage = null },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(EinkSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(EinkSpacing.md),
        ) {
            BasicText(
                text = stringResource(R.string.nav_title_settings),
                modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() },
                style = EinkTheme.typography.headline.copy(color = EinkTheme.colors.content),
            )
            EinkButton(
                text = stringResource(R.string.nav_back_to_timer),
                onClick = { navigate(Routes.TIMER) },
            )
            BasicText(
                text = stringResource(R.string.settings_note),
                style = EinkTheme.typography.body.copy(color = EinkTheme.colors.content),
            )
            val current = settings
            if (current != null) {
                TimerSection(current, ::write)
                DisplaySection(current, ::write)
                AlertsSection(current, hasVibrator, ::write)
                PermissionsSection(permissionStatus, onOpenFailed = { openFailed = true })
                if (dataTransfer != null) {
                    DataSection(dataTransfer, onMessage = { transferMessage = it })
                }
            }
        }
    }
}

@Composable
private fun TimerSection(settings: Settings, write: (suspend SettingsStore.() -> Unit) -> Unit) {
    Heading(stringResource(R.string.settings_timer_heading))
    DurationStepper(R.string.settings_work_label, settings.workMinutes, MAX_WORK_MINUTES) {
        write { setWorkMinutes(it) }
    }
    DurationStepper(R.string.settings_short_break_label, settings.shortBreakMinutes, MAX_BREAK_MINUTES) {
        write { setShortBreakMinutes(it) }
    }
    DurationStepper(R.string.settings_long_break_label, settings.longBreakMinutes, MAX_BREAK_MINUTES) {
        write { setLongBreakMinutes(it) }
    }
    EinkStepper(
        value = settings.longBreakInterval,
        onValueChange = { write { setLongBreakInterval(it) } },
        label = stringResource(R.string.settings_interval_label),
        range = 1..maxOf(MAX_INTERVAL, settings.longBreakInterval),
    )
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

@Composable
private fun DisplaySection(settings: Settings, write: (suspend SettingsStore.() -> Unit) -> Unit) {
    Heading(stringResource(R.string.settings_display_heading))
    EinkChoiceGroup(
        options = listOf(
            EinkChoice(DisplayCadence.PerMinute, stringResource(R.string.settings_cadence_per_minute)),
            EinkChoice(DisplayCadence.PerSecond, stringResource(R.string.settings_cadence_per_second)),
        ),
        selected = settings.displayCadence,
        onSelect = { write { setDisplayCadence(it) } },
        label = stringResource(R.string.settings_cadence_label),
    )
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
    EinkToggle(
        checked = settings.keepScreenOn,
        onCheckedChange = { write { setKeepScreenOn(it) } },
        label = stringResource(R.string.settings_keep_screen_on),
    )
}

@Composable
private fun AlertsSection(
    settings: Settings,
    hasVibrator: Boolean,
    write: (suspend SettingsStore.() -> Unit) -> Unit,
) {
    Heading(stringResource(R.string.settings_alerts_heading))
    EinkToggle(
        checked = settings.soundEnabled,
        onCheckedChange = { write { setSoundEnabled(it) } },
        label = stringResource(R.string.settings_sound),
    )
    if (hasVibrator) {
        EinkToggle(
            checked = settings.vibrationEnabled,
            onCheckedChange = { write { setVibrationEnabled(it) } },
            label = stringResource(R.string.settings_vibration),
        )
    }
    EinkToggle(
        checked = settings.fullScreenAlertEnabled,
        onCheckedChange = { write { setFullScreenAlertEnabled(it) } },
        label = stringResource(R.string.settings_full_screen_alert),
    )
    EinkToggle(
        checked = settings.autoStartEnabled,
        onCheckedChange = { write { setAutoStartEnabled(it) } },
        label = stringResource(R.string.settings_auto_start),
    )
}

@Composable
private fun PermissionsSection(permissionStatus: PermissionStatus, onOpenFailed: () -> Unit) {
    val context = LocalContext.current
    val states by permissionStatus.states.collectAsState()

    // Returning from system settings changes a permission outside the app.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permissionStatus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionStatus.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Heading(stringResource(R.string.settings_permissions_heading))
    AppPermission.entries.filter { permissionStatus.isApplicable(it) }.forEach { permission ->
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
        )
    }
}

/** Export and import rows that hand a picked document to [dataTransfer] and report through [onMessage]. */
@Composable
private fun DataSection(dataTransfer: DataTransfer, onMessage: (String) -> Unit) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<Int?>(null) }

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

    Heading(stringResource(R.string.portability_heading))
    EinkListRow(
        title = stringResource(R.string.portability_export_title),
        supportingText = stringResource(
            if (busy == R.string.portability_exporting) R.string.portability_exporting else R.string.portability_export_supporting,
        ),
        enabled = busy == null,
        onClick = { if (busy == null) exportLauncher.launch("eink-pomodoro-${LocalDate.now()}.json") },
    )
    EinkListRow(
        title = stringResource(R.string.portability_import_title),
        supportingText = stringResource(
            if (busy == R.string.portability_importing) R.string.portability_importing else R.string.portability_import_supporting,
        ),
        enabled = busy == null,
        onClick = {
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

@Composable
private fun Heading(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.semantics { heading() },
        style = EinkTheme.typography.title.copy(color = EinkTheme.colors.content),
    )
}
