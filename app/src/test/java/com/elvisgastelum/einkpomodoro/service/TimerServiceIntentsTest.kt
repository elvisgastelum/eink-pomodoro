package com.elvisgastelum.einkpomodoro.service

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.domain.timer.LabelChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerServiceIntentsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun startPendingIntentsAreDistinctPerLabelAndKeepTheirOwnLabelExtra() {
        val none = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app))
        val seven = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app, LabelChoice.Chosen(7L)))
        val eight = TimerServiceIntents.pendingIntent(app, TimerServiceIntents.start(app, LabelChoice.Chosen(8L)))

        assertNotEquals(none, seven)
        assertNotEquals(none, eight)
        assertNotEquals(seven, eight)
        val noneIntent = shadowOf(none).savedIntent
        assertFalse(noneIntent.hasExtra(TimerServiceIntents.EXTRA_LABEL_ID))
        assertEquals(7L, shadowOf(seven).savedIntent.getLongExtra(TimerServiceIntents.EXTRA_LABEL_ID, -1L))
        assertEquals(8L, shadowOf(eight).savedIntent.getLongExtra(TimerServiceIntents.EXTRA_LABEL_ID, -1L))
    }

    @Test
    fun labelChoicesRoundTripWithDistinctIdentifiers() {
        val default = TimerServiceIntents.start(app)
        val none = TimerServiceIntents.start(app, LabelChoice.None)
        val seven = TimerServiceIntents.start(app, LabelChoice.Chosen(7L))

        assertNull(default.identifier)
        assertEquals("label:none", none.identifier)
        assertEquals("label:7", seven.identifier)
        assertFalse(default.hasExtra(TimerServiceIntents.EXTRA_NO_LABEL))
        assertFalse(seven.hasExtra(TimerServiceIntents.EXTRA_NO_LABEL))
        assertFalse(none.hasExtra(TimerServiceIntents.EXTRA_LABEL_ID))
        assertEquals(TimerAction.Start(LabelChoice.Default), TimerServiceIntents.actionOf(default))
        assertEquals(TimerAction.Start(LabelChoice.None), TimerServiceIntents.actionOf(none))
        assertEquals(TimerAction.Start(LabelChoice.Chosen(7L)), TimerServiceIntents.actionOf(seven))
    }

    @Test
    fun actionOfMapsEachIntentActionToItsTimerAction() {
        assertEquals(TimerAction.Start(LabelChoice.Default), TimerServiceIntents.actionOf(TimerServiceIntents.start(app)))
        assertEquals(TimerAction.Start(LabelChoice.Chosen(7L)), TimerServiceIntents.actionOf(TimerServiceIntents.start(app, LabelChoice.Chosen(7L))))
        assertEquals(TimerAction.Pause, TimerServiceIntents.actionOf(TimerServiceIntents.pause(app)))
        assertEquals(TimerAction.Resume, TimerServiceIntents.actionOf(TimerServiceIntents.resume(app)))
        assertEquals(TimerAction.Skip, TimerServiceIntents.actionOf(TimerServiceIntents.skip(app)))
        assertEquals(TimerAction.Reset, TimerServiceIntents.actionOf(TimerServiceIntents.reset(app)))
        assertEquals(TimerAction.Sync, TimerServiceIntents.actionOf(TimerServiceIntents.sync(app)))
    }

    @Test
    fun actionOfReturnsNullForNullAndUnknownActions() {
        assertNull(TimerServiceIntents.actionOf(null))
        assertNull(TimerServiceIntents.actionOf(Intent("com.example.UNKNOWN")))
        assertNull(TimerServiceIntents.actionOf(Intent()))
    }
}
