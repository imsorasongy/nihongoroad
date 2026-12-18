package com.nihongoroad.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.app.VoiceSpec
import com.nihongoroad.core.Cast
import com.nihongoroad.core.Dialogue
import com.nihongoroad.core.Keys
import com.nihongoroad.core.QType
import com.nihongoroad.core.Question
import com.nihongoroad.core.Sessions
import com.nihongoroad.core.Speech
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 사람마다 목소리 높낮이. 남자는 낮게, 여자는 높게.
 * 두 사람이 같은 성별이면 두 번째 사람을 조금 더 높여서 구분함.
 */
fun voiceOf(d: Dialogue, s: Int): VoiceSpec {
    val male = d.sp.getOrNull(s)?.g == "m"
    val same = d.sp.size == 2 && d.sp[0].g == d.sp[1].g
    return VoiceSpec(male, alt = same && s == 1)
}

private fun Dialogue.voiced() = ln.map { it.jp to voiceOf(this, it.s) }

/** 사람마다 말풍선 색. */
private fun speakerColor(s: Int): Color = if (s == 0) Brand.Listen else Brand.Dialogue

/**
 * 말풍선 한 줄.
 * mine: 내 쪽(오른쪽)에 둘지. hidden: 대본을 가리고 누가 말하는지만 보여 줌.
 */
@Composable
fun DialogueBubble(
    name: String, jp: String, kana: String?, ko: String?, speaker: Int,
    mine: Boolean, active: Boolean, hidden: Boolean = false, onClick: (() -> Unit)? = null, face: Int? = null,
) {
    val p = palette()
    val color = speakerColor(speaker)
    Row(
        // 지금 읽는 줄이면 화면을 그 줄까지 내림
        Modifier.fillMaxWidth().followWhen(active), horizontalArrangement = Arrangement.spacedBy(8.dp, if (mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Top,
    ) {
        if (face != null && !mine) PersonFace(face, color, active, 40.dp)
        Column(
            Modifier.widthIn(max = 280.dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.padding(horizontal = 6.dp))
            val shape = if (mine) RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp) else RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)
            Column(
                Modifier.clip(shape)
                    .background(if (active) color.copy(alpha = 0.16f) else p.card)
                    .border(if (active) 1.5.dp else 0.dp, if (active) color else Color.Transparent, shape)
                    .let { if (onClick != null) it.clickable(onClick = onClick) else it }
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (hidden) {
                    Text(if (active) "🔊 ・・・" else "・・・", fontSize = 16.sp, color = p.sub)
                } else {
                    val app0 = LocalAppState.current
                    if (app0 != null) TappableText(app0, jp, fontSize = 17.sp, lineHeight = 25.sp) else Text(jp, fontSize = 17.sp, lineHeight = 25.sp, color = p.ink)
                    if (!kana.isNullOrBlank()) Text(kana, fontSize = 12.5.sp, lineHeight = 17.sp, color = p.sub)
                    if (!ko.isNullOrBlank()) Text(ko, fontSize = 13.sp, lineHeight = 18.sp, color = p.sub)
                }
            }
        }
        if (face != null && mine) PersonFace(face, color, active, 40.dp)
    }
}

/** 대화 인물 얼굴. 말하는 중이면 테두리 색을 넣고 살짝 들썩임. */
@Composable
fun PersonFace(res: Int, color: Color, active: Boolean, size: Dp, dim: Boolean = false) {
    val pulse = rememberInfiniteTransition(label = "talk")
    val bob by pulse.animateFloat(1f, 1.05f, infiniteRepeatable(tween(260), RepeatMode.Reverse), label = "bob")
    val scale = if (active) bob else 1f
    Image(
        painterResource(res), contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (dim) 0.55f else 1f }
            .clip(CircleShape).background(Color(0xFFEFE9DD))
            .border(if (active) 3.dp else 1.5.dp, if (active) color else Color.White, CircleShape),
    )
}

/** 이 대화의 두 사람 얼굴 그림. */
@Composable
fun rememberFaces(app: AppState, d: Dialogue): List<Int> = remember(d.id) {
    val lv = app.content?.levelOf(Keys.dialogue(d.id))
    d.sp.indices.map { FaceRes[Cast.face(d, it, lv)] ?: FaceRes.values.first() }
}

/** 위쪽에 두 사람 얼굴을 크게. 지금 말하는 사람은 테두리와 들썩임, 다른 사람은 흐리게. */
@Composable
fun DialogueStage(app: AppState, d: Dialogue, mine: Int, talking: Int?) {
    val faces = rememberFaces(app, d)
    val p = palette()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        d.sp.forEachIndexed { i, s ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PersonFace(faces[i], speakerColor(i), talking == i, 92.dp, dim = talking != null && talking != i)
                Text(if (i == mine) "${s.ko} (나)" else s.ko, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (talking == i) speakerColor(i) else p.sub)
            }
        }
    }
}

/** 대본 전체. 줄을 누르면 그 줄부터 읽어 줌. */
@Composable
fun DialogueScript(app: AppState, d: Dialogue, mine: Int, showKana: Boolean, showKo: Boolean, hidden: Boolean = false) {
    val playing = app.tts.lineIndex
    val faces = rememberFaces(app, d)
    d.ln.forEachIndexed { i, l ->
        DialogueBubble(
            d.sp.getOrNull(l.s)?.ko.orEmpty(), l.jp, if (showKana) l.kana else null, if (showKo) l.ko else null,
            l.s, mine = l.s == mine, active = playing == i, hidden = hidden,
            onClick = if (hidden) null else ({ app.tts.speakLines(d.voiced(), i) }),
            face = faces.getOrNull(l.s),
        )
    }
}

/** 상황 설명과 두 사람 이름표. */
@Composable
private fun SituationCard(d: Dialogue) {
    val p = palette()
    SurfaceCard {
        Text(d.t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
        if (d.sit.isNotBlank()) Text(d.sit, fontSize = 14.sp, lineHeight = 20.sp, color = p.sub)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            d.sp.forEachIndexed { i, s ->
                Text(
                    "${s.ko}（${s.n}）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = speakerColor(i),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(speakerColor(i).copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** 라이브러리에서 연 대화: 상황, 전체 듣기, 대본. */
@Composable
fun DialogueDetail(app: AppState, d: Dialogue) {
    Prefetch(app, d.id) { d.voiced() }
    var showKo by remember(d.id) { mutableStateOf(true) }
    SituationCard(d)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(if (app.tts.speaking) "■ 멈추기" else "▶ 전체 듣기", Brand.Dialogue) {
            if (app.tts.speaking) app.tts.stop() else app.tts.speakLines(d.voiced())
        }
        PillButton(if (showKo) "해석 가리기" else "해석 보기", Brand.Navy) { showKo = !showKo }
    }
    DialogueScript(app, d, d.me, showKana = true, showKo = showKo)
}

/**
 * 대화 학습: 듣기 → 내용 문제 → 대본 확인 → 한 사람 역할 맡아 말하기.
 */
@Composable
fun DialogueSession(app: AppState, id: String, onClose: () -> Unit, dayStep: com.nihongoroad.core.DayStep? = null, mode: Int = 0) {
    val content = app.content ?: return
    val d = content.dialogue(id) ?: return
    Prefetch(app, d.id) { d.voiced() }
    val context = LocalContext.current
    // 0: 듣기, 1..qs: 문제, qs+1: 대본, qs+2: 역할 말하기, qs+3: 끝
    var step by remember { mutableIntStateOf(if (mode == 2) d.qs.size + 1 else 0) }
    var right by remember { mutableIntStateOf(0) }
    var role by remember { mutableIntStateOf(d.me.coerceIn(0, d.sp.lastIndex)) }
    var showScript by remember { mutableStateOf(false) }
    var showKo by remember { mutableStateOf(true) }
    var li by remember { mutableIntStateOf(0) }
    var heard by remember { mutableStateOf<List<String>?>(null) }
    var hearAgain by remember { mutableIntStateOf(0) } // '다시 들어 보기'를 누른 횟수
    var noRecognizer by remember { mutableStateOf(false) }
    var spoken by remember { mutableIntStateOf(0) }
    var passed by remember { mutableIntStateOf(0) }
    var marked by remember { mutableStateOf(false) }

    val mic = rememberMic("내 대사를 말해 보세요") { heard = it }
    if (mic.unavailable) noRecognizer = true
    fun listen() {
        app.tts.stop()
        heard = null
        mic.start()
    }

    val qn = d.qs.size
    val total = (qn + 3).toFloat()
    val pal = palette()
    SessionScaffold(app, "대화", step / total, onClose, accent = Brand.Dialogue, page = step) {
        when {
            // 1. 듣기: 대본은 가리고 누가 말하는지만 보여 줌
            step == 0 -> {
                LaunchedEffect(Unit) { delay(400); app.tts.speakLines(d.voiced()) }
                SituationCard(d)
                DialogueStage(app, d, d.me, d.ln.getOrNull(app.tts.lineIndex)?.s)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(if (app.tts.speaking) "■ 멈추기" else "▶ 처음부터 듣기", Brand.Dialogue) {
                        if (app.tts.speaking) app.tts.stop() else app.tts.speakLines(d.voiced())
                    }
                    PillButton(if (showScript) "대본 가리기" else "대본 보기", Brand.Navy) { showScript = !showScript }
                }
                if (!app.tts.canSpeak) Text("일본어 음성을 쓸 수 없어요. 설정에서 '음성 데이터 설치'를 눌러 주세요.", color = Brand.Wrong, fontSize = 13.sp)
                DialogueScript(app, d, d.me, showKana = false, showKo = false, hidden = !showScript)
                PinnedBottom { PrimaryButton(if (qn > 0) "문제 풀기" else "대본 보기", { app.tts.stop(); step = 1 }, Modifier.fillMaxWidth(), color = Brand.Dialogue) }
            }
            // 2. 내용 문제
            step in 1..qn -> {
                val rq = d.qs[step - 1]
                Text("문제 $step / $qn", fontSize = 12.5.sp, color = pal.sub)
                Text(rq.q, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = pal.ink)
                PillButton(if (app.tts.speaking) "■ 멈추기" else "↻ 대화 다시 듣기", Brand.Dialogue) {
                    if (app.tts.speaking) app.tts.stop() else app.tts.speakLines(d.voiced())
                }
                val q = remember(step) { Question(QType.MEANING, Keys.dialogue(d.id), "", "", null, rq.opts, rq.a) }
                QuestionView(app, q) { ok -> if (ok) right++; app.tts.stop(); step++ }
            }
            // 3. 대본 확인과 역할 고르기
            step == qn + 1 -> {
                // 마지막 대사까지 다 읽으면 아래 '역할 말하기' 칸이 보이게 맨 아래로 내림
                val scroll = LocalSessionScroll.current
                LaunchedEffect(d.id) {
                    var prev = -1
                    snapshotFlow { app.tts.lineIndex }.collect { now ->
                        val finished = now == -1 && prev == d.ln.lastIndex
                        prev = now
                        if (finished && scroll != null) {
                            delay(400)
                            if (!app.tts.speaking) scroll.animateScrollTo(scroll.maxValue)
                        }
                    }
                }
                SituationCard(d)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(if (app.tts.speaking) "■ 멈추기" else "▶ 전체 듣기", Brand.Dialogue) {
                        if (app.tts.speaking) app.tts.stop() else app.tts.speakLines(d.voiced())
                    }
                    PillButton(if (showKo) "해석 가리기" else "해석 보기", Brand.Navy) { showKo = !showKo }
                }
                Text("줄을 누르면 거기서부터 읽어 줘요.", fontSize = 12.5.sp, color = pal.sub)
                DialogueScript(app, d, role, showKana = true, showKo = showKo)
                if (mode == 1) {
                    PinnedBottom { PrimaryButton("대화 마치기", { app.tts.stop(); step = qn + 3 }, Modifier.fillMaxWidth(), color = Brand.Dialogue) }
                } else SurfaceCard {
                    Text("역할 말하기: 누구 대사를 말해 볼까요?", fontWeight = FontWeight.Bold, color = pal.ink)
                    SegmentRow(d.sp.map { it.ko }, role, { role = it })
                    PrimaryButton("역할 말하기 시작", {
                        app.tts.stop(); li = 0; heard = null; spoken = 0; passed = 0; step = qn + 2
                    }, Modifier.fillMaxWidth(), color = Brand.Dialogue)
                    TextButton(onClick = { app.tts.stop(); step = qn + 3 }, modifier = Modifier.fillMaxWidth()) {
                        Text("말하기는 건너뛰고 끝내기", color = pal.sub)
                    }
                }
            }
            // 4. 역할 말하기: 상대 대사는 읽어 주고, 내 대사는 말해서 채점
            step == qn + 2 -> {
                val line = d.ln.getOrNull(li)
                if (line == null) {
                    LaunchedEffect(Unit) { step = qn + 3 }
                } else {
                    Text("${d.sp[role].ko} 역할", fontSize = 12.5.sp, color = pal.sub)
                    val faces = rememberFaces(app, d)
                    DialogueStage(app, d, role, if (line.s != role) (if (app.tts.speaking) line.s else null) else role)
                    // 지난 줄
                    d.ln.take(li).forEach { l ->
                        DialogueBubble(d.sp[l.s].ko, l.jp, null, null, l.s, mine = l.s == role, active = false, face = faces[l.s])
                    }
                    if (line.s != role) {
                        // 상대 차례: 읽어 주고 끝나면 다음 줄로
                        DialogueBubble(d.sp[line.s].ko, line.jp, null, line.ko, line.s, mine = false, active = true, face = faces[line.s])
                        LaunchedEffect(li, role) {
                            if (app.tts.canSpeak) {
                                app.tts.speak(line.jp, voice = voiceOf(d, line.s))
                                withTimeoutOrNull(3000) { snapshotFlow { app.tts.speaking }.first { it } }
                                withTimeoutOrNull(60000) { snapshotFlow { app.tts.speaking }.first { !it } }
                                delay(350)
                            } else {
                                delay(2500)
                            }
                            li++
                        }
                    } else {
                        // 내 차례
                        val item = Sessions.roleLine(d, line)
                        SurfaceCard {
                            Text("내 차례예요", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = speakerColor(line.s))
                            Text(line.jp, fontSize = 20.sp, lineHeight = 29.sp, color = pal.ink)
                            Text(line.kana, fontSize = 13.sp, color = pal.sub)
                            Text(line.ko, fontSize = 14.sp, color = pal.sub)
                            PillButton(if (app.tts.speaking) "♪ 먼저 들어 보세요" else "↻ 다시 들어 보기", Brand.Dialogue) {
                                // 결과가 나온 뒤에는 소리만, 말하기 전이면 듣고 나서 다시 마이크
                                if (heard != null) app.tts.speak(line.jp, voice = voiceOf(d, line.s)) else hearAgain++
                            }
                        }
                        fun next(ok: Boolean) {
                            mic.stop()
                            spoken++
                            if (ok) passed++
                            app.log(AppState.LOG_SPEAK)
                            heard = null
                            li++
                        }
                        val h = heard
                        if (h == null) {
                            if (!noRecognizer) {
                                MicButton(mic, Brand.Dialogue, size = 78.dp)
                                TextButton(onClick = { next(false) }, modifier = Modifier.fillMaxWidth()) { Text("건너뛰기", color = pal.sub) }
                            } else {
                                Text("이 폰에서 음성 인식을 쓸 수 없어요. 소리 내어 말하고 스스로 평가해 주세요.", color = Brand.Wrong)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TonalButton("다시 연습할게요", { next(false) }, Modifier.weight(1f))
                                    PrimaryButton("잘 말했어요", { next(true) }, Modifier.weight(1f), color = Brand.Dialogue)
                                }
                            }
                        } else {
                            val score = Speech.score(item, h)
                            val ok = score >= Speech.PASS
                            SpeakResultCard(item, h, score)
                            PinnedBottom {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TonalButton("다시 말하기", { listen() }, Modifier.weight(1f))
                                    PrimaryButton("다음", { app.recordSpeak(item.key, item.jp, h.firstOrNull().orEmpty(), (score * 100).toInt(), ok, "dialogue"); next(ok) }, Modifier.weight(1f), color = Brand.Dialogue)
                                }
                            }
                        }
                        // 내 차례: 내 대사를 먼저 들려주고, 다 들은 뒤에 마이크를 켬
                        LaunchedEffect(li, role, hearAgain) {
                            if (heard != null) return@LaunchedEffect
                            mic.stop()
                            if (app.tts.canSpeak) {
                                app.tts.speak(line.jp, voice = voiceOf(d, line.s))
                                withTimeoutOrNull(3000) { snapshotFlow { app.tts.speaking }.first { it } }
                                withTimeoutOrNull(60000) { snapshotFlow { app.tts.speaking }.first { !it } }
                            }
                            delay(300)
                            if (!noRecognizer && heard == null && !mic.listening) listen()
                        }
                        // 듣는 도중에 마이크를 직접 누르면 소리를 멈춤
                        LaunchedEffect(mic.listening) { if (mic.listening) app.tts.stop() }
                    }
                    // 새 줄이 나오거나 결과가 뜨면 늘 맨 아래(지금 줄·마이크)까지 내림
                    ScrollToEnd(Triple(li, heard != null, mic.listening))
                }
            }
            // 5. 끝
            else -> {
                LaunchedEffect(Unit) { if (!marked) { marked = true; app.markDialogueDone(d.id); dayStep?.let { app.markStep(it) } } }
                val lines = buildList {
                    if (qn > 0) add("문제 ${qn}개 중 ${right}개 맞혔어요.")
                    if (spoken > 0) add("내 대사 ${spoken}줄 중 ${passed}줄을 잘 말했어요.")
                }
                DoneView("대화 · ${d.t}", lines, onClose)
                TextButton(onClick = { step = qn + 1 }, modifier = Modifier.fillMaxWidth()) {
                    Text("대본 다시 보기 · 다른 역할로 말하기", color = Brand.Dialogue, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
