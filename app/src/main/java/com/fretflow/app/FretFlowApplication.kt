package com.fretflow.app

import android.app.Application
import com.fretflow.app.core.crash.CrashProcess
import com.fretflow.app.core.crash.GlobalCrashHandler
import com.fretflow.app.di.AppContainer

class FretFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Crash guard first: any uncaught exception (including during DI
        // init below) lands on the diagnostic screen instead of a silent FC.
        GlobalCrashHandler.install(this)
        // The :crash process only hosts CrashReportActivity - building the
        // full DI graph there is slow and can itself fail.
        if (CrashProcess.isCrashProcess(this)) return
        container = try {
            AppContainer(this)
        } catch (t: Throwable) {
            // Last-resort: rethrow so the crash guard captures a useful report
            // instead of leaving an uninitialized container to NPE later.
            throw t
        }
    }
}
