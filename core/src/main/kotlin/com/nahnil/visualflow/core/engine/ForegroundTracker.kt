package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.ports.ForegroundMonitor

/**
 * Remembers which app is in front, fed by window-change events. Windows that are not "an app
 * the user switched to" (system UI such as the notification shade, the keyboard) are ignored
 * through [ignoredPackages], so pulling down the shade does not pause a running workflow.
 *
 * It is null until the first usable event arrives; the engine does not guard against other
 * apps while the answer is unknown.
 */
class ForegroundTracker(
    private val ignoredPackages: () -> Set<String> = { emptySet() },
) : ForegroundMonitor {

    @Volatile
    private var current: String? = null

    fun onWindowChanged(packageName: String?) {
        if (packageName.isNullOrEmpty()) return
        if (packageName in ignoredPackages()) return
        current = packageName
    }

    fun reset() {
        current = null
    }

    override fun currentPackage(): String? = current
}
