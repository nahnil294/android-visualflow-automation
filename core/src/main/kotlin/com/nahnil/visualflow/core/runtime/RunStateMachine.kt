package com.nahnil.visualflow.core.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RunState {
    IDLE, VALIDATING, RUNNING, WAITING, VERIFYING, PAUSED, RECOVERING,
    COMPLETED, STOPPED, FAILED;

    val isTerminal: Boolean get() = this == COMPLETED || this == STOPPED || this == FAILED

    /** A run exists and has not finished; a second START must be rejected. */
    val isActive: Boolean get() = this != IDLE && !isTerminal
}

enum class RunEvent {
    START, VALIDATION_OK, VALIDATION_FAILED,
    WAIT_STARTED, WAIT_ENDED, VERIFY_STARTED, VERIFY_ENDED,
    RECOVERY_STARTED, RECOVERY_ENDED,
    PAUSE, RESUME, STEP_FAILED, ALL_STEPS_DONE, STOP,
}

/** Pure transition table. Returns null when the event is illegal in that state. */
object RunStateMachine {

    fun next(state: RunState, event: RunEvent): RunState? = when (state) {
        RunState.IDLE, RunState.COMPLETED, RunState.STOPPED, RunState.FAILED ->
            if (event == RunEvent.START) RunState.VALIDATING else null

        RunState.VALIDATING -> when (event) {
            RunEvent.VALIDATION_OK -> RunState.RUNNING
            RunEvent.VALIDATION_FAILED -> RunState.FAILED
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }

        RunState.RUNNING -> when (event) {
            RunEvent.WAIT_STARTED -> RunState.WAITING
            RunEvent.VERIFY_STARTED -> RunState.VERIFYING
            RunEvent.RECOVERY_STARTED -> RunState.RECOVERING
            RunEvent.PAUSE -> RunState.PAUSED
            RunEvent.ALL_STEPS_DONE -> RunState.COMPLETED
            RunEvent.STEP_FAILED -> RunState.FAILED
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }

        RunState.WAITING -> when (event) {
            RunEvent.WAIT_ENDED -> RunState.RUNNING
            RunEvent.PAUSE -> RunState.PAUSED
            RunEvent.RECOVERY_STARTED -> RunState.RECOVERING
            RunEvent.STEP_FAILED -> RunState.FAILED
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }

        RunState.VERIFYING -> when (event) {
            RunEvent.VERIFY_ENDED -> RunState.RUNNING
            RunEvent.PAUSE -> RunState.PAUSED
            RunEvent.RECOVERY_STARTED -> RunState.RECOVERING
            RunEvent.STEP_FAILED -> RunState.FAILED
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }

        RunState.RECOVERING -> when (event) {
            RunEvent.RECOVERY_ENDED -> RunState.RUNNING
            RunEvent.STEP_FAILED -> RunState.FAILED
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }

        RunState.PAUSED -> when (event) {
            RunEvent.RESUME -> RunState.RUNNING
            RunEvent.STOP -> RunState.STOPPED
            else -> null
        }
    }
}

/** Thread-safe holder: one run at a time, illegal events are rejected, not thrown. */
class RunController {
    private val lock = Any()
    private var current: RunState = RunState.IDLE
    private val flow = MutableStateFlow(RunState.IDLE)

    /** Observable copy of [state] for UIs. */
    val stateFlow: StateFlow<RunState> = flow.asStateFlow()

    val state: RunState
        get() = synchronized(lock) { current }

    /** Applies [event] if legal. Returns false (state unchanged) otherwise. */
    fun dispatch(event: RunEvent): Boolean = synchronized(lock) {
        val next = RunStateMachine.next(current, event)
        if (next == null) {
            false
        } else {
            current = next
            flow.value = next
            true
        }
    }

    /** False when a run is already active (prevents overlapping runs). */
    fun tryStart(): Boolean = dispatch(RunEvent.START)
}
