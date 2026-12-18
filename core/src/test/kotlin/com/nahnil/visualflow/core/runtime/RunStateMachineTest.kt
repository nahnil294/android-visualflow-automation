package com.nahnil.visualflow.core.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RunStateMachineTest {

    private fun walk(vararg events: RunEvent): RunState {
        var state = RunState.IDLE
        for (event in events) {
            state = RunStateMachine.next(state, event)
                ?: error("Illegal event $event in state $state")
        }
        return state
    }

    @Test
    fun happyPathReachesCompleted() {
        val end = walk(
            RunEvent.START, RunEvent.VALIDATION_OK,
            RunEvent.WAIT_STARTED, RunEvent.WAIT_ENDED,
            RunEvent.VERIFY_STARTED, RunEvent.VERIFY_ENDED,
            RunEvent.ALL_STEPS_DONE,
        )
        assertEquals(RunState.COMPLETED, end)
    }

    @Test
    fun validationFailureEndsInFailed() {
        assertEquals(RunState.FAILED, walk(RunEvent.START, RunEvent.VALIDATION_FAILED))
    }

    @Test
    fun pauseAndResumeReturnToRunning() {
        assertEquals(
            RunState.RUNNING,
            walk(RunEvent.START, RunEvent.VALIDATION_OK, RunEvent.PAUSE, RunEvent.RESUME),
        )
    }

    @Test
    fun recoveryCanReturnToRunning() {
        assertEquals(
            RunState.RUNNING,
            walk(RunEvent.START, RunEvent.VALIDATION_OK, RunEvent.RECOVERY_STARTED, RunEvent.RECOVERY_ENDED),
        )
    }

    @Test
    fun everyActiveStateCanBeStopped() {
        RunState.entries.filter { it.isActive }.forEach { state ->
            assertEquals(RunState.STOPPED, RunStateMachine.next(state, RunEvent.STOP), "from $state")
        }
    }

    @Test
    fun activeStatesRejectStart() {
        RunState.entries.filter { it.isActive }.forEach { state ->
            assertNull(RunStateMachine.next(state, RunEvent.START), "from $state")
        }
    }

    @Test
    fun terminalStatesOnlyAcceptStart() {
        RunState.entries.filter { it.isTerminal }.forEach { state ->
            RunEvent.entries.forEach { event ->
                val next = RunStateMachine.next(state, event)
                if (event == RunEvent.START) {
                    assertEquals(RunState.VALIDATING, next, "from $state")
                } else {
                    assertNull(next, "$event from $state")
                }
            }
        }
    }

    @Test
    fun controllerRejectsOverlappingRuns() {
        val controller = RunController()
        assertTrue(controller.tryStart())
        assertFalse(controller.tryStart())
        assertEquals(RunState.VALIDATING, controller.state)
        assertTrue(controller.dispatch(RunEvent.STOP))
        assertEquals(RunState.STOPPED, controller.state)
        assertTrue(controller.tryStart())
    }

    @Test
    fun controllerIgnoresIllegalEventsWithoutChangingState() {
        val controller = RunController()
        assertFalse(controller.dispatch(RunEvent.PAUSE))
        assertEquals(RunState.IDLE, controller.state)
    }
}
