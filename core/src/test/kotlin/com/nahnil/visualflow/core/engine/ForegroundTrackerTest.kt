package com.nahnil.visualflow.core.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ForegroundTrackerTest {
    private val ignored = setOf("com.android.systemui", "com.keyboard")
    private val tracker = ForegroundTracker { ignored }

    @Test
    fun startsUnknown() {
        assertNull(tracker.currentPackage())
    }

    @Test
    fun followsTheAppInFront() {
        tracker.onWindowChanged("com.game")
        assertEquals("com.game", tracker.currentPackage())
        tracker.onWindowChanged("com.other")
        assertEquals("com.other", tracker.currentPackage())
    }

    @Test
    fun ignoresSystemUiAndKeyboardWindows() {
        tracker.onWindowChanged("com.game")
        tracker.onWindowChanged("com.android.systemui")
        tracker.onWindowChanged("com.keyboard")
        assertEquals("com.game", tracker.currentPackage())
    }

    @Test
    fun ignoresMissingPackageNames() {
        tracker.onWindowChanged("com.game")
        tracker.onWindowChanged(null)
        tracker.onWindowChanged("")
        assertEquals("com.game", tracker.currentPackage())
    }

    @Test
    fun resetForgetsTheCurrentApp() {
        tracker.onWindowChanged("com.game")
        tracker.reset()
        assertNull(tracker.currentPackage())
    }
}
