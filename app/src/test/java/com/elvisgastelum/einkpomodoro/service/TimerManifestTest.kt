package com.elvisgastelum.einkpomodoro.service

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerManifestTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val packageInfo
        get() = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PERMISSIONS,
        )

    @Test
    fun timerServiceIsPrivateSpecialUseForegroundService() {
        val info = packageInfo.services!!.first { it.name == TimerService::class.java.name }
        assertFalse(info.exported)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, info.foregroundServiceType)
    }

    /**
     * Robolectric's PackageManager does not expose `<property>` elements (getProperty throws
     * NameNotFoundException), so the declaration is asserted on the app manifest source instead.
     */
    @Test
    fun timerServiceDeclaresTheSpecialUseSubtypeProperty() {
        val manifest = File("src/main/AndroidManifest.xml")
        assertTrue("manifest not found at ${manifest.absolutePath}", manifest.exists())
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifest)
        val androidNs = "http://schemas.android.com/apk/res/android"
        val services = document.getElementsByTagName("service")
        val service = (0 until services.length).map { services.item(it) as Element }
            .first { it.getAttributeNS(androidNs, "name") == ".service.TimerService" }
        val properties = service.getElementsByTagName("property")
        val subtype = (0 until properties.length).map { properties.item(it) as Element }
            .firstOrNull { it.getAttributeNS(androidNs, "name") == "android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" }
        assertNotNull("special use subtype property missing", subtype)
        assertFalse(subtype!!.getAttributeNS(androidNs, "value").isBlank())
    }

    @Test
    fun foregroundServiceAndAlarmPermissionsAreRequested() {
        val requested = packageInfo.requestedPermissions!!.toSet()
        listOf(
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.POST_NOTIFICATIONS",
        ).forEach { assertTrue("missing $it", it in requested) }
    }

    @Test
    fun alarmReceiverIsDeclaredAndPrivate() {
        val receiver = packageInfo.receivers!!.firstOrNull { it.name == TimerAlarmReceiver::class.java.name }
        assertNotNull(receiver)
        assertFalse(receiver!!.exported)
    }
}
