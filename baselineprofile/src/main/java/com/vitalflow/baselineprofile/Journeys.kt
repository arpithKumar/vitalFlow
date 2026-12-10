package com.vitalflow.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

/** The app's main paths, shared by the startup profile and the benchmarks. */
const val PACKAGE = "com.vitalflow.app"
private const val WAIT_MS = 5_000L

/** At most this long for the screen to settle after a step, so a moving screen never stalls a run. */
private const val IDLE_MS = 1_000L

/** Waits until Home has drawn (signed in) or the sign-in screen is showing. */
fun MacrobenchmarkScope.waitForHome() {
    device.wait(Until.hasObject(By.res(PACKAGE, "homeScroll")), WAIT_MS)
}

/** Flings a screen's scrolling page down and back up. */
fun MacrobenchmarkScope.scroll(scrollId: String) {
    val page = device.wait(Until.findObject(By.res(PACKAGE, scrollId)), WAIT_MS) ?: return
    // Keep clear of the edges, where flings become system gestures.
    page.setGestureMargin(device.displayWidth / 6)
    repeat(2) {
        page.fling(Direction.DOWN)
        device.waitForIdle(IDLE_MS)
    }
    page.fling(Direction.UP)
    device.waitForIdle(IDLE_MS)
}

/** Opens a tab from the bottom bar. */
fun MacrobenchmarkScope.openTab(tabId: String) {
    device.findObject(By.res(PACKAGE, tabId))?.click()
    device.waitForIdle(IDLE_MS)
}

/** Home, then each tab with its page scrolled. */
fun MacrobenchmarkScope.everyTab() {
    waitForHome()
    scroll("homeScroll")
    openTab("medsFragment")
    scroll("rvMeds")
    openTab("vitalsFragment")
    scroll("vitalsScroll")
    openTab("periodFragment")
    scroll("cycleScroll")
    openTab("homeFragment")
}

/** Vitals: scrolls to "Show all" and taps it, so every reading is listed. */
fun MacrobenchmarkScope.showAllReadings() {
    val page = device.findObject(By.res(PACKAGE, "vitalsScroll")) ?: return
    page.setGestureMargin(device.displayWidth / 6)
    repeat(4) {
        device.findObject(By.res(PACKAGE, "btnShowAll"))?.let {
            it.click()
            device.waitForIdle(IDLE_MS)
            return
        }
        page.scroll(Direction.DOWN, 1f)
    }
}
