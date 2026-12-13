package com.nihongoroad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState

@Composable
fun NihongoApp(app: AppState) {
    NihongoTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LaunchedEffect(Unit) { if (app.content == null) app.load() }
            when {
                app.content == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("내용을 불러오는 중이에요")
                    }
                }
                !app.onboarded -> OnboardingFlow(app)
                else -> MainShell(app)
            }
        }
    }
}

private data class TabDef(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    TabDef("오늘", Icons.Filled.Home),
    TabDef("라이브러리", Icons.AutoMirrored.Filled.List),
    TabDef("모의고사", Icons.Filled.Edit),
    TabDef("통계", Icons.Filled.Star),
    TabDef("설정", Icons.Filled.Settings),
)

@Composable
private fun MainShell(app: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<Session?>(null) }
    // 상세 화면은 쌓아 둠(단어장 → 단어 → 닫으면 단어장으로)
    var details by remember { mutableStateOf(listOf<Detail>()) }
    var cheers by remember { mutableStateOf(listOf<AppState.Cheer>()) }
    val checkCheers: () -> Unit = { val n = app.takeCheers(); if (n.isNotEmpty()) cheers = cheers + n }
    LaunchedEffect(Unit) { checkCheers() }
    val open: (Detail) -> Unit = { details = details + it }
    val pop: () -> Unit = { details = details.dropLast(1) }

    CompositionLocalProvider(LocalAppState provides app, LocalCheer provides checkCheers) {
        Box(Modifier.fillMaxSize()) {
            val s = session
            val d = details.lastOrNull()
            when {
                s != null -> SessionHost(app, s) { session = null; checkCheers() }
                d is Detail.Book -> WordbookScreen(app, pop, open) { details = emptyList(); session = it }
                d is Detail.AllBadges -> BadgesScreen(app, pop)
                d != null -> DetailScreen(app, d, pop)
                else -> Scaffold(
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { i, t ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i },
                                    icon = { Icon(t.icon, contentDescription = null) },
                                    label = { Text(t.label, maxLines = 1, fontSize = 11.sp) },
                                )
                            }
                        }
                    },
                ) { pad ->
                    when (tab) {
                        0 -> HomeScreen(app, pad) { session = it }
                        1 -> LibraryScreen(app, pad, open)
                        2 -> MockScreen(app, pad) { session = it }
                        3 -> StatsScreen(app, pad, open)
                        else -> SettingsScreen(app, pad)
                    }
                }
            }
            CheerHost(cheers) { cheers = cheers.drop(1) }
        }
    }
}
