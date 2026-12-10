package com.elvisgastelum.einkpomodoro.domain.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DeadlineTest {

    private val duration = 25 * 60_000L

    @Test
    fun freshDeadlineRemainingEqualsDuration() {
        val clock = FakeClock(elapsed = 5_000L)
        val deadline = Deadline.after(clock, duration)
        assertEquals(duration, deadline.remaining(clock))
    }

    @Test
    fun advanceWithinBootReducesRemaining() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(60_000L)
        assertEquals(duration - 60_000L, deadline.remaining(clock))
    }

    @Test
    fun sameBootIgnoresWallJumpForward() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(10_000L)
        clock.jumpWallBy(3_600_000L)
        assertEquals(duration - 10_000L, deadline.remaining(clock))
    }

    @Test
    fun sameBootIgnoresWallJumpBackward() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(10_000L)
        clock.jumpWallBy(-3_600_000L)
        assertEquals(duration - 10_000L, deadline.remaining(clock))
    }

    @Test
    fun rebootBeforeEndUsesWallEndCountingOffTime() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(60_000L)
        clock.reboot(offMs = 120_000L, elapsedAfterBoot = 30_000L)
        // 60s ran, 120s off, 30s after boot -> 210s consumed.
        assertEquals(duration - 210_000L, deadline.remaining(clock))
    }

    @Test
    fun rebootAfterEndReturnsZero() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.reboot(offMs = duration + 1_000L)
        assertEquals(0L, deadline.remaining(clock))
    }

    @Test
    fun expiredInSameBootReturnsZeroAndStaysZero() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(duration)
        assertEquals(0L, deadline.remaining(clock))
        clock.advanceBy(10 * duration)
        assertEquals(0L, deadline.remaining(clock))
    }

    @Test
    fun wallSetBackAfterRebootCapsAtDuration() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.reboot()
        clock.jumpWallBy(-10 * 3_600_000L)
        assertEquals(duration, deadline.remaining(clock))
    }

    @Test
    fun unknownBootCountFallsBackToWall() {
        val clock = FakeClock(boots = Clock.UNKNOWN_BOOT_COUNT)
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(10_000L)
        // Elapsed is ignored; wall is used even though both sides are unknown.
        clock.elapsed = 0L
        assertEquals(duration - 10_000L, deadline.remaining(clock))
    }

    @Test
    fun unknownOnOneSideFallsBackToWall() {
        val clock = FakeClock(boots = 3)
        val deadline = Deadline.after(clock, duration)
        clock.boots = Clock.UNKNOWN_BOOT_COUNT
        clock.advanceBy(10_000L)
        clock.elapsed = 0L
        assertEquals(duration - 10_000L, deadline.remaining(clock))
    }

    @Test
    fun zeroDurationIsImmediatelyZero() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, 0L)
        assertEquals(0L, deadline.remaining(clock))
    }

    @Test
    fun negativeDurationThrows() {
        val clock = FakeClock()
        assertThrows(IllegalArgumentException::class.java) {
            Deadline.after(clock, -1L)
        }
    }

    @Test
    fun rebasedWallAfterWallJumpForwardMovesOnlyWallEnd() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(10_000L)
        clock.jumpWallBy(3_600_000L)
        val remaining = deadline.remaining(clock)
        val rebased = deadline.rebasedWall(clock)
        assertEquals(clock.wall + remaining, rebased.wallEndMs)
        assertEquals(remaining, rebased.remaining(clock))
        assertEquals(deadline.elapsedEndMs, rebased.elapsedEndMs)
        assertEquals(deadline.bootCount, rebased.bootCount)
        assertEquals(deadline.durationMs, rebased.durationMs)
    }

    @Test
    fun rebasedWallAfterWallJumpBackwardMovesOnlyWallEnd() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(10_000L)
        clock.jumpWallBy(-3_600_000L)
        val remaining = deadline.remaining(clock)
        val rebased = deadline.rebasedWall(clock)
        assertEquals(clock.wall + remaining, rebased.wallEndMs)
        assertEquals(remaining, rebased.remaining(clock))
        assertEquals(deadline.elapsedEndMs, rebased.elapsedEndMs)
        assertEquals(deadline.bootCount, rebased.bootCount)
        assertEquals(deadline.durationMs, rebased.durationMs)
    }

    @Test
    fun rebasedWallOnDifferentBootReturnsSameDeadline() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.reboot(offMs = 1_000L, elapsedAfterBoot = 500L)
        assertEquals(deadline, deadline.rebasedWall(clock))
    }

    @Test
    fun rebasedWallWithUnknownBootCountReturnsSameDeadline() {
        val clock = FakeClock(boots = Clock.UNKNOWN_BOOT_COUNT)
        val deadline = Deadline.after(clock, duration)
        clock.jumpWallBy(3_600_000L)
        assertEquals(deadline, deadline.rebasedWall(clock))
        val known = Deadline.after(FakeClock(), duration)
        assertEquals(known, known.rebasedWall(clock))
    }

    @Test
    fun rebasedWallWhenExpiredReturnsSameDeadline() {
        val clock = FakeClock()
        val deadline = Deadline.after(clock, duration)
        clock.advanceBy(duration)
        clock.jumpWallBy(3_600_000L)
        assertEquals(deadline, deadline.rebasedWall(clock))
        clock.advanceBy(1_000L)
        assertEquals(deadline, deadline.rebasedWall(clock))
    }
}
