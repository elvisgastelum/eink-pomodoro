package com.elvisgastelum.einkpomodoro.ui.onboarding

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.permissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButton
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkButtonStyle
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkPagedLayout
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.rememberEinkPagedState
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.Routes
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.io.IOException
import java.text.BreakIterator
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Onboarding screen (route [Routes.ONBOARDING]): one step per applicable permission, each with a
 * primary action and Skip. Finishing or skipping the last step stores onboardingDone and opens the
 * timer. Each step is paged: fixed header, paged step content, and actions fixed below so Skip and
 * Next stay reachable on every page. Later tickets keep this signature and route.
 */
@Composable
fun OnboardingScreen(container: AppContainer, navigate: (route: String) -> Unit) {
    val status = remember { permissionStatus(container) }
    val states by status.states.collectAsState()
    val steps = remember {
        AppPermission.entries.filter { status.isApplicable(it) }
    }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var finishing by remember { mutableStateOf(false) }

    // Returning from system settings changes the permission outside the app.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, status) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) status.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activity = LocalActivity.current
    var notificationRequested by rememberSaveable { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { status.refresh() }

    val finish: () -> Unit = {
        if (!finishing) {
            finishing = true
            scope.launch {
                try {
                    container.settingsRepository.setOnboardingDone(true)
                } catch (e: IOException) {
                    // The user still reaches the timer; onboarding shows again next launch.
                }
                navigate(Routes.TIMER)
            }
        }
    }

    val index = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val isLastStep = index == steps.lastIndex
    val advance: () -> Unit = { if (isLastStep) finish() else stepIndex = index + 1 }

    OnboardingContent(
        step = step,
        stepNumber = index + 1,
        stepCount = steps.size,
        state = states[step] ?: PermissionState.DENIED,
        isLastStep = isLastStep,
        onPrimary = {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            val needsSettings = step != AppPermission.NOTIFICATIONS ||
                ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED ||
                (notificationRequested &&
                    activity?.shouldShowRequestPermissionRationale(permission) != true)
            if (!needsSettings) {
                notificationRequested = true
                notificationLauncher.launch(permission)
            } else {
                try {
                    context.startActivity(status.settingsIntent(step))
                } catch (e: ActivityNotFoundException) {
                    // No settings screen on this device: stay on the step so the user can skip.
                }
            }
        },
        onSkip = advance,
        onNext = advance,
    )
}

/**
 * Stateless body of one onboarding step: a fixed header, the step content in a paged layout, and
 * the actions fixed below it so Skip and Next stay reachable on every page.
 */
@Composable
internal fun OnboardingContent(
    step: AppPermission,
    stepNumber: Int,
    stepCount: Int,
    state: PermissionState,
    isLastStep: Boolean,
    onPrimary: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    val (titleRes, bodyRes) = when (step) {
        AppPermission.NOTIFICATIONS ->
            R.string.onboarding_notifications_title to R.string.onboarding_notifications_body
        AppPermission.FULL_SCREEN_INTENT ->
            R.string.onboarding_full_screen_title to R.string.onboarding_full_screen_body
        AppPermission.BATTERY_OPTIMIZATION ->
            R.string.onboarding_battery_title to R.string.onboarding_battery_body
    }
    val primaryRes = if (step == AppPermission.NOTIFICATIONS) {
        R.string.onboarding_allow_notifications
    } else {
        R.string.onboarding_open_settings
    }
    val granted = state == PermissionState.GRANTED
    val locale = LocalConfiguration.current.locales[0]
    val bodyText = if (step == AppPermission.BATTERY_OPTIMIZATION) {
        stringResource(bodyRes, stringResource(R.string.app_name))
    } else {
        stringResource(bodyRes)
    }
    val titleSource = stringResource(titleRes)
    val titleText = remember(titleSource, locale) { titleSource.uppercase(locale) }
    val sentences = remember(bodyText, locale) { bodySentences(bodyText, locale) }
    val typography = EinkTheme.typography
    val content = EinkTheme.colors.content
    Column(modifier = Modifier.fillMaxSize().padding(EinkSpacing.lg)) {
        BasicText(
            text = stringResource(R.string.nav_title_onboarding),
            modifier = Modifier.testTag(SCREEN_TITLE_TAG).semantics { heading() },
            style = typography.headline.copy(color = content),
        )
        BasicText(
            text = stringResource(R.string.onboarding_step_counter, stepNumber, stepCount),
            modifier = Modifier.padding(top = EinkSpacing.sm),
            style = typography.meta.copy(color = content),
        )
        // A new step opens on its first page.
        val pagedState = key(step) { rememberEinkPagedState() }
        EinkPagedLayout(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = EinkSpacing.lg),
            state = pagedState,
            rowSpacing = EinkSpacing.md,
        ) {
            section(step.name) {
                row("title") {
                    BasicText(
                        text = titleText,
                        modifier = Modifier.semantics { heading() },
                        style = typography.sectionHeader.copy(color = content),
                    )
                }
                row("status") {
                    if (granted) {
                        BasicText(
                            text = stringResource(R.string.onboarding_status_allowed),
                            style = typography.meta.copy(color = content),
                        )
                    } else {
                        EinkBanner(message = stringResource(R.string.onboarding_status_not_allowed))
                    }
                }
                // One row per sentence so a long body flows across pages instead of being clipped.
                rows(sentences.withIndex().toList(), key = { "body-${it.index}" }) {
                    BasicText(text = it.value, style = typography.body.copy(color = content))
                }
            }
        }
        if (granted) {
            EinkButton(
                text = stringResource(
                    if (isLastStep) R.string.nav_onboarding_get_started else R.string.onboarding_next,
                ),
                onClick = onNext,
                modifier = Modifier.padding(top = EinkSpacing.md),
                style = EinkButtonStyle.Main,
            )
        } else {
            EinkButton(
                text = stringResource(primaryRes),
                onClick = onPrimary,
                modifier = Modifier.padding(top = EinkSpacing.md),
                style = EinkButtonStyle.Main,
            )
            EinkButton(
                text = stringResource(R.string.onboarding_skip),
                onClick = onSkip,
                modifier = Modifier.padding(top = EinkSpacing.md),
            )
        }
    }
}

/** Splits [text] into trimmed, non-blank sentences for [locale]. */
internal fun bodySentences(text: String, locale: Locale): List<String> {
    val iterator = BreakIterator.getSentenceInstance(locale)
    iterator.setText(text)
    val result = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        val sentence = text.substring(start, end).trim()
        if (sentence.isNotEmpty()) result.add(sentence)
        start = end
        end = iterator.next()
    }
    return result
}
