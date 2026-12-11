package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.EinkBanner
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkSpacing

/** Test tag of the notifications-denied banner. */
internal const val TIMER_NOTIFICATIONS_BANNER_TAG = "timer_notifications_banner"

/**
 * Whether notifications are denied, refreshed from [permissionStatus] on every resume, since
 * returning from system settings changes the permission outside the app. Call it once per screen,
 * never inside the notices or footer slot of a scaffold, which composes them more than once.
 */
@Composable
internal fun collectNotificationsDenied(permissionStatus: PermissionStatus): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permissionStatus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionStatus.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val states by permissionStatus.states.collectAsState()
    return states[AppPermission.NOTIFICATIONS] == PermissionState.DENIED
}

/**
 * Banner shown while notifications are denied; the timer itself is unaffected. Stateless, so the
 * scaffold can compose it more than once. Its short message keeps it, "Open settings" included,
 * within one page at 2x font on a 320 x 470 dp screen.
 */
@Composable
internal fun NotificationsNotice(permissionStatus: PermissionStatus) {
    val context = LocalContext.current
    EinkBanner(
        message = stringResource(R.string.timer_notifications_denied_short),
        modifier = Modifier
            .padding(bottom = EinkSpacing.md)
            .testTag(TIMER_NOTIFICATIONS_BANNER_TAG),
        actionLabel = stringResource(R.string.timer_notifications_open_settings),
        onAction = { openNotificationSettings(context, permissionStatus) },
    )
}

private fun openNotificationSettings(context: Context, permissionStatus: PermissionStatus) {
    try {
        context.startActivity(permissionStatus.settingsIntent(AppPermission.NOTIFICATIONS))
    } catch (e: ActivityNotFoundException) {
        // Nothing to open; the banner stays so the user still knows alerts are off.
    } catch (e: SecurityException) {
        // Same: leave the banner in place.
    }
}
