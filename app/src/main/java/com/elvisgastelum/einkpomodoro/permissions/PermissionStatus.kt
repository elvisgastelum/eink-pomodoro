package com.elvisgastelum.einkpomodoro.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A permission or system exemption the app needs to alert reliably. */
enum class AppPermission {
    /** Posting notifications (runtime permission plus the app notification switch). */
    NOTIFICATIONS,

    /** Showing the session-end alert over the lock screen. */
    FULL_SCREEN_INTENT,

    /** Being exempt from battery optimization so timers keep running. */
    BATTERY_OPTIMIZATION,
}

/** Whether the system currently allows an [AppPermission]. */
enum class PermissionState { GRANTED, DENIED }

/** Read-only view of the permissions the app depends on, shared by onboarding, settings and banners. */
interface PermissionStatus {
    /** Last known state of every [AppPermission] (all keys always present). */
    val states: StateFlow<Map<AppPermission, PermissionState>>

    /** Last known state of [permission], the same value as `states.value[permission]`. */
    fun state(permission: AppPermission): PermissionState

    /** Re-reads the system; call when the user returns from system settings (ON_RESUME). */
    fun refresh()

    /** Intent that opens the system screen where the user can change [permission]. */
    fun settingsIntent(permission: AppPermission): Intent

    /** False when [permission] does not exist on this API level (full-screen intent below 34). */
    fun isApplicable(permission: AppPermission): Boolean
}

/**
 * [PermissionStatus] read from the system.
 *
 * Battery optimization deliberately opens the system list
 * ([Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS]) instead of the direct request dialog,
 * because the manifest does not declare REQUEST_IGNORE_BATTERY_OPTIMIZATIONS by design.
 */
class SystemPermissionStatus(context: Context) : PermissionStatus {

    private val context = context.applicationContext
    private val notificationManager = this.context.getSystemService(NotificationManager::class.java)
    private val powerManager = this.context.getSystemService(PowerManager::class.java)

    private val mutableStates = MutableStateFlow(read())

    override val states: StateFlow<Map<AppPermission, PermissionState>> = mutableStates.asStateFlow()

    override fun state(permission: AppPermission): PermissionState =
        states.value.getValue(permission)

    override fun refresh() {
        mutableStates.value = read()
    }

    override fun isApplicable(permission: AppPermission): Boolean =
        permission != AppPermission.FULL_SCREEN_INTENT || fullScreenIntentIsRuntime()

    override fun settingsIntent(permission: AppPermission): Intent {
        val intent = when (permission) {
            AppPermission.NOTIFICATIONS -> notificationSettings()
            AppPermission.FULL_SCREEN_INTENT ->
                if (fullScreenIntentIsRuntime()) {
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData("package:${context.packageName}".toUri())
                } else {
                    notificationSettings()
                }
            AppPermission.BATTERY_OPTIMIZATION ->
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun notificationSettings(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private fun read(): Map<AppPermission, PermissionState> = mapOf(
        AppPermission.NOTIFICATIONS to granted(notificationsGranted()),
        AppPermission.FULL_SCREEN_INTENT to granted(fullScreenIntentGranted()),
        AppPermission.BATTERY_OPTIMIZATION to
            granted(powerManager.isIgnoringBatteryOptimizations(context.packageName)),
    )

    private fun notificationsGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED && notificationManager.areNotificationsEnabled()

    private fun fullScreenIntentGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

    /** The full-screen intent permission is user-revocable only from API 34. */
    private fun fullScreenIntentIsRuntime(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    private fun granted(value: Boolean) = if (value) PermissionState.GRANTED else PermissionState.DENIED
}
