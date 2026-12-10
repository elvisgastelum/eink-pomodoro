package com.elvisgastelum.einkpomodoro.di

import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.EinkPomodoroApp
import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import java.lang.reflect.Modifier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppContainerTest {

    private val app = ApplicationProvider.getApplicationContext<EinkPomodoroApp>()

    @Test
    fun containerIsSharedThroughContextExtension() {
        assertSame(app.container, app.appContainer)
        assertSame(app.container, app.applicationContext.appContainer)
    }

    @Test
    fun everyBasePieceIsAvailable() {
        val c = app.container
        assertNotNull(c.applicationContext)
        assertNotNull(c.labelDao)
        assertNotNull(c.sessionDao)
        assertNotNull(c.settingsRepository)
        assertNotNull(c.clock)
        assertNotNull(c.timerStateStore)
        assertNotNull(c.timerRepository)
    }

    @Test
    fun daosWork() = runTest {
        val c = app.container
        val id = c.labelDao.insert(LabelEntity(uuid = "container-label", name = "x", createdAt = 1L))
        assertEquals("x", c.labelDao.getById(id)?.name)
        assertTrue(c.sessionDao.getInRange(0L, Long.MAX_VALUE).isEmpty())
    }

    @Test
    fun publicSurfaceIsExactlyTheSevenBasePieces() {
        val getters = AppContainer::class.java.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()
        assertEquals(
            setOf(
                "getApplicationContext",
                "getLabelDao",
                "getSessionDao",
                "getSettingsRepository",
                "getClock",
                "getTimerStateStore",
                "getTimerRepository",
            ),
            getters,
        )
    }

    @Test
    fun containerClassIsFinal() {
        assertTrue(Modifier.isFinal(AppContainer::class.java.modifiers))
    }
}
