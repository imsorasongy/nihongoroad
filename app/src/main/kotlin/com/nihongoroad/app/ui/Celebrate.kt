package com.nihongoroad.app.ui

import android.media.MediaPlayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nihongoroad.app.AppState
import com.nihongoroad.app.R
import com.nihongoroad.core.Badge
import com.nihongoroad.core.Xp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 배지 그림. */
fun badgeRes(id: String): Int = when (id) {
    "first" -> R.drawable.badge_first
    "streak3" -> R.drawable.badge_streak3
    "streak7" -> R.drawable.badge_streak7
    "streak30" -> R.drawable.badge_streak30
    "streak100" -> R.drawable.badge_streak100
    "vocab100" -> R.drawable.badge_vocab100
    "vocab500" -> R.drawable.badge_vocab500
    "vocab1000" -> R.drawable.badge_vocab1000
    "vocab3000" -> R.drawable.badge_vocab3000
    "kanji100" -> R.drawable.badge_kanji100
    "kanji500" -> R.drawable.badge_kanji500
    "grammar50" -> R.drawable.badge_grammar50
    "reading10" -> R.drawable.badge_reading10
    "dialogue10" -> R.drawable.badge_dialogue10
    "rina" -> R.drawable.badge_rina
    else -> R.drawable.badge_mock
}

/** 짧은 소리 하나를 재생하고 화면이 닫히면 멈춤. */
@Composable
private fun PlayOnce(res: Int) {
    val context = LocalContext.current
    DisposableEffect(res) {
        val mp = runCatching { MediaPlayer.create(context, res) }.getOrNull()
        mp?.setOnCompletionListener { it.release() }
        runCatching { mp?.start() }
        onDispose { runCatching { mp?.stop(); mp?.release() } }
    }
}

/** 공부를 마친 뒤 레벨업·새 배지를 하나씩 보여 줌. */
@Composable
fun CheerHost(cheers: List<AppState.Cheer>, onDone: () -> Unit) {
    when (val c = cheers.firstOrNull() ?: return) {
        is AppState.Cheer.LevelUp -> LevelUpScreen(c, onDone)
        is AppState.Cheer.NewBadge -> BadgeUnlock(c.badge, onDone)
    }
}

// ───── 레벨업: 리나 방, 박수 치는 리나, 폭죽과 색종이, 효과음과 리나 목소리 ─────

private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Color, val life: Float, var age: Float = 0f)
private class Rocket(val x: Float, val y: Float, val at: Float, val color: Color, var fired: Boolean = false)
private class Paper(val x: Float, val w: Float, val h: Float, val color: Color, val delay: Float, val speed: Float, val sway: Float, val phase: Float, val spin: Float)

private val fireColors = listOf(Color(0xFFFFD36E), Color(0xFFFF7A59), Color(0xFF9C95F0), Color(0xFF5DCAA5), Color(0xFFF4A6C0), Color.White, Color(0xFF6FB7FF))

@Composable
private fun Fireworks(modifier: Modifier) {
    val rnd = remember { Random(System.nanoTime()) }
    // 효과음과 맞춘 시각(초): 이때 터짐. 로켓은 0.35초 먼저 올라감.
    val rockets = remember {
        listOf(0.9f to Offset(0.5f, 0.2f), 1.2f to Offset(0.2f, 0.33f), 1.5f to Offset(0.8f, 0.3f), 1.8f to Offset(0.33f, 0.13f),
            2.1f to Offset(0.7f, 0.45f), 2.4f to Offset(0.5f, 0.55f), 2.7f to Offset(0.18f, 0.55f), 2.7f to Offset(0.82f, 0.14f))
            .mapIndexed { i, (t, o) -> Rocket(o.x, o.y, t, fireColors[i % fireColors.size]) }
    }
    val papers = remember {
        List(70) { i ->
            Paper(rnd.nextFloat(), 6f + rnd.nextFloat() * 5f, 10f + rnd.nextFloat() * 7f, fireColors[i % fireColors.size],
                0.95f + rnd.nextFloat() * 1.6f, 0.11f + rnd.nextFloat() * 0.08f, 20f + rnd.nextFloat() * 30f, rnd.nextFloat() * 6.28f, 2f + rnd.nextFloat() * 4f)
        }
    }
    val sparks = remember { ArrayList<Spark>() }
    var time by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableLongStateOf(0L) }
    // 그리는 중에 상태를 바꾸지 않도록 크기는 보통 변수에 담음
    val box = remember { floatArrayOf(0f, 0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        var last = start
        while (time < 8f) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                time = (now - start) / 1e9f
                val s = Size(box[0], box[1])
                if (s.width > 0) {
                    for (r in rockets) if (!r.fired && time >= r.at) {
                        r.fired = true
                        val n = 48
                        repeat(n) { k ->
                            val a = (k / n.toFloat()) * 2 * PI.toFloat()
                            val sp = s.width * (0.32f + rnd.nextFloat() * 0.16f)
                            sparks += Spark(r.x * s.width, r.y * s.height, cos(a) * sp, sin(a) * sp, if (k % 3 == 0) Color.White else r.color, 1.1f + rnd.nextFloat() * 0.5f)
                        }
                    }
                    val it = sparks.iterator()
                    while (it.hasNext()) {
                        val p = it.next()
                        p.age += dt
                        if (p.age > p.life) { it.remove(); continue }
                        p.vx *= 0.955f; p.vy = p.vy * 0.955f + s.height * 0.09f * dt
                        p.x += p.vx * dt; p.y += p.vy * dt
                    }
                }
                frame = now
            }
        }
    }
    Canvas(modifier) {
        frame // 다시 그리기
        box[0] = this.size.width; box[1] = this.size.height
        val w = this.size.width
        val h = this.size.height
        // 올라가는 로켓
        for (r in rockets) {
            val k = (time - (r.at - 0.35f)) / 0.35f
            if (k in 0f..1f) {
                val y = h - (h - r.y * h) * k
                drawLine(Brush.verticalGradient(listOf(Color.White, Color.Transparent), y, y + 60f), Offset(r.x * w, y), Offset(r.x * w, y + 60f), 5f)
            }
        }
        // 불꽃
        for (p in sparks) {
            val a = (1f - p.age / p.life).coerceIn(0f, 1f)
            drawCircle(p.color.copy(alpha = a * 0.35f), 9f, Offset(p.x, p.y), blendMode = BlendMode.Plus)
            drawLine(p.color.copy(alpha = a), Offset(p.x, p.y), Offset(p.x - p.vx * 0.04f, p.y - p.vy * 0.04f), 4f)
        }
        // 처음 터질 때 번쩍
        if (time in 0.9f..1.1f) drawRect(Color.White.copy(alpha = (1.1f - time) * 1.6f))
        // 흩날리는 색종이
        val dens = density
        for (p in papers) {
            val t = time - p.delay
            if (t < 0) continue
            val y = -20f + t * p.speed * h * 1.6f
            if (y > h + 20f) continue
            val x = p.x * w + sin(t * 2.4f + p.phase) * p.sway * dens
            // 뒤집히는 종이: 폭을 cos로 줄였다 늘림
            val ww = p.w * dens * kotlin.math.abs(cos(t * p.spin + p.phase)).coerceAtLeast(0.15f)
            val hh = p.h * dens
            rotate(t * 30f * p.spin, Offset(x, y)) {
                drawRect(p.color, Offset(x - ww / 2, y - hh / 2), Size(ww, hh))
            }
        }
    }
}

@Composable
fun LevelUpScreen(c: AppState.Cheer.LevelUp, onDone: () -> Unit) {
    PlayOnce(R.raw.levelup)
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val s = withFrameNanos { it }; while (t < 3f) withFrameNanos { t = (it - s) / 1e9f } }
    val info = c.info
    val newTitle = Xp.title(c.from) != info.title
    val hop = rememberInfiniteTransition(label = "hop")
    val dy by hop.animateFloat(0f, -10f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "dy")
    val bar by animateFloatAsState(if (t < 0.85f) 1f else info.ratio, tween(if (t < 0.85f) 600 else 900), label = "bar")
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.seong_room), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x73191637), 0.45f to Color(0x59191637), 0.72f to Color(0xD9141230), 1f to Color(0xF0141230))))
            Fireworks(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AnimatedVisibility(t > 1.15f, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) {
                    Text(
                        "やったー！レベルアップ！", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF222222),
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                Image(
                    painterResource(R.drawable.rina_clap), null,
                    modifier = Modifier.size(290.dp).graphicsLayer { translationY = dy * density },
                )
                Text("LEVEL UP", color = Color(0xFFFFD36E), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 4.sp)
                AnimatedContent(if (t < 0.85f) c.from else info.level, transitionSpec = {
                    (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it } + fadeIn()) togetherWith slideOutVertically { -it }
                }, label = "lv") { n ->
                    Text("$n", color = Color.White, fontSize = 84.sp, fontWeight = FontWeight.Black, lineHeight = 90.sp)
                }
                AnimatedVisibility(t > 1.6f, enter = slideInVertically { it / 2 } + fadeIn()) {
                    Text(
                        if (newTitle) "새 칭호 「${info.title}」" else info.title, color = Color(0xFF5A3D00), fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFD36E)).padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.width(220.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFFFD36E)))
                }
                Text("다음 레벨까지 ${info.need - info.into} XP", color = Color(0xFFC9CBE8), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(18.dp))
                PrimaryButton("좋아요!", onDone, Modifier.width(200.dp), color = Color.White.copy(alpha = 0.18f))
            }
        }
    }
}

// ───── 새 배지 ─────

private fun rinaLine(id: String) = when {
    id.startsWith("streak") -> "毎日えらいです！"
    id.startsWith("vocab") -> "たくさん覚えましたね！"
    id.startsWith("kanji") -> "漢字もばっちりですね！"
    id == "mock" -> "合格おめでとうございます！"
    id == "rina" -> "いつも話してくれてありがとう！"
    id == "first" -> "これから一緒にがんばりましょう！"
    else -> "すごいですね！"
}

@Composable
fun BadgeUnlock(b: Badge, onDone: () -> Unit) {
    PlayOnce(R.raw.fanfare)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val s by animateFloatAsState(if (shown) 1f else 0.3f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "s")
    val p = palette()
    Dialog(onDismissRequest = onDone) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("새 배지를 받았어요!", fontSize = 13.sp, color = p.sub)
            Image(painterResource(badgeRes(b.id)), null, modifier = Modifier.size(150.dp).scale(s))
            Text(b.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
            Text(b.desc, fontSize = 14.sp, color = p.sub, textAlign = TextAlign.Center)
            Text(
                "리나: 「${rinaLine(b.id)}」", fontSize = 13.sp, color = p.ink,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.chip).padding(10.dp), textAlign = TextAlign.Center,
            )
            PrimaryButton("좋아요", onDone, Modifier.fillMaxWidth())
        }
    }
}
