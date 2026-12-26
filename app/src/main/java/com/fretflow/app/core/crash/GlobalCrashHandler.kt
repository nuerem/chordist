package com.fretflow.app.core.crash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pure formatter for crash reports (unit-testable on the JVM). */
object CrashReportFormatter {
    fun format(
        throwable: Throwable,
        appVersionName: String,
        appVersionCode: Int,
        deviceModel: String,
        androidVersion: String,
        sdkInt: Int,
        timestampMillis: Long = System.currentTimeMillis(),
    ): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMillis))
        val sb = StringBuilder()
        sb.append("FretFlow 3D crash report\n")
        sb.append("Time: ").append(date).append('\n')
        sb.append("App version: ").append(appVersionName).append(" (").append(appVersionCode).append(")\n")
        sb.append("Device: ").append(deviceModel).append('\n')
        sb.append("Android: ").append(androidVersion).append(" (API ").append(sdkInt).append(")\n")
        sb.append("Exception: ").append(throwable.javaClass.name).append('\n')
        sb.append("Message: ").append(throwable.message ?: "(no message)").append('\n')
        sb.append("--- Stack trace ---\n")
        sb.append(throwable.stackTraceToString())
        var cause = throwable.cause
        var depth = 0
        while (cause != null && depth < 6) {
            sb.append("--- Caused by: ").append(cause.javaClass.name).append(": ")
                .append(cause.message ?: "").append(" ---\n")
            sb.append(cause.stackTraceToString())
            cause = cause.cause
            depth++
        }
        return sb.toString()
    }
}

/** True when the current process is the dedicated crash-report process. */
object CrashProcess {
    fun isCrashProcess(context: Context): Boolean {
        val name = processName(context) ?: return false
        return name.endsWith(":crash")
    }

    private fun processName(context: Context): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                val pid = Process.myPid()
                val reader = java.io.BufferedReader(
                    java.io.FileReader("/proc/$pid/cmdline")
                )
                reader.bufferedReaderName()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun java.io.BufferedReader.bufferedReaderName(): String? {
        return try {
            val raw = readText()
            raw.trim().trim('\u0000').ifBlank { null }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { close() }
        }
    }
}

/**
 * Global uncaught-exception handler. Persists a full report to
 * filesDir/last_crash.txt, then opens CrashReportActivity in the :crash
 * process so the user sees a diagnostic screen instead of a silent close.
 * Everything here is defensive: any failure still falls through to the
 * previous handler / process termination.
 */
object GlobalCrashHandler {
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = CrashReportFormatter.format(
                    throwable = throwable,
                    appVersionName = versionNameOf(appContext),
                    appVersionCode = versionCodeOf(appContext),
                    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    androidVersion = Build.VERSION.RELEASE ?: "unknown",
                    sdkInt = Build.VERSION.SDK_INT,
                )
                runCatching {
                    File(appContext.filesDir, "last_crash.txt").writeText(report)
                }
                val intent = Intent(appContext, CrashReportActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                }
                runCatching { appContext.startActivity(intent) }
            } catch (ignored: Exception) {
                // Never let the handler itself throw.
            }
            try {
                previous?.uncaughtException(thread, throwable)
            } catch (ignored: Exception) {
                // Fall through to termination below.
            }
            Process.killProcess(Process.myPid())
            kotlin.system.exitProcess(10)
        }
    }

    fun readLastCrash(context: Context): String? =
        runCatching { File(context.filesDir, "last_crash.txt").readText() }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching { File(context.filesDir, "last_crash.txt").delete() }
    }

    private fun versionNameOf(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName ?: "unknown"
    }.getOrDefault("unknown")

    private fun versionCodeOf(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)
}
