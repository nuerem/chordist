package com.fretflow.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.fretflow.app.core.theme.FretFlowTheme
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.ui.navigation.FretFlowScaffold

class MainActivity : ComponentActivity() {
    private val mic_permission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            (application as FretFlowApplication).container.tuner.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FretFlowApplication).container
        container.haptics.enabled = true
        handleImportIntent(intent)
        setContent {
            val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
            val v2prefs by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())
            container.haptics.enabled = settings.hapticsEnabled
            androidx.compose.runtime.LaunchedEffect(Unit) { container.maybeSilentUpdateCheck() }
            FretFlowTheme(mode = settings.theme) {
                Box(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
                    if (v2prefs.onboardingDone) {
                        FretFlowScaffold(container)
                    } else {
                        com.fretflow.app.ui.onboarding.OnboardingScreen(container) {}
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleImportIntent(intent)
    }

    /** TikTok/browser/files share intents land in PendingImport; the
     *  scaffold observes importSignal and routes to the importer screen. */
    private fun handleImportIntent(intent: Intent?) {
        val action = intent?.action ?: return
        var found = false
        when (action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
                    com.fretflow.app.ui.importer.PendingImport.text = it
                    found = true
                }
                streamUri(intent)?.let {
                    com.fretflow.app.ui.importer.PendingImport.uri = it
                    com.fretflow.app.ui.importer.PendingImport.mime = intent.type
                    found = true
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                streamUriList(intent)?.firstOrNull()?.let {
                    com.fretflow.app.ui.importer.PendingImport.uri = it
                    com.fretflow.app.ui.importer.PendingImport.mime = intent.type
                    found = true
                }
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let {
                    com.fretflow.app.ui.importer.PendingImport.uri = it
                    com.fretflow.app.ui.importer.PendingImport.mime = intent.type
                    if (it.lastPathSegment?.endsWith(".alphatex") == true) {
                        com.fretflow.app.ui.importer.PendingImport.displayName = it.lastPathSegment
                    }
                    found = true
                }
            }
        }
        if (found) {
            (application as FretFlowApplication).container.importSignal.value++
        }
    }

    @Suppress("DEPRECATION")
    private fun streamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    @Suppress("DEPRECATION")
    private fun streamUriList(intent: Intent): ArrayList<Uri>? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }

    fun requestMicPermission(onGranted: () -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onGranted()
        } else {
            mic_permission.launch(Manifest.permission.RECORD_AUDIO)
            pendingMicAction = onGranted
        }
    }

    private companion object { var pendingMicAction: (() -> Unit)? = null }
}
