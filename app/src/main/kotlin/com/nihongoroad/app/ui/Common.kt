package com.nihongoroad.app.ui

import androidx.activity.compose.BackHandler
import com.nihongoroad.app.VoiceSpec
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Kana
import com.nihongoroad.core.Question

/**
 * 학습 화면 틀: 위에 닫기, 제목, 진행 막대, 개수. 머문 시간을 공부 시간으로 기록.
 * accent: 진행 막대 색(영역 색). count: 오른쪽에 보일 '4/10' 같은 글.
 */
@Composable
fun SessionScaffold(
    app: AppState,
    title: String,
    progress: Float?,
    onClose: () -> Unit,
    accent: Color = Brand.Navy,
    count: String? = null,
    actions: (@Composable () -> Unit)? = null,
    /** 바뀌면(다음 카드·문제) 맨 위부터 보여 줌. */
    page: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    DisposableEffect(Unit) {
        val start = System.currentTimeMillis()
        onDispose {
            app.tts.stop()
            app.addStudySeconds((System.currentTimeMillis() - start) / 1000)
        }
    }
    val p = palette()
    val bottom = remember { BottomSlot() }
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().nightBg().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 18.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "닫기", tint = p.sub) }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.ink)
            if (progress != null) {
                Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(p.track)) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(7.dp).clip(RoundedCornerShape(4.dp)).background(accent))
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (count != null) Text(count, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            actions?.invoke()
        }
        CompositionLocalProvider(LocalBottomSlot provides bottom, LocalSessionScroll provides scroll) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
        // 다음·채점 버튼은 스크롤과 상관없이 늘 화면 아래에 둠
        bottom.content?.let { pinned ->
            Column(
                Modifier.fillMaxWidth().background(p.bg).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { pinned() }
        }
    }
}

/** 학습 화면 아래에 고정할 버튼 자리. */
class BottomSlot {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalBottomSlot = staticCompositionLocalOf<BottomSlot?> { null }

/** 학습 화면의 스크롤(맨 아래로 내릴 때 씀). */
val LocalSessionScroll = staticCompositionLocalOf<androidx.compose.foundation.ScrollState?> { null }

/** key가 바뀌면 학습 화면을 맨 아래까지 부드럽게 내림(새 줄·마이크가 늘 보이게). */
@Composable
fun ScrollToEnd(key: Any?) {
    val s = LocalSessionScroll.current ?: return
    LaunchedEffect(key) {
        // 새 줄이 그려지고 높이가 늘어난 뒤에 내림(한 번 더 확인)
        kotlinx.coroutines.delay(120); s.animateScrollTo(s.maxValue)
        kotlinx.coroutines.delay(350); if (s.value < s.maxValue) s.animateScrollTo(s.maxValue)
    }
}

/**
 * 이 안의 버튼을 학습 화면 맨 아래에 고정해서 보여 줌(스크롤하지 않아도 보임).
 * 학습 화면 밖에서 쓰면 그 자리에 그대로 그림.
 */
@Composable
fun PinnedBottom(content: @Composable () -> Unit) {
    val slot = LocalBottomSlot.current
    if (slot == null) { content(); return }
    val latest = androidx.compose.runtime.rememberUpdatedState(content)
    DisposableEffect(slot) {
        val c: @Composable () -> Unit = { latest.value() }
        slot.content = c
        onDispose { if (slot.content === c) slot.content = null }
    }
}

@Composable
fun SpeakButton(app: AppState, text: String, label: String = "듣기") {
    SpeakerIcon({ app.tts.speak(text) })
}

/** 가나 읽기와 한글 발음 표기를 같이 보여 줌. */
@Composable
fun ReadingLine(kana: String, showHangul: Boolean = true) {
    val p = remember(kana) { Kana.pron(kana) }
    Text(kana, style = MaterialTheme.typography.titleMedium)
    if (showHangul) {
        Text("${p.romaji} · ${p.hangul}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    SurfaceCard(modifier, content = content)
}

/** 작은 스피커 단추: 누르면 읽어 줌. */
@Composable
fun SpeakerIcon(onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 34.dp, stop: Boolean = false) {
    Box(
        Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(Brand.Navy.copy(alpha = 0.22f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 읽는 중이면 같은 자리에 멈추기(■)
        if (stop) Box(Modifier.size(size * 0.34f).clip(RoundedCornerShape(3.dp)).background(Color(0xFFAEB6FF)))
        else androidx.compose.material3.Icon(
            androidx.compose.ui.res.painterResource(com.nihongoroad.app.R.drawable.ic_speaker), contentDescription = "듣기",
            tint = Color(0xFFAEB6FF), modifier = Modifier.size(size * 0.58f),
        )
    }
}

/** 큰 단어. onSpeak가 있으면 왼쪽에 스피커 단추. */
@Composable
fun BigText(text: String, onSpeak: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val size = when {
        text.length <= 4 -> 56
        text.length <= 10 -> 36
        else -> 24
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (onSpeak != null) {
            SpeakerIcon(onSpeak, 38.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text,
            fontSize = size.sp,
            lineHeight = (size * 1.3f).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        // 단어가 가운데에 오도록 오른쪽에도 같은 폭을 비워 둠
        if (trailing != null) { Spacer(Modifier.width(12.dp)); Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) { trailing() } }
        else if (onSpeak != null) Spacer(Modifier.width(50.dp))
    }
}

/**
 * 객관식 문제 하나. 고르면 선택지를 치우고 정답/오답과 '다음'만 보여 줌. '다음'을 누르면 onNext(맞았는지).
 * 듣기 문제는 위에 말하는 얼굴이 나오고 문장을 읽어 줌.
 */
@Composable
fun QuestionView(app: AppState, q: Question, record: Boolean = true, onNext: (Boolean) -> Unit) {
    var chosen by remember(q) { mutableStateOf<Int?>(null) }
    var why by remember(q) { mutableStateOf<com.nihongoroad.core.Why?>(null) }
    val shownAt = remember(q) { System.currentTimeMillis() }
    val audio = q.audio
    val p = palette()
    LaunchedEffect(q) { audio?.let { app.tts.speak(it) } }

    if (audio != null) SpeakerCard(app, audio, Brand.Listen, "잘 듣고 골라 보세요")
    if (q.prompt.isNotBlank()) BigText(q.prompt)
    val pic = q.pic
    if (pic != null) {
        // 그림 문제: 그림과 질문을 나란히
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WordPic(pic, 120.dp)
            Text(q.sub, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.ink, modifier = Modifier.weight(1f))
        }
    } else if (q.sub.isNotBlank()) {
        Text(
            q.sub, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p.ink,
            textAlign = if (audio != null) TextAlign.Start else TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        )
    }
    // 입력식: 읽기를 직접 씀(가나로 답할 수 있는 문제만)
    val typeAns = remember(q, app.typing) { if (app.typing && audio == null) typingAnswers(app, q.options[q.answer], q.key) else null }
    if (typeAns != null) { TypingAnswer(app, q, typeAns, record, onNext); return }
    // 답을 고른 뒤에는 선택지를 치워서 '다음' 버튼이 바로 손 닿는 곳에 오게 함
    if (chosen == null) q.options.forEachIndexed { i, opt ->
        val c = chosen
        val isRight = c != null && i == q.answer
        val isWrong = c != null && i == c && i != q.answer
        val border = when { isRight -> Brand.Right; isWrong -> Brand.Wrong; else -> MaterialTheme.colorScheme.outlineVariant }
        val bg = when { isRight -> Brand.Right.copy(alpha = 0.10f); isWrong -> Brand.Wrong.copy(alpha = 0.08f); else -> p.card }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
                .border(BorderStroke(1.5.dp, border), RoundedCornerShape(14.dp))
                .clickable(enabled = chosen == null) {
                    chosen = i
                    if (record) why = app.recordAnswer(q, i, opt, i == q.answer, System.currentTimeMillis() - shownAt)
                }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape)
                    .background(when { isRight -> Brand.Right; isWrong -> Brand.Wrong; else -> p.chip }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when { isRight -> "✓"; isWrong -> "✕"; else -> "${i + 1}" },
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isRight || isWrong) Color.White else p.sub,
                )
            }
            Text(opt, fontSize = 16.sp, fontWeight = if (isRight) FontWeight.Bold else FontWeight.Normal, color = p.ink, modifier = Modifier.weight(1f))
        }
    }
    val c = chosen
    if (c != null) {
        val ok = c == q.answer
        SurfaceCard {
            Text(
                if (ok) "✓ 정답이에요" else "✕ 아쉬워요",
                color = if (ok) Brand.Right else Brand.Wrong, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
            )
            if (!ok) SlipLines(app, why, q.options[c], q.options[q.answer])
            Text("정답: ${q.options[q.answer]}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Right)
            if (audio != null) Text(audio, fontSize = 19.sp, color = p.ink)
            // 해설에서 위 문장과 같은 줄은 빼고 보여 줌(같은 문장이 두 번 나오지 않게)
            val explain = q.explain.lines().filter { it.isNotBlank() && it.trim() != audio?.trim() && it.trim() != q.options[q.answer].trim() }
            if (explain.isNotEmpty()) Text(explain.joinToString("\n"), fontSize = 13.5.sp, color = p.sub)
        }
        PinnedBottom { PrimaryButton("다음", { onNext(ok) }, Modifier.fillMaxWidth(), color = if (ok) Brand.Right else Brand.Navy) }
    }
}

/** 입력식 문제: 로마자로 쳐도 가나로 바뀜. 틀리면 정답과 내가 쓴 답을 나란히 보여 줌. */
@Composable
private fun TypingAnswer(app: AppState, q: Question, answers: List<String>, record: Boolean, onNext: (Boolean) -> Unit) {
    var text by remember(q) { mutableStateOf("") }
    var result by remember(q) { mutableStateOf<Boolean?>(null) }
    var why by remember(q) { mutableStateOf<com.nihongoroad.core.Why?>(null) }
    val shownAt = remember(q) { System.currentTimeMillis() }
    val p = palette()
    val r = result
    if (r == null) {
        KanaField(text, { text = it }, "읽기를 쓰세요 (로마자로 쳐도 돼요)", big = true)
        PinnedBottom { PrimaryButton("확인", {
            val ok = answers.any { sameKana(text, it) }
            result = ok
            val typed = com.nihongoroad.core.Romaji.finish(text.trim())
            // 입력한 읽기는 정답 읽기들과 비교해서 소리 착각인지 찾음
            if (record) why = app.recordAnswer(q, null, typed, ok, System.currentTimeMillis() - shownAt, alts = answers)
        }, Modifier.fillMaxWidth(), enabled = text.isNotBlank()) }
    } else {
        val right = q.options[q.answer]
        SurfaceCard {
            Text(if (r) "✓ 정답이에요" else "✕ 아쉬워요", color = if (r) Brand.Right else Brand.Wrong, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            if (!r) SlipLines(app, why, com.nihongoroad.core.Romaji.finish(text), answers.first(), label = "내가 쓴 답")
            Text("정답: ${answers.first()}" + (if (answers.first() != right) "（$right）" else ""), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Right)
            val explain = q.explain.lines().filter { it.isNotBlank() }
            if (explain.isNotEmpty()) Text(explain.joinToString("\n"), fontSize = 13.5.sp, color = p.sub)
        }
        LaunchedEffect(q) { app.tts.speak(answers.first()) }
        PinnedBottom { PrimaryButton("다음", { onNext(r) }, Modifier.fillMaxWidth(), color = if (r) Brand.Right else Brand.Navy) }
    }
}

/**
 * 틀린 까닭 몇 줄: 무엇을 헷갈렸는지, 고른 답이 실제로 무슨 말인지, 최근 같은 실수가 몇 번인지.
 * 소리로 구별되는 실수면 정답과 고른 답을 차례로 들려주는 버튼.
 */
@Composable
fun SlipLines(app: AppState, why: com.nihongoroad.core.Why?, given: String, right: String, label: String = "고른 답") {
    val p = palette()
    val slip = why?.slip?.takeIf { it != com.nihongoroad.core.Slip.UNKNOWN }
    if (slip != null) Text(slip.say, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Wrong)
    Text("$label: $given" + (why?.note?.takeIf { it.isNotBlank() }?.let { "  ·  $it" } ?: ""), fontSize = 14.sp, color = p.sub)
    if (slip != null) {
        val n = remember(why) { app.slipCount(slip) }
        if (n >= 2) Text("최근 2주 동안 이런 실수가 ${n}번 있었어요.", fontSize = 12.5.sp, color = p.sub)
        val kana = { s: String -> s.isNotBlank() && s.all { com.nihongoroad.core.Kana.isKana(it) || it in "()（）" } }
        if (slip.bySound && kana(given) && kana(right)) {
            PillButton("🔊 둘 다 듣기", Brand.Listen) {
                val clean = { s: String -> com.nihongoroad.core.Kana.toHiragana(s.replace("(", "").replace(")", "")) }
                app.tts.speak(clean(right) + "。" + clean(given) + "。")
            }
        }
    }
}

/** 공부를 마친 화면이 뜨면 레벨업·배지를 확인하라고 알림(MainShell이 넣어 줌). */
/** 화면 깊은 곳(말풍선 등)에서 앱 상태가 필요할 때. */
val LocalAppState = staticCompositionLocalOf<AppState?> { null }

val LocalCheer = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun DoneView(title: String, lines: List<String>, onClose: () -> Unit) {
    val cheer = LocalCheer.current
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(500); cheer?.invoke() }
    Spacer(Modifier.height(24.dp))
    Text("おつかれさま！", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    lines.forEach { Text(it, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    Spacer(Modifier.height(12.dp))
    PrimaryButton("돌아가기", onClose, Modifier.fillMaxWidth())
}

/**
 * on이 true가 되면(또는 key가 바뀌면) 이 요소가 보이도록 스크롤을 내림.
 * 대화를 읽어 나갈 때 지금 줄을 따라가는 데 씀.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.followWhen(on: Boolean, key: Any? = null): Modifier {
    val r = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(on, key) {
        if (on) { kotlinx.coroutines.delay(80); r.bringIntoView() }
    }
    return this.bringIntoViewRequester(r)
}

/** 버튼을 눌러 새로 펼쳐진 내용이나 결과가 보이게 화면을 내림. */
@Composable
fun ShowBelow(key: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().followWhen(true, key), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** 화면 상태를 회전에도 유지하고 싶을 때 쓰는 간단한 정수 상태. */
@Composable
fun rememberIndex(key: Any?): androidx.compose.runtime.MutableIntState =
    rememberSaveable(key) { androidx.compose.runtime.mutableIntStateOf(0) }


/**
 * 곧 읽을 글을 VOICEVOX로 미리 만들어 둠(듣기 버튼을 누르면 바로 나오게).
 * 목소리가 나중에 준비되면 그때 다시 만듦.
 */
@Composable
fun Prefetch(app: AppState, key: Any?, items: () -> List<Pair<String, VoiceSpec?>>) {
    val vvState = app.voicevox.state
    androidx.compose.runtime.LaunchedEffect(key, vvState) { app.tts.prefetch(items()) }
}

/** 단어·한자·문법 하나에서 읽어 줄 글들(화면의 듣기 버튼과 같은 글). */
fun speakTextsOf(item: Any?): List<String> = when (item) {
    is com.nihongoroad.core.Vocab -> listOf(com.nihongoroad.app.wordSay(item.w, item.r), item.ex)
    is com.nihongoroad.core.Kanji -> item.w.map { com.nihongoroad.app.wordSay(it.getOrElse(0) { "" }, it.getOrElse(1) { "" }) } +
        listOf(com.nihongoroad.core.Kana.toHiragana(item.on.joinToString("、")), item.kun.joinToString("、") { it.trim('-').replace(".", "") })
    is com.nihongoroad.core.Grammar -> item.ex.map { it.jp }
    else -> emptyList()
}.filter { it.isNotBlank() }
