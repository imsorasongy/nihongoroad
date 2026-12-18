package com.nihongoroad.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.AiChat
import com.nihongoroad.core.AiConfig
import com.nihongoroad.core.AiError
import com.nihongoroad.core.AiFix
import com.nihongoroad.core.AiProvider
import com.nihongoroad.core.AiTopic
import com.nihongoroad.core.AiTurn
import com.nihongoroad.core.ChatMsg
import com.nihongoroad.core.TalkReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Rina = Brand.Dialogue

/** 화면에 보이는 말 하나. 내 말의 교정은 성리나가 대답할 때 붙음. */
private sealed interface Line {
    data class Rina(val turn: AiTurn) : Line
    /** quiet: 리나가 말로 짚어 준 약점 실수(화면에는 교정 칸을 띄우지 않음). */
    data class Me(val text: String, val fix: AiFix? = null, val good: String? = null, val quiet: Boolean = false) : Line
}

/** 성리나와 AI 대화. 주제를 고르면 시작하고, 열 번 주고받으면 끝남. */
@Composable
fun AiTalkSession(app: AppState, onClose: () -> Unit, onStart: (Session) -> Unit) {
    var topic by remember { mutableStateOf<AiTopic?>(null) }
    val review = remember(app.version, app.aiConfig.provider) { app.talkReview() }
    var picked by remember { mutableStateOf<TalkReview?>(null) }
    val t = topic
    if (t == null) {
        SessionScaffold(app, "성리나와 대화", null, onClose, accent = Rina) {
            AiTopicPicker(app, review, { picked = review; topic = AiChat.reviewTopic }) { picked = null; topic = it }
        }
    } else {
        AiChatView(app, t, picked, onClose, onStart)
    }
}

@Composable
private fun AiTopicPicker(app: AppState, review: TalkReview?, onReview: () -> Unit, onPick: (AiTopic) -> Unit) {
    val pal = palette()
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TalkingFace(app.tts, Rina, size = 72.dp)
            Column(Modifier.weight(1f)) {
                Text("리나랑 일본어로 이야기해요", fontWeight = FontWeight.Bold, color = pal.ink, fontSize = 16.sp)
                Text(
                    "${app.settings.level.label} 수준으로 말해요. 내가 한 말에서 틀린 곳은 바로 고쳐 줘요. 열 번 주고받으면 끝나요.",
                    fontSize = 13.sp, color = pal.sub, lineHeight = 18.sp,
                )
            }
        }
    }
    if (!app.aiConfig.ready) {
        Text("먼저 AI를 연결해 주세요", fontWeight = FontWeight.Bold, color = pal.ink, modifier = Modifier.padding(start = 4.dp))
        AiSettingsCard(app)
        return
    }
    OutlinedTextField(
        app.myName, { app.updateMyName(it) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("리나가 부를 내 이름") }, placeholder = { Text("예: 민수 (비우면 리나가 물어봐요)") },
    )
    Text("이야기 고르기", fontWeight = FontWeight.Bold, color = pal.ink, modifier = Modifier.padding(start = 4.dp))
    // 맨 앞 칸: 오늘(또는 지난번) 배운 걸로. 다른 주제와 같은 크기
    val reviewTile: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(pal.card)
                .then(if (review != null) Modifier.border(1.5.dp, Rina, RoundedCornerShape(16.dp)) else Modifier)
                .clickable(enabled = review != null, onClick = onReview)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(if (review?.today == false) "지난번 배운 것" else "오늘 배운 것", fontWeight = FontWeight.SemiBold,
                color = if (review != null) pal.ink else pal.sub, fontSize = 15.sp)
            Text(review?.let { "${it.day}일째 · ${it.title}" } ?: "문법·단어를 마치면 열려요", color = pal.sub, fontSize = 12.sp,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
    val tiles: List<AiTopic?> = listOf(null) + AiChat.topics
    tiles.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { tp ->
                if (tp == null) reviewTile() else Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(pal.card).clickable { onPick(tp) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(tp.ko, fontWeight = FontWeight.SemiBold, color = pal.ink, fontSize = 15.sp)
                    Text(tp.ja, color = pal.sub, fontSize = 12.sp)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Text(
        "연결: ${app.aiConfig.provider.label} · ${app.aiConfig.model}  (설정 탭에서 바꿀 수 있어요)",
        fontSize = 12.sp, color = pal.sub, modifier = Modifier.padding(start = 4.dp),
    )
}

/** 써 볼 표현들. 쓴 것은 ✓. onTap이 있으면 눌러서 듣고 뜻을 봄. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TargetChips(review: TalkReview, used: Set<Int>, dark: Boolean = false, onTap: ((Int) -> Unit)?) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        review.targets.forEachIndexed { i, t ->
            val on = i in used
            Text(
                // 앞 글자 자리를 늘 남겨 둠(✓가 붙을 때 줄이 바뀌며 리나 화면이 움직이지 않게)
                (if (on) "✓ " else "· ") + t.label, fontSize = 12.5.sp, maxLines = 1,
                color = if (on) Color.White else Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(9.dp))
                    .background(if (on) Brand.Right.copy(alpha = 0.85f) else if (dark) Color(0xFF161A38) else Color.White.copy(alpha = 0.12f))
                    .then(if (onTap != null) Modifier.clickable { onTap(i) } else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AiChatView(app: AppState, topic: AiTopic, review: TalkReview?, onClose: () -> Unit, onStart: (Session) -> Unit) {
    val scope = rememberCoroutineScope()
    val cfg = remember { app.aiConfig }
    val phone = cfg.provider == AiProvider.PHONE
    // 이번 통화에서 다룰 약점(폰 AI는 작은 모델이라 빼고)
    val weak = remember { if (phone) emptyList() else app.talkWeaks() }
    val system = remember {
        if (phone) AiChat.phoneSystemPrompt(app.settings.level, topic, learnerName = app.myName, review = review)
        else AiChat.systemPrompt(app.settings.level, topic, learnerName = app.myName, review = review, weak = weak)
    }
    // 약점별: 맞게 쓴 횟수, 짚어 준 횟수, 복습에 올렸는지
    val weakOk = remember { mutableStateMapOf<Int, Int>() }
    val weakCoached = remember { mutableStateMapOf<Int, Int>() }
    val credited = remember { HashSet<Int>() }
    var coachNoVoice by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf(ChatMsg(true, AiChat.START)) }
    val lines = remember { mutableStateListOf<Line>() }
    // 자막을 끈 채로 지금 말을 엿본 단계(1 일본어, 2 한국어까지). 말이 바뀌면 다시 0
    var peek by remember { mutableIntStateOf(0) }
    var peeks by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    // 복습 통화: 내가 쓴 표현 번호(0부터)
    var used by remember { mutableStateOf(emptySet<Int>()) }
    var showTargets by remember { mutableStateOf(false) }
    val rinaTurns = lines.count { it is Line.Rina }

    fun speak(text: String, slow: Boolean = false) {
        val r = app.tts.rate
        if (app.rinaVoicevox && app.voicevox.state == com.nihongoroad.app.Voicevox.State.READY) {
            // 첫 문장을 따로 먼저 만들어 바로 말하기 시작(나머지는 말하는 동안 만듦)
            app.voicevox.speak(text, if (slow) r * 0.7f else r, quick = true)
            return
        }
        if (slow) app.tts.rate = r * 0.7f
        app.tts.speak(text)
        app.tts.rate = r
    }

    /** 약점을 짚어 줄 말이 있으면 한국어로 먼저 말하고, 다 말한 뒤 일본어 대사. */
    fun speakTurn(coach: String, ja: String) {
        if (coach.isBlank()) { speak(ja); return }
        scope.launch {
            app.tts.stop()
            if (app.tts.speakKo(coach)) {
                var waited = 0
                while (!app.tts.speaking && waited < 1500) { delay(50); waited += 50 }
                while (app.tts.speaking) delay(120)
                delay(250)
            } else {
                // 폰에 한국어 목소리가 없으면 글로라도 보여 줌
                coachNoVoice = coach
            }
            speak(ja)
        }
    }

    fun request() {
        loading = true
        error = null
        scope.launch {
            try {
                val h = history.toList()
                com.nihongoroad.app.Lat.mark("AI에 보냄")
                // 일본어 대사가 다 오면 나머지(읽는 법·뜻·힌트)를 기다리지 않고 바로 말함
                var early: String? = null
                val raw = if (phone) com.nihongoroad.app.PhoneAi.send(system, h) else withContext(Dispatchers.IO) {
                    AiChat.send(cfg, system, h) { partial ->
                        if (early == null) {
                            if (com.nihongoroad.app.Lat.first) com.nihongoroad.app.Lat.mark("AI 첫 글자")
                            AiChat.earlyJa(partial)?.let { ja ->
                                early = ja
                                com.nihongoroad.app.Lat.mark("일본어 대사 도착")
                                // 짚어 줄 말("coach")은 "ja"보다 앞에 오므로 이때 이미 와 있음
                                val coach = AiChat.earlyField(partial, "coach").orEmpty()
                                scope.launch { speakTurn(coach, ja) }
                            }
                        }
                    }
                }
                com.nihongoroad.app.Lat.mark("AI 대답 다 받음")
                val turn = if (phone) AiChat.parsePhone(raw) else AiChat.parseTurn(raw)
                history += ChatMsg(false, raw)
                val last = lines.lastOrNull()
                coachNoVoice = ""
                val said = (last as? Line.Me)?.let { turn.heard.ifBlank { it.text } }.orEmpty()
                val weakFix = turn.fix?.weak?.takeIf { it in 1..weak.size && turn.coach.isNotBlank() }
                if (last is Line.Me) lines[lines.lastIndex] = last.copy(text = said, fix = turn.fix, good = turn.good, quiet = weakFix != null)
                turn.fix?.let { f -> if (last is Line.Me) app.recordTalkFix(f, said) }
                weakFix?.let { weakCoached[it - 1] = (weakCoached[it - 1] ?: 0) + 1 }
                if (last is Line.Me) turn.weakOk.map { it - 1 }.filter { it in weak.indices }.distinct().forEach { i ->
                    weakOk[i] = (weakOk[i] ?: 0) + 1
                    // 복습 '알맞음'은 한 통화에 한 번만
                    if (credited.add(i)) app.creditTalkWeak(weak[i], said)
                }
                if (review != null && last is Line.Me) {
                    // 단어는 글자로도 확인하고, 문법은 AI가 알려 준 것을 믿음(폰 AI는 알려 주지 않아서 글자로 확인)
                    used = used + turn.used.map { it - 1 }.filter { it in review.targets.indices } +
                        review.usedIn(turn.heard.ifBlank { last.text }, grammar = phone)
                }
                if (turn.kana.isNotBlank()) app.tts.readings[turn.ja.trim()] = turn.kana
                lines += Line.Rina(turn)
                peek = 0
                if (early == null || early != turn.ja.trim()) speakTurn(if (early == null) turn.coach else "", turn.ja)
                // AI가 일찍 끝내자고 해도 정한 횟수까지는 계속함
                if (lines.count { it is Line.Rina } >= AiChat.TURNS) finished = true
            } catch (e: AiError) {
                error = e.message
            } catch (e: Exception) {
                error = "대답을 받지 못했어요. 다시 보내 보세요."
            } finally {
                loading = false
            }
        }
    }

    /** 내 말 보내기. 음성이면 인식 후보를 모두 보내서 AI가 대화에 맞는 것을 고르게 함. */
    fun send(text: String, candidates: List<String> = emptyList()) {
        val s = text.trim()
        if (s.isEmpty() || loading || finished) return
        com.nihongoroad.app.Lat.startIfStale("글로 보냄")
        app.tts.stop()
        history += ChatMsg(true, AiChat.userMessage(listOf(s) + candidates))
        lines += Line.Me(s)
        app.log(AppState.LOG_AI)
        draft = ""
        request()
    }

    LaunchedEffect(Unit) { request() }
    val mic = rememberMic("리나에게 일본어로 대답해 보세요", continuous = true) { results -> results.firstOrNull()?.let { send(it, results) } }

    // 대화가 끝나면 정리 화면(마지막 말은 끝까지 들려줌)
    var showSummary by remember { mutableStateOf(false) }
    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        mic.stop()
        delay(400)
        while (app.tts.speaking) delay(200)
        delay(600)
        showSummary = true
    }
    if (showSummary) {
        SessionScaffold(app, "성리나와 대화", null, onClose, accent = Rina) {
            WeakTalkCard(app, weak, weakOk, weakCoached, lines, onStart)
            if (review != null) SurfaceCard {
                Text("배운 표현 ${used.size} / ${review.targets.size}개를 써 봤어요", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = palette().ink)
                TargetChips(review, used, dark = true) { app.tts.speak(review.targets[it].say) }
            }
            AiSummary(app, lines, peeks, onStart)
            PinnedBottom { PrimaryButton("다 했어요", onClose, Modifier.fillMaxWidth(), color = Rina) }
        }
        return
    }

    BackHandler(onBack = onClose)
    DisposableEffect(Unit) {
        val start = System.currentTimeMillis()
        onDispose {
            app.tts.stop()
            app.addStudySeconds((System.currentTimeMillis() - start) / 1000)
        }
    }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); seconds++ } }

    val pal = palette()
    val v = rememberMouth(app.tts)
    val lastRina = lines.lastOrNull { it is Line.Rina } as Line.Rina?
    val lastMe = lines.lastOrNull { it is Line.Me } as Line.Me?
    val subtitle = app.aiSubtitle
    Column(Modifier.fillMaxSize().nightBg().statusBarsPadding().navigationBarsPadding()) {
        // 위: 닫기, 이름과 통화 시간, 자막 버튼
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "끊기", tint = Color.White.copy(alpha = 0.8f)) }
            Column(Modifier.weight(1f)) {
                Text("성리나", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "%s · %02d:%02d · %d/%d".format(topic.ko, seconds / 60, seconds % 60, rinaTurns.coerceAtMost(AiChat.TURNS), AiChat.TURNS),
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
            // 복습 통화: 써 볼 표현은 작은 버튼으로. 누르면 리나 화면 위에 목록
            if (review != null) {
                Text(
                    "표현 ${used.size}/${review.targets.size}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 6.dp).clip(CircleShape)
                        .background(if (showTargets) Rina.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.1f))
                        .clickable { showTargets = !showTargets }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Text(
                "자막 " + listOf("끔", "일본어", "일+한")[subtitle], color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (subtitle > 0) 0.22f else 0.1f))
                    .clickable { app.updateAiSubtitle((subtitle + 1) % 3) }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        // 가운데: 성리나 화면. 아래에 지금 하는 말만 자막으로
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFFF4EFE8))) {
            SeongPortrait(v, Modifier.fillMaxSize(), upperBody = true, dusk = true)
            if (review != null && showTargets) Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE61B2044)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("이번 통화에서 써 볼 표현", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                    Text("닫기", color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp,
                        modifier = Modifier.clickable { showTargets = false }.padding(6.dp))
                }
                review.targets.forEachIndexed { i, t ->
                    val on = i in used
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { if (!mic.listening) speak(t.say) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (on) "✓" else "·", color = if (on) Brand.Right else Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(18.dp))
                        Text(t.label + (t.vocab?.let { "（${it.r}）" } ?: ""), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("  " + t.ko, color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (app.tts.speaking) {
                Text(
                    "● 말하는 중", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp).clip(CircleShape).background(Rina.copy(alpha = 0.85f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 내가 방금 한 말과 교정
                val me = if (mic.listening && mic.partial.isNotBlank()) Line.Me(mic.partial) else lastMe
                if (me != null) {
                    MyCaption(me, pending = loading || mic.listening)
                }
                when {
                    error != null -> Caption {
                        Text(error!!, color = Color(0xFFFFB4A8), fontSize = 14.sp, textAlign = TextAlign.Center)
                        Text("↻ 다시 보내기", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { request() }.padding(4.dp))
                    }
                    loading -> Caption { Text(if (lastRina == null) "연결하는 중…" else "리나가 생각하는 중…", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp) }
                    lastRina != null -> {
                        val shown = maxOf(subtitle, peek)
                        Caption(Modifier.clickable { if (shown < 2) { peek = shown + 1; if (subtitle == 0 && peek == 1) peeks++ } }) {
                            if (coachNoVoice.isNotBlank()) Text(coachNoVoice, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                            if (shown == 0) {
                                Text("♪ 잘 들어 보세요 · 누르면 자막", color = Color.White.copy(alpha = 0.75f), fontSize = 13.5.sp)
                            } else {
                                // 한국어로 짚어 준 말: 일+한 자막일 때만(말로 들려주는 게 먼저)
                                if (shown >= 2 && lastRina.turn.coach.isNotBlank() && coachNoVoice.isBlank()) {
                                    Text(lastRina.turn.coach, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, textAlign = TextAlign.Center)
                                }
                                Text(lastRina.turn.ja, color = Color.White, fontSize = 18.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
                                if (shown >= 2 && lastRina.turn.ko.isNotBlank()) {
                                    Text(lastRina.turn.ko, color = Color.White.copy(alpha = 0.75f), fontSize = 13.5.sp, textAlign = TextAlign.Center)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Text("↻ 다시", color = CallAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { speak(lastRina.turn.ja) })
                                Text("🐢 천천히", color = CallAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { speak(lastRina.turn.ja, slow = true) })
                            }
                        }
                    }
                }
            }
        }
        // 아래: 힌트, 마이크, 글로 쓰기, 끊기
        Column(
            Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val hints = lastRina?.turn?.hints.orEmpty()
            // 힌트가 없을 때도 자리를 남겨 둠(아래 칸 높이가 바뀌면 위 리나 화면이 커졌다 작아지며 리나가 움직임)
            Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) { if (hints.isNotEmpty() && !loading && !finished) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("힌트", fontSize = 12.sp, color = pal.sub)
                    hints.take(2).forEach { h ->
                        Text(
                            h, fontSize = 12.5.sp, color = pal.ink, maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(12.dp)).background(pal.card)
                                .border(1.dp, pal.track, RoundedCornerShape(12.dp)).clickable { speak(h) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            } }
            Box(Modifier.fillMaxWidth().heightIn(min = 112.dp), contentAlignment = Alignment.Center) {
            if (typing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("日本語で書いてみて") }, singleLine = true)
                    PillButton("보내기", Rina) { send(draft) }
                }
            } else if (!finished) {
                Box(Modifier.alpha(if (loading) 0.4f else 1f)) { MicButton(mic, Rina, size = 62.dp, idleLabel = if (loading) "리나가 대답하는 중" else "눌러서 대답하기", showHeard = false, lantern = true) }
            }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (typing) "🎤 말로 하기" else "⌨ 글로 쓰기", color = pal.sub, fontSize = 13.sp,
                    modifier = Modifier.clickable { mic.stop(); typing = !typing }.padding(6.dp),
                )
                Text(
                    "통화 끝내기", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(Brand.Wrong).clickable { mic.stop(); app.tts.stop(); finished = true }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

private val CallAccent = Brand.Lantern

/** 영상 위에 얹는 반투명 자막 칸. */
@Composable
private fun Caption(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xB8161A38))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
        content = content,
    )
}

/** 내가 한 말(오른쪽 위 작은 칸)과 교정. */
@Composable
private fun MyCaption(me: Line.Me, pending: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "나  ${me.text}", color = Color.White, fontSize = 14.sp,
            modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(12.dp)).background(Brand.Navy.copy(alpha = if (pending) 0.6f else 0.85f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        me.fix?.takeIf { !me.quiet }?.let { FixCard(it, Modifier.widthIn(max = 300.dp).background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(10.dp))) }
        me.good?.let { g ->
            Text(
                "✓ $g", color = Color.White, fontSize = 12.5.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Brand.Right.copy(alpha = 0.9f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

private val FixColor = Color(0xFFB45309)

@Composable
private fun FixCard(f: AiFix, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(FixColor.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // 발음이 다르게 알아들린 것은 실수가 아니라 소리 문제로
        Text(if (f.sound) "🔈 이렇게 들렸어요" else "✎ 고쳐 볼까요", color = FixColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("${f.wrong} → ${f.right}", color = FixColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (f.why.isNotBlank()) Text(f.why, color = FixColor, fontSize = 12.5.sp)
    }
}

private fun times(n: Int) = when (n) { 1 -> "한"; 2 -> "두"; 3 -> "세"; 4 -> "네"; else -> "$n" } + " 번"

/** 받침이 있으면 a, 없으면 b(한글로 끝나지 않으면 b). */
private fun josa(word: String, a: String, b: String): String {
    val c = word.lastOrNull { !it.isWhitespace() } ?: return b
    val code = c.code - 0xAC00
    return if (code in 0 until 11172 && code % 28 != 0) a else b
}

/**
 * 통화 끝 약점 정리: 맞게 쓴 약점(복습 '알맞음'), 또 틀린 약점과 반복되는 실수(약점 연습으로).
 * 다룬 약점도 실수도 없으면 아무것도 안 보임.
 */
@Composable
private fun WeakTalkCard(
    app: AppState, weak: List<com.nihongoroad.core.TalkWeak>, ok: Map<Int, Int>, coached: Map<Int, Int>,
    lines: List<Line>, onStart: (Session) -> Unit,
) {
    val pal = palette()
    val spots = remember { app.weakSpots().map { it.slip }.toSet() }
    val fixes = lines.filterIsInstance<Line.Me>().mapNotNull { it.fix }.filter { !it.sound }
    data class WRow(val good: Boolean, val title: String, val detail: String, val practice: com.nihongoroad.core.Slip?)
    val rows = remember(lines.size) {
        val out = ArrayList<WRow>()
        weak.forEachIndexed { i, w ->
            val n = ok[i] ?: 0
            val c = coached[i] ?: 0
            val wrong = fixes.lastOrNull { it.weak == i + 1 }
            when {
                n > 0 -> out += WRow(true, "${w.label}, ${times(n)} 맞게 썼어요",
                    (if (c > 0) "짚어 준 뒤 고쳐 말했어요 · " else "") + "복습에 '알맞음'으로 넣었어요", null)
                c > 0 -> out += WRow(false, "${w.label}, 이번에도 헷갈렸어요", wrong?.let { "${it.wrong} → ${it.right}" }.orEmpty(),
                    w.slip.takeIf { it in spots })
            }
        }
        // 약점 말고도 같은 까닭으로 또 틀린 것
        fixes.filter { it.weak == 0 && it.slip != com.nihongoroad.core.Slip.UNKNOWN }.groupBy { it.slip }.forEach { (slip, fs) ->
            if (out.any { it.practice == slip }) return@forEach
            val again = slip in spots
            out += WRow(false, "${slip.label}${josa(slip.label, "이", "가")} ${if (again) "또 " else ""}나왔어요",
                fs.last().let { "${it.wrong} → ${it.right}" }, slip.takeIf { again })
        }
        out
    }
    if (rows.isEmpty()) return
    SurfaceCard {
        Text("약점, 이번 통화에서는", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = pal.ink)
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (r.good) "✓" else "!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.size(24.dp).clip(CircleShape).background(if (r.good) Brand.Right else Brand.Sakura).padding(top = 2.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(r.title, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = pal.ink)
                    if (r.detail.isNotBlank()) Text(r.detail, fontSize = 12.5.sp, color = pal.sub)
                    r.practice?.let { s -> PillButton("${s.label} 연습하기 ›", Brand.Sakura) { onStart(Session.PracticeS(s.name)) } }
                }
            }
        }
    }
}

/** 대화가 끝나면: 고친 것, 새 단어, 대본 전체. */
@Composable
private fun AiSummary(app: AppState, lines: List<Line>, peeks: Int, onStart: (Session) -> Unit) {
    val pal = palette()
    val mine = lines.filterIsInstance<Line.Me>()
    // 발음이 다르게 들린 것은 고칠 곳으로 세지 않음
    val fixes = mine.mapNotNull { it.fix }.filter { !it.sound }
    val heard = mine.mapNotNull { it.fix }.filter { it.sound }
    val words = lines.filterIsInstance<Line.Rina>().flatMap { it.turn.words }.distinctBy { it.w }
    SurfaceCard {
        Text("대화 끝!", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = pal.ink)
        Text(
            "${mine.size}번 말했고, 그중 ${mine.size - fixes.size}번은 고칠 곳이 없었어요." +
                if (peeks > 0) " 자막은 ${peeks}번 열어 봤어요." else "",
            fontSize = 14.sp, color = pal.sub,
        )
    }
    if (fixes.isNotEmpty()) SurfaceCard {
        Text("고친 표현", fontWeight = FontWeight.Bold, color = pal.ink)
        fixes.forEach { FixCard(it, Modifier.fillMaxWidth()) }
    }
    if (heard.isNotEmpty()) SurfaceCard {
        Text("잘 안 들린 말", fontWeight = FontWeight.Bold, color = pal.ink)
        Text("말을 틀린 게 아니라 발음이 다르게 알아들린 거예요.", fontSize = 12.5.sp, color = pal.sub)
        heard.forEach { FixCard(it, Modifier.fillMaxWidth()) }
    }
    if (words.isNotEmpty()) {
        val content = app.content
        // 앱 단어장에 있는데 아직 안 배운 것은 바로 카드로 공부할 수 있게 함
        val learnable = remember(words) {
            content?.allVocab.orEmpty().filter { v -> words.any { it.w == v.w } && app.card(v.id) == null }.distinctBy { it.w }
        }
        SurfaceCard {
            Text("리나가 쓴 단어", fontWeight = FontWeight.Bold, color = pal.ink)
            words.forEach { w -> Text("${w.w}  ${w.r}  ·  ${w.ko}", fontSize = 14.sp, color = pal.ink) }
            if (learnable.isNotEmpty()) {
                TonalButton("이 중 ${learnable.size}개를 단어 카드로 공부하기", { onStart(Session.Cards("대화 속 단어", learnable.map { it.id })) }, Modifier.fillMaxWidth(), color = Rina)
            }
        }
    }
    SurfaceCard {
        Text("대본 전체", fontWeight = FontWeight.Bold, color = pal.ink)
        lines.forEach { l ->
            when (l) {
                is Line.Rina -> {
                    Text("리나  ${l.turn.ja}", fontSize = 14.sp, color = pal.ink)
                    if (l.turn.ko.isNotBlank()) Text(l.turn.ko, fontSize = 12.5.sp, color = pal.sub, modifier = Modifier.padding(start = 34.dp))
                }
                is Line.Me -> Text("나  ${l.text}", fontSize = 14.sp, color = Brand.Navy)
            }
        }
    }
}

/** AI 연결 설정(설정 탭과 대화 시작 화면에서 같이 씀). */
@Composable
fun AiSettingsCard(app: AppState) {
    val pal = palette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf(app.aiConfig.provider) }
    var key by remember(provider) { mutableStateOf(app.aiFor(provider).key) }
    var model by remember(provider) { mutableStateOf(app.aiFor(provider).model) }
    var base by remember(provider) { mutableStateOf(app.aiFor(provider).base) }
    var showKey by remember { mutableStateOf(false) }
    var models by remember(provider) { mutableStateOf<List<String>>(emptyList()) }
    var status by remember(provider) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableIntStateOf(0) }

    fun save() = app.updateAi(AiConfig(provider, key, model, base))
    fun open(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
    }

    SurfaceCard {
        Text("AI 대화 연결", fontWeight = FontWeight.Bold, color = pal.ink)
        SegmentRow(AiProvider.entries.map { it.label }, provider.ordinal, { i ->
            provider = AiProvider.entries[i]
            app.updateAi(app.aiFor(provider))
        })
        val help = when (provider) {
            AiProvider.PHONE -> "폰 안의 Gemini Nano. 키·인터넷 필요 없음(최신 폰만, 시험 중)"
            AiProvider.GEMINI -> "무료 키, 하루 횟수 제한 있음"
            AiProvider.CLAUDE -> "유료 키(대화 한 번 1원 안팎)"
            AiProvider.CUSTOM -> "OpenAI 형식 주소(예: OpenRouter)"
        }
        Text(help, fontSize = 12.5.sp, color = pal.sub, lineHeight = 17.sp)
        if (provider == AiProvider.PHONE) {
            PhoneAiPanel()
            return@SurfaceCard
        }
        when (provider) {
            AiProvider.PHONE -> {}
            AiProvider.GEMINI -> PillButton("키 만들러 가기 (aistudio.google.com)", Rina) { open("https://aistudio.google.com/apikey") }
            AiProvider.CLAUDE -> PillButton("키 만들러 가기 (console.anthropic.com)", Rina) { open("https://console.anthropic.com/settings/keys") }
            AiProvider.CUSTOM -> {
                OutlinedTextField(base, { base = it; save() }, Modifier.fillMaxWidth(), label = { Text("주소") }, singleLine = true)
            }
        }
        OutlinedTextField(
            key, { key = it; save() }, Modifier.fillMaxWidth(), label = { Text("API 키") }, singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { Text(if (showKey) "숨기기" else "보기", fontSize = 12.sp, color = pal.sub, modifier = Modifier.clickable { showKey = !showKey }.padding(8.dp)) },
        )
        OutlinedTextField(model, { model = it; save() }, Modifier.fillMaxWidth(), label = { Text("모델") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(if (busy == 1) "불러오는 중…" else "모델 목록 불러오기", Rina) {
                if (busy != 0) return@PillButton
                busy = 1; status = null
                scope.launch {
                    try {
                        models = withContext(Dispatchers.IO) { AiChat.listModels(AiConfig(provider, key, model, base)) }
                        if (models.isEmpty()) status = false to "쓸 수 있는 모델이 없어요."
                    } catch (e: AiError) { status = false to (e.message ?: "") } finally { busy = 0 }
                }
            }
            PillButton(if (busy == 2) "확인 중…" else "연결 시험", Rina) {
                if (busy != 0) return@PillButton
                busy = 2; status = null
                scope.launch {
                    try {
                        val r = withContext(Dispatchers.IO) {
                            AiChat.send(AiConfig(provider, key, model, base), "Reply with one short Japanese greeting only.", listOf(ChatMsg(true, "こんにちは")))
                        }
                        status = true to "연결됐어요: ${r.trim().take(40)}"
                    } catch (e: AiError) { status = false to (e.message ?: "") } finally { busy = 0 }
                }
            }
        }
        status?.let { (ok, msg) -> Text(msg, color = if (ok) Brand.Right else Brand.Wrong, fontSize = 13.sp) }
        if (models.isNotEmpty()) {
            Text("눌러서 고르기", fontSize = 12.sp, color = pal.sub)
            models.take(30).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { m ->
                        Text(
                            m, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center,
                            color = if (m == model) Color.White else pal.ink,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (m == model) Rina else pal.chip).clickable { model = m; save() }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text("키는 이 폰에만 저장되고 백업되지 않아요. 대화 내용은 고른 AI 회사로 보내져요.", fontSize = 12.sp, color = pal.sub)
    }
}

/** 폰 AI: 이 폰에서 되는지, 모델 받기, 시험해 보기. */
@Composable
private fun PhoneAiPanel() {
    val pal = palette()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(com.nihongoroad.app.PhoneAi.State.CHECKING) }
    var name by remember { mutableStateOf("") }
    var got by remember { mutableStateOf(0L) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        state = com.nihongoroad.app.PhoneAi.state()
        if (state == com.nihongoroad.app.PhoneAi.State.READY) name = com.nihongoroad.app.PhoneAi.modelName()
    }
    fun download() {
        state = com.nihongoroad.app.PhoneAi.State.DOWNLOADING
        scope.launch {
            try {
                com.nihongoroad.app.PhoneAi.download().collect { s ->
                    when (s) {
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadProgress -> got = s.totalBytesDownloaded
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadFailed -> msg = false to "받지 못했어요: ${s.e.message ?: ""}"
                        else -> {}
                    }
                }
            } catch (e: Throwable) {
                msg = false to "받지 못했어요: ${e.message ?: ""}"
            }
            state = com.nihongoroad.app.PhoneAi.state()
            if (state == com.nihongoroad.app.PhoneAi.State.READY) name = com.nihongoroad.app.PhoneAi.modelName()
        }
    }
    when (state) {
        com.nihongoroad.app.PhoneAi.State.CHECKING -> Text("이 폰에서 되는지 확인하는 중…", fontSize = 13.sp, color = pal.ink)
        com.nihongoroad.app.PhoneAi.State.UNAVAILABLE -> {
            val ctx = LocalContext.current
            val core = remember { com.nihongoroad.app.PhoneAi.aicoreVersion(ctx) }
            Text("지금은 폰 AI를 쓸 수 없어요.", fontSize = 13.sp, color = Brand.Wrong)
            Text(
                if (core == null) "구글 AICore 앱이 없어요. 폰 AI는 이 앱이 관리해요. Play 스토어에서 'AICore'를 설치하거나 업데이트해 주세요."
                else "AICore 앱은 있어요(버전 $core). 막 설치·업데이트했다면 AI 설정을 받는 데 시간이 걸릴 수 있어요. 와이파이에 연결하고 충전기를 꽂은 채 잠시 뒤 다시 확인해 주세요.",
                fontSize = 12.5.sp, color = pal.ink, lineHeight = 17.sp,
            )
            Text("폰: ${android.os.Build.MODEL} · 안드로이드 ${android.os.Build.VERSION.RELEASE} · ${com.nihongoroad.app.PhoneAi.lastCheck}", fontSize = 11.5.sp, color = pal.sub)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("AICore 업데이트", Rina) {
                    val uri = Uri.parse("market://details?id=${com.nihongoroad.app.PhoneAi.AICORE}")
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (_: ActivityNotFoundException) {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${com.nihongoroad.app.PhoneAi.AICORE}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                PillButton("다시 확인", Rina) {
                    state = com.nihongoroad.app.PhoneAi.State.CHECKING
                    scope.launch {
                        state = com.nihongoroad.app.PhoneAi.state()
                        if (state == com.nihongoroad.app.PhoneAi.State.READY) name = com.nihongoroad.app.PhoneAi.modelName()
                    }
                }
            }
        }
        com.nihongoroad.app.PhoneAi.State.DOWNLOADABLE -> {
            Text("이 폰에서 쓸 수 있어요. 처음 한 번 구글 AI 모델을 받아야 해요(앱 크기는 늘지 않아요).", fontSize = 13.sp, color = pal.ink)
            PillButton("폰 AI 받기", Rina) { download() }
        }
        com.nihongoroad.app.PhoneAi.State.DOWNLOADING -> Text(
            if (got > 0) "받는 중… ${got / 1_000_000}MB" else "받는 중… (와이파이에서 몇 분 걸릴 수 있어요)", fontSize = 13.sp, color = pal.ink,
        )
        com.nihongoroad.app.PhoneAi.State.READY -> {
            Text("✓ 이 폰에서 바로 쓸 수 있어요" + if (name.isNotBlank()) " ($name)" else "", fontSize = 13.sp, color = Brand.Right)
            PillButton(if (busy) "리나가 생각하는 중…" else "시험해 보기", Rina) {
                if (busy) return@PillButton
                busy = true; msg = null
                scope.launch {
                    try {
                        val t0 = System.currentTimeMillis()
                        val sys = AiChat.phoneSystemPrompt(com.nihongoroad.core.Level.N4, AiChat.topics[1])
                        val r = AiChat.parsePhone(com.nihongoroad.app.PhoneAi.send(sys, listOf(ChatMsg(true, AiChat.START))))
                        val sec = (System.currentTimeMillis() - t0) / 100 / 10f
                        msg = true to "${r.ja}\n${r.ko}\n(${sec}초 걸림)"
                    } catch (e: Throwable) {
                        msg = false to (e.message ?: "대답을 받지 못했어요.")
                    } finally { busy = false }
                }
            }
        }
    }
    msg?.let { (ok, m) -> Text(m, color = if (ok) pal.ink else Brand.Wrong, fontSize = 13.sp) }
}

/** 앱의 모든 일본어 소리를 VOICEVOX로 폰 안에서 만들어 읽음. 리나와 학습은 九州そら, 대화 인물은 다른 목소리. */
@Composable
fun RinaVoiceCard(app: AppState) {
    val pal = palette()
    val vv = app.voicevox
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("VOICEVOX 목소리", fontWeight = FontWeight.Bold, color = pal.ink, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = app.rinaVoicevox, onCheckedChange = { app.updateRinaVoicevox(it) })
        }
        if (app.rinaVoicevox) {
            when (vv.state) {
                com.nihongoroad.app.Voicevox.State.NONE ->
                    PillButton("목소리 받기 (약 200MB)", Rina) { vv.prepare() }
                com.nihongoroad.app.Voicevox.State.DOWNLOADING -> {
                    Text("목소리 받는 중… ${(vv.progress * 100).toInt()}%", fontSize = 13.sp, color = pal.ink)
                    androidx.compose.material3.LinearProgressIndicator(progress = { vv.progress }, modifier = Modifier.fillMaxWidth(), color = Rina)
                }
                com.nihongoroad.app.Voicevox.State.LOADING -> Text("목소리를 불러오는 중…", fontSize = 13.sp, color = pal.ink)
                com.nihongoroad.app.Voicevox.State.READY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillButton("▶ 리나", Rina) { vv.speak("こんにちは、リナです。今日もいっしょに日本語を話しましょう！", app.tts.rate) }
                        PillButton("▶ 대화", Brand.Dialogue) {
                            vv.speakLines(listOf(
                                "すみません、駅はどこですか。" to com.nihongoroad.app.VoiceSpec(male = true),
                                "まっすぐ行って、二つ目の角を右です。" to com.nihongoroad.app.VoiceSpec(male = false),
                            ), 0, app.tts.rate, lines = false)
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = { vv.delete(); app.updateRinaVoicevox(false) }) { Text("받은 목소리 지우기", color = pal.sub) }
                }
                com.nihongoroad.app.Voicevox.State.FAILED -> {
                    Text("이 폰에서 목소리를 만들지 못했어요: ${vv.error.orEmpty()}", fontSize = 13.sp, color = Brand.Wrong)
                    PillButton("다시 시도", Rina) { vv.prepare() }
                }
            }
        }
    }
}
