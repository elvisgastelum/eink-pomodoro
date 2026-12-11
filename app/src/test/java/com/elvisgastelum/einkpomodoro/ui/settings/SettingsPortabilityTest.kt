package com.elvisgastelum.einkpomodoro.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.data.portability.DataTransfer
import com.elvisgastelum.einkpomodoro.data.portability.ExportResult
import com.elvisgastelum.einkpomodoro.data.portability.ImportResult
import com.elvisgastelum.einkpomodoro.data.settings.Settings
import com.elvisgastelum.einkpomodoro.permissions.AppPermission
import com.elvisgastelum.einkpomodoro.permissions.PermissionState
import com.elvisgastelum.einkpomodoro.permissions.PermissionStatus
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainButtonLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.components.assertPlainDisabledLook
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkColors
import com.elvisgastelum.einkpomodoro.ui.designsystem.theme.EinkTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class PortStore : SettingsStore {
    override val settings: Flow<Settings> = MutableStateFlow(Settings.DEFAULT)
    override suspend fun setWorkMinutes(value: Int) = Unit
    override suspend fun setShortBreakMinutes(value: Int) = Unit
    override suspend fun setLongBreakMinutes(value: Int) = Unit
    override suspend fun setLongBreakInterval(value: Int) = Unit
    override suspend fun setDisplayCadence(value: com.elvisgastelum.einkpomodoro.data.settings.DisplayCadence) = Unit
    override suspend fun setTheme(value: com.elvisgastelum.einkpomodoro.data.settings.ThemeMode) = Unit
    override suspend fun setDoubleTapAction(value: com.elvisgastelum.einkpomodoro.data.settings.DoubleTapAction) = Unit
    override suspend fun setKeepScreenOn(value: Boolean) = Unit
    override suspend fun setSoundEnabled(value: Boolean) = Unit
    override suspend fun setVibrationEnabled(value: Boolean) = Unit
    override suspend fun setFullScreenAlertEnabled(value: Boolean) = Unit
    override suspend fun setAutoStartEnabled(value: Boolean) = Unit
}

private class PortPermissions : PermissionStatus {
    override val states: StateFlow<Map<AppPermission, PermissionState>> =
        MutableStateFlow(AppPermission.entries.associateWith { PermissionState.DENIED })
    override fun state(permission: AppPermission) = PermissionState.DENIED
    override fun refresh() = Unit
    override fun settingsIntent(permission: AppPermission) = Intent("test.OPEN")
    override fun isApplicable(permission: AppPermission) = true
}

private class FakeDataTransfer : DataTransfer {
    val exportCalls = mutableListOf<Uri>()
    val importCalls = mutableListOf<Uri>()
    var exportResult: ExportResult = ExportResult.Exported(2, 5)
    var importResult: ImportResult = ImportResult.Imported(1, 0, 3, 4)
    var failWith: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun exportTo(uri: Uri): ExportResult {
        exportCalls += uri
        gate?.await()
        failWith?.let { throw it }
        return exportResult
    }

    override suspend fun importFrom(uri: Uri): ImportResult {
        importCalls += uri
        gate?.await()
        failWith?.let { throw it }
        return importResult
    }
}

/** Records each launch input and answers it with [picked] (null means the user cancelled). */
private class RecordingRegistry(var picked: Uri?) : ActivityResultRegistry() {
    val inputs = mutableListOf<Any?>()

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        inputs += input
        @Suppress("UNCHECKED_CAST")
        dispatchResult(requestCode, picked as O)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsPortabilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val transfer = FakeDataTransfer()
    private val registry = RecordingRegistry(Uri.parse("content://test/doc"))

    private fun show(withTransfer: Boolean = true) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                EinkTheme {
                    SettingsContent(
                        PortStore(),
                        PortPermissions(),
                        hasVibrator = true,
                        navigate = {},
                        dataTransfer = if (withTransfer) transfer else null,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun row(titleRes: Int) = hasText(str(titleRes)) and hasClickAction()

    private fun waitForText(text: String) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun exportClick() = rule.pageTo(row(R.string.portability_export_title)).performClick()

    private fun importClick() = rule.pageTo(row(R.string.portability_import_title)).performClick()

    @Test
    fun rowsAreShownWithHeading() {
        show()
        rule.pageTo(hasText(str(R.string.portability_heading)))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        rule.pageTo(row(R.string.portability_export_title)).assertIsDisplayed()
            .assert(hasText(str(R.string.portability_export_supporting)))
        rule.pageTo(row(R.string.portability_import_title)).assertIsDisplayed()
            .assert(hasText(str(R.string.portability_import_supporting)))
    }

    @Test
    fun sectionIsAbsentWithoutTransfer() {
        show(withTransfer = false)
        rule.onNodeWithText(str(R.string.portability_heading)).assertDoesNotExist()
    }

    @Test
    fun exportLaunchesPickerWithDatedNameAndShowsSuccess() {
        show()
        exportClick()
        val name = registry.inputs.single() as String
        assertTrue(name, Regex("eink-pomodoro-\\d{4}-\\d{2}-\\d{2}\\.json").matches(name))
        waitForText(str(R.string.portability_export_success, 2, 5))
        assertEquals(listOf(Uri.parse("content://test/doc")), transfer.exportCalls)
    }

    @Test
    fun exportFailureShowsMessage() {
        transfer.exportResult = ExportResult.Failed
        show()
        exportClick()
        waitForText(str(R.string.portability_export_failed))
    }

    @Test
    fun cancelledPickerDoesNothing() {
        registry.picked = null
        show()
        exportClick()
        importClick()
        rule.waitForIdle()
        assertEquals(2, registry.inputs.size)
        assertTrue(transfer.exportCalls.isEmpty())
        assertTrue(transfer.importCalls.isEmpty())
        rule.onNodeWithText(str(R.string.portability_export_failed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.portability_dismiss)).assertDoesNotExist()
    }

    @Test
    fun importLaunchesPickerAndShowsSuccess() {
        show()
        importClick()
        @Suppress("UNCHECKED_CAST")
        val types = (registry.inputs.single() as Array<String>).toList()
        assertEquals(listOf("application/json", "text/plain", "application/octet-stream"), types)
        waitForText(str(R.string.portability_import_success, 3, 1, 4))
        assertEquals(listOf(Uri.parse("content://test/doc")), transfer.importCalls)
    }

    @Test
    fun unsupportedVersionShowsMessage() {
        transfer.importResult = ImportResult.UnsupportedVersion(7)
        show()
        importClick()
        waitForText(str(R.string.portability_import_unsupported_version, 7))
        rule.onNodeWithText(str(R.string.portability_import_unsupported_version, 7)).assertIsDisplayed()
    }

    private fun assertImportOutcome(result: ImportResult, message: Int) {
        transfer.importResult = result
        show()
        importClick()
        waitForText(str(message))
        rule.onNodeWithText(str(R.string.portability_dismiss)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(message)).assertDoesNotExist()
    }

    @Test
    fun invalidFileShowsMessageAndDismisses() =
        assertImportOutcome(ImportResult.Invalid, R.string.portability_import_invalid)

    @Test
    fun tooLargeFileShowsMessage() =
        assertImportOutcome(ImportResult.TooLarge, R.string.portability_import_too_large)

    @Test
    fun readFailureShowsMessage() =
        assertImportOutcome(ImportResult.ReadFailed, R.string.portability_import_read_failed)

    @Test
    fun writeFailureShowsMessage() =
        assertImportOutcome(ImportResult.WriteFailed, R.string.portability_import_write_failed)

    @Test
    fun throwingTransferShowsFailureWithoutCrash() {
        transfer.failWith = IllegalStateException("boom")
        show()
        importClick()
        waitForText(str(R.string.portability_import_read_failed))
    }

    @Test
    fun throwingExportShowsFailureWithoutCrash() {
        transfer.failWith = RuntimeException("boom")
        show()
        exportClick()
        waitForText(str(R.string.portability_export_failed))
    }

    @Test
    fun busyDisablesRowsAndIgnoresSecondTap() {
        transfer.gate = CompletableDeferred()
        show()
        exportClick()
        waitForText(str(R.string.portability_exporting))
        rule.onNode(row(R.string.portability_export_title)).assertIsNotEnabled()
        rule.onNode(row(R.string.portability_import_title)).assertIsNotEnabled()
        assertEquals(1, registry.inputs.size)
        transfer.gate!!.complete(Unit)
        waitForText(str(R.string.portability_export_success, 2, 5))
        assertEquals(1, transfer.exportCalls.size)
    }

    @Test
    fun rowsArePlainAtRestAndGrayWithoutOutlineWhileBusy() {
        transfer.gate = CompletableDeferred()
        show()
        assertPlainButtonLook(rule, rule.pageTo(row(R.string.portability_export_title)), EinkColors.Light)
        assertPlainButtonLook(rule, rule.pageTo(row(R.string.portability_import_title)), EinkColors.Light)
        exportClick()
        waitForText(str(R.string.portability_exporting))
        assertPlainDisabledLook(rule, rule.pageTo(row(R.string.portability_export_title)), EinkColors.Light)
        assertPlainDisabledLook(rule, rule.pageTo(row(R.string.portability_import_title)), EinkColors.Light)
        transfer.gate!!.complete(Unit)
        waitForText(str(R.string.portability_export_success, 2, 5))
    }

    @Test
    @Config(qualifiers = "es")
    fun spanishStringsRender() {
        show()
        rule.pageTo(hasText("Datos")).assertIsDisplayed()
        rule.pageTo(hasText("Exportar datos")).assertIsDisplayed()
        rule.pageTo(hasText("Importar datos")).assertIsDisplayed()
    }
}
