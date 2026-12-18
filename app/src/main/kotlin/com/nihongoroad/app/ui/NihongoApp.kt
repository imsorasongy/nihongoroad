package com.nihongoroad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.nihongoroad.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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

private data class TabDef(val label: String, val icon: Int)

private val tabs = listOf(
    TabDef("오늘", R.drawable.nav_today),
    TabDef("라이브러리", R.drawable.nav_library),
    TabDef("모의고사", R.drawable.nav_mock),
    TabDef("통계", R.drawable.nav_stats),
    TabDef("설정", R.drawable.nav_settings),
)

/** 하단 메뉴: 선 아이콘, 지금 화면만 등불색 알약으로 빛남. */
@Composable
private fun NavBar(tab: Int, onTab: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF161A38)).navigationBarsPadding().padding(top = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        tabs.forEachIndexed { i, t ->
            val on = tab == i
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onTab(i) }.padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                var pill = Modifier.size(width = 52.dp, height = 32.dp).clip(RoundedCornerShape(16.dp))
                if (on) pill = pill.background(Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura)))
                Box(pill, contentAlignment = Alignment.Center) {
                    Icon(painterResource(t.icon), contentDescription = null, tint = if (on) Color.White else NavOff, modifier = Modifier.size(22.dp))
                }
                Text(t.label, maxLines = 1, fontSize = 11.sp, color = if (on) Color.White else NavOff, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

private val NavOff = Color(0xFF8E94C4)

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
                    bottomBar = { NavBar(tab) { tab = it } },
                ) { pad ->
                    when (tab) {
                        0 -> HomeScreen(app, pad) { session = it }
                        1 -> LibraryScreen(app, pad, open)
                        2 -> MockScreen(app, pad) { session = it }
                        3 -> StatsScreen(app, pad, open) { session = it }
                        else -> SettingsScreen(app, pad)
                    }
                }
            }
            CheerHost(cheers) { cheers = cheers.drop(1) }
        }
    }
}
