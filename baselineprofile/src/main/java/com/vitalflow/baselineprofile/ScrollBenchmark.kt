package com.vitalflow.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Frame times while scrolling each main tab (target: under 1 % of frames over budget). */
@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun home() = scrollTab(null, "homeScroll")

    @Test
    fun meds() = scrollTab("medsFragment", "rvMeds")

    @Test
    fun vitals() = scrollTab("vitalsFragment", "vitalsScroll")

    @Test
    fun cycle() = scrollTab("periodFragment", "cycleScroll")

    private fun scrollTab(tabId: String?, scrollId: String) = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            waitForHome()
            if (tabId != null) openTab(tabId)
        },
    ) {
        scroll(scrollId)
    }
}
