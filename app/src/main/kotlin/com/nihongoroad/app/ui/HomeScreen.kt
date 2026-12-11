package com.nihongoroad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Planner
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(app: AppState, pad: PaddingValues, onStart: (Session) -> Unit) {
    val content = app.content ?: return
    val v = app.version
    val settings = app.settings
    val plan = remember(v, settings) { app.plan() } ?: return
    val log = remember(v) { app.todayLog() }
    val streak = remember(v) { app.streak() }
    val studiedMin = (log[AppState.LOG_SECONDS] ?: 0) / 60
    val listenLeft = (plan.listening - (log[AppState.LOG_LISTEN] ?: 0)).coerceAtLeast(0)
    val speakLeft = (plan.speaking - (log[AppState.LOG_SPEAK] ?: 0)).coerceAtLeast(0)
    val date = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)) }
    val allDone = plan.isEmpty && listenLeft == 0 && speakLeft == 0

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(date, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("오늘의 공부", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("학습 레벨 ${settings.level.label} · 목표 ${settings.minutes}분 · 연속 ${streak}일")
                Text("오늘 ${studiedMin}분 공부했어요" + if (!allDone) " · 남은 계획 약 ${plan.estimateMinutes}분" else "")
                LinearProgressIndicator(
                    progress = { (studiedMin.toFloat() / settings.minutes).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
        if (allDone) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("오늘 계획을 다 했어요", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("더 하고 싶으면 아래 '더 공부하기'를 눌러요. 내일 복습이 늘어나는 점은 생각해 두세요.")
                    }
                }
            }
        }
        item {
            TaskCard("복습", "기억이 흐려질 때쯤 다시 보는 카드", plan.reviews.size, "장") {
                onStart(Session.Cards("복습", plan.reviews.map { it.key }))
            }
        }
        item {
            TaskCard("새 단어", plan.newVocab.firstOrNull()?.let { "${content.levelOf(it.id)?.label} · ${it.w} 외" } ?: "오늘 몫을 마쳤어요", plan.newVocab.size, "개") {
                onStart(Session.Cards("새 단어", plan.newVocab.map { it.id }))
            }
        }
        item {
            TaskCard("새 한자", plan.newKanji.joinToString(" ") { it.k }.ifBlank { "오늘 몫을 마쳤어요" }, plan.newKanji.size, "자") {
                onStart(Session.Cards("새 한자", plan.newKanji.map { it.id }))
            }
        }
        item {
            TaskCard("새 문법", plan.newGrammar.joinToString(" · ") { it.p }.ifBlank { "오늘 몫을 마쳤어요" }, plan.newGrammar.size, "개") {
                onStart(Session.GrammarNew(plan.newGrammar.map { it.id }))
            }
        }
        item {
            TaskCard("듣기", "단어와 예문을 듣고 뜻 고르기", listenLeft, "문제") { onStart(Session.Listening(listenLeft)) }
        }
        item {
            TaskCard("말하기", "예문을 듣고 따라 말하면 발음을 채점해요", speakLeft, "문장") { onStart(Session.Speaking(speakLeft)) }
        }
        plan.reading.forEach { r ->
            item {
                TaskCard("독해", "${content.levelOf(Keys.reading(r.id))?.label} · ${r.t}", 1, "편") { onStart(Session.ReadingS(r.id)) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("더 공부하기", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            val more = Planner.pickNew(content, settings, app.progress(), 10, { it.vocab }, { it.id })
                            if (more.isNotEmpty()) onStart(Session.Cards("새 단어", more.map { it.id }))
                        }, modifier = Modifier.weight(1f)) { Text("단어 10") }
                        FilledTonalButton(onClick = {
                            val more = Planner.pickNew(content, settings, app.progress(), 5, { it.kanji }, { it.id })
                            if (more.isNotEmpty()) onStart(Session.Cards("새 한자", more.map { it.id }))
                        }, modifier = Modifier.weight(1f)) { Text("한자 5") }
                        FilledTonalButton(onClick = {
                            val more = Planner.pickNew(content, settings, app.progress(), 1, { it.grammar }, { Keys.grammar(it.id) })
                            if (more.isNotEmpty()) onStart(Session.GrammarNew(more.map { it.id }))
                        }, modifier = Modifier.weight(1f)) { Text("문법 1") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onStart(Session.Listening(10)) }, modifier = Modifier.weight(1f)) { Text("듣기 10") }
                        FilledTonalButton(onClick = { onStart(Session.Speaking(5)) }, modifier = Modifier.weight(1f)) { Text("말하기 5") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(title: String, detail: String, count: Int, unit: String, onClick: () -> Unit) {
    val done = count == 0
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (done) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
            if (done) {
                Icon(Icons.Filled.Check, contentDescription = "완료", tint = Good)
            } else {
                Button(onClick = onClick) { Text("$count$unit") }
            }
        }
    }
}
