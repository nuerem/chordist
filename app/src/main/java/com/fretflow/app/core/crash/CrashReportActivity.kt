package com.fretflow.app.core.crash

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Ultra-lightweight crash diagnostic screen. Runs in the :crash process and
 * uses only framework Views built in code - no Room, no WebView, no Compose -
 * so it renders even when the rest of the app is broken.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = GlobalCrashHandler.readLastCrash(this)
            ?: "No crash report was saved.\n\nThe error may have happened too early to capture. Restarting the app usually works; if it keeps happening, clear app data below."

        val bg = Color.rgb(10, 12, 16)
        val surface = Color.rgb(18, 22, 30)
        val textPrimary = Color.rgb(244, 247, 251)
        val textSecondary = Color.rgb(141, 151, 168)
        val accent = Color.rgb(46, 139, 255)
        val amber = Color.rgb(245, 166, 35)
        val errorRed = Color.rgb(240, 82, 82)
        val dp = resources.displayMetrics.density

        fun v2px(v: Int) = (v * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(v2px(20), v2px(28), v2px(20), v2px(20))
        }

        val title = TextView(this).apply {
            text = "FretFlow 3D stopped"
            textSize = 24f
            setTextColor(textPrimary)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "A crash report was saved on this device. Send it to the developer (Copy Crash Log) or restart - your practice data is stored separately and is not deleted unless you choose Clear."
            textSize = 14f
            setTextColor(textSecondary)
            setPadding(0, v2px(8), 0, v2px(16))
        }
        root.addView(title)
        root.addView(subtitle)

        val summary = report.lineSequence().take(6).joinToString("\n")
        val summaryView = TextView(this).apply {
            text = summary
            textSize = 13f
            setTextColor(errorRed)
            setBackgroundColor(surface)
            setPadding(v2px(14), v2px(12), v2px(14), v2px(12))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        root.addView(summaryView)
        root.addView(spacer(v2px(12)))

        val traceView = TextView(this).apply {
            text = report
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(textSecondary)
            setBackgroundColor(surface)
            setPadding(v2px(12), v2px(12), v2px(12), v2px(12))
            setLineSpacing(2f, 1.1f)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(surface)
            addView(traceView)
        }
        val scrollParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        root.addView(scroll, scrollParams)
        root.addView(spacer(v2px(14)))

        fun actionButton(label: String, color: Int, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.WHITE)
                setBackgroundColor(color)
                setPadding(0, v2px(12), 0, v2px(12))
                gravity = Gravity.CENTER
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, 0, 0, v2px(10))
                layoutParams = lp
                setOnClickListener { onClick() }
            }
        }

        root.addView(actionButton("Copy Crash Log", accent) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("FretFlow 3D crash report", report))
            Toast.makeText(this, "Crash log copied - paste it into a GitHub issue or message.", Toast.LENGTH_LONG).show()
        })
        root.addView(actionButton("Restart App", amber) {
            restartApp()
        })
        root.addView(actionButton("Clear App Data & Restart", errorRed) {
            GlobalCrashHandler.clearLastCrash(this)
            runCatching {
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                am?.clearApplicationUserData()
            }
            restartApp()
        })

        val hint = TextView(this).apply {
            text = "Clearing app data resets onboarding and settings. Practice history stored in the app database is removed too."
            textSize = 12f
            setTextColor(textSecondary)
            setPadding(0, v2px(4), 0, 0)
        }
        root.addView(hint)

        setContentView(root)
    }

    private fun spacer(heightPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, heightPx
        )
    }

    private fun restartApp() {
        runCatching {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(launch)
            }
        }
        finish()
        @Suppress("DEPRECATION")
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
