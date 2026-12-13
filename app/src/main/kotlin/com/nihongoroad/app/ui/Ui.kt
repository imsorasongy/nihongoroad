package com.nihongoroad.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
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

/** 앱 전체에서 쓰는 색. 남색 밤 바탕에 밝게 보이는 색들. 등불색(주황→분홍)이 포인트, 영역마다 색 하나. */
object Brand {
    val Lantern = Color(0xFFFFB86B)
    val Sakura = Color(0xFFFF7AA8)
    val Navy = Color(0xFF5866E0)
    val Vermilion = Color(0xFFFF7A59)
    val Vocab = Color(0xFF5B8DFF)
    val Kanji = Color(0xFFA57BFF)
    val Grammar = Color(0xFFF0A043)
    val Listen = Color(0xFF2DD4BF)
    val Speak = Color(0xFFFF8A4C)
    val Read = Color(0xFF94A3B8)
    val Dialogue = Color(0xFFF472B6)
    val Right = Color(0xFF3DD68C)
    val Wrong = Color(0xFFFF6B5E)
}

class Palette(val bg: Color, val card: Color, val ink: Color, val sub: Color, val track: Color, val line: Color, val chip: Color)

@Composable
fun palette(): Palette = NightPalette

/** 남색 밤 바탕 색. */
val NightPalette = Palette(Color(0xFF1B2044), Color(0xFF2A3163), Color(0xFFF3F4FF), Color(0xFFB9BEE6), Color(0xFF3C4480), Color(0xFF333A70), Color(0xFF323A72))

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

/**
 * 말하는 성리나 얼굴. 읽는 글의 모음(あ·い·う·え·お·ん)에 맞춰 입을 그려 움직임.
 * 읽지 않을 때는 다문 입.
 */
@Composable
fun TalkingFace(tts: Tts, ring: Color, size: Dp = 150.dp) {
    val v = rememberMouth(tts)
    Box(
        Modifier.size(size + 12.dp).clip(CircleShape).background(ring.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        SeongPortrait(v, Modifier.size(size).clip(CircleShape).background(Color(0xFFEFE9DD)).border(4.dp, Color.White, CircleShape))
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

/** 남색 바탕에 옅은 물결 무늬(세이가이하). 무늬 한 칸을 그림으로 한 번 만들어 바둑판처럼 깔아서 가벼움. */
fun Modifier.nightBg(): Modifier = this.drawWithCache {
    val tw = 40.dp.toPx()
    val th = 20.dp.toPx()
    val tile = ImageBitmap(tw.toInt().coerceAtLeast(1), th.toInt().coerceAtLeast(1))
    val c = androidx.compose.ui.graphics.Canvas(tile)
    val paint = androidx.compose.ui.graphics.Paint().apply {
        color = Color.White.copy(alpha = 0.05f)
        style = PaintingStyle.Stroke
        strokeWidth = 1.5.dp.toPx()
        isAntiAlias = true
    }
    val u = tw / 40f
    for (r in listOf(18f, 12f, 6f)) c.drawCircle(Offset(20f * u, 20f * u), r * u, paint)
    c.drawCircle(Offset(0f, 20f * u), 18f * u, paint)
    c.drawCircle(Offset(40f * u, 20f * u), 18f * u, paint)
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind {
        drawRect(NightPalette.bg)
        drawRect(brush)
    }
}
