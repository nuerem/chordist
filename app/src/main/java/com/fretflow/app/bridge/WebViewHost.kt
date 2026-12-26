package com.fretflow.app.bridge

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Hosts the offline Three.js studio (assets/guitar3d/index.html) inside a
 * hardware-accelerated WebView. JS is enabled for the local module graph;
 * file access is limited to the app's own assets.
 */
@Composable
fun Guitar3DWebViewHost(
    bridge: Guitar3DBridge,
    modifier: Modifier = Modifier,
    onPageFinished: () -> Unit = {},
) {
    val context = LocalContext.current
    val webView = remember(context) {
        @SuppressLint("SetJavaScriptEnabled")
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = false
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                setSupportMultipleWindows(false)
            }
            setBackgroundColor(0xFF0A0C10.toInt())
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) { onPageFinished() }
            }
            if (tag == null) loadUrl("file:///android_asset/guitar3d/index.html")
        }
    }
    DisposableEffect(webView) {
        bridge.attach(webView)
        onDispose {
            bridge.detach(webView)
            webView.stopLoading()
            webView.destroy()
        }
    }
    AndroidView(factory = { webView }, modifier = modifier)
}
