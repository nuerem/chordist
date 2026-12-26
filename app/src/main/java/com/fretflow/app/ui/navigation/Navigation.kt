package com.fretflow.app.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fretflow.app.R
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.ui.chords.ChordDetailScreen
import com.fretflow.app.ui.chords.ChordLibraryScreen
import com.fretflow.app.ui.chords.ReverseChordScreen
import com.fretflow.app.ui.chords.ScaleExplorerScreen
import com.fretflow.app.ui.home.HomeScreen
import com.fretflow.app.ui.learn.LearnScreen
import com.fretflow.app.ui.learn.LessonDetailScreen
import com.fretflow.app.ui.practice.MetronomeScreen
import com.fretflow.app.ui.practice.OneMinuteChangesScreen
import com.fretflow.app.ui.practice.PracticeHubScreen
import com.fretflow.app.ui.practice.ProgressionPlayerScreen
import com.fretflow.app.ui.practice.TabEditorScreen
import com.fretflow.app.ui.settings.SettingsScreen
import com.fretflow.app.ui.songs.BeginnerSongsScreen
import com.fretflow.app.ui.songs.SongDetailScreen
import com.fretflow.app.ui.tabs.TabLibraryScreen
import com.fretflow.app.ui.tabs.TabPlayerScreen
import com.fretflow.app.ui.importer.ImportScreen
import com.fretflow.app.ui.practice.FollowAlongScreen
import com.fretflow.app.ui.update.ChangelogScreen
import com.fretflow.app.ui.update.LicensesScreen
import com.fretflow.app.ui.update.UpdateSheet
import com.fretflow.app.ui.tuner.TunerScreen

object Routes {
    const val HOME = "home"
    const val LEARN = "learn"
    const val CHORDS = "chords"
    const val PRACTICE = "practice"
    const val TUNER = "tuner"
    const val SETTINGS = "settings"
    const val STUDIO = "studio3d"
    const val SCALES = "scales"
    const val REVERSE = "reverse"
    const val METRONOME = "metronome"
    const val ONE_MINUTE = "oneMinute"
    const val TAB_EDITOR = "tabEditor"
    const val SONGS = "songs"
    const val TABS = "tabs"
    const val IMPORT = "importer"
    const val CHANGELOG = "changelog"
    const val LICENSES = "licenses"
    fun lesson(id: String) = "lesson/$id"
    fun chord(id: String) = "chord/$id"
    fun progression(id: String) = "progression/$id"
    fun song(id: String) = "song/$id"
    fun followSong(id: String) = "followSong/$id"
    fun followProg(id: String) = "followProg/$id"
    fun tabSample(file: String) = "tabSample/$file"
    fun tabSong(id: String) = "tabSong/$id"
    fun tabFile(file: String) = "tabFile/$file"
}

private data class Tab(val route: String, val label: String, val icon: Int)

@Composable
fun FretFlowScaffold(container: AppContainer) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME
    val topLevel = setOf(Routes.HOME, Routes.LEARN, Routes.CHORDS, Routes.PRACTICE, Routes.TUNER)
    val showPill = currentRoute in topLevel

    val tabs = remember {
        listOf(
            Tab(Routes.HOME, "Home", R.drawable.ic_home),
            Tab(Routes.LEARN, "Learn", R.drawable.ic_learn),
            Tab(Routes.CHORDS, "Chords", R.drawable.ic_chords),
            Tab(Routes.PRACTICE, "Practice", R.drawable.ic_practice),
            Tab(Routes.TUNER, "Tuner", R.drawable.ic_tuner),
        )
    }

    val pendingUpdate by container.pendingUpdate.collectAsState()
    val importTick by container.importSignal.collectAsState()
    LaunchedEffect(importTick) {
        if (importTick > 0 && currentRoute != Routes.IMPORT) {
            nav.navigate(Routes.IMPORT)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxSize()) {
                NavHost(navController = nav, startDestination = Routes.HOME) {
                    composable(Routes.HOME) {
                        HomeScreen(container, onOpenLesson = { nav.navigate(Routes.lesson(it)) },
                            onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) },
                            onOpenChords = { nav.navigate(Routes.CHORDS) },
                            onOpenSongs = { nav.navigate(Routes.SONGS) },
                            onOpenTabs = { nav.navigate(Routes.TABS) },
                            onOpenImporter = { nav.navigate(Routes.IMPORT) })
                    }
                    composable(Routes.LEARN) {
                        LearnScreen(container, onOpenLesson = { nav.navigate(Routes.lesson(it)) })
                    }
                    composable(Routes.CHORDS) {
                        ChordLibraryScreen(container,
                            onOpenChord = { nav.navigate(Routes.chord(it)) },
                            onOpenScales = { nav.navigate(Routes.SCALES) },
                            onOpenReverse = { nav.navigate(Routes.REVERSE) })
                    }
                    composable(Routes.PRACTICE) {
                        PracticeHubScreen(container,
                            onOpenProgression = { nav.navigate(Routes.progression(it)) },
                            onOpenMetronome = { nav.navigate(Routes.METRONOME) },
                            onOpenOneMinute = { nav.navigate(Routes.ONE_MINUTE) },
                            onOpenTabEditor = { nav.navigate(Routes.TAB_EDITOR) },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.TUNER) { TunerScreen(container) }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(container, onBack = { nav.popBackStack() },
                            onOpenChangelog = { nav.navigate(Routes.CHANGELOG) },
                            onOpenLicenses = { nav.navigate(Routes.LICENSES) },
                            onOpenImporter = { nav.navigate(Routes.IMPORT) })
                    }
                    composable(Routes.lesson("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        LessonDetailScreen(container, id, onBack = { nav.popBackStack() },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.chord("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        ChordDetailScreen(container, id, onBack = { nav.popBackStack() },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.progression("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        ProgressionPlayerScreen(container, id, onBack = { nav.popBackStack() },
                            onFollowAlong3D = { nav.navigate(Routes.followProg(it)) })
                    }
                    composable(Routes.SCALES) { ScaleExplorerScreen(container, onBack = { nav.popBackStack() }) }
                    composable(Routes.REVERSE) { ReverseChordScreen(container, onBack = { nav.popBackStack() }, onOpenChord = { nav.navigate(Routes.chord(it)) }) }
                    composable(Routes.METRONOME) { MetronomeScreen(container, onBack = { nav.popBackStack() }) }
                    composable(Routes.ONE_MINUTE) { OneMinuteChangesScreen(container, onBack = { nav.popBackStack() }) }
                    composable(Routes.TAB_EDITOR) { TabEditorScreen(container, onBack = { nav.popBackStack() }) }
                    composable(Routes.SONGS) {
                        BeginnerSongsScreen(container, onBack = { nav.popBackStack() },
                            onOpenSong = { nav.navigate(Routes.song(it)) })
                    }
                    composable(Routes.song("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        SongDetailScreen(container, id, onBack = { nav.popBackStack() },
                            onFollowAlong = { nav.navigate(Routes.followSong(it)) },
                            onOpenTab = { nav.navigate(Routes.tabSong(it)) })
                    }
                    composable(Routes.TABS) {
                        TabLibraryScreen(container, onBack = { nav.popBackStack() },
                            onOpenSample = { nav.navigate(Routes.tabSample(it)) },
                            onOpenFile = { nav.navigate(Routes.tabFile(it)) },
                            onOpenImporter = { nav.navigate(Routes.IMPORT) })
                    }
                    composable(Routes.tabSample("{file}")) { entry ->
                        val f = entry.arguments?.getString("file") ?: ""
                        TabPlayerScreen(container, "sample:$f", onBack = { nav.popBackStack() },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.tabSong("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        TabPlayerScreen(container, "song:$id", onBack = { nav.popBackStack() },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.tabFile("{file}")) { entry ->
                        val f = entry.arguments?.getString("file") ?: ""
                        TabPlayerScreen(container, "file:$f", onBack = { nav.popBackStack() },
                            onOpenStudio = { nav.navigate(Routes.STUDIO) })
                    }
                    composable(Routes.IMPORT) {
                        ImportScreen(container, onBack = { nav.popBackStack() },
                            onOpenTabFile = { nav.navigate(Routes.tabFile(it)) })
                    }
                    composable(Routes.CHANGELOG) { ChangelogScreen(container, onBack = { nav.popBackStack() }) }
                    composable(Routes.LICENSES) { LicensesScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.followSong("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        FollowAlongScreen(container, "song:$id", onBack = { nav.popBackStack() })
                    }
                    composable(Routes.followProg("{id}")) { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        FollowAlongScreen(container, "prog:$id", onBack = { nav.popBackStack() })
                    }
                    composable(Routes.STUDIO) { StudioScreen(container, onBack = { nav.popBackStack() }) }
                }
            }
            pendingUpdate?.let { release ->
                UpdateSheet(container, release, onDismiss = { container.pendingUpdate.value = null })
            }
            if (showPill) {
                PillNav(tabs = tabs, current = currentRoute, onSelect = { route ->
                    nav.navigate(route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                })
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun PillNav(tabs: List<Tab>, current: String, onSelect: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(999.dp))
                .background(StudioColors.GlassFill)
                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(999.dp))
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = tab.route == current
                val alpha by animateFloatAsState(if (selected) 1f else 0.62f, label = "tabAlpha")
                Column(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) StudioColors.Sapphire.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { onSelect(tab.route) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(tab.icon), contentDescription = tab.label,
                        Modifier.size(21.dp).alpha(alpha),
                        tint = if (selected) Color(0xFF9CC8FF) else MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text(tab.label, fontSize = 9.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Color(0xFF9CC8FF) else StudioColors.TextSecondary,
                        modifier = Modifier.alpha(alpha))
                }
            }
        }
    }
}
