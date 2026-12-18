package com.nihongoroad.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.nihongoroad.app.R
import com.nihongoroad.app.Tts
import com.nihongoroad.core.Lip
import com.nihongoroad.core.Viseme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * 성리나 얼굴: 입을 다문 그림(1024×1024) 한 장 위에, Codex가 그린 입 모양 조각을 얹어 말하게 함.
 * 조각은 같은 그림에서 입 둘레(456,352 ~ 596,428)만 잘라 낸 것이라 얼굴이 흔들리지 않음.
 * 실제 사람처럼 입을 작게 움직이고, 조각이 바뀔 때는 짧게 겹쳐서 부드럽게 넘어감.
 */

private const val PATCH_X = 456
private const val PATCH_Y = 352

/** 눈 조각 자리(그림 좌표). 반쯤 감은 눈과 감은 눈을 같은 그림에서 눈 둘레만 잘라 냄. */
private const val EYE_X = 405
private const val EYE_Y = 238

/** 눈 깜빡임: 0 뜬 눈, 1 반쯤, 2 감음. 2.5~5.5초마다 한 번(가끔 두 번) 깜빡임. */
@Composable
fun rememberBlink(): Int {
    var e by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val r = kotlin.random.Random(System.nanoTime())
        while (true) {
            delay(2500L + r.nextLong(3000L))
            repeat(if (r.nextInt(6) == 0) 2 else 1) {
                e = 1; delay(55); e = 2; delay(90); e = 1; delay(55); e = 0; delay(140)
            }
        }
    }
    return e
}

@Composable
private fun eyePatches(): List<ImageBitmap> = listOf(
    ImageBitmap.imageResource(R.drawable.seong_eye_half),
    ImageBitmap.imageResource(R.drawable.seong_eye_closed),
)

private fun DrawScope.drawEye(eyes: List<ImageBitmap>, eye: Int, crop: Rect, scale: Float) {
    if (eye == 0) return
    val p = eyes[eye - 1]
    drawImage(
        p,
        dstOffset = IntOffset(((EYE_X - crop.left) * scale).roundToInt(), ((EYE_Y - crop.top) * scale).roundToInt()),
        dstSize = IntSize((p.width * scale).roundToInt(), (p.height * scale).roundToInt()),
        filterQuality = FilterQuality.High,
    )
}

/** 홈 맨 위에 서 있는 리나: 배경 없이, 눈을 깜빡이고 아주 작게 숨 쉬듯 움직임. */
@Composable
fun QuietRina(modifier: Modifier = Modifier) {
    val img = ImageBitmap.imageResource(R.drawable.seong_full)
    val eyes = eyePatches()
    val eye = rememberBlink()
    val breath = androidx.compose.animation.core.rememberInfiniteTransition(label = "숨")
    val b by breath.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(2100, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "숨",
    )
    Canvas(modifier.graphicsLayer {
        translationY = -2.dp.toPx() * b
        scaleX = 1f + 0.006f * b; scaleY = scaleX
        transformOrigin = TransformOrigin(0.5f, 1f)
    }) {
        val scale = minOf(size.width / img.width, size.height / img.height)
        val full = Rect(0f, 0f, img.width.toFloat(), img.height.toFloat())
        drawImage(img, dstOffset = IntOffset(0, 0), dstSize = IntSize((img.width * scale).roundToInt(), (img.height * scale).roundToInt()), filterQuality = FilterQuality.High)
        drawEye(eyes, eye, full, scale)
    }
}

/** 입 모양 조각. 0이면 다문 입(얼굴 그림 그대로). */
private val mouthRes = intArrayOf(
    0,
    R.drawable.seong_m_a,
    R.drawable.seong_m_a1,
    R.drawable.seong_m_i,
    R.drawable.seong_m_u,
    R.drawable.seong_m_e,
    R.drawable.seong_m_o,
    R.drawable.seong_m_half,
)

private const val M_CLOSED = 0
private const val M_A = 1
private const val M_A_SMALL = 2
private const val M_I = 3
private const val M_U = 4
private const val M_E = 5
private const val M_O = 6
private const val M_HALF = 7

private fun mouthOf(v: Viseme, small: Boolean) = when (v) {
    Viseme.N -> M_CLOSED
    Viseme.A -> if (small) M_A_SMALL else M_A
    Viseme.I -> M_I
    Viseme.U -> M_U
    Viseme.E -> M_E
    Viseme.O -> M_O
}

/**
 * TTS가 읽는 글에 맞춰 지금 입 모양을 정함. 한 박(모라)마다 넘기고, TTS가 읽는 위치를 알려 주면 맞춤.
 * 박 사이에는 잠깐 반쯤 다물고, あ가 이어지면 작게 벌려서 같은 모양이 반복되지 않게 함.
 */
@Composable
fun rememberMouth(tts: Tts): Int {
    val speaking = tts.speaking
    val utt = tts.utterance
    val text = tts.mouthText
    val beats = remember(utt, text) { Lip.beats(text, tts.readings[text.trim()]) }
    var m by remember { mutableIntStateOf(M_CLOSED) }
    LaunchedEffect(utt, speaking, beats) {
        if (!speaking || beats.isEmpty()) { m = M_CLOSED; return@LaunchedEffect }
        val step = (125 / tts.rate).toLong().coerceIn(70L, 230L)
        var k = 0
        var seenChar = 0
        var lastOpen = false
        while (true) {
            val c = tts.mouthChar
            if (c != seenChar) { seenChar = c; k = Lip.beatAt(beats, c) }
            val v = beats.getOrNull(k)?.v ?: Viseme.N
            m = mouthOf(v, small = lastOpen && v == Viseme.A)
            lastOpen = v != Viseme.N
            delay(step * 2 / 3)
            if (v != Viseme.N) m = M_HALF
            delay(step / 3)
            k++
        }
    }
    return m
}

/**
 * 성리나 그림. upperBody면 상반신이 보이게 화면 비율에 맞춰 자르고, 아니면 얼굴 둘레만.
 */
@Composable
fun SeongPortrait(mouth: Int, modifier: Modifier = Modifier, upperBody: Boolean = false, dusk: Boolean = false) {
    val img = ImageBitmap.imageResource(R.drawable.seong_full)
    val room = ImageBitmap.imageResource(R.drawable.seong_room)
    val patches = mouthRes.map { if (it == 0) null else ImageBitmap.imageResource(it) }
    val eyes = eyePatches()
    val eye = rememberBlink()
    var prev by remember { mutableStateOf(M_CLOSED) }
    var cur by remember { mutableStateOf(M_CLOSED) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(mouth) {
        if (mouth == cur) return@LaunchedEffect
        prev = cur
        cur = mouth
        fade.snapTo(0f)
        fade.animateTo(1f, tween(55))
    }
    val t = fade.value
    // 영상통화: 아주 작게 숨 쉬듯 오르내림(4.2초에 한 번)
    val breath = androidx.compose.animation.core.rememberInfiniteTransition(label = "숨")
    val b by breath.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(2100, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "숨",
    )
    val lift = if (dusk) b else 0f
    Canvas(modifier) {
        // 집 배경을 화면에 꽉 채움(가운데 기준으로 자름)
        val bs = maxOf(size.width / room.width, size.height / room.height)
        val bw = room.width * bs
        val bh = room.height * bs
        drawImage(
            room,
            dstOffset = IntOffset(((size.width - bw) / 2).roundToInt(), ((size.height - bh) / 2).roundToInt()),
            dstSize = IntSize(bw.roundToInt(), bh.roundToInt()),
            filterQuality = FilterQuality.High,
        )
        // 저녁빛: 뒤 거실에만 보랏빛을 곱해 덮음(리나 얼굴은 그대로)
        if (dusk) drawRect(
            Brush.verticalGradient(0f to Color(0xB33A2F7A), 0.55f to Color(0x737850A0), 1f to Color(0x40FF8C6E)),
            blendMode = BlendMode.Multiply,
        )
        // 투명 성리나 그림: crop(그림 좌표)이 화면에 오도록 통째로 늘려 그림. crop이 그림 밖이어도 배경이 보임.
        val crop = if (upperBody) bodyCrop(size) else Rect(332f, 90f, 712f, 470f)
        val scale = size.width / crop.width
        translate(top = -3.dp.toPx() * lift) {
        drawImage(
            img,
            dstOffset = IntOffset((-crop.left * scale).roundToInt(), (-crop.top * scale).roundToInt()),
            dstSize = IntSize((img.width * scale).roundToInt(), (img.height * scale).roundToInt()),
            filterQuality = FilterQuality.High,
        )
        drawEye(eyes, eye, crop, scale)
        if (t < 1f) patches[prev]?.let { drawPatch(it, crop, scale, 1f - t) }
        patches[cur]?.let { drawPatch(it, crop, scale, t) }
        }
        if (dusk) {
            // 오른쪽 위 구석 등불빛, 아래는 남색으로 살짝 어둡게
            drawRect(Brush.radialGradient(listOf(Color(0x38FFB86B), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.96f, size.height * 0.04f), radius = size.width * 0.45f))
            drawRect(Brush.verticalGradient(0.78f to Color.Transparent, 1f to Color(0x801B2044)))
        }
    }
}

private fun DrawScope.drawPatch(p: ImageBitmap, crop: Rect, scale: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    drawImage(
        p,
        dstOffset = IntOffset(((PATCH_X - crop.left) * scale).roundToInt(), ((PATCH_Y - crop.top) * scale).roundToInt()),
        dstSize = IntSize((p.width * scale).roundToInt(), (p.height * scale).roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.High,
    )
}

/** 상반신: 가로 660(그림 좌표)이 화면 폭에 맞고, 그림 아래(가슴)가 화면 아래에 붙게 함. 화면이 길면 머리 위로 배경이 보임. */
private fun bodyCrop(view: Size): Rect {
    val cw = 660f
    val ch = cw * view.height / view.width
    val left = 512f - cw / 2
    // 화면이 낮으면 아래(몸)를 자르고 머리는 늘 보이게
    val top = minOf(1024f - ch, 40f)
    return Rect(left, top, left + cw, top + ch)
}
