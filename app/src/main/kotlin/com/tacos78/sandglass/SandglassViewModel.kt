package com.tacos78.sandglass

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tacos78.sandglass.timer.FocusTimer
import com.tacos78.sandglass.timer.TimerSnapshot
import com.tacos78.sandglass.timer.TimerStatus
import com.tacos78.sandglass.timer.displayedSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SandglassViewModel internal constructor(
    private val timer: FocusTimer,
    private val scopeOverride: CoroutineScope? = null,
    private val awaitNextTick: suspend () -> Unit = { delay(TICK_INTERVAL_MS) },
) : ViewModel() {
    constructor() : this(
        timer = FocusTimer(clock = SystemClock::elapsedRealtime),
    )

    private val _snapshot = MutableStateFlow(timer.snapshot())
    val snapshot: StateFlow<TimerSnapshot> = _snapshot.asStateFlow()

    private val _secondTick = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val secondTick: SharedFlow<Unit> = _secondTick.asSharedFlow()

    private var lastAnnouncedSecond: Long = -1L
    private var tickerJob: Job? = null

    internal val isTickerActive: Boolean
        get() = tickerJob?.isActive == true

    private val tickerScope: CoroutineScope
        get() = scopeOverride ?: viewModelScope

    fun startOrPause() {
        when (snapshot.value.status) {
            TimerStatus.Running -> {
                stopTicker()
                timer.pause()
                lastAnnouncedSecond = -1L
                _snapshot.value = timer.snapshot()
            }
            TimerStatus.Idle, TimerStatus.Paused, TimerStatus.Finished -> {
                timer.start()
                val next = timer.snapshot()
                _snapshot.value = next
                if (next.status == TimerStatus.Running) {
                    lastAnnouncedSecond = displayedSeconds(next.remainingMillis)
                    startTicker()
                }
            }
        }
    }

    fun reset() {
        stopTicker()
        timer.reset()
        lastAnnouncedSecond = -1L
        _snapshot.value = timer.snapshot()
    }

    fun setDurationMinutes(minutes: Int) {
        timer.setDuration(minutes.toLong() * 60_000L)
        val next = timer.snapshot()
        if (next.status != TimerStatus.Running) {
            lastAnnouncedSecond = -1L
        }
        _snapshot.value = next
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = tickerScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                while (isActive) {
                    awaitNextTick()
                    val next = timer.tick()
                    _snapshot.value = next
                    announceSecondIfNeeded(next)
                    if (next.status != TimerStatus.Running) {
                        break
                    }
                }
            } finally {
                if (tickerJob === currentJob) {
                    tickerJob = null
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun announceSecondIfNeeded(next: TimerSnapshot) {
        when (next.status) {
            TimerStatus.Running -> {
                val second = displayedSeconds(next.remainingMillis)
                if (lastAnnouncedSecond >= 0L && second != lastAnnouncedSecond) {
                    lastAnnouncedSecond = second
                    _secondTick.tryEmit(Unit)
                } else if (lastAnnouncedSecond < 0L) {
                    lastAnnouncedSecond = second
                }
            }
            TimerStatus.Finished -> {
                if (lastAnnouncedSecond > 0L) {
                    _secondTick.tryEmit(Unit)
                }
                lastAnnouncedSecond = -1L
            }
            TimerStatus.Idle, TimerStatus.Paused -> {
                lastAnnouncedSecond = -1L
            }
        }
    }

    private companion object {
        const val TICK_INTERVAL_MS = 50L
    }
}
