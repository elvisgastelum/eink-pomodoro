package com.elvisgastelum.einkpomodoro.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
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
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.WithFontScale
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import com.elvisgastelum.einkpomodoro.ui.navigation.SCREEN_TITLE_TAG
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every write fails, so changing a setting shows the write-failure banner. */
private class BannerFailingStore : SettingsStore {
    override val settings: Flow<Settings> = MutableStateFlow(Settings.DEFAULT)
    override suspend fun setWorkMinutes(value: Int) = fail()
    override suspend fun setShortBreakMinutes(value: Int) = fail()
    override suspend fun setLongBreakMinutes(value: Int) = fail()
    override suspend fun setLongBreakInterval(value: Int) = fail()
    override suspend fun setDisplayCadence(value: DisplayCadence) = fail()
    override suspend fun setTheme(value: ThemeMode) = fail()
    override suspend fun setDoubleTapAction(value: DoubleTapAction) = fail()
    override suspend fun setKeepScreenOn(value: Boolean) = fail()
    override suspend fun setSoundEnabled(value: Boolean) = fail()
    override suspend fun setVibrationEnabled(value: Boolean) = fail()
    override suspend fun setFullScreenAlertEnabled(value: Boolean) = fail()
    override suspend fun setAutoStartEnabled(value: Boolean) = fail()

    private fun fail(): Unit = throw IOException("disk")
}

private class BannerPermissions : PermissionStatus {
    override val states: StateFlow<Map<AppPermission, PermissionState>> =
        MutableStateFlow(AppPermission.entries.associateWith { PermissionState.DENIED })
    override fun state(permission: AppPermission) = PermissionState.DENIED
    override fun refresh() = Unit
    override fun settingsIntent(permission: AppPermission) = Intent("test.OPEN_${permission.name}")
    override fun isApplicable(permission: AppPermission) = true
}

/** Export fails, so exporting shows the transfer banner. */
private class BannerFailingTransfer : DataTransfer {
    override suspend fun exportTo(uri: Uri): ExportResult = ExportResult.Failed
    override suspend fun importFrom(uri: Uri): ImportResult = ImportResult.ReadFailed
}

/** Answers every file picker with the same document. */
private class BannerPickerRegistry : ActivityResultRegistry() {
    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        @Suppress("UNCHECKED_CAST")
        dispatchResult(requestCode, Uri.parse("content://test/doc") as O)
    }
}

/**
 * The Settings banners follow the timer's notices rule: fixed above the pages while they take at
 * most half of the height, otherwise the first rows of the first page, so they never crowd out the
 * settings pages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsBannersTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        // Unresolvable system-settings intents fail, so opening a permission shows the open banner.
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
    }

    private fun show(fontScale: Float, size: DpSize? = null) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = BannerPickerRegistry()
        }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                EinkTheme {
                    WithFontScale(fontScale) {
                        Box(if (size != null) Modifier.requiredSize(size) else Modifier.fillMaxSize()) {
                            SettingsContent(
                                BannerFailingStore(),
                                BannerPermissions(),
                                hasVibrator = true,
                                navigate = {},
                                dataTransfer = BannerFailingTransfer(),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private val writeBanner get() = str(R.string.settings_error_write)
    private val openBanner get() = str(R.string.settings_error_open)
    private val transferBanner get() = str(R.string.portability_export_failed)
    private val banners get() = listOf(writeBanner, openBanner, transferBanner)

    private fun row(nameRes: Int) = hasText(str(nameRes)) and hasClickAction()

    private fun increase(labelRes: Int) =
        hasContentDescription(str(R.string.designsystem_stepper_increase, str(labelRes)))

    private fun placed(matcher: SemanticsMatcher) =
        rule.onAllNodes(matcher).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }

    private fun waitForText(text: String) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    /** Pages to [matcher], checks it is on screen and taps it. */
    private fun tap(matcher: SemanticsMatcher) {
        rule.pageTo(matcher).assertIsDisplayed().performClick()
        rule.waitForIdle()
    }

    private fun showWriteBanner() {
        tap(increase(R.string.settings_work_label))
        waitForText(writeBanner)
    }

    private fun showOpenBanner() {
        tap(row(R.string.settings_permission_notifications))
        waitForText(openBanner)
    }

    private fun showTransferBanner() {
        tap(row(R.string.portability_export_title))
        waitForText(transferBanner)
    }

    private fun y(matcher: SemanticsMatcher) = rule.onNode(matcher).fetchSemanticsNode().positionInRoot.y

    @Test
    fun bannerStaysFixedAbovePagesAtNormalFontScale() {
        show(fontScale = 1f)
        showWriteBanner()

        rule.pageTo(hasTestTag(SCREEN_TITLE_TAG)).assertIsDisplayed()
        rule.pageTo(hasText(writeBanner)).assertIsDisplayed()
        assertTrue(y(hasText(writeBanner)) < y(hasTestTag(SCREEN_TITLE_TAG)))

        // Still on screen on the last page, without paging back: it sits above the pages.
        rule.pageTo(row(R.string.portability_import_title)).assertIsDisplayed()
        assertFalse(placed(hasTestTag(SCREEN_TITLE_TAG)))
        assertTrue(placed(hasText(writeBanner)))
        rule.onNode(hasText(writeBanner)).assertIsDisplayed()
    }

    @Test
    fun allBannersJoinThePagesAtLargeFontOnASmallScreen() {
        show(fontScale = 2f, size = DpSize(320.dp, 400.dp))
        showTransferBanner()
        showWriteBanner()
        showOpenBanner()

        // Every banner and every setting can be reached by paging.
        banners.forEach { rule.pageTo(hasText(it)).assertIsDisplayed() }
        listOf(
            hasTestTag(SCREEN_TITLE_TAG),
            increase(R.string.settings_work_label),
            increase(R.string.settings_interval_label),
            hasText(str(R.string.settings_keep_screen_on)) and isToggleable(),
            hasText(str(R.string.settings_double_tap_off)) and isSelectable(),
            hasText(str(R.string.settings_auto_start)) and isToggleable(),
            row(R.string.settings_permission_battery),
            row(R.string.portability_import_title),
        ).forEach { rule.pageTo(it).assertIsDisplayed() }

        // The banners joined the pages: the last page shows none of them.
        assertTrue(banners.none { placed(hasText(it)) })
    }
}
