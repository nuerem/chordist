package com.fretflow.app.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.AppThemeMode
import com.fretflow.app.domain.model.BodyTone
import com.fretflow.app.domain.model.CameraView
import com.fretflow.app.domain.model.HandStyle
import com.fretflow.app.domain.model.HighlightMode
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenChangelog: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenImporter: () -> Unit = {},
) {
    val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
    val v2prefs by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())
    val updatePrefs by container.updateStore.prefs.collectAsState(initial = com.fretflow.app.updater.UpdatePrefs())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    val root = JSONObject(text)
                    val sessions = root.optJSONArray("sessions") ?: org.json.JSONArray()
                    for (i in 0 until sessions.length()) {
                        val sObj = sessions.getJSONObject(i)
                        container.database.practiceDao().insertSession(
                            com.fretflow.app.data.local.PracticeSessionEntity(
                                startedAtMillis = sObj.optLong("startedAt", System.currentTimeMillis()),
                                durationSeconds = sObj.optInt("seconds", 60),
                                kind = sObj.optString("kind", "imported"),
                                referenceId = "imported",
                                referenceTitle = sObj.optString("title", "Imported session"),
                                bpm = sObj.optInt("bpm", 0),
                                xpEarned = sObj.optInt("xp", 0),
                            )
                        )
                    }
                    container.haptics.success()
                }
            }
        }
    }
    fun update(f: (com.fretflow.app.data.prefs.AppSettings) -> com.fretflow.app.data.prefs.AppSettings) {
        scope.launch { container.settingsStore.update(f) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Settings", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionTitle("Appearance")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppThemeMode.entries.forEach { m -> ChipLabel(m.label, settings.theme == m) { update { it.copy(theme = m) } } }
                    }
                    Text("Default 3D camera POV", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CameraView.entries.forEach { v -> ChipLabel(v.label, settings.defaultCamera == v) { update { it.copy(defaultCamera = v) } } }
                    }
                    Text("Hand style", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HandStyle.entries.forEach { h -> ChipLabel(h.label, settings.handStyle == h) { update { it.copy(handStyle = h) } } }
                    }
                    Text("Fret colour coding", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HighlightMode.entries.forEach { h -> ChipLabel(h.label.replace("Colour by ", ""), settings.highlightMode == h) { update { it.copy(highlightMode = h) } } }
                    }
                }
            }
            SectionTitle("Guitar & sound")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Acoustic body tone", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BodyTone.entries.forEach { t ->
                            ChipLabel(t.label, settings.bodyTone == t) {
                                update { it.copy(bodyTone = t) }
                                container.guitarAudio.bodyToneBoost = when (t) {
                                    BodyTone.DREADNOUGHT -> 1.0f; BodyTone.FOLK -> 1.1f; BodyTone.NYLON -> 0.88f
                                }
                            }
                        }
                    }
                    VolumeRow("Master volume", settings.masterVolume) { v ->
                        update { it.copy(masterVolume = v) }
                        container.guitarAudio.applyMasterVolume(v)
                    }
                    VolumeRow("Metronome volume", settings.metronomeVolume) { v ->
                        update { it.copy(metronomeVolume = v) }
                        container.metronome.setVolume(v)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_vibrate), null, tint = StudioColors.Sapphire, modifier = Modifier.width(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Haptics", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(checked = settings.hapticsEnabled, onCheckedChange = { update { s -> s.copy(hapticsEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = StudioColors.Sapphire))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_spark), null, tint = StudioColors.SpruceAmber, modifier = Modifier.width(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Fret-focus lighting in 3D", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(checked = settings.fretFocusLighting, onCheckedChange = { update { s -> s.copy(fretFocusLighting = it) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = StudioColors.Sapphire))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_left_handed), null, tint = StudioColors.Success, modifier = Modifier.width(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Left-handed guitarist mode", fontWeight = FontWeight.SemiBold)
                            Text("Mirrors guitar, hand and camera in 3D.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        }
                        Switch(checked = settings.leftHanded, onCheckedChange = { update { s -> s.copy(leftHanded = it) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = StudioColors.Sapphire))
                    }
                }
            }
            SectionTitle("Practice defaults")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Daily goal: ${settings.dailyGoalMinutes} min", style = tabularStyle(14f, FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 20, 30, 45, 60).forEach { m -> ChipLabel("$m min", settings.dailyGoalMinutes == m) { update { it.copy(dailyGoalMinutes = m) } } }
                    }
                    Text("Auto-strum speed", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { v -> ChipLabel("${v}x", settings.autoStrumSpeed == v) { update { it.copy(autoStrumSpeed = v) } } }
                    }
                }
            }
            SectionTitle("Finish, updates & licensing")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("3D guitar finish", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.fretflow.app.data.prefs.GuitarFinishes.ALL.forEach { (id, label) ->
                            ChipLabel(label, v2prefs.guitarFinish == id) {
                                scope.launch { container.v2Prefs.setFinish(id) }
                                container.bridge3d.setFinish(id)
                                container.haptics.tick()
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-check for updates", fontWeight = FontWeight.SemiBold)
                            Text("Silent GitHub Releases check at most once a day.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        }
                        Switch(checked = updatePrefs.autoCheckEnabled, onCheckedChange = { v ->
                            scope.launch { container.updateStore.setAutoCheck(v) }
                        }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = StudioColors.Sapphire))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoxButton("Check for updates", icon = R.drawable.ic_spark, onClick = {
                            android.widget.Toast.makeText(context, "Checking GitHub Releases...", android.widget.Toast.LENGTH_SHORT).show()
                            container.checkForUpdatesNow(manual = true)
                        }, modifier = Modifier.weight(1f))
                        BoxButton("What's New", icon = R.drawable.ic_learn, onClick = onOpenChangelog, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoxButton("Licenses", icon = R.drawable.ic_import, onClick = onOpenLicenses, modifier = Modifier.weight(1f))
                        BoxButton("Importer & AI key", icon = R.drawable.ic_guitar, onClick = onOpenImporter, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoxButton("Redo onboarding", icon = R.drawable.ic_loop, onClick = {
                            scope.launch { container.v2Prefs.resetOnboarding() }
                        }, modifier = Modifier.weight(1f))
                    }
                    Text("FretFlow 3D v${com.fretflow.app.BuildConfig.VERSION_NAME} - updates install in-place and keep all your progress.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                }
            }
            SectionTitle("Your data")
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Export everything (progress, custom progressions, tabs) as JSON and share it to Files, Drive or any app you choose. Import reads the same file back.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Export JSON", onClick = {
                            scope.launch {
                                val payload = exportAll(container)
                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                val file = File(dir, "fretflow-export.json")
                                file.writeText(payload.toString(2))
                                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "FretFlow 3D export")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Export FretFlow data"))
                            }
                        }, modifier = Modifier.weight(1f))
                        BoxButton("Import JSON", icon = R.drawable.ic_import, onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.weight(1f))
                    }
                    Text("Offline-first: your lessons, chords, samples and tuner all live in this APK. No account, no cloud, no ads.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun VolumeRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(130.dp), fontSize = 13.sp)
        Slider(value = value, onValueChange = onChange, valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = StudioColors.Sapphire, activeTrackColor = StudioColors.Sapphire),
            modifier = Modifier.weight(1f))
        Text("${(value * 100).toInt()}", style = tabularStyle(12f, FontWeight.Bold), modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun BoxButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 8.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

private suspend fun exportAll(container: AppContainer): JSONObject {
    val root = JSONObject()
    root.put("app", "FretFlow3D")
    root.put("version", 1)
    root.put("exportedAt", System.currentTimeMillis())
    val sessionList = container.database.practiceDao().recentSessions(500).first()
    val sArr = org.json.JSONArray()
    sessionList.forEach { s ->
        sArr.put(JSONObject().apply {
            put("startedAt", s.startedAtMillis); put("seconds", s.durationSeconds)
            put("kind", s.kind); put("title", s.referenceTitle); put("bpm", s.bpm); put("xp", s.xpEarned)
        })
    }
    root.put("sessions", sArr)
    val custom = container.database.libraryDao().customProgressions().first()
    val cArr = org.json.JSONArray()
    custom.forEach { c -> cArr.put(JSONObject().put("title", c.title).put("bars", c.barsJson)) }
    root.put("customProgressions", cArr)
    return root
}
