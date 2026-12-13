package com.nihongoroad.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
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
import com.nihongoroad.core.Level

@Composable
fun SettingsScreen(app: AppState, pad: PaddingValues) {
    val context = LocalContext.current
    val s = app.settings
    var rate by remember { mutableFloatStateOf(app.ttsRate) }
    var confirmReset by remember { mutableStateOf(false) }
    val content = app.content

    val p = palette()
    fun openTtsInstall() {
        try {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {}
        }
    }
    Column(
        Modifier.fillMaxSize().background(p.bg).padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("설정", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))

        SurfaceCard {
            Text("하루 공부 시간", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.ink)
            val labels = minuteChoices.map { m -> if (m < 60) "${m}분" else if (m % 60 == 0) "${m / 60}시간" else "${m / 60}시간 반" }
            SegmentRow(labels, minuteChoices.indexOf(s.minutes), { app.updateSettings(s.copy(minutes = minuteChoices[it])) })
        }

        SurfaceCard {
            Text("학습 레벨", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.ink)
            SegmentRow(Level.entries.map { it.label }, s.level.ordinal, { app.updateSettings(s.copy(level = Level.entries[it])) })
            Text("새 단어·한자·문법·독해를 이 레벨부터 가져와요. 이 레벨을 다 하면 다음 레벨로 넘어가요.", fontSize = 12.5.sp, color = p.sub)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("아래 레벨도 포함", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = p.ink)
                    Text("켜면 N5부터 아직 안 한 것을 먼저 가져와요.", fontSize = 12.5.sp, color = p.sub)
                }
                Switch(checked = s.includeLower, onCheckedChange = { app.updateSettings(s.copy(includeLower = it)) })
            }
        }

        SurfaceCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("음성 속도", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.ink, modifier = Modifier.weight(1f))
                Text("${"%.1f".format(rate)}×", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Brand.Navy)
            }
            Slider(
                value = rate, onValueChange = { rate = it }, valueRange = 0.5f..1.5f, steps = 9,
                onValueChangeFinished = { app.updateTtsRate(rate); app.tts.speak("こんにちは。よろしくお願いします。") },
            )
            if (!app.tts.ready) {
                Text(
                    "일본어 음성(TTS)을 찾지 못했어요. 듣기와 예문 읽기에 필요해요. '음성 데이터 설치'를 눌러 일본어를 내려받아 주세요.",
                    color = Brand.Wrong, fontSize = 13.sp,
                )
            }
            TonalButton("음성 데이터 설치", { openTtsInstall() }, Modifier.fillMaxWidth())
        }

        SurfaceCard {
            Text("문제 푸는 방식", fontWeight = FontWeight.Bold, color = p.ink)
            SegmentRow(listOf("객관식", "입력식"), if (app.typing) 1 else 0, { app.updateTyping(it == 1) })
            Text("입력식은 읽기를 로마자로 쳐도 가나로 바뀌어요.", fontSize = 12.sp, color = p.sub)
        }
        AiSettingsCard(app)
        RinaVoiceCard(app)

        if (app.tts.voices.isNotEmpty()) SurfaceCard {
            Text("목소리", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.ink)
            Text("누르면 그 목소리로 들려줘요. 대화에서는 남자·여자 목소리를 따로 써요.", fontSize = 12.5.sp, color = p.sub)
            val sample = "こんにちは。今日もいっしょに日本語を勉強しましょう。"
            var chosen by remember { mutableStateOf(app.tts.voiceName) }
            val opts: List<Pair<String?, String>> = listOf<Pair<String?, String>>(null to "기본") +
                app.tts.voices.mapIndexed { i, v ->
                    val g = when (app.tts.genderOf(v)) { 'm' -> " 남"; 'f' -> " 여"; else -> "" }
                    v.name to "목소리 ${i + 1}$g"
                }
            opts.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (name, label) ->
                        val on = chosen == name
                        Text(
                            label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            color = if (on) Color.White else Brand.Navy,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) Brand.Navy else Brand.Navy.copy(alpha = 0.10f))
                                .clickable { chosen = name; app.updateVoice(name); app.tts.preview(name, sample) }
                                .padding(vertical = 10.dp),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                "더 자연스럽게 들으려면: 폰 설정 › 텍스트 음성 변환에서 기본 엔진을 'Google 음성 서비스'로 하고, 일본어 음성 데이터를 내려받으세요.",
                fontSize = 12.5.sp, color = p.sub,
            )
            TonalButton("텍스트 음성 변환 설정 열기", {
                try {
                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: ActivityNotFoundException) { openTtsInstall() }
            }, Modifier.fillMaxWidth())
        }

        SurfaceCard {
            TonalButton("레벨 테스트 다시 보기", { app.restartOnboarding() }, Modifier.fillMaxWidth())
            Text("학습 기록은 그대로 두고 시작 레벨만 다시 정해요.", fontSize = 12.5.sp, color = p.sub)
            DangerButton("학습 기록 지우기", { confirmReset = true }, Modifier.fillMaxWidth().padding(top = 4.dp))
        }

        SurfaceCard {
            Text("내용과 출처", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.ink)
            if (content != null) {
                Text(
                    "단어 ${content.allVocab.size}개 · 한자 ${content.allKanji.size}자 · 문법 ${content.allGrammar.size}개 · 독해 ${content.allReading.size}편",
                    fontSize = 13.sp, color = p.ink,
                )
            }
            Text(
                "모든 설명, 예문, 문제는 이 앱을 위해 새로 쓴 것이에요. 레벨 나누기와 배우는 순서는 다음을 참고했어요: " +
                    "みんなの日本語 초급 I·II와 げんき I·II(N5·N4 문법 순서), 日本語総まとめ와 新完全マスター 문법(N3~N1 주제별 구성), " +
                    "옛 JLPT 급별 한자표와 공개된 비공식 JLPT 단어 목록. JLPT는 공식 출제 목록을 공개하지 않아서 레벨 경계는 대략적이에요.",
                fontSize = 12.sp, color = p.sub,
            )
            Text("인터넷 없이 동작하고, 학습 기록은 이 폰 안에만 저장돼요.", fontSize = 12.sp, color = p.sub)
            Text("목소리: VOICEVOX:九州そら(성리나·학습), VOICEVOX:四国めたん, VOICEVOX:春日部つむぎ, VOICEVOX:玄野武宏, VOICEVOX:剣崎雌雄", fontSize = 12.sp, color = p.sub)
            val ver = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
            Text("앱 버전 $ver", fontSize = 12.sp, color = p.sub)
        }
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
