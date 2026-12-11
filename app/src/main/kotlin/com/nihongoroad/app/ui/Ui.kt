package com.nihongoroad.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.app.R
import com.nihongoroad.app.Tts
import com.nihongoroad.core.Lip
import com.nihongoroad.core.Viseme
import kotlinx.coroutines.delay

/** 앱 전체에서 쓰는 색. 남색이 기본, 주홍이 포인트, 영역마다 색 하나. */
object Brand {
    val Navy = Color(0xFF3B47B0)
    val Vermilion = Color(0xFFE0482A)
    val Vocab = Color(0xFF2563EB)
    val Kanji = Color(0xFF7C3AED)
    val Grammar = Color(0xFFB45309)
    val Listen = Color(0xFF0D9488)
    val Speak = Color(0xFFEA580C)
    val Read = Color(0xFF475569)
    val Dialogue = Color(0xFFDB2777)
    val Right = Color(0xFF1F8A4C)
    val Wrong = Color(0xFFC93A2B)
}

class Palette(val bg: Color, val card: Color, val ink: Color, val sub: Color, val track: Color, val line: Color, val chip: Color)

@Composable
fun palette(): Palette = if (isSystemInDarkTheme()) {
    Palette(Color(0xFF15171D), Color(0xFF23262F), Color(0xFFECEDF2), Color(0xFFA3A7B5), Color(0xFF353947), Color(0xFF2E313B), Color(0xFF2C2F39))
} else {
    Palette(Color(0xFFF6F4EF), Color.White, Color(0xFF1F2230), Color(0xFF6B6F80), Color(0xFFEEECE6), Color(0xFFF1EFEA), Color(0xFFF3F1EC))
}

private val ButtonShape = RoundedCornerShape(14.dp)

/** 주로 누를 버튼: 색으로 꽉 찬 버튼. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Brand.Navy, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(50.dp), shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** 보조 버튼: 연한 바탕에 진한 글씨. */
@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Brand.Navy) {
    Button(
        onClick = onClick, modifier = modifier.height(50.dp), shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = color.copy(alpha = 0.11f), contentColor = color),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** 되돌릴 수 없는 일을 하는 버튼: 빨간 테두리. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(50.dp), shape = ButtonShape,
        border = BorderStroke(1.5.dp, Brand.Wrong.copy(alpha = 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand.Wrong),
    ) { Text(text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) }
}

/** 작은 둥근 버튼(다시 듣기 등). */
@Composable
fun PillButton(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** 흰 카드. */
@Composable
fun SurfaceCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = palette()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card).padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** 한 줄에서 하나를 고르는 칸(공부 시간, 레벨). */
@Composable
fun SegmentRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = palette()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) Brand.Navy else p.chip)
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else p.sub, maxLines = 1)
            }
        }
    }
}

/** 입 모양별 얼굴 그림. */
private fun mouthRes(v: Viseme): Int = when (v) {
    Viseme.N -> R.drawable.seong_face
    Viseme.A -> R.drawable.seong_face_a
    Viseme.I -> R.drawable.seong_face_i
    Viseme.U -> R.drawable.seong_face_u
    Viseme.E -> R.drawable.seong_face_e
    Viseme.O -> R.drawable.seong_face_o
}

/**
 * 말하는 성리나 얼굴. 읽는 글의 모음(あ·い·う·え·お·ん)에 맞춰 입 모양 여섯 장을 바꿔 보여 줌.
 * 한 박(모라)마다 한 장씩 넘기고, TTS가 지금 읽는 글자 위치를 알려 주면 그 자리로 맞춤.
 * 읽지 않을 때는 다문 입.
 */
@Composable
fun TalkingFace(tts: Tts, ring: Color, size: Dp = 150.dp) {
    val speaking = tts.speaking
    val utt = tts.utterance
    val text = tts.mouthText
    val beats = remember(utt, text) { Lip.beats(text) }
    var v by remember { mutableStateOf(Viseme.N) }
    LaunchedEffect(utt, speaking, beats) {
        if (!speaking || beats.isEmpty()) { v = Viseme.N; return@LaunchedEffect }
        // 말 빠르기에 맞춘 한 박 길이
        val step = (120 / tts.rate).toLong().coerceIn(60L, 220L)
        var k = 0
        var seenChar = 0
        while (true) {
            val c = tts.mouthChar
            if (c != seenChar) { seenChar = c; k = Lip.beatAt(beats, c) }
            v = beats.getOrNull(k)?.v ?: Viseme.N
            // 같은 모양이 이어지면 잠깐 반쯤 다물어서 박이 느껴지게 함
            val next = beats.getOrNull(k + 1)?.v
            delay(step * 2 / 3)
            if (next == v && v != Viseme.N) { v = Viseme.I.takeIf { v == Viseme.A || v == Viseme.E } ?: Viseme.N }
            delay(step / 3)
            k++
        }
    }
    val res = mouthRes(v)
    Box(
        Modifier.size(size + 12.dp).clip(CircleShape).background(ring.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(res), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape).background(Color(0xFFEFE9DD)).border(4.dp, Color.White, CircleShape),
        )
    }
}

/** 얼굴과 함께 쓰는 위쪽 카드: 얼굴, 상태 글, 다시 듣기. */
@Composable
fun SpeakerCard(app: AppState, text: String, color: Color, idleLabel: String) {
    val speaking = app.tts.speaking
    SurfaceCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TalkingFace(app.tts, color)
            Text(if (speaking) "읽어 주는 중…" else idleLabel, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            PillButton("↻ 다시 듣기", color) { app.tts.speak(text) }
            if (!app.tts.ready) {
                Text(
                    "일본어 음성을 쓸 수 없어요. 설정에서 '음성 데이터 설치'를 눌러 주세요.\n$text",
                    color = Brand.Wrong, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
