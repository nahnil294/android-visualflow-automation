package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.runtime.RunState

data class EngineConfig(
    /** How often a condition is re-checked while waiting. */
    val pollIntervalMs: Long = 500L,
    /** A long Wait is split into slices of this size so pause/stop react quickly. */
    val waitSliceMs: Long = 250L,
    /** How often a paused run re-checks whether it may resume. */
    val pauseRecheckMs: Long = 250L,
    val doubleTapGapMs: Long = 80L,
    /** Walk the workflow and log gestures without sending them. */
    val dryRun: Boolean = false,
    /** Also log condition checks that did not match (noisy in long runs). */
    val verbose: Boolean = false,
    val maxConsecutiveCaptureFailures: Int = 10,
    /** Oldest entries are dropped beyond this, so a run of hours cannot exhaust memory. */
    val maxLogEntries: Int = 500,
) {
    init {
        require(pollIntervalMs > 0 && waitSliceMs > 0 && pauseRecheckMs > 0) { "Intervals must be positive" }
        require(maxConsecutiveCaptureFailures > 0 && maxLogEntries > 0) { "Limits must be positive" }
    }
}

data class LogEntry(val timeMs: Long, val message: String)

data class RunResult(
    val state: RunState,
    /** Null when the run completed normally. */
    val reason: String?,
    val actionsExecuted: Int,
    val elapsedMs: Long,
    val log: List<LogEntry>,
) {
    val succeeded: Boolean get() = state == RunState.COMPLETED
}
