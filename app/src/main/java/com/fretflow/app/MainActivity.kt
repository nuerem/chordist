package com.fretflow.app

import android.Manifest
import android.content.pm.PackageManager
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
        setContent {
            val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
            container.haptics.enabled = settings.hapticsEnabled
            FretFlowTheme(mode = settings.theme) {
                Box(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
                    FretFlowScaffold(container)
                }
            }
        }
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
