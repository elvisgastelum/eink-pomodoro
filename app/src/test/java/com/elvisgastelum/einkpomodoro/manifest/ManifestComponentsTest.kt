package com.elvisgastelum.einkpomodoro.manifest

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.service.TimerBroadcasts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManifestComponentsTest {

    private val context: Context = ApplicationProvider.getApplicationContext<Context>()
    private val pm: PackageManager = context.packageManager
    private val pkg: String = context.packageName

    @Test
    fun rearmReceiverHandlesBootPackageReplaceAndClockChanges() {
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        actions.forEach { action ->
            assertTrue(
                "RearmReceiver must handle $action",
                receiversFor(action).contains(REARM_RECEIVER),
            )
        }
    }

    @Test
    fun rearmReceiverIgnoresLockedBootCompleted() {
        assertFalse(
            "RearmReceiver must not handle LOCKED_BOOT_COMPLETED",
            receiversFor("android.intent.action.LOCKED_BOOT_COMPLETED").contains(REARM_RECEIVER),
        )
    }

    @Test
    fun sessionEndedActionResolvesToSessionEndedReceiver() {
        assertTrue(
            "ACTION_SESSION_ENDED must resolve to SessionEndedReceiver",
            receiversFor(TimerBroadcasts.ACTION_SESSION_ENDED).contains(SESSION_ENDED_RECEIVER),
        )
    }

    @Test
    fun widgetUpdateAndTimerStateActionsResolveToTimerWidgetReceiver() {
        listOf(
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            TimerBroadcasts.ACTION_TIMER_STATE_CHANGED,
        ).forEach { action ->
            assertTrue(
                "$action must resolve to TimerWidgetReceiver",
                receiversFor(action).contains(TIMER_WIDGET_RECEIVER),
            )
        }
    }

    @Test
    fun internalReceiversAreNotExported() {
        listOf(REARM_RECEIVER, SESSION_ENDED_RECEIVER, TIMER_WIDGET_RECEIVER).forEach { name ->
            val receiver = declaredReceiver(name)
            assertFalse("$name must not be exported", receiver.exported)
        }
    }

    @Test
    fun manifestRequestsBootFullScreenIntentAndVibratePermissions() {
        val requested = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
            .requestedPermissions
            ?.toList()
            .orEmpty()
        listOf(
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.USE_FULL_SCREEN_INTENT",
            "android.permission.VIBRATE",
        ).forEach { permission ->
            assertTrue("Manifest must request $permission", requested.contains(permission))
        }
    }

    @Test
    fun timerWidgetReceiverPointsAtWidgetInfoXml() {
        val componentName = ComponentName(pkg, TIMER_WIDGET_RECEIVER)
        val receiverInfo = try {
            pm.getReceiverInfo(componentName, PackageManager.GET_META_DATA)
        } catch (e: PackageManager.NameNotFoundException) {
            fail("TimerWidgetReceiver is missing from the manifest: ${e.message}")
            return
        }
        val metaData = receiverInfo.metaData
        assertNotNull("TimerWidgetReceiver must declare meta-data", metaData)
        val declaredId = metaData.getInt(APPWIDGET_PROVIDER_META, 0)
        assertNotEquals(
            "TimerWidgetReceiver must point at a widget_info resource",
            0,
            declaredId,
        )
        assertEquals(widgetInfoResourceId(), declaredId)
    }

    @Test
    fun widgetInfoDeclaresNoPeriodicUpdates() {
        val id = widgetInfoResourceId()
        assertNotEquals("widget_info resource must exist", 0, id)
        val parser = context.resources.getXml(id)
        val updatePeriod = try {
            advanceToTag(parser, "appwidget-provider")
            parser.getAttributeIntValue(ANDROID_NS, "updatePeriodMillis", -1)
        } finally {
            parser.close()
        }
        assertEquals("widget_info must declare updatePeriodMillis 0", 0, updatePeriod)
    }

    @Test
    fun alertActivityIsPortraitAndNotExported() {
        val activities = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities
            ?: emptyArray()
        val alert = activities.firstOrNull { it.name == ALERT_ACTIVITY }
        assertNotNull("AlertActivity must be declared in the manifest", alert)
        alert!!
        assertEquals(
            "AlertActivity must be locked to portrait",
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            alert.screenOrientation,
        )
        assertFalse("AlertActivity must not be exported", alert.exported)
    }

    private fun receiversFor(action: String): List<String> =
        pm.queryBroadcastReceivers(Intent(action).setPackage(pkg), 0)
            .map { it.activityInfo.name }

    private fun declaredReceiver(name: String): ActivityInfo {
        val receivers = pm.getPackageInfo(pkg, PackageManager.GET_RECEIVERS).receivers
            ?: emptyArray()
        val receiver = receivers.firstOrNull { it.name == name }
        assertNotNull("$name must be declared in the manifest", receiver)
        return receiver!!
    }

    private fun widgetInfoResourceId(): Int =
        context.resources.getIdentifier("widget_info", "xml", context.packageName)

    private fun advanceToTag(parser: XmlPullParser, tag: String) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == tag) return
            event = parser.next()
        }
        fail("widget_info.xml has no <$tag> element")
    }

    private companion object {
        const val REARM_RECEIVER = "com.elvisgastelum.einkpomodoro.rearm.RearmReceiver"
        const val SESSION_ENDED_RECEIVER = "com.elvisgastelum.einkpomodoro.alerts.SessionEndedReceiver"
        const val TIMER_WIDGET_RECEIVER = "com.elvisgastelum.einkpomodoro.widget.TimerWidgetReceiver"
        const val ALERT_ACTIVITY = "com.elvisgastelum.einkpomodoro.alerts.AlertActivity"
        const val APPWIDGET_PROVIDER_META = "android.appwidget.provider"
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
