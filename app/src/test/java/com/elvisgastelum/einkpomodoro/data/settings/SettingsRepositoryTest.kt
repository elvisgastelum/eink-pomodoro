package com.elvisgastelum.einkpomodoro.data.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.newStore(name: String = "test_settings") =
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tmp.root, "$name.preferences_pb") },
        )

    private fun TestScope.newRepository() = SettingsRepository(newStore())

    // Defaults, one per field.

    @Test
    fun defaultWorkMinutes() = runTest {
        assertEquals(25, newRepository().settings.first().workMinutes)
    }

    @Test
    fun defaultShortBreakMinutes() = runTest {
        assertEquals(5, newRepository().settings.first().shortBreakMinutes)
    }

    @Test
    fun defaultLongBreakMinutes() = runTest {
        assertEquals(15, newRepository().settings.first().longBreakMinutes)
    }

    @Test
    fun defaultLongBreakInterval() = runTest {
        assertEquals(4, newRepository().settings.first().longBreakInterval)
    }

    @Test
    fun defaultDisplayCadence() = runTest {
        assertEquals(DisplayCadence.PerMinute, newRepository().settings.first().displayCadence)
    }

    @Test
    fun defaultTheme() = runTest {
        assertEquals(ThemeMode.Light, newRepository().settings.first().theme)
    }

    @Test
    fun defaultKeepScreenOn() = runTest {
        assertFalse(newRepository().settings.first().keepScreenOn)
    }

    @Test
    fun defaultSoundEnabled() = runTest {
        assertTrue(newRepository().settings.first().soundEnabled)
    }

    @Test
    fun defaultVibrationEnabled() = runTest {
        assertTrue(newRepository().settings.first().vibrationEnabled)
    }

    @Test
    fun defaultFullScreenAlertEnabled() = runTest {
        assertTrue(newRepository().settings.first().fullScreenAlertEnabled)
    }

    @Test
    fun defaultAutoStartEnabled() = runTest {
        assertFalse(newRepository().settings.first().autoStartEnabled)
    }

    @Test
    fun defaultLastUsedLabelId() = runTest {
        assertNull(newRepository().settings.first().lastUsedLabelId)
    }

    @Test
    fun defaultOnboardingDone() = runTest {
        assertFalse(newRepository().settings.first().onboardingDone)
    }

    @Test
    fun defaultDoubleTapAction() = runTest {
        assertEquals(DoubleTapAction.RefreshScreen, newRepository().settings.first().doubleTapAction)
    }

    // Round trips, one per field.

    @Test
    fun roundTripDoubleTapActionForEveryEntry() = runTest {
        val repository = newRepository()
        for (action in DoubleTapAction.entries) {
            repository.setDoubleTapAction(action)
            assertEquals(
                "action: $action",
                Settings.DEFAULT.copy(doubleTapAction = action),
                repository.settings.first(),
            )
        }
    }

    @Test
    fun doubleTapActionIsStoredAsItsKeyString() = runTest {
        val store = newStore()
        SettingsRepository(store).setDoubleTapAction(DoubleTapAction.StartPauseTimer)
        assertEquals(
            "start_pause_timer",
            store.data.first()[stringPreferencesKey("double_tap_action")],
        )
    }

    @Test
    fun roundTripWorkMinutes() = runTest {
        val repository = newRepository()
        repository.setWorkMinutes(50)
        assertEquals(Settings.DEFAULT.copy(workMinutes = 50), repository.settings.first())
    }

    @Test
    fun roundTripShortBreakMinutes() = runTest {
        val repository = newRepository()
        repository.setShortBreakMinutes(10)
        assertEquals(Settings.DEFAULT.copy(shortBreakMinutes = 10), repository.settings.first())
    }

    @Test
    fun roundTripLongBreakMinutes() = runTest {
        val repository = newRepository()
        repository.setLongBreakMinutes(30)
        assertEquals(Settings.DEFAULT.copy(longBreakMinutes = 30), repository.settings.first())
    }

    @Test
    fun roundTripLongBreakInterval() = runTest {
        val repository = newRepository()
        repository.setLongBreakInterval(2)
        assertEquals(Settings.DEFAULT.copy(longBreakInterval = 2), repository.settings.first())
    }

    @Test
    fun roundTripDisplayCadencePerSecond() = runTest {
        val repository = newRepository()
        repository.setDisplayCadence(DisplayCadence.PerSecond)
        assertEquals(
            Settings.DEFAULT.copy(displayCadence = DisplayCadence.PerSecond),
            repository.settings.first(),
        )
    }

    @Test
    fun roundTripThemeDark() = runTest {
        val repository = newRepository()
        repository.setTheme(ThemeMode.Dark)
        assertEquals(Settings.DEFAULT.copy(theme = ThemeMode.Dark), repository.settings.first())
    }

    @Test
    fun roundTripThemeFollowSystem() = runTest {
        val repository = newRepository()
        repository.setTheme(ThemeMode.FollowSystem)
        assertEquals(
            Settings.DEFAULT.copy(theme = ThemeMode.FollowSystem),
            repository.settings.first(),
        )
    }

    @Test
    fun roundTripKeepScreenOn() = runTest {
        val repository = newRepository()
        repository.setKeepScreenOn(true)
        assertEquals(Settings.DEFAULT.copy(keepScreenOn = true), repository.settings.first())
    }

    @Test
    fun roundTripSoundEnabled() = runTest {
        val repository = newRepository()
        repository.setSoundEnabled(false)
        assertEquals(Settings.DEFAULT.copy(soundEnabled = false), repository.settings.first())
    }

    @Test
    fun roundTripVibrationEnabled() = runTest {
        val repository = newRepository()
        repository.setVibrationEnabled(false)
        assertEquals(Settings.DEFAULT.copy(vibrationEnabled = false), repository.settings.first())
    }

    @Test
    fun roundTripFullScreenAlertEnabled() = runTest {
        val repository = newRepository()
        repository.setFullScreenAlertEnabled(false)
        assertEquals(
            Settings.DEFAULT.copy(fullScreenAlertEnabled = false),
            repository.settings.first(),
        )
    }

    @Test
    fun roundTripAutoStartEnabled() = runTest {
        val repository = newRepository()
        repository.setAutoStartEnabled(true)
        assertEquals(Settings.DEFAULT.copy(autoStartEnabled = true), repository.settings.first())
    }

    @Test
    fun roundTripLastUsedLabelIdThenNullClears() = runTest {
        val repository = newRepository()
        repository.setLastUsedLabelId(42L)
        assertEquals(Settings.DEFAULT.copy(lastUsedLabelId = 42L), repository.settings.first())
        repository.setLastUsedLabelId(null)
        assertNull(repository.settings.first().lastUsedLabelId)
        assertEquals(Settings.DEFAULT, repository.settings.first())
    }

    @Test
    fun roundTripOnboardingDone() = runTest {
        val repository = newRepository()
        repository.setOnboardingDone(true)
        assertEquals(Settings.DEFAULT.copy(onboardingDone = true), repository.settings.first())
    }

    // Other behavior.

    @Test
    fun defaultConstantMatchesDocumentedValues() {
        val d = Settings.DEFAULT
        assertEquals(25, d.workMinutes)
        assertEquals(5, d.shortBreakMinutes)
        assertEquals(15, d.longBreakMinutes)
        assertEquals(4, d.longBreakInterval)
        assertEquals(DisplayCadence.PerMinute, d.displayCadence)
        assertEquals(ThemeMode.Light, d.theme)
        assertFalse(d.keepScreenOn)
        assertTrue(d.soundEnabled)
        assertTrue(d.vibrationEnabled)
        assertTrue(d.fullScreenAlertEnabled)
        assertFalse(d.autoStartEnabled)
        assertNull(d.lastUsedLabelId)
        assertFalse(d.onboardingDone)
        assertEquals(DoubleTapAction.RefreshScreen, d.doubleTapAction)
        assertEquals(Settings(), d)
    }

    @Test
    fun settersRejectZero() = runTest {
        val repository = newRepository()
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setWorkMinutes(0) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setShortBreakMinutes(0) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setLongBreakMinutes(0) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setLongBreakInterval(0) }
        }
        assertEquals(Settings.DEFAULT, repository.settings.first())
    }

    @Test
    fun corruptEnumStringsFallBackToDefaults() = runTest {
        val store = newStore()
        store.edit {
            it[stringPreferencesKey("display_cadence")] = "Hourly"
            it[stringPreferencesKey("theme")] = "Sepia"
        }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(DisplayCadence.PerMinute, settings.displayCadence)
        assertEquals(ThemeMode.Light, settings.theme)
    }

    @Test
    fun unknownStoredDoubleTapActionFallsBackToDefault() = runTest {
        val store = newStore()
        store.edit { it[stringPreferencesKey("double_tap_action")] = "fly_to_moon" }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(DoubleTapAction.RefreshScreen, settings.doubleTapAction)
    }

    @Test
    fun corruptFileResetsToDefaultsAndStaysWritable() = runTest {
        val file = File(tmp.root, "corrupt.preferences_pb")
        file.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x7F, 0x55, 0x66, 0x77, 0x13))
        val store = PreferenceDataStoreFactory.create(
            corruptionHandler = settingsCorruptionHandler,
            scope = backgroundScope,
            produceFile = { file },
        )
        val repository = SettingsRepository(store)
        assertEquals(Settings.DEFAULT, repository.settings.first())
        repository.setWorkMinutes(42)
        assertEquals(Settings.DEFAULT.copy(workMinutes = 42), repository.settings.first())
    }

    @Test
    fun allFieldsPersistAcrossStoreInstances() = runTest {
        val file = File(tmp.root, "persist.preferences_pb")
        val expected = Settings(
            workMinutes = 50,
            shortBreakMinutes = 10,
            longBreakMinutes = 30,
            longBreakInterval = 2,
            displayCadence = DisplayCadence.PerSecond,
            theme = ThemeMode.Dark,
            keepScreenOn = true,
            soundEnabled = false,
            vibrationEnabled = false,
            fullScreenAlertEnabled = false,
            autoStartEnabled = true,
            lastUsedLabelId = 7L,
            onboardingDone = true,
        )
        val scopeA = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val repositoryA = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scopeA, produceFile = { file }),
        )
        repositoryA.setWorkMinutes(expected.workMinutes)
        repositoryA.setShortBreakMinutes(expected.shortBreakMinutes)
        repositoryA.setLongBreakMinutes(expected.longBreakMinutes)
        repositoryA.setLongBreakInterval(expected.longBreakInterval)
        repositoryA.setDisplayCadence(expected.displayCadence)
        repositoryA.setTheme(expected.theme)
        repositoryA.setKeepScreenOn(expected.keepScreenOn)
        repositoryA.setSoundEnabled(expected.soundEnabled)
        repositoryA.setVibrationEnabled(expected.vibrationEnabled)
        repositoryA.setFullScreenAlertEnabled(expected.fullScreenAlertEnabled)
        repositoryA.setAutoStartEnabled(expected.autoStartEnabled)
        repositoryA.setLastUsedLabelId(expected.lastUsedLabelId)
        repositoryA.setOnboardingDone(expected.onboardingDone)
        scopeA.coroutineContext[Job]!!.let {
            it.cancel()
            it.join()
        }

        val repositoryB = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }),
        )
        assertEquals(expected, repositoryB.settings.first())
    }

    // Uses the process-wide delegate singleton, so it must stay read-only.
    @Test
    fun contextConstructorEmitsDefaults() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(Settings.DEFAULT, SettingsRepository(context).settings.first())
    }
}
