package com.nahnil.visualflow

import com.nahnil.visualflow.core.ports.Frame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hands a screenshot taken from the floating button over to the editor screen. */
object CaptureInbox {
    private val mutableFrame = MutableStateFlow<Frame?>(null)
    val frame: StateFlow<Frame?> = mutableFrame.asStateFlow()

    fun deliver(frame: Frame) {
        mutableFrame.value = frame
    }

    fun clear() {
        mutableFrame.value = null
    }
}
