package com.nihongoroad.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState

@Composable
fun SettingsScreen(app: AppState, pad: PaddingValues) {
    val context = LocalContext.current
    val s = app.settings
    var rate by remember { mutableFloatStateOf(app.ttsRate) }
    var confirmReset by remember { mutableStateOf(false) }
    val content = app.content

    Column(
        Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("설정", fontSize = 28.sp, fontWeight = FontWeight.Bold)

        Text("하루 공부 시간", fontWeight = FontWeight.Bold)
        MinuteChips(s.minutes) { app.updateSettings(s.copy(minutes = it)) }

        Text("학습 레벨", fontWeight = FontWeight.Bold)
        Text("새 단어·한자·문법·독해를 이 레벨부터 가져와요. 이 레벨을 다 하면 다음 레벨로 넘어가요.", style = MaterialTheme.typography.bodySmall)
        LevelChips(s.level) { app.updateSettings(s.copy(level = it)) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("아래 레벨도 포함", fontWeight = FontWeight.Bold)
                Text("켜면 N5부터 아직 안 한 것을 먼저 가져와요.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = s.includeLower, onCheckedChange = { app.updateSettings(s.copy(includeLower = it)) })
        }
        HorizontalDivider()

        Text("음성 속도 ${"%.1f".format(rate)}배", fontWeight = FontWeight.Bold)
        Slider(
            value = rate, onValueChange = { rate = it }, valueRange = 0.5f..1.5f, steps = 9,
            onValueChangeFinished = { app.updateTtsRate(rate); app.tts.speak("こんにちは。よろしくお願いします。") },
        )
        if (!app.tts.ready) {
            Text(
                "일본어 음성(TTS)을 찾지 못했어요. 듣기와 예문 읽기에 필요해요. '음성 데이터 설치'를 눌러 일본어를 내려받아 주세요.",
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(onClick = {
                try {
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    try {
                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: ActivityNotFoundException) {}
                }
            }) { Text("음성 데이터 설치") }
        }
        HorizontalDivider()

        OutlinedButton(onClick = { app.restartOnboarding() }, modifier = Modifier.fillMaxWidth()) { Text("레벨 테스트 다시 보기") }
        Text("학습 기록은 그대로 두고 시작 레벨만 다시 정해요.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("학습 기록 지우기") }
        HorizontalDivider()

        Text("내용과 출처", fontWeight = FontWeight.Bold)
        if (content != null) {
            Text(
                "단어 ${content.allVocab.size}개 · 한자 ${content.allKanji.size}자 · 문법 ${content.allGrammar.size}개 · 독해 ${content.allReading.size}편",
            )
        }
        Text(
            "모든 설명, 예문, 문제는 이 앱을 위해 새로 쓴 것이에요. 레벨 나누기와 배우는 순서는 다음을 참고했어요: " +
                "みんなの日本語 초급 I·II와 げんき I·II(N5·N4 문법 순서), 日本語総まとめ와 新完全マスター 문법(N3~N1 주제별 구성), " +
                "옛 JLPT 급별 한자표와 공개된 비공식 JLPT 단어 목록. JLPT는 공식 출제 목록을 공개하지 않아서 레벨 경계는 대략적이에요.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text("인터넷 없이 동작하고, 학습 기록은 이 폰 안에만 저장돼요.", style = MaterialTheme.typography.bodySmall)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("학습 기록을 지울까요?") },
            text = { Text("카드 복습 일정, 공부 시간, 읽은 독해 기록이 모두 지워지고 되돌릴 수 없어요. 설정은 남아요.") },
            confirmButton = { TextButton(onClick = { app.resetProgress(); confirmReset = false }) { Text("지우기") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("취소") } },
        )
    }
}
