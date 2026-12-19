package com.nahnil.visualflow.core.runtime

import kotlin.test.Test
import kotlin.test.assertEquals

class RunControllerFlowTest {
    @Test
    fun flowStartsIdleAndFollowsAcceptedEvents() {
        val controller = RunController()
        assertEquals(RunState.IDLE, controller.stateFlow.value)
        controller.dispatch(RunEvent.START)
        assertEquals(RunState.VALIDATING, controller.stateFlow.value)
        controller.dispatch(RunEvent.VALIDATION_OK)
        assertEquals(RunState.RUNNING, controller.stateFlow.value)
    }

    @Test
    fun rejectedEventsDoNotChangeTheFlow() {
        val controller = RunController()
        controller.dispatch(RunEvent.PAUSE)
        assertEquals(RunState.IDLE, controller.stateFlow.value)
    }
}
