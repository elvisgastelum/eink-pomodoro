package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.service.TimerServiceIntents
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerCommandTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun everyCommandMapsToItsServiceIntent() {
        assertEquals(TimerServiceIntents.start(context).action, TimerCommand.Start.intent(context).action)
        assertEquals(TimerServiceIntents.pause(context).action, TimerCommand.Pause.intent(context).action)
        assertEquals(TimerServiceIntents.resume(context).action, TimerCommand.Resume.intent(context).action)
        assertEquals(TimerServiceIntents.skip(context).action, TimerCommand.Skip.intent(context).action)
        assertEquals(TimerServiceIntents.reset(context).action, TimerCommand.Reset.intent(context).action)
    }

    @Test
    fun startCarriesNoLabelExtras() {
        val intent = TimerCommand.Start.intent(context)
        assertEquals(false, intent.hasExtra(TimerServiceIntents.EXTRA_LABEL_ID))
        assertEquals(false, intent.hasExtra(TimerServiceIntents.EXTRA_NO_LABEL))
    }
}
