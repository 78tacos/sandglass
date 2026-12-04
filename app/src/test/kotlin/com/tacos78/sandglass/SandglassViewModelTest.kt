package com.tacos78.sandglass

import com.tacos78.sandglass.timer.FakeClock
import com.tacos78.sandglass.timer.FocusTimer
import com.tacos78.sandglass.timer.TimerStatus
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SandglassViewModelTest {
    @Test
    fun tickerRunsOnlyWhileRunningAndStopsOnPauseResetAndFinish() = runBlocking {
        val clock = FakeClock()
        val ticks = Channel<Unit>(Channel.UNLIMITED)
        val vm = SandglassViewModel(
            timer = FocusTimer(durationMillis = 2_000L, clock = { clock.now }),
            scopeOverride = this,
            awaitNextTick = { ticks.receive() },
        )

        // Idle: no background polling coroutine active.
        assertFalse(vm.isTickerActive)

        // Start: ticker becomes active.
        vm.startOrPause()
        assertEquals(TimerStatus.Running, vm.snapshot.value.status)
        assertTrue(vm.isTickerActive)

        // Pause: ticker cancels immediately.
        vm.startOrPause()
        assertEquals(TimerStatus.Paused, vm.snapshot.value.status)
        assertFalse(vm.isTickerActive)

        // Resume then reset: ticker cancels immediately.
        vm.startOrPause()
        assertTrue(vm.isTickerActive)
        vm.reset()
        assertEquals(TimerStatus.Idle, vm.snapshot.value.status)
        assertFalse(vm.isTickerActive)

        // Start and run to completion: ticker stops on Finished.
        vm.startOrPause()
        assertTrue(vm.isTickerActive)
        clock.advance(2_000L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(TimerStatus.Finished, vm.snapshot.value.status)
        assertFalse(vm.isTickerActive)
    }

    @Test
    fun secondTicksSyncWithDisplayedSecondsAndNeverDoubleFireOnStart() = runBlocking {
        val clock = FakeClock()
        val ticks = Channel<Unit>(Channel.UNLIMITED)
        val vm = SandglassViewModel(
            timer = FocusTimer(durationMillis = 3_000L, clock = { clock.now }),
            scopeOverride = this,
            awaitNextTick = { ticks.receive() },
        )

        val emitted = mutableListOf<Unit>()
        val collector = launch {
            vm.secondTick.collect { emitted.add(it) }
        }
        yield()

        // Starting at 3000ms (display "0:03") must not fire a haptic tick.
        vm.startOrPause()
        yield()
        assertEquals(0, emitted.size)

        // At 50ms (remaining 2950ms, still "0:03"): no tick.
        clock.advance(50L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(0, emitted.size)

        // At 950ms (remaining 2050ms, still "0:03"): no tick.
        clock.advance(900L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(0, emitted.size)

        // At 1000ms (remaining 2000ms, display changes to "0:02"): 1st tick.
        clock.advance(50L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(1, emitted.size)

        // At 2000ms (remaining 1000ms, display changes to "0:01"): 2nd tick.
        clock.advance(1_000L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(2, emitted.size)

        // At 3000ms (remaining 0ms, display changes to "0:00" and finishes): 3rd tick.
        clock.advance(1_000L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(3, emitted.size)
        assertEquals(TimerStatus.Finished, vm.snapshot.value.status)
        assertFalse(vm.isTickerActive)

        collector.cancel()
    }

    @Test
    fun pauseAndResumeDoesNotDoubleTickMidSecond() = runBlocking {
        val clock = FakeClock()
        val ticks = Channel<Unit>(Channel.UNLIMITED)
        val vm = SandglassViewModel(
            timer = FocusTimer(durationMillis = 5_000L, clock = { clock.now }),
            scopeOverride = this,
            awaitNextTick = { ticks.receive() },
        )

        val emitted = mutableListOf<Unit>()
        val collector = launch {
            vm.secondTick.collect { emitted.add(it) }
        }
        yield()

        vm.startOrPause()
        clock.advance(300L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(0, emitted.size)

        // Pause at 4700ms (still displaying "0:05"), wait 10s, then resume.
        vm.startOrPause()
        clock.advance(10_000L)
        vm.startOrPause()
        yield()
        assertEquals(0, emitted.size)

        // 50ms after resume (remaining 4650ms, still "0:05"): still no tick.
        clock.advance(50L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(0, emitted.size)

        // 650ms later (remaining 4000ms, display changes to "0:04"): 1 tick.
        clock.advance(650L)
        ticks.send(Unit)
        yield()
        yield()
        assertEquals(1, emitted.size)

        vm.reset()
        collector.cancel()
    }
}
