package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.elvisgastelum.einkpomodoro.domain.clock.FakeClock
import org.junit.After
import org.junit.Before
import org.junit.Rule
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeMetaTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // 2026-12-10T12:00:00Z
    private val wallMs = 1_796_904_000_000L
    private val utc = TimeZone.getTimeZone("UTC")

    private fun sendBattery(level: Int, scale: Int) {
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, level)
                .putExtra(BatteryManager.EXTRA_SCALE, scale),
        )
    }

    @Test
    fun homeDateFormatsShortWeekdayDayAndMonthForEnglish() {
        assertEquals("Thu, Dec 10", homeDate(wallMs, Locale.US, utc))
    }

    @Test
    fun homeDateFormatsShortWeekdayDayAndMonthForSpanish() {
        assertEquals("jue, 10 dic", homeDate(wallMs, Locale.forLanguageTag("es"), utc))
    }

    @Test
    fun homeMetaLineIsTheDateAloneWithoutBattery() {
        assertEquals("Thu, Dec 10", homeMetaLine("Thu, Dec 10", null))
    }

    @Test
    fun homeMetaLineJoinsDateAndBatteryWithAMiddleDot() {
        assertEquals("Thu, Dec 10 · 42%", homeMetaLine("Thu, Dec 10", "42%"))
    }

    @Test
    fun batteryIsNullWithoutAStickyBroadcast() {
        assertNull(StickyBatteryLevelSource(context).percent())
    }

    @Test
    fun batteryReadsTheLevelAsAPercentage() {
        sendBattery(level = 42, scale = 100)
        assertEquals(42, StickyBatteryLevelSource(context).percent())
    }

    @Test
    fun batteryRoundsToTheNearestPercent() {
        sendBattery(level = 1, scale = 3)
        assertEquals(33, StickyBatteryLevelSource(context).percent())
    }

    @Test
    fun batteryIsNullForANegativeLevel() {
        sendBattery(level = -1, scale = 100)
        assertNull(StickyBatteryLevelSource(context).percent())
    }

    @Test
    fun batteryIsNullForAZeroScale() {
        sendBattery(level = 50, scale = 0)
        assertNull(StickyBatteryLevelSource(context).percent())
    }

    // Meta line refresh

    @get:Rule
    val rule = createComposeRule()

    private val defaultZone = TimeZone.getDefault()

    @Before
    fun useUtc() {
        TimeZone.setDefault(utc)
    }

    @After
    fun restoreZone() {
        TimeZone.setDefault(defaultZone)
    }

    private class CountingBattery(var level: Int) : BatteryLevelSource {
        var reads = 0
        override fun percent(): Int {
            reads++
            return level
        }
    }

    private class TestLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
        fun moveTo(state: Lifecycle.State) {
            registry.currentState = state
        }
    }

    private fun line(wall: Long, percent: Int) =
        homeMetaLine(homeDate(wall, Locale.US, utc), "$percent%")

    private fun metaNode() = rule.onNodeWithTag("meta")

    // 2026-12-10T23:30:00Z, half an hour before midnight
    private val lateMs = 1_796_945_400_000L

    private fun showMeta(clock: FakeClock, battery: BatteryLevelSource, owner: LifecycleOwner) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val meta by rememberHomeMeta(clock, battery)
                BasicText(meta, Modifier.testTag("meta"))
            }
        }
        rule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun metaRefreshesDateAndBatteryEveryMinuteWhileStarted() {
        val clock = FakeClock(wall = lateMs)
        val battery = CountingBattery(80)
        val owner = TestLifecycleOwner().also { it.moveTo(Lifecycle.State.STARTED) }
        showMeta(clock, battery, owner)
        metaNode().assertTextEquals(line(lateMs, 80))

        clock.advanceBy(60 * 60_000L)
        battery.level = 70
        rule.mainClock.advanceTimeBy(60_000L)

        metaNode().assertTextEquals(line(lateMs + 60 * 60_000L, 70))
        assertEquals("Fri, Dec 11 · 70%", line(lateMs + 60 * 60_000L, 70))
    }

    @Test
    fun metaReadsNothingWhileStoppedAndRefreshesAtOnceOnStart() {
        val clock = FakeClock(wall = lateMs)
        val battery = CountingBattery(80)
        val owner = TestLifecycleOwner().also { it.moveTo(Lifecycle.State.STARTED) }
        showMeta(clock, battery, owner)

        owner.moveTo(Lifecycle.State.CREATED)
        rule.mainClock.advanceTimeByFrame()
        val readsWhenStopped = battery.reads
        clock.advanceBy(60 * 60_000L)
        battery.level = 55
        rule.mainClock.advanceTimeBy(180_000L)
        assertEquals(readsWhenStopped, battery.reads)
        metaNode().assertTextEquals(line(lateMs, 80))

        owner.moveTo(Lifecycle.State.STARTED)
        rule.mainClock.advanceTimeByFrame()
        assertEquals(readsWhenStopped + 1, battery.reads)
        metaNode().assertTextEquals(line(lateMs + 60 * 60_000L, 55))
    }
}
