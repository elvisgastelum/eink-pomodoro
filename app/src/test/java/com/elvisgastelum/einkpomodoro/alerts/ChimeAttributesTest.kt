package com.elvisgastelum.einkpomodoro.alerts

import android.media.AudioAttributes
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChimeAttributesTest {

    @Test
    fun usageIsNotificationEvent() {
        assertEquals(AudioAttributes.USAGE_NOTIFICATION_EVENT, SystemChimePlayer.AUDIO_ATTRIBUTES.usage)
    }

    @Test
    fun contentTypeIsSonification() {
        assertEquals(
            AudioAttributes.CONTENT_TYPE_SONIFICATION,
            SystemChimePlayer.AUDIO_ATTRIBUTES.contentType,
        )
    }
}
