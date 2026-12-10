package com.elvisgastelum.einkpomodoro.ui.timer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.icu.text.DateFormat
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.elvisgastelum.einkpomodoro.R
import com.elvisgastelum.einkpomodoro.domain.clock.Clock
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val META_REFRESH_MS = 60_000L

/** Source of the battery charge, injectable so tests are deterministic. */
internal fun interface BatteryLevelSource {
    /** Battery charge in percent, 0..100, or null when unknown. */
    fun percent(): Int?
}

/**
 * Reads the battery charge from the sticky [Intent.ACTION_BATTERY_CHANGED] broadcast. A null
 * receiver registers nothing and needs no permission.
 */
internal class StickyBatteryLevelSource(context: Context) : BatteryLevelSource {
    private val context: Context = context.applicationContext

    override fun percent(): Int? {
        val intent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            Context.RECEIVER_NOT_EXPORTED,
        ) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return (level * 100f / scale).roundToInt().coerceIn(0, 100)
    }
}

/** Remembers a [StickyBatteryLevelSource] for the application context. */
@Composable
internal fun rememberBatteryLevelSource(): BatteryLevelSource {
    val context = LocalContext.current.applicationContext
    return remember(context) { StickyBatteryLevelSource(context) }
}

/** Short weekday, day and month of [wallMs] for [locale] in [zone], e.g. "Thu, Dec 10". */
internal fun homeDate(wallMs: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String {
    val format = DateFormat.getInstanceForSkeleton("EEEdMMM", locale)
    format.timeZone = android.icu.util.TimeZone.getTimeZone(zone.id)
    return format.format(wallMs)
}

/** The home meta line: [date] alone without [battery], otherwise "date · battery". */
internal fun homeMetaLine(date: String, battery: String?): String =
    if (battery == null) date else "$date · $battery"

/**
 * The home meta line (date and battery), current at first composition, recomputed on every start
 * and then once a minute while started. Nothing runs while stopped.
 */
@Composable
internal fun rememberHomeMeta(clock: Clock, battery: BatteryLevelSource): State<String> {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val compute = {
        val percent = battery.percent()
        homeMetaLine(
            date = homeDate(clock.wallNow(), locale),
            battery = percent?.let { resources.getString(R.string.timer_home_battery, it) },
        )
    }
    val meta = remember(clock, battery, locale, resources) { mutableStateOf(compute()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(clock, battery, locale, resources, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                meta.value = compute()
                delay(META_REFRESH_MS)
            }
        }
    }
    return meta
}
