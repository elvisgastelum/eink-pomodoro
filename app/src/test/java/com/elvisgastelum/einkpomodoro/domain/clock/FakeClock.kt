package com.elvisgastelum.einkpomodoro.domain.clock

/**
 * Shared controllable [Clock] for unit tests. Intended for reuse by later tickets
 * (state machine, timer repository).
 *
 * All values are in milliseconds, except [boots], which is a boot counter.
 *
 * @property wall wall-clock ms since the Unix epoch.
 * @property elapsed ms since boot (monotonic within one boot).
 * @property boots current boot count.
 */
class FakeClock(
    var wall: Long = 1_700_000_000_000L,
    var elapsed: Long = 0L,
    var boots: Int = 1,
) : Clock {

    override fun wallNow(): Long = wall

    override fun elapsedNow(): Long = elapsed

    override fun bootCount(): Int = boots

    /** Advances both the wall clock and the elapsed clock by [ms], as real time passing. */
    fun advanceBy(ms: Long) {
        wall += ms
        elapsed += ms
    }

    /** Moves only the wall clock by [ms] (may be negative), as a user or network clock change. */
    fun jumpWallBy(ms: Long) {
        wall += ms
    }

    /**
     * Simulates a reboot: the boot count increments, the device is off for [offMs],
     * and [elapsedAfterBoot] ms have passed since the new boot started. The wall clock
     * advances by the off time plus the time since boot; elapsed restarts at [elapsedAfterBoot].
     */
    fun reboot(offMs: Long = 0L, elapsedAfterBoot: Long = 0L) {
        boots++
        wall += offMs + elapsedAfterBoot
        elapsed = elapsedAfterBoot
    }
}
