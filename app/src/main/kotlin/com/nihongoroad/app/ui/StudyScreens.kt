package com.nihongoroad.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Card
import com.nihongoroad.core.Grade
import com.nihongoroad.core.ItemKind
import com.nihongoroad.core.Keys
import com.nihongoroad.core.QType
import com.nihongoroad.core.Question
import com.nihongoroad.core.QuestionFactory
import com.nihongoroad.core.Sessions
import com.nihongoroad.core.SpeakItem
import com.nihongoroad.core.Speech
import com.nihongoroad.core.Srs
import kotlin.random.Random

/** 홈에서 여는 학습 화면 종류. */
sealed interface Session {
    /** step: 하루 단계로 연 것이면 그 단계(마치면 기록). sources: 카드마다 오늘 글에서 나온 문장. */
    data class Cards(
        val title: String, val keys: List<String>,
        val step: com.nihongoroad.core.DayStep? = null,
        val sources: Map<String, Pair<com.nihongoroad.core.SourceLine, String>> = emptyMap(),
    ) : Session
    data class GrammarNew(
        val ids: List<String>,
        val step: com.nihongoroad.core.DayStep? = null,
        val sources: Map<String, Pair<com.nihongoroad.core.SourceLine, String>> = emptyMap(),
    ) : Session
    data class Listening(val n: Int) : Session
    data class Speaking(val n: Int) : Session
    /** again: 다시 읽기(문제 없이 소리 내어 읽기). */
    data class ReadingS(val id: String, val step: com.nihongoroad.core.DayStep? = null, val again: Boolean = false) : Session
    /** mode: 0 전체, 1 듣기·문제·대본까지, 2 역할 말하기부터. */
    data class DialogueS(val id: String, val step: com.nihongoroad.core.DayStep? = null, val mode: Int = 0) : Session
    data object MiniTest : Session
    data object AiTalk : Session
    data class MockS(val level: com.nihongoroad.core.Level) : Session
    /** 틀린 것 다시 보기. */
    data object GhostS : Session
    /** 약점 하나 연습(까닭 이름). */
    data class PracticeS(val slip: String) : Session
    /** 여러 번 틀린 것을 다른 방법으로 익히기. */
    data object LeechS : Session
}

@Composable
fun SessionHost(app: AppState, session: Session, onClose: () -> Unit) {
    // 화면별로 걸린 시간을 재서 하루 양 계산에 쓰는 속도를 배움
    val paceKind = when (session) {
        is Session.Cards -> when (session.title) {
            "복습" -> "review"
            "단어" -> "vocab"
            "한자" -> "kanji"
            else -> null
        }
        is Session.GrammarNew -> "grammar"
        is Session.Listening -> "listen"
        is Session.Speaking -> "speak"
        is Session.ReadingS -> "read"
        is Session.DialogueS -> "dialogue"
        Session.GhostS -> "ghost"
        is Session.PracticeS -> "practice"
        Session.MiniTest, Session.AiTalk, is Session.MockS, Session.LeechS -> null
    }
    DisposableEffect(session) {
        if (paceKind != null) app.beginPace(paceKind)
        onDispose { if (paceKind != null) app.endPace() }
    }
    // 학습 화면 안에서 다른 학습(약한 단어 연습)으로 바로 넘어갈 때 씀
    var chained by remember(session) { mutableStateOf<Session?>(null) }
    chained?.let { SessionHost(app, it, onClose); return }
    when (session) {
        is Session.Cards -> CardsSession(app, session, onClose) { chained = it }
        is Session.GrammarNew -> GrammarSession(app, session.ids, onClose, session.step, session.sources)
        is Session.Listening -> ListeningSession(app, session.n, onClose)
        is Session.Speaking -> SpeakingSession(app, session.n, onClose)
        is Session.ReadingS -> ReadingSession(app, session.id, onClose, session.step, session.again)
        is Session.DialogueS -> DialogueSession(app, session.id, onClose, session.step, session.mode)
        Session.MiniTest -> MiniTestSession(app, onClose)
        Session.AiTalk -> AiTalkSession(app, onClose) { chained = it }
        is Session.MockS -> MockSession(app, session.level, onClose) { chained = it }
        Session.GhostS -> GhostSession(app, onClose)
        is Session.PracticeS -> PracticeSession(app, session.slip, onClose)
        Session.LeechS -> LeechSession(app, onClose)
    }
}

/** 오늘의 미니테스트: 오늘 공부한 것에서 10문제. 틀린 것은 내일 복습에 다시 나옴. */
@Composable
fun MiniTestSession(app: AppState, onClose: () -> Unit) {
    val content = app.content ?: return
    val rnd = remember { Random(System.nanoTime()) }
    val queue = remember { RetryQueue(Sessions.miniTest(content, app.progress(), app.today(), 10, rnd, app.recallKeys())) }
    val qs = queue.list
    Prefetch(app, queue) { qs.mapNotNull { it.audio }.map { it to null } }
    var i by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableStateOf(listOf<Question>()) }
    SessionScaffold(
        app, "미니테스트", i.toFloat() / qs.size.coerceAtLeast(1), onClose,
        accent = Brand.Navy, page = i,
    ) {
        val q = qs.getOrNull(i)
        if (qs.isEmpty()) {
            DoneView("미니테스트", listOf("오늘 공부한 단어·한자·문법이 아직 없어요."), onClose)
        } else if (q == null) {
            LaunchedEffect(Unit) { app.saveMiniResult(right, queue.original) }
            val pal = palette()
            DoneView("미니테스트", listOf("${queue.original}문제 중 ${right}개 맞혔어요.") +
                if (wrong.isEmpty()) listOf("오늘 배운 것을 다 기억하고 있어요!") else listOf("틀린 ${wrong.size}개는 내일 복습에 다시 나와요."), onClose)
            if (wrong.isNotEmpty()) SurfaceCard {
                Text("다시 볼 것", fontWeight = FontWeight.Bold, color = pal.ink)
                wrong.forEach { w -> Text(w.explain.lines().first(), fontSize = 14.sp, color = pal.sub) }
            }
        } else {
            QuestionView(app, q) { ok ->
                val again = q in queue.retried
                if (ok) { if (!again) right++ }
                else {
                    if (!again) { wrong = wrong + q; app.relearn(q.key) }
                    queue.onWrong(content, i, q, app.progress(), rnd)
                }
                i++
            }
        }
    }
}

private fun intervalLabel(days: Int) = when {
    days <= 0 -> "오늘"
    days < 30 -> "${days}일"
    days < 365 -> "${days / 30}달"
    else -> "1년"
}

/** 단어·한자 카드와 문법 복습을 섞어서 하는 화면. 새 항목은 설명을 먼저 보여 줌. */
@Composable
fun CardsSession(app: AppState, s: Session.Cards, onClose: () -> Unit, onStart: (Session) -> Unit = {}) {
    val content = app.content ?: return
    val rnd = remember { Random(System.nanoTime()) }
    val valid = remember(s) {
        s.keys.filter {
            when (Keys.kind(it)) {
                ItemKind.VOCAB -> content.vocab(it) != null
                ItemKind.KANJI -> content.kanji(it) != null
                ItemKind.GRAMMAR -> content.grammar(it.removePrefix("g:"))?.q?.isNotEmpty() == true
                ItemKind.READING, ItemKind.DIALOGUE -> false
            }
        }
    }
    var queue by remember(s) { mutableStateOf(valid) }
    // 오늘 볼 카드들의 듣기 글을 미리 만들어 둠
    Prefetch(app, s) {
        valid.flatMap { k -> speakTextsOf(content.vocab(k) ?: content.kanji(k) ?: content.grammar(k.removePrefix("g:"))) }.map { it to null }
    }
    var graded by remember(s) { mutableStateOf(setOf<String>()) }
    var finished by remember(s) { mutableIntStateOf(0) }
    var revealed by remember(s) { mutableStateOf(false) }
    var round by remember(s) { mutableIntStateOf(0) }
    val total = valid.size.coerceAtLeast(1)
    // 다지기: 카드를 다 본 뒤 그 단어·한자로 푸는 문제
    var drill by remember(s) { mutableStateOf<RetryQueue?>(null) }
    var di by remember(s) { mutableIntStateOf(0) }
    var dRight by remember(s) { mutableIntStateOf(0) }
    var dWrong by remember(s) { mutableStateOf(listOf<Question>()) }
    // 복습 다지기 끝에 붙이는 것: 지난번 틀린 것 다시 보기, 약점 연습(하루 한 번). 문제 → 위에 보일 이름
    val extra = remember(s) { HashMap<Question, String>() }
    val isReview = s.step == com.nihongoroad.core.DayStep.REVIEW || s.title == "복습"
    val dq = drill?.list
    val drilling = queue.isEmpty() && dq != null && di < dq.size

    val accent = when (s.title) { "단어", "추가 단어" -> Brand.Vocab; "한자" -> Brand.Kanji; else -> Brand.Navy }
    // 오늘 배울 단어 한눈에(하루 「단어」 단계에서 처음 한 번)
    var intro by remember(s) { mutableStateOf(s.step == com.nihongoroad.core.DayStep.WORDS && valid.size > 1) }
    if (intro) {
        SessionScaffold(app, s.title, 0f, onClose, accent = accent) {
            Text("오늘 배울 단어 ${valid.size}개", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette().ink)
            WordGrid(content, valid)
            PinnedBottom { PrimaryButton("▶ 배우기 시작", { intro = false }, Modifier.fillMaxWidth(), color = accent) }
        }
        return
    }
    SessionScaffold(
        app, if (drilling) "${s.title} 다지기" else s.title,
        if (drilling) di.toFloat() / dq!!.size else finished.toFloat() / total, onClose, accent = accent,
        page = Triple(round, di, drilling),
    ) {
        val ctxDrill = androidx.compose.ui.platform.LocalContext.current
        val key = queue.firstOrNull()
        if (key == null) {
            if (dq == null) {
                LaunchedEffect(Unit) {
                    val base = Sessions.drill(content, valid, app.progress(), rnd, max = if (isReview) 10 else 20, pics = WordPics.ids(ctxDrill).keys, recall = app.recallKeys())
                    val add = ArrayList<Question>()
                    if (isReview) {
                        val progress = app.progress()
                        val pics = WordPics.ids(ctxDrill).keys
                        val recall = app.recallKeys()
                        app.ghostDue().filter { it !in valid }.shuffled(rnd).take(8)
                            .mapNotNull { com.nihongoroad.core.Practice.variant(content, it, progress, rnd, pics, recall = it in recall) }
                            .forEach { add += it; extra[it] = "지난번에 틀린 것" }
                        val practiced = (app.store.logsSince(app.today())[app.today()]?.get(AppState.LOG_PRACTICE) ?: 0) > 0
                        val spot = if (practiced) null else app.weakSpots().firstOrNull()
                        if (spot != null) com.nihongoroad.core.Practice.forSpot(content, spot, progress, app.settings.level, rnd, 4, pics)
                            .forEach { add += it; extra[it] = "약점 · " + spotTitle(spot) }
                    }
                    drill = RetryQueue(base + add)
                }
            } else if (di < dq.size) {
                if (di == 0) Text("방금 본 것으로 다지기 문제를 풀어요.", fontSize = 13.sp, color = palette().sub)
                val q = dq[di]
                extra[q]?.let { Text(it, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Brand.Sakura) }
                QuestionView(app, q) { ok ->
                    val again = q in drill!!.retried
                    val tag = extra[q]
                    if (tag == "지난번에 틀린 것") app.ghostResult(q.key, ok)
                    if (tag?.startsWith("약점") == true) app.log(AppState.LOG_PRACTICE)
                    if (ok) { if (!again) dRight++ }
                    else {
                        if (!again) { dWrong = dWrong + q; if (tag == null) app.relearn(q.key) }
                        drill!!.onWrong(content, di, q, app.progress(), rnd, WordPics.ids(ctxDrill).keys)
                    }
                    di++
                }
                TextButton(onClick = { app.tts.stop(); di = dq.size }, modifier = Modifier.fillMaxWidth()) {
                    Text("다지기 건너뛰기", color = palette().sub)
                }
            } else {
                LaunchedEffect(Unit) { s.step?.let { app.markStep(it) } }
                val pal = palette()
                val lines = buildList {
                    add("${valid.size}개를 마쳤어요.")
                    if (dq.isNotEmpty() && dRight + dWrong.size > 0) add("다지기 ${dRight + dWrong.size}문제 중 ${dRight}개 맞혔어요.")
                    if (dWrong.isNotEmpty()) add("틀린 것은 내일 복습에 다시 나와요.")
                }
                DoneView(s.title, lines, onClose)
                if (dWrong.isNotEmpty()) SurfaceCard {
                    Text("다시 볼 것", fontWeight = FontWeight.Bold, color = pal.ink)
                    dWrong.forEach { w -> Text(w.explain.lines().first(), fontSize = 14.sp, color = pal.sub) }
                }
                val leeches = remember { if (isReview) app.leeches() else emptyList() }
                if (leeches.isNotEmpty()) SurfaceCard {
                    Text("여러 번 틀린 것 ${leeches.size}개", fontWeight = FontWeight.Bold, color = pal.ink)
                    Text(leeches.joinToString("  ") { c -> content.vocab(c.key)?.w ?: content.kanji(c.key)?.k ?: content.grammar(c.key.removePrefix("g:"))?.p ?: "" }, fontSize = 16.sp, color = pal.ink)
                    Text("같은 카드를 또 보지 않고 그림·다른 문장·비슷한 것과 비교하며 익혀요.", fontSize = 12.5.sp, color = pal.sub)
                    TonalButton("다른 방법으로 익히기", { onStart(Session.LeechS) }, Modifier.fillMaxWidth())
                }
                val weak = remember { Sessions.weak(app.progress(), 30) }
                if (weak.isNotEmpty() && s.title != "약한 단어") SurfaceCard {
                    Text("자주 틀리는 단어·한자 ${weak.size}개", fontWeight = FontWeight.Bold, color = pal.ink)
                    Text(
                        weak.take(8).joinToString("  ") { c -> content.vocab(c.key)?.w ?: content.kanji(c.key)?.k ?: "" },
                        fontSize = 16.sp, color = pal.ink,
                    )
                    Text("예문과 같은 한자가 들어간 단어를 같이 보며 다시 익혀요.", fontSize = 12.5.sp, color = pal.sub)
                    TonalButton("약한 것만 연습하기", { onStart(Session.Cards("약한 단어", weak.map { it.key })) }, Modifier.fillMaxWidth())
                }
            }
        } else {
            val isNew = app.card(key) == null && key !in graded
            // again: 이번 공부 안에서 한 번 더 보여 줌(문법 문제를 틀렸을 때만). 카드 버튼은 다음 날로.
            fun next(g: Grade, again: Boolean = g == Grade.AGAIN) {
                if (key !in graded) {
                    app.grade(key, g)
                    graded = graded + key
                } else if (g != Grade.AGAIN && (app.card(key)?.interval ?: 0) == 0) {
                    // 이번에 틀렸다가 다시 맞힌 카드는 내일 다시 보도록 일정만 잡음
                    app.grade(key, Grade.GOOD)
                }
                queue = queue.drop(1) + if (again) listOf(key) else emptyList()
                if (!again) finished++
                revealed = false
                round++
            }
            // 단어장 별표는 단어 오른쪽에
            val star: @Composable () -> Unit = { StarButton(app, key) }
            when (Keys.kind(key)) {
                ItemKind.VOCAB -> {
                    val v = content.vocab(key)!!
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val hasPic = remember(key) { WordPics.has(ctx, key) }
                    val say = { app.tts.speak(com.nihongoroad.app.wordSay(v.w, v.r)) }
                    // 그림이 있는 단어는 답을 본 뒤 그림과 글자를 나란히
                    LaunchedEffect(key) { app.voicevox.warm(com.nihongoroad.app.wordSay(v.w, v.r)) }
                    // 그림이 있든 없든 같은 모양: 읽기 / 스피커·단어·별표 / 뜻
                    if (isNew || revealed) PicWordHead(v.id, v.w, v.r, v.ko, say, star)
                    else BigText(v.w, null, star)
                    if (isNew || revealed) {
                        LaunchedEffect(key, round) { say() }
                        s.sources[key]?.let { (src, f) -> SourceCard(app, src, f, Brand.Vocab) }
                        VocabBack(app, v, head = false)
                        PinnedBottom { GradeButtons(app, key, isNew) { next(it, false) } }
                    } else {
                        Text("뜻과 읽기를 떠올려 보세요", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        PinnedBottom { PrimaryButton("정답 보기", { revealed = true }, Modifier.fillMaxWidth()) }
                    }
                }
                ItemKind.KANJI -> {
                    val k = content.kanji(key)!!
                    BigText(k.k, trailing = star)
                    if (isNew || revealed) {
                        KanjiBack(app, k)
                        PinnedBottom { GradeButtons(app, key, isNew) { next(it, false) } }
                    } else {
                        Text("음독·훈독과 이 한자가 들어간 단어를 떠올려 보세요", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        PinnedBottom { PrimaryButton("정답 보기", { revealed = true }, Modifier.fillMaxWidth()) }
                    }
                }
                else -> {
                    val g = content.grammar(key.removePrefix("g:"))!!
                    val q = remember(key, round) { Sessions.grammarReview(g, rnd, content.allGrammar)!! }
                    Text("${g.p}  ${g.ko}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    QuestionView(app, q) { ok -> next(if (ok) Grade.GOOD else Grade.AGAIN) }
                    var show by remember(key, round) { mutableStateOf(false) }
                    TextButton(onClick = { show = !show }) { Text(if (show) "설명 숨기기" else "문법 설명 보기") }
                    if (show) ShowBelow { GrammarLesson(app, g) }
                }
            }
        }
    }
}

@Composable
private fun GradeButtons(app: AppState, key: String, isNew: Boolean, onGrade: (Grade) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isNew) {
            PrimaryButton("외웠어요", { onGrade(Grade.GOOD) }, Modifier.weight(1f))
            TonalButton("이미 알아요", { onGrade(Grade.EASY) }, Modifier.weight(1f), color = Brand.Right)
        } else {
            // 까먹었으면 다음 날 다시, 알고 있으면 복습 간격이 점점 길어짐
            TonalButton("까먹었어요", { onGrade(Grade.AGAIN) }, Modifier.weight(1f), color = Brand.Wrong)
            PrimaryButton("알고 있어요", { onGrade(Grade.GOOD) }, Modifier.weight(1f))
        }
    }
}

/** 새 문법: 설명 → 연습 문제 → 다음 문법. */
@Composable
fun GrammarSession(
    app: AppState, ids: List<String>, onClose: () -> Unit,
    dayStep: com.nihongoroad.core.DayStep? = null,
    sources: Map<String, Pair<com.nihongoroad.core.SourceLine, String>> = emptyMap(),
) {
    val content = app.content ?: return
    val items = remember(ids) { ids.mapNotNull { content.grammar(it) } }
    Prefetch(app, ids) { items.flatMap { speakTextsOf(it) }.map { it to null } }
    val rnd = remember { Random(System.nanoTime()) }
    var gi by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) } // 0 = 설명·예문, 1.. = 연습 문제
    var page by remember { mutableIntStateOf(0) } // 0 = 설명, 1.. = 예문 하나씩
    var right by remember { mutableIntStateOf(0) }
    val total = items.size.coerceAtLeast(1)

    SessionScaffold(app, "문법", gi.toFloat() / total, onClose, accent = Brand.Grammar, page = Triple(gi, step, page)) {
        val g = items.getOrNull(gi)
        if (g == null) {
            LaunchedEffect(Unit) { dayStep?.let { app.markStep(it) } }
            DoneView("문법", listOf("${items.size}개를 익혔어요. 내일부터 복습에 나와요."), onClose)
        } else if (step == 0) {
            // 한 쪽씩: 설명 → 예문 하나씩 → 연습 문제
            val last = g.ex.size
            val pg = page.coerceIn(0, last)
            if (pg == 0) {
                sources[g.id]?.let { (src, f) -> SourceCard(app, src, f, Brand.Grammar) }
                GrammarExplain(app, g)
            } else {
                Text(g.p, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Brand.Grammar)
                val e = g.ex[pg - 1]
                LaunchedEffect(g.id, pg) { app.tts.speak(e.jp) }
                GrammarExample(app, e, big = true)
            }
            PinnedBottom {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pg > 0) PrimaryButton("이전", { app.tts.stop(); page = pg - 1 }, Modifier.weight(1f), color = Brand.Navy)
                    PrimaryButton(
                        when { pg < last -> if (pg == 0) "예문 보기" else "다음 예문"; g.q.isEmpty() -> "다음"; else -> "연습 문제 풀기" },
                        { app.tts.stop(); if (pg < last) page = pg + 1 else { step = 1; page = 0 } },
                        Modifier.weight(2f), color = Brand.Grammar,
                    )
                }
            }
        } else {
            val drill = g.q.getOrNull(step - 1)
            if (drill == null) {
                val grade = when {
                    g.q.isEmpty() || right == g.q.size -> Grade.GOOD
                    right * 2 >= g.q.size -> Grade.HARD
                    else -> Grade.AGAIN
                }
                LaunchedEffect(gi) {
                    app.grade(Keys.grammar(g.id), grade)
                    gi++; step = 0; right = 0
                }
            } else {
                val q = remember(g.id, step) { QuestionFactory.grammar(g, drill, rnd, content.allGrammar) }
                Text(g.p, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                QuestionView(app, q) { ok ->
                    if (ok) right++
                    step++
                }
            }
        }
    }
}

@Composable
fun ListeningSession(app: AppState, n: Int, onClose: () -> Unit) {
    val content = app.content ?: return
    val qs = remember { Sessions.listening(content, app.settings, app.progress(), n, Random(System.nanoTime())) }
    Prefetch(app, qs) { qs.mapNotNull { it.audio }.map { it to null } }
    var i by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    SessionScaffold(
        app, "듣기", i.toFloat() / qs.size.coerceAtLeast(1), onClose,
        accent = Brand.Listen, page = i,
    ) {
        val q = qs.getOrNull(i)
        if (q == null) {
            DoneView("듣기", listOf("${qs.size}문제 중 ${right}개 맞혔어요."), onClose)
        } else {
            QuestionView(app, q) { ok ->
                if (ok) right++
                app.log(AppState.LOG_LISTEN)
                i++
            }
        }
    }
}

@Composable
fun SpeakingSession(app: AppState, n: Int, onClose: () -> Unit) {
    val content = app.content ?: return
    val context = LocalContext.current
    val items = remember { Sessions.speaking(content, app.settings, app.progress(), n, Random(System.nanoTime())) }
    Prefetch(app, items) { items.map { it.jp to null } }
    var i by remember { mutableIntStateOf(0) }
    var heard by remember { mutableStateOf<List<String>?>(null) }
    var noRecognizer by remember { mutableStateOf(false) }
    var passed by remember { mutableIntStateOf(0) }

    val mic = rememberMic("일본어로 말해 보세요") { heard = it }
    if (mic.unavailable) noRecognizer = true
    fun listen() {
        app.tts.stop()
        heard = null
        mic.start()
    }
    fun next(ok: Boolean) {
        mic.stop()
        if (ok) passed++
        app.log(AppState.LOG_SPEAK)
        heard = null
        i++
    }

    SessionScaffold(
        app, "말하기", i.toFloat() / items.size.coerceAtLeast(1), onClose,
        accent = Brand.Speak, page = i,
    ) {
        val item: SpeakItem? = items.getOrNull(i)
        if (item == null) {
            DoneView("말하기", listOf("${items.size}문장 중 ${passed}문장을 잘 말했어요."), onClose)
        } else {
            val pal = palette()
            LaunchedEffect(item) { app.tts.speak(item.jp) }
            SpeakerCard(app, item.jp, Brand.Speak, "먼저 들어 보세요")
            SurfaceCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.jp, fontSize = 21.sp, lineHeight = 30.sp, textAlign = TextAlign.Center, color = pal.ink)
                    Text(item.kana, fontSize = 13.sp, textAlign = TextAlign.Center, color = pal.sub)
                    Text(item.ko, fontSize = 14.sp, textAlign = TextAlign.Center, color = pal.sub)
                }
            }
            val h = heard
            if (h == null) {
                if (!noRecognizer) {
                    MicButton(mic, Brand.Speak, idleLabel = "눌러서 따라 말하기")
                    TextButton(onClick = { next(false) }, modifier = Modifier.fillMaxWidth()) { Text("건너뛰기", color = pal.sub) }
                } else {
                    Text("이 폰에서 음성 인식을 쓸 수 없어요. 소리 내어 따라 읽고 스스로 평가해 주세요.", color = Brand.Wrong)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalButton("다시 연습할게요", { next(false) }, Modifier.weight(1f))
                        PrimaryButton("잘 말했어요", { next(true) }, Modifier.weight(1f))
                    }
                }
            } else {
                val score = Speech.score(item, h)
                val ok = score >= Speech.PASS
                ShowBelow(h) { SpeakResultCard(item, h, score) }
                PinnedBottom {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalButton("다시 말하기", { listen() }, Modifier.weight(1f))
                        PrimaryButton("다음", { app.recordSpeak(item.key, item.jp, h.firstOrNull().orEmpty(), (score * 100).toInt(), ok, "speak"); next(ok) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun ReadingSession(app: AppState, id: String, onClose: () -> Unit, dayStep: com.nihongoroad.core.DayStep? = null, again: Boolean = false) {
    val content = app.content ?: return
    val r = content.reading(id) ?: return
    if (again) {
        // 다시 읽기: 문제 없이 본문을 들으며 소리 내어 읽기
        var finished by remember { mutableStateOf(false) }
        SessionScaffold(app, "다시 읽기", if (finished) 1f else 0f, onClose, accent = Brand.Read) {
            if (!finished) {
                Text("들으면서 소리 내어 따라 읽어 보세요.", fontSize = 13.sp, color = palette().sub)
                ReadingBody(app, r, "다 읽었어요") { finished = true }
            } else {
                LaunchedEffect(Unit) { dayStep?.let { app.markStep(it) } }
                DoneView("다시 읽기", listOf("「${r.t}」를 다시 읽었어요."), onClose)
            }
        }
        return
    }
    var step by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var showText by remember { mutableStateOf(false) }
    SessionScaffold(app, "독해", step.toFloat() / (r.qs.size + 1), onClose, accent = Brand.Read, page = step) {
        if (step == 0) {
            ReadingBody(app, r, if (r.qs.isNotEmpty()) "문제 풀기" else "다 읽었어요") { step = 1 }
        } else {
            val rq = r.qs.getOrNull(step - 1)
            if (rq == null) {
                LaunchedEffect(id) { app.markReadingDone(id); dayStep?.let { app.markStep(it) } }
                DoneView("독해", listOf("${r.qs.size}문제 중 ${right}개 맞혔어요."), onClose)
            } else {
                Text("문제 $step / ${r.qs.size}", style = MaterialTheme.typography.labelMedium)
                Text(rq.q, style = MaterialTheme.typography.titleMedium)
                val q = remember(id, step) {
                    Question(QType.MEANING, Keys.reading(id), "", "", null, rq.opts, rq.a)
                }
                QuestionView(app, q) { ok -> if (ok) right++; step++; showText = false }
                TextButton(onClick = { showText = !showText }) { Text(if (showText) "본문 숨기기" else "본문 다시 보기") }
                if (showText) ShowBelow { ReadingBody(app, r) }
            }
        }
    }
}


/**
 * 말하기 결과: 점수, 목표 문장을 글자 묶음별 색으로(초록 잘됨 · 주황 다르게 들림 · 빨강 빠짐), 틀린 부분 설명.
 * 들린 말을 그대로 늘어놓지 않음.
 */
@Composable
fun SpeakResultCard(item: SpeakItem, heard: List<String>, score: Double) {
    val pal = palette()
    val ok = score >= Speech.PASS
    val chk = remember(item, heard) { Speech.check(item, heard) }
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${(score * 100).toInt()}점", fontSize = 32.sp, fontWeight = FontWeight.Black, color = if (ok) Brand.Right else Brand.Wrong)
            Text(if (score >= 0.97) "아주 정확해요." else if (ok) "통과예요." else "아래 부분을 살려서 다시 말해 보세요.", fontWeight = FontWeight.Bold, color = pal.ink)
        }
        if (chk.marks.any { it.status != 0 }) {
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    chk.marks.forEach { m ->
                        val style = when (m.status) {
                            0 -> androidx.compose.ui.text.SpanStyle(color = Brand.Right)
                            1 -> androidx.compose.ui.text.SpanStyle(color = Color(0xFFD9822B), fontWeight = FontWeight.Bold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                            else -> androidx.compose.ui.text.SpanStyle(color = Brand.Wrong, fontWeight = FontWeight.Bold, background = Color(0x22D0594A))
                        }
                        pushStyle(style); append(m.text); pop()
                    }
                },
                fontSize = 19.sp, lineHeight = 27.sp,
            )
            chk.tips.forEach { Text("• $it", fontSize = 13.5.sp, lineHeight = 19.sp, color = pal.ink) }
        }
    }
}
