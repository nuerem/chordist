package com.fretflow.app.ui.update

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.ChangelogRelease
import com.fretflow.app.updater.ApkInstaller
import com.fretflow.app.updater.AppRelease
import com.fretflow.app.updater.DownloadResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v2.0 auto-updater UI: "What's New" sheet with download + checksum
 * verification + guided install, the full changelog history, and the
 * open-source licenses screen. All data comes from GitHub Releases with a
 * bundled offline fallback (bundled_changelog.json).
 */

private fun versionMeta(version: String) = version.removePrefix("v").removePrefix("V")

@Composable
private fun ReleaseNotesBody(body: String) {
    val lines = body.lineSequence().toList()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> Spacer(Modifier.height(2.dp))
                line.startsWith("###") -> Text(
                    line.removePrefix("###").trim(), fontSize = 13.sp, fontWeight = FontWeight.Black,
                    color = StudioColors.Sapphire, modifier = Modifier.padding(top = 6.dp),
                )
                line.startsWith("##") -> Text(
                    line.removePrefix("##").trim(), fontSize = 14.sp, fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp),
                )
                line.startsWith("-") || line.startsWith("*") -> Row {
                    Text("•  ", fontSize = 13.sp, color = StudioColors.SpruceAmber)
                    Text(cleanMarkdown(line.trimStart('-', '*', ' ')), fontSize = 12.5.sp, color = StudioColors.TextSecondary, modifier = Modifier.weight(1f))
                }
                else -> Text(cleanMarkdown(line), fontSize = 12.5.sp, color = StudioColors.TextSecondary)
            }
        }
    }
}

private fun cleanMarkdown(text: String): String =
    text.replace("**", "").replace("`", "").trim()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
    container: AppContainer,
    release: AppRelease,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var verified by remember { mutableStateOf<Boolean?>(null) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfacePrimary,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painterResource(R.drawable.update_banner_v2), contentDescription = "FretFlow 2.0 update banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(16.dp)),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("FretFlow 3D ${versionMeta(release.tagName)} is available", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Published ${release.publishedAt.take(10)} - free update from GitHub Releases",
                        fontSize = 12.sp, color = StudioColors.TextSecondary,
                    )
                }
                ChipLabel(release.versionLabel, selected = true) {}
            }
            Box(
                Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(14.dp))
                    .background(StudioColors.SurfaceElevated).padding(12.dp),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (release.body.isBlank()) {
                        Text("No release notes were published for this version.", color = StudioColors.TextSecondary, fontSize = 12.5.sp)
                    } else {
                        ReleaseNotesBody(release.body)
                    }
                }
            }

            verified?.let { ok ->
                ChipLabel(if (ok) "SHA-256 checksum verified" else "Checksum not available for this build", selected = ok) {}
            }
            error?.let { msg ->
                Text(msg, fontSize = 12.5.sp, color = StudioColors.Error)
            }
            if (downloading) {
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = StudioColors.Sapphire, modifier = Modifier.fillMaxWidth())
                Text("Downloading update... ${(progress * 100).toInt()}%", fontSize = 12.sp, color = StudioColors.TextSecondary)
            }

            val file = downloadedFile
            if (file != null) {
                if (!ApkInstaller.canRequestInstalls(context)) {
                    Text(
                        "Android needs one permission before FretFlow can install updates. Tap Install - we will send you to the system toggle, allow \"Install via unknown apps\" for FretFlow, then come back and tap again.",
                        fontSize = 12.5.sp, color = StudioColors.TextSecondary,
                    )
                }
                PrimaryButton(text = "Install update", onClick = {
                    if (!ApkInstaller.canRequestInstalls(context)) {
                        ApkInstaller.openInstallSettings(context)
                        Toast.makeText(context, "Allow installs for FretFlow, then tap Install again.", Toast.LENGTH_LONG).show()
                    } else {
                        val launched = ApkInstaller.installApk(context, file)
                        if (!launched) Toast.makeText(context, "Installer could not open - the download is kept in cache, tap again.", Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.fillMaxWidth())
            } else {
                PrimaryButton(text = if (downloading) "Downloading..." else "Download update", enabled = !downloading, onClick = {
                    val asset = release.apkAsset()
                    if (asset == null) {
                        error = "This release has no APK asset to download."
                        return@PrimaryButton
                    }
                    downloading = true
                    error = null
                    scope.launch {
                        val destDir = File(context.cacheDir, "updates").apply { mkdirs() }
                        val result = container.updateManager.downloadApk(release, asset, destDir) { p -> progress = p }
                        downloading = false
                        when (result) {
                            is DownloadResult.Success -> {
                                downloadedFile = result.file
                                verified = result.verified
                            }
                            is DownloadResult.Failed -> error = result.message
                        }
                    }
                }, modifier = Modifier.fillMaxWidth())
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            scope.launch { container.updateStore.remindLater() }
                            onDismiss()
                        }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Remind tomorrow", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            scope.launch { container.updateStore.skipVersion(release.tagName) }
                            onDismiss()
                        }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Skip this version", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun ChangelogScreen(container: AppContainer, onBack: () -> Unit) {
    var remote by remember { mutableStateOf<List<AppRelease>?>(null) }
    var bundled by remember { mutableStateOf<List<ChangelogRelease>>(emptyList()) }

    LaunchedEffect(Unit) {
        bundled = container.changelogRepo.bundled()
        remote = withContext(Dispatchers.IO) { container.updateManager.fetchReleases(30) }
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = "What's New", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val remoteList = remote.orEmpty()
            if (remoteList.isNotEmpty()) {
                Text("Release history from GitHub Releases.", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                remoteList.forEach { release ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(release.name.ifBlank { "FretFlow ${versionMeta(release.tagName)}" },
                                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                if (release.isPrerelease) ChipLabel("Pre-release", false) {}
                            }
                            Text("${versionMeta(release.tagName)} - ${release.publishedAt.take(10)}", fontSize = 11.5.sp, color = StudioColors.TextTertiary)
                            if (release.body.isNotBlank()) ReleaseNotesBody(release.body)
                            else Text("No notes published.", fontSize = 12.5.sp, color = StudioColors.TextSecondary)
                        }
                    }
                }
            } else {
                Text(
                    if (remote == null) "Loading release history..." else "You're offline - showing the bundled notes shipped with this version.",
                    style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary,
                )
                bundled.forEach { release ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("FretFlow ${release.version} - ${release.codename}",
                                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(release.date, fontSize = 11.5.sp, color = StudioColors.TextTertiary)
                            release.groups.forEach { (group, items) ->
                                Text(group.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Black, color = StudioColors.Sapphire, modifier = Modifier.padding(top = 4.dp))
                                items.forEach { item ->
                                    Row {
                                        Text("•  ", fontSize = 12.5.sp, color = StudioColors.SpruceAmber)
                                        Text(item, fontSize = 12.5.sp, color = StudioColors.TextSecondary, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private data class LicenseEntry(val name: String, val license: String, val detail: String)

private val LICENSES = listOf(
    LicenseEntry(
        "alphaTab", "Mozilla Public License 2.0 (MPL-2.0)",
        "Interactive guitar tab and notation engine, bundled locally at assets/tabengine/vendor/alphaTab.min.js (with the Bravura music font, SIL Open Font License 1.1 - see vendor/font/Bravura-OFL.txt).\n" +
            "Copyright the alphaTab project contributors - https://www.alphatab.net\n" +
            "This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0. If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.\n" +
            "The full license text ships with the app in alphaTab_LICENSE.txt and also applies to the combined work's covered files as required by the MPL."
    ),
    LicenseEntry(
        "VexFlow", "MIT License",
        "Music notation engraving (fallback renderer), bundled at assets/tabengine/vendor/vexflow-min.js.\n" +
            "Copyright the VexFlow contributors - https://vexflow.com\n" +
            "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files, to deal in the software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies, subject to including the copyright notice and this permission notice in all copies or substantial portions of the software."
    ),
    LicenseEntry(
        "chords-db (tombatossals)", "MIT License",
        "Open guitar chord database (lib/guitar.json) normalized into the bundled mega chord index (3,500+ voicings) by tools/build_mega_chords_db.py.\n" +
            "Copyright the chords-db contributors - https://github.com/tombatossals/chords-db\n" +
            "MIT terms apply; see tools/chords_seed/chords-db_LICENSE.txt in the project repository."
    ),
    LicenseEntry(
        "Three.js", "MIT License",
        "WebGL rendering for the 3D studio, bundled offline under assets/guitar3d/vendor.\n" +
            "Copyright three.js authors - https://threejs.org. MIT terms apply."
    ),
    LicenseEntry(
        "Fonts - Inter, JetBrains Mono, Plus Jakarta Sans", "SIL Open Font License 1.1",
        "Embedded variable/ttf releases: Inter by rsms, JetBrains Mono by JetBrains, Plus Jakarta Sans by Tokotype. All three are licensed under the SIL Open Font License, which permits embedding in this application."
    ),
    LicenseEntry(
        "Kotlin, AndroidX, Room, DataStore, Navigation", "Apache License 2.0",
        "JetBrains Kotlin and the AndroidX libraries are licensed under the Apache License, Version 2.0. You may obtain a copy at http://www.apache.org/licenses/LICENSE-2.0."
    ),
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = "Open Source Licenses", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "FretFlow 3D stands on excellent open-source work. Every bundled component keeps its original license and attribution - nothing is hidden or removed.",
                style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary,
            )
            LICENSES.forEach { entry ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(entry.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(entry.license, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = StudioColors.Sapphire)
                        Text(entry.detail, fontSize = 12.sp, color = StudioColors.TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
