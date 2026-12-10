package com.elvisgastelum.einkpomodoro.domain.clock

/**
 * A point in the future captured in both time bases so it stays correct across
 * reboots and wall-clock changes. All values are in milliseconds.
 *
 * @property bootCount boot count when the deadline was created.
 * @property elapsedEndMs end instant on the elapsed-since-boot base; only valid in the same boot.
 * @property wallEndMs end instant on the wall-clock base; valid across reboots but
 *   affected by wall-clock changes.
 * @property durationMs total length of the timer, used to cap the remaining time.
 */
data class Deadline(
    val bootCount: Int,
    val elapsedEndMs: Long,
    val wallEndMs: Long,
    val durationMs: Long,
) {
    init {
        require(durationMs >= 0) { "durationMs must be >= 0, was $durationMs" }
    }

    /**
     * Remaining ms, in `[0, durationMs]`.
     *
     * In the same boot (equal boot counts, neither [Clock.UNKNOWN_BOOT_COUNT]) the elapsed
     * base is used, so wall-clock jumps are ignored. After a reboot, or when either boot
     * count is unknown, the wall base is used, so time spent powered off counts. An
     * expired deadline returns zero. The result is capped at [durationMs] so a wall
     * clock set backwards after a reboot cannot extend the timer.
     */
    fun remaining(clock: Clock): Long {
        val currentBoot = clock.bootCount()
        val sameBoot = currentBoot != Clock.UNKNOWN_BOOT_COUNT &&
            bootCount != Clock.UNKNOWN_BOOT_COUNT &&
            currentBoot == bootCount
        val raw = if (sameBoot) {
            elapsedEndMs - clock.elapsedNow()
        } else {
            wallEndMs - clock.wallNow()
        }
        return raw.coerceIn(0L, durationMs)
    }

    /**
     * Returns a copy whose [wallEndMs] is recomputed from the remaining elapsed time, for when
     * the wall clock changed during this boot. Only [wallEndMs] moves, so [remaining] is unchanged.
     *
     * Applies only in the same boot (equal boot counts, neither [Clock.UNKNOWN_BOOT_COUNT]) and
     * before expiry. After a reboot, with an unknown boot count, or once expired, returns this
     * deadline unchanged: after a reboot Restore re-anchors the deadline instead.
     */
    fun rebasedWall(clock: Clock): Deadline {
        val currentBoot = clock.bootCount()
        val sameBoot = currentBoot != Clock.UNKNOWN_BOOT_COUNT &&
            bootCount != Clock.UNKNOWN_BOOT_COUNT &&
            currentBoot == bootCount
        val elapsedRemaining = elapsedEndMs - clock.elapsedNow()
        if (!sameBoot || elapsedRemaining <= 0) return this
        return copy(wallEndMs = clock.wallNow() + elapsedRemaining)
    }

    companion object {
        /**
         * Creates a deadline [durationMs] from now, snapshotting both time bases and
         * the boot count. Requires `durationMs >= 0`.
         */
        fun after(clock: Clock, durationMs: Long): Deadline {
            require(durationMs >= 0) { "durationMs must be >= 0, was $durationMs" }
            return Deadline(
                bootCount = clock.bootCount(),
                elapsedEndMs = clock.elapsedNow() + durationMs,
                wallEndMs = clock.wallNow() + durationMs,
                durationMs = durationMs,
            )
        }
    }
}
