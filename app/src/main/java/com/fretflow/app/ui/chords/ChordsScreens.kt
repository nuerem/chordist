package com.fretflow.app.ui.chords

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.bridge.Guitar3DWebViewHost
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.ChordDiagram
import com.fretflow.app.core.components.FingerLegend
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.CameraView
import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.HighlightMode
import com.fretflow.app.domain.model.MusicTheory
import com.fretflow.app.domain.parser.ReverseChordFinder

@Composable
fun ChordLibraryScreen(container: AppContainer, onOpenChord: (String) -> Unit, onOpenScales: () -> Unit, onOpenReverse: () -> Unit) {
    var chords by remember { mutableStateOf<List<Chord>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var rootFilter by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) { chords = container.chordRepo.all() }
    val categories = remember(chords) { listOf("All") + chords.map { it.category }.distinct().sorted() }
    val roots = listOf("All", "C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    val shown = chords.filter { c ->
        (category == "All" || c.category == category) &&
            (rootFilter == "All" || c.root.startsWith(rootFilter) || c.root == rootFilter) &&
            (query.isBlank() || c.name.contains(query, ignoreCase = true) || c.category.contains(query, ignoreCase = true))
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Chords", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.material3.IconButton(onClick = onOpenScales) { Icon(painterResource(R.drawable.ic_chart), "Scales", tint = StudioColors.SpruceAmber) }
                androidx.compose.material3.IconButton(onClick = onOpenReverse) { Icon(painterResource(R.drawable.ic_search), "Reverse finder", tint = StudioColors.Sapphire) }
            }
        })
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Search 145 chords - try F#m7 or sus") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, tint = StudioColors.TextSecondary) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = StudioColors.GlassBorder, focusedBorderColor = StudioColors.Sapphire,
                unfocusedContainerColor = StudioColors.SurfacePrimary, focusedContainerColor = StudioColors.SurfacePrimary,
            ),
            singleLine = true,
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { c -> ChipLabel(c, category == c) { category = c } }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(roots) { r -> ChipLabel(r, rootFilter == r) { rootFilter = r } }
        }
        Spacer(Modifier.height(10.dp))
        Text("${shown.size} chords", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(shown) { chord ->
                Card(
                    onClick = { onOpenChord(chord.id) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StudioColors.GlassFill),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioColors.GlassBorder),
                ) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(chord.name, style = MaterialTheme.typography.titleMedium)
                        Text(chord.category, fontSize = 9.5.sp, color = StudioColors.TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        ChordDiagram(
                            frets = chord.primary.frets, fingers = chord.primary.fingers,
                            barreFret = chord.primary.barreFret,
                            modifier = Modifier.fillMaxWidth().aspectRatio(0.9f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Row {
                            repeat(5) { i ->
                                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(
                                    if (i < chord.difficulty) StudioColors.SpruceAmber else StudioColors.SurfaceElevated
                                ).padding(1.dp))
                                Spacer(Modifier.width(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChordDetailScreen(container: AppContainer, chordId: String, onBack: () -> Unit, onOpenStudio: () -> Unit) {
    var chord by remember { mutableStateOf<Chord?>(null) }
    var voicingIdx by remember { mutableStateOf(0) }
    var highlight by remember { mutableStateOf(HighlightMode.FINGER) }
    var showSplit by remember { mutableStateOf(true) }
    val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
    val progress by container.practiceRepo.chordProgress().collectAsState(initial = emptyList())
    LaunchedEffect(chordId) { chord = container.chordRepo.byId(chordId) }

    val c = chord
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar(c?.name ?: "Chord", onBack = onBack, trailing = {
            Icon(painterResource(R.drawable.ic_3d), "3D", tint = StudioColors.Sapphire, modifier = Modifier.clickable { onOpenStudio() }.padding(8.dp))
        })
        if (c == null) {
            Text("Loading chord...", color = StudioColors.TextSecondary, modifier = Modifier.padding(16.dp))
            return@Column
        }
        val v = c.voicings[voicingIdx.coerceIn(0, c.voicings.lastIndex)]
        val rootPc = MusicTheory.parseRoot(c.root)?.first ?: 0
        val mastered = progress.firstOrNull { it.chordId == c.id }?.mastered == true
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.name, style = MaterialTheme.typography.headlineLarge)
                    Text("${c.category} - difficulty ${c.difficulty}/5", color = StudioColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Text("Notes: ${v.notes.filterNotNull().joinToString(" - ")}  Intervals: ${v.intervals.joinToString(" ")}",
                        style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                }
                if (mastered) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(StudioColors.Success.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("Mastered", color = StudioColors.Success, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.voicings.forEachIndexed { i, vo ->
                    ChipLabel(vo.label.substringBefore(" fret").take(14), voicingIdx == i) { voicingIdx = i; container.haptics.tick() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HighlightMode.entries.forEach { h -> ChipLabel(h.label.replace("Colour by ", ""), highlight == h) { highlight = h } }
            }
            FingerLegend()
            ChordDiagram(
                frets = v.frets, fingers = v.fingers, barreFret = v.barreFret,
                startFret = if (v.barreFret > 5) v.barreFret else 1,
                notes = v.notes, degrees = MusicTheory.degreesFor(v.frets, rootPc),
                highlightMode = highlight,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassCard(Modifier.fillMaxWidth()) {
                Text("COACHING TIP", style = MaterialTheme.typography.labelSmall, color = StudioColors.SpruceAmber)
                Spacer(Modifier.height(6.dp))
                Text(c.tip, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Open in 3D", onClick = {
                    container.bridge3d.setChord(c, voicingIdx)
                    container.bridge3d.setCamera(CameraView.toWire(settings.defaultCamera))
                    onOpenStudio()
                }, modifier = Modifier.weight(1f))
                Box(
                    Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.SpruceAmber)
                        .clickable { container.guitarAudio.strum(v.frets, true, settings.autoStrumSpeed); container.haptics.tick() }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Strum", color = Color(0xFF1A1206), fontWeight = FontWeight.Bold) }
            }
            ChipLabel(if (showSplit) "Hide 3D split preview" else "Show 3D split preview", showSplit) { showSplit = !showSplit }
            if (showSplit) {
                SectionTitle("3D split preview", "The same voicing on the studio neck. Tap Strum to hear it.")
                Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(18.dp)).background(StudioColors.Canvas)) {
                    Guitar3DWebViewHost(container.bridge3d, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun ScaleExplorerScreen(container: AppContainer, onBack: () -> Unit) {
    var scales by remember { mutableStateOf<List<com.fretflow.app.domain.model.GuitarScale>>(emptyList()) }
    var selected by remember { mutableStateOf<com.fretflow.app.domain.model.GuitarScale?>(null) }
    var boxIdx by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        scales = container.scaleRepo.all()
        selected = scales.firstOrNull { it.id == "a-minor-pentatonic" } ?: scales.firstOrNull()
    }
    val shown = scales.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.type.contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Scale Explorer", onBack = onBack)
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Search scales - key or type") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, tint = StudioColors.TextSecondary) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = StudioColors.GlassBorder, focusedBorderColor = StudioColors.Sapphire, unfocusedContainerColor = StudioColors.SurfacePrimary, focusedContainerColor = StudioColors.SurfacePrimary),
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown.take(60)) { s -> ChipLabel(s.name, selected?.id == s.id) { selected = s; boxIdx = 0 } }
        }
        Spacer(Modifier.height(12.dp))
        val s = selected
        if (s != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.name, style = MaterialTheme.typography.headlineMedium)
                Text("Intervals: ${s.intervals.joinToString(" - ")}", color = StudioColors.TextSecondary)
                Text(s.tip, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.boxes.forEachIndexed { i, b -> ChipLabel(b.name, boxIdx == i) { boxIdx = i } }
                }
                val box = s.boxes.getOrNull(boxIdx)
                if (box != null) {
                    // Render the box on a diagram: one marker map per string.
                    val byString = box.notes.groupBy { it.string }
                    for (str in 6 downTo 1) {
                        val notes = byString[str].orEmpty()
                        if (notes.isNotEmpty()) {
                            GlassCard(Modifier.fillMaxWidth()) {
                                Text("String $str", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StudioColors.TextSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(notes.joinToString("   ") { "f${it.fret} (${it.degree})" }, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    PrimaryButton("Open box in 3D", onClick = {
                        // Highlight via first box note as a chord-shaped preview anchor.
                        container.bridge3d.setCamera("player")
                    }, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun ReverseChordScreen(container: AppContainer, onBack: () -> Unit, onOpenChord: (String) -> Unit) {
    var chords by remember { mutableStateOf<List<Chord>>(emptyList()) }
    var frets by remember { mutableStateOf(listOf(-1, -1, -1, -1, -1, -1)) }
    LaunchedEffect(Unit) { chords = container.chordRepo.all() }
    val matches = remember(frets, chords) { ReverseChordFinder.identify(frets, chords) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Chord Finder", onBack = onBack)
        Text("Tap the fretboard to place notes. Tap a cell again to cycle muted, open, then frets 1-9. We identify the closest standard voicings live.",
            style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        Spacer(Modifier.height(12.dp))
        Text(ReverseChordFinder.describe(frets), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        ChordDiagram(
            frets = frets,
            modifier = Modifier.fillMaxWidth(),
            onCellTap = { stringIdx, fret ->
                val cur = frets[stringIdx]
                val next = when {
                    cur == -1 && fret == 1 -> 0 // first tap near nut zone cycles through open
                    cur == -1 -> fret
                    cur == 0 -> fret.coerceAtLeast(1)
                    cur >= 9 -> -1
                    else -> {
                        val cand = fret
                        if (cand == cur) cur + 1 else cand
                    }
                }
                frets = frets.mapIndexed { i, f -> if (i == stringIdx) next.coerceIn(-1, 12) else f }
                container.haptics.tick()
                if (next >= 0) container.guitarAudio.playString(stringIdx, next, 0.9f)
            },
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Clear", onClick = { frets = List(6) { -1 } }, modifier = Modifier.weight(1f))
            PrimaryButton("Load Am", onClick = {
                frets = listOf(-1, 0, 2, 2, 1, 0)
                frets.forEachIndexed { i, f -> if (f >= 0) container.guitarAudio.playString(i, f, 0.8f) }
            }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        SectionTitle("Closest matches", if (matches.isEmpty()) "No match yet - add at least a root and a third." else "${matches.size} candidates, best first.")
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(matches) { chord ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenChord(chord.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(chord.name, style = MaterialTheme.typography.titleMedium)
                            Text("${chord.category} - ${chord.primary.label}", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                            Text(chord.primary.frets.joinToString(" ") { if (it < 0) "x" else it.toString() }, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                        }
                        Icon(painterResource(R.drawable.ic_3d), null, tint = StudioColors.Sapphire)
                    }
                }
            }
        }
    }
}
