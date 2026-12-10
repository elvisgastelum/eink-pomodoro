package com.elvisgastelum.einkpomodoro.permissions

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [FullScreenIntentShadow::class])
class SystemPermissionStatusTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val power = app.getSystemService(PowerManager::class.java)

    @Before
    fun resetFullScreenIntent() {
        FullScreenIntentShadow.allowed = true
    }

    private fun grantNotifications() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notifications).setNotificationsEnabled(true)
    }

    private fun setFullScreenIntentAllowed(allowed: Boolean) {
        FullScreenIntentShadow.allowed = allowed
    }

    @Test
    fun notificationsGrantedWhenRuntimePermissionAndSwitchAreOn() {
        grantNotifications()
        assertEquals(PermissionState.GRANTED, SystemPermissionStatus(app).state(AppPermission.NOTIFICATIONS))
    }

    @Test
    fun notificationsDeniedWhenRuntimePermissionIsDenied() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notifications).setNotificationsEnabled(true)
        assertEquals(PermissionState.DENIED, SystemPermissionStatus(app).state(AppPermission.NOTIFICATIONS))
    }

    @Test
    fun notificationsDeniedWhenSwitchIsOff() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notifications).setNotificationsEnabled(false)
        assertEquals(PermissionState.DENIED, SystemPermissionStatus(app).state(AppPermission.NOTIFICATIONS))
    }

    @Test
    fun fullScreenIntentGrantedWhenSystemAllowsIt() {
        setFullScreenIntentAllowed(true)
        assertEquals(PermissionState.GRANTED, SystemPermissionStatus(app).state(AppPermission.FULL_SCREEN_INTENT))
    }

    @Test
    fun fullScreenIntentDeniedWhenSystemBlocksIt() {
        setFullScreenIntentAllowed(false)
        assertEquals(PermissionState.DENIED, SystemPermissionStatus(app).state(AppPermission.FULL_SCREEN_INTENT))
    }

    @Test
    fun batteryOptimizationGrantedWhenIgnored() {
        shadowOf(power).setIgnoringBatteryOptimizations(app.packageName, true)
        assertEquals(PermissionState.GRANTED, SystemPermissionStatus(app).state(AppPermission.BATTERY_OPTIMIZATION))
    }

    @Test
    fun batteryOptimizationDeniedWhenOptimized() {
        shadowOf(power).setIgnoringBatteryOptimizations(app.packageName, false)
        assertEquals(PermissionState.DENIED, SystemPermissionStatus(app).state(AppPermission.BATTERY_OPTIMIZATION))
    }

    @Test
    fun statesHoldAllThreeKeys() {
        val states = SystemPermissionStatus(app).states.value
        assertEquals(AppPermission.entries.toSet(), states.keys)
    }

    @Test
    fun refreshPicksUpChangesMadeAfterConstruction() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(power).setIgnoringBatteryOptimizations(app.packageName, false)
        val status = SystemPermissionStatus(app)
        assertEquals(PermissionState.DENIED, status.states.value[AppPermission.NOTIFICATIONS])
        assertEquals(PermissionState.DENIED, status.states.value[AppPermission.BATTERY_OPTIMIZATION])

        grantNotifications()
        shadowOf(power).setIgnoringBatteryOptimizations(app.packageName, true)
        assertEquals(PermissionState.DENIED, status.state(AppPermission.NOTIFICATIONS))

        status.refresh()

        assertEquals(PermissionState.GRANTED, status.states.value[AppPermission.NOTIFICATIONS])
        assertEquals(PermissionState.GRANTED, status.states.value[AppPermission.BATTERY_OPTIMIZATION])
        assertEquals(PermissionState.GRANTED, status.state(AppPermission.NOTIFICATIONS))
    }

    @Test
    fun everyPermissionIsApplicableOnApi35() {
        val status = SystemPermissionStatus(app)
        AppPermission.entries.forEach { assertTrue(status.isApplicable(it)) }
    }

    @Test
    fun notificationsSettingsIntent() {
        val intent = SystemPermissionStatus(app).settingsIntent(AppPermission.NOTIFICATIONS)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun fullScreenIntentSettingsIntent() {
        val intent = SystemPermissionStatus(app).settingsIntent(AppPermission.FULL_SCREEN_INTENT)
        assertEquals(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, intent.action)
        assertEquals(Uri.parse("package:${app.packageName}"), intent.data)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun batterySettingsIntentOpensTheSystemListWithoutAPackage() {
        val intent = SystemPermissionStatus(app).settingsIntent(AppPermission.BATTERY_OPTIMIZATION)
        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, intent.action)
        assertNull(intent.data)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    @Config(sdk = [33])
    fun fullScreenIntentIsImplicitlyGrantedAndNotApplicableBelowApi34() {
        val status = SystemPermissionStatus(app)
        assertEquals(PermissionState.GRANTED, status.state(AppPermission.FULL_SCREEN_INTENT))
        assertFalse(status.isApplicable(AppPermission.FULL_SCREEN_INTENT))
        assertTrue(status.isApplicable(AppPermission.NOTIFICATIONS))
        assertTrue(status.isApplicable(AppPermission.BATTERY_OPTIMIZATION))
        val intent = status.settingsIntent(AppPermission.FULL_SCREEN_INTENT)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}

/**
 * Robolectric 4.18.1 has no setter for NotificationManager.canUseFullScreenIntent(), so this shadow
 * adds one; each test resets the flag to allowed.
 */
@Implements(NotificationManager::class)
class FullScreenIntentShadow : ShadowNotificationManager() {

    @Implementation
    fun canUseFullScreenIntent(): Boolean = allowed

    companion object {
        @JvmStatic
        var allowed: Boolean = true
    }
}
