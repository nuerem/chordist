package com.fretflow.app

import com.fretflow.app.core.crash.CrashReportFormatter
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the pure crash-report formatter (no Android framework). */
class CrashGuardTest {

    @Test
    fun formatIncludesExceptionVersionAndStack() {
        val report = CrashReportFormatter.format(
            throwable = IllegalStateException("Room cannot verify the data integrity"),
            appVersionName = "2.0.1",
            appVersionCode = 3,
            deviceModel = "Google Pixel 8",
            androidVersion = "15",
            sdkInt = 35,
            timestampMillis = 1_700_000_000_000L,
        )
        assertTrue(report.contains("IllegalStateException"))
        assertTrue(report.contains("Room cannot verify"))
        assertTrue(report.contains("2.0.1 (3)"))
        assertTrue(report.contains("Pixel 8"))
        assertTrue(report.contains("API 35"))
        assertTrue(report.contains("CrashGuardTest"))
    }

    @Test
    fun formatIncludesCausedByChain() {
        val root = java.io.FileNotFoundException("missing asset")
        val wrapped = IllegalArgumentException("wrapper", root)
        val report = CrashReportFormatter.format(
            throwable = wrapped,
            appVersionName = "2.0.1",
            appVersionCode = 3,
            deviceModel = "Test Device",
            androidVersion = "14",
            sdkInt = 34,
        )
        assertTrue(report.contains("Caused by"))
        assertTrue(report.contains("FileNotFoundException"))
    }
}
