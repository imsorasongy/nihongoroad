package com.nihongoroad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import kotlinx.coroutines.delay

/** 성리나 소개 한 마디: 일본어로 말하고(목소리), 한국어로 설명함(자막). */
private data class IntroLine(val ja: String, val ko: String)

private val introLines = listOf(
    IntroLine("はじめまして、リナです！", "안녕하세요, 성리나예요!\n앞으로 일본어 공부, 저랑 같이 해요."),
    IntroLine("毎日やることは、私が決めておきますね。", "하루에 공부할 시간만 알려 주세요.\n그날 할 건 제가 다 정해 둘게요. 홈에서 '오늘의 학습'만 누르면 돼요."),
    IntroLine("忘れたころに、また出しますよ。", "외운 건 까먹을 때쯤 다시 나와요.\n틀린 건 더 자주 나오고요."),
    IntroLine("会話もいっぱい練習しましょう。", "대화도 듣고, 한 사람 역할을 맡아 직접 말해 볼 수 있어요.\n마이크에 대고 말하면 제대로 했는지 알려 드려요."),
    IntroLine("私とおしゃべりもできますよ。", "AI를 연결하면 저랑 영상통화하듯 일본어로 수다 떨 수 있어요.\n틀린 데는 바로 고쳐 드릴게요. 무료 Gemini 키로도 돼요."),
    IntroLine("じゃあ、始めましょうか。", "그럼 시작해 볼까요?\n먼저 공부 시간이랑 레벨부터 정해요."),
)

/** 처음 실행할 때 성리나가 앱을 소개함. 한 마디씩 말하고, '다음'을 누르면 넘어감. */
@Composable
fun RinaIntro(app: AppState, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val line = introLines[step]
    val last = step == introLines.lastIndex
    LaunchedEffect(step) {
        delay(350)
        // 처음 켤 때는 목소리 준비가 늦을 수 있어서 잠깐 기다림
        var waited = 0
        while (!app.tts.ready && waited < 4000) { delay(200); waited += 200 }
        app.tts.speak(line.ja)
    }
    fun finish() { app.tts.stop(); onDone() }

    Box(Modifier.fillMaxSize().background(Color(0xFF15171D))) {
        SeongPortrait(rememberMouth(app.tts), Modifier.fillMaxSize(), upperBody = true)
        // 아래쪽 글이 잘 보이게 어둡게
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xEE15171D)),
            ),
        )
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("성리나", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            if (!last) Text(
                "건너뛰기", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { finish() }.padding(8.dp),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xCC000000))
                    .clickable { app.tts.speak(line.ja) }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(line.ja, color = Color(0xFFFFB8D4), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(line.ko, color = Color.White, fontSize = 16.sp, lineHeight = 23.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                introLines.indices.forEach { i ->
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (i == step) Color.White else Color.White.copy(alpha = 0.3f)))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) TonalButton("이전", { step-- }, Modifier.weight(1f))
                PrimaryButton(if (last) "시작하기" else "다음", { if (last) finish() else step++ }, Modifier.weight(2f), color = Brand.Dialogue)
            }
        }
    }
}
