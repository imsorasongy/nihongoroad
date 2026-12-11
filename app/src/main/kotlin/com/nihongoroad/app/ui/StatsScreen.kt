package com.nihongoroad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Level
import com.nihongoroad.core.Stats
import java.time.LocalDate

@Composable
fun StatsScreen(app: AppState, pad: PaddingValues) {
    val content = app.content ?: return
    val v = app.version
    val today = app.today()
    val logs = remember(v) { app.store.logsSince(today - 13) }
    val total = remember(v) { app.store.totalSeconds() }
    val streak = remember(v) { app.streak() }
    val progress = remember(v) { app.progress() }
    val levels = remember(v) { Level.entries.map { Stats.level(content, progress, it) } }
    val mins = (0..13).map { i -> (logs[today - 13 + i]?.get(AppState.LOG_SECONDS) ?: 0) / 60 }
    val maxMin = (mins.maxOrNull() ?: 0).coerceAtLeast(app.settings.minutes)

    Column(
        Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("통계", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("연속", "${streak}일", Modifier.weight(1f))
            StatBox("총 공부", "${total / 3600}시간 ${(total % 3600) / 60}분", Modifier.weight(1f))
            StatBox("오늘", "${mins.last()}분", Modifier.weight(1f))
        }
        InfoCard {
            Text("최근 14일 (분)", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                mins.forEach { m ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (m > 0) Text("$m", fontSize = 9.sp)
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight((m.toFloat() / maxMin).coerceIn(0.02f, 0.85f))
                                .background(if (m >= app.settings.minutes) Good else MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text(LocalDate.ofEpochDay(today - 13).let { "${it.monthValue}/${it.dayOfMonth}" }, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text("오늘", fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        Text("레벨별 진도", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("'익힘'은 복습 간격이 7일 이상이 된 항목이에요.", style = MaterialTheme.typography.bodySmall)
        levels.forEach { s ->
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.level.label, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    Text("${s.percent}%")
                }
                Bar("단어", s.vocabLearned, s.vocabStarted, s.vocabTotal)
                Bar("한자", s.kanjiLearned, s.kanjiStarted, s.kanjiTotal)
                Bar("문법", s.grammarLearned, s.grammarStarted, s.grammarTotal)
                Bar("독해", s.readingDone, s.readingDone, s.readingTotal)
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier) {
    InfoCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun Bar(label: String, learned: Int, started: Int, total: Int) {
    Column {
        Row {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text("익힘 $learned · 시작 $started / $total", style = MaterialTheme.typography.bodySmall)
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else learned.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}
