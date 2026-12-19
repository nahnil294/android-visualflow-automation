package com.nahnil.visualflow.core.ports

/** Monotonic time in milliseconds. Injected so tests can use virtual time. */
fun interface Clock {
    fun nowMs(): Long
}

object SystemMonotonicClock : Clock {
    override fun nowMs(): Long = System.nanoTime() / 1_000_000L
}

/** Loads reference images by the id stored in a workflow. */
fun interface TemplateStore {
    fun load(templateId: String): Frame?
}

data class ScreenSize(val width: Int, val height: Int)

/** Current real screen size, in the current orientation. */
fun interface ScreenInfo {
    fun screenSize(): ScreenSize
}

/** Package of the app currently in front, or null when unknown. */
fun interface ForegroundMonitor {
    fun currentPackage(): String?
}
