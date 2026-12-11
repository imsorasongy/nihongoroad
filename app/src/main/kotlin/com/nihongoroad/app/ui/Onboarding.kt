package com.nihongoroad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Level
import com.nihongoroad.core.Placement

val minuteChoices = listOf(30, 45, 60, 90, 120)

val levelInfo = mapOf(
    Level.N5 to "히라가나·가타카나를 읽을 수 있고, 아주 기초적인 문장을 공부하는 단계",
    Level.N4 to "기본 문법(て형, 과거형 등)과 일상 단어를 익히는 단계",
    Level.N3 to "일상 회화와 쉬운 글을 어느 정도 이해하는 중급 단계",
    Level.N2 to "신문 기사, 업무 대화 수준의 표현을 익히는 단계",
    Level.N1 to "논설, 추상적인 글, 빠른 회화까지 다루는 최상위 단계",
)

/** 처음 실행: 하루 공부 시간을 고르고 레벨 테스트로 시작 레벨을 정함. */
@Composable
fun OnboardingFlow(app: AppState) {
    var minutes by rememberSaveable { mutableIntStateOf(app.settings.minutes) }
    var testing by rememberSaveable { mutableStateOf(false) }
    if (testing) {
        PlacementScreen(app, onCancel = { testing = false }) { level -> app.finishOnboarding(level, minutes) }
        return
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text("니혼고 로드", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("N5부터 N1까지, 하루 계획대로 단어·한자·문법·듣기·말하기·독해를 공부해요.")
        Text("하루에 얼마나 공부할까요?", style = MaterialTheme.typography.titleMedium)
        MinuteChips(minutes) { minutes = it }
        Text("나중에 설정에서 바꿀 수 있어요.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Text("시작 레벨 정하기", style = MaterialTheme.typography.titleMedium)
        Text("레벨 테스트는 N5부터 차례로 단어 뜻, 한자 읽기, 문법 문제를 내요. 레벨마다 8문제이고, 6개 이상 맞히면 다음 레벨로 넘어가요. 모르는 문제는 '모르겠어요'를 눌러 주세요. 5~15분쯤 걸려요.")
        Button(onClick = { testing = true }, modifier = Modifier.fillMaxWidth()) { Text("레벨 테스트 보기", fontSize = 17.sp) }
        OutlinedButton(onClick = { app.finishOnboarding(Level.N5, minutes) }, modifier = Modifier.fillMaxWidth()) {
            Text("테스트 없이 N5부터 시작")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinuteChips(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        minuteChoices.forEach { m ->
            FilterChip(
                selected = selected == m,
                onClick = { onSelect(m) },
                label = { Text(if (m < 60) "${m}분" else if (m % 60 == 0) "${m / 60}시간" else "${m / 60}시간 ${m % 60}분") },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelChips(selected: Level?, onSelect: (Level) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Level.entries.forEach { lv ->
            FilterChip(selected = selected == lv, onClick = { onSelect(lv) }, label = { Text(lv.label) })
        }
    }
}

@Composable
fun PlacementScreen(app: AppState, onCancel: () -> Unit, onDone: (Level) -> Unit) {
    val content = app.content ?: return
    val placement = remember { Placement(content) }
    var tick by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Level?>(null) }

    SessionScaffold(app, "레벨 테스트", null, onCancel) {
        key(tick) {
            val result = placement.result
            val q = placement.current
            if (result == null && q != null) {
                Text(
                    "${placement.level.label} 문제 ${placement.indexInBlock + 1} / ${placement.blockSize}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                )
                QuestionView(app, q) { ok ->
                    placement.answer(if (ok) q.answer else (q.answer + 1) % q.options.size)
                    tick++
                }
                TextButton(onClick = {
                    placement.answer((q.answer + 1) % q.options.size)
                    tick++
                }) { Text("모르겠어요") }
            } else {
                val rec = result ?: Level.N5
                val pick = chosen ?: rec
                val passed = Level.entries.filter { it < rec }
                Text("추천 시작 레벨", style = MaterialTheme.typography.titleMedium)
                Text(rec.label, fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(levelInfo.getValue(rec))
                val right = placement.answered.count { it.second }
                Text("${placement.answered.size}문제 중 ${right}개를 맞혔어요." +
                    if (passed.isNotEmpty()) " ${passed.joinToString(", ") { it.label }}은 통과했어요." else "")
                if (passed.isNotEmpty()) {
                    Text("통과한 레벨의 내용은 라이브러리에서 언제든 볼 수 있고, 설정에서 '아래 레벨도 포함'을 켜면 오늘의 학습에도 나와요.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text("다른 레벨에서 시작하고 싶으면 골라 주세요.")
                LevelChips(pick) { chosen = it }
                Button(onClick = { onDone(pick) }, modifier = Modifier.fillMaxWidth()) { Text("${pick.label}부터 시작하기", fontSize = 17.sp) }
            }
        }
    }
}
