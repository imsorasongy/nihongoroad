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
    data class Cards(val title: String, val keys: List<String>) : Session
    data class GrammarNew(val ids: List<String>) : Session
    data class Listening(val n: Int) : Session
    data class Speaking(val n: Int) : Session
    data class ReadingS(val id: String) : Session
    data class DialogueS(val id: String) : Session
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
    }
    DisposableEffect(session) {
        if (paceKind != null) app.beginPace(paceKind)
        onDispose { if (paceKind != null) app.endPace() }
    }
    when (session) {
        is Session.Cards -> CardsSession(app, session, onClose)
        is Session.GrammarNew -> GrammarSession(app, session.ids, onClose)
        is Session.Listening -> ListeningSession(app, session.n, onClose)
        is Session.Speaking -> SpeakingSession(app, session.n, onClose)
        is Session.ReadingS -> ReadingSession(app, session.id, onClose)
        is Session.DialogueS -> DialogueSession(app, session.id, onClose)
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
fun CardsSession(app: AppState, s: Session.Cards, onClose: () -> Unit) {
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
    var graded by remember(s) { mutableStateOf(setOf<String>()) }
    var finished by remember(s) { mutableIntStateOf(0) }
    var revealed by remember(s) { mutableStateOf(false) }
    var round by remember(s) { mutableIntStateOf(0) }
    val total = valid.size.coerceAtLeast(1)

    val accent = when (s.title) { "단어" -> Brand.Vocab; "한자" -> Brand.Kanji; else -> Brand.Navy }
    SessionScaffold(app, s.title, finished.toFloat() / total, onClose, accent = accent, count = "${finished.coerceAtMost(total)}/$total") {
        val key = queue.firstOrNull()
        if (key == null) {
            DoneView(s.title, listOf("${valid.size}개를 마쳤어요."), onClose)
        } else {
            val isNew = app.card(key) == null && key !in graded
            fun next(g: Grade) {
                if (key !in graded) {
                    app.grade(key, g)
                    graded = graded + key
                } else if (g != Grade.AGAIN && (app.card(key)?.interval ?: 0) == 0) {
                    // 이번에 틀렸다가 다시 맞힌 카드는 내일 다시 보도록 일정만 잡음
                    app.grade(key, Grade.GOOD)
                }
                queue = queue.drop(1) + if (g == Grade.AGAIN) listOf(key) else emptyList()
                if (g != Grade.AGAIN) finished++
                revealed = false
                round++
            }
            Text("남은 카드 ${queue.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (Keys.kind(key)) {
                ItemKind.VOCAB -> {
                    val v = content.vocab(key)!!
                    BigText(v.w)
                    if (isNew || revealed) {
                        LaunchedEffect(key, round) { app.tts.speak(v.r) }
                        VocabBack(app, v)
                        GradeButtons(app, key, isNew, ::next)
                    } else {
                        Text("뜻과 읽기를 떠올려 보세요", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        PrimaryButton("정답 보기", { revealed = true }, Modifier.fillMaxWidth())
                    }
                }
                ItemKind.KANJI -> {
                    val k = content.kanji(key)!!
                    BigText(k.k)
                    if (isNew || revealed) {
                        KanjiBack(app, k)
                        GradeButtons(app, key, isNew, ::next)
                    } else {
                        Text("훈음과 읽기를 떠올려 보세요", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        PrimaryButton("정답 보기", { revealed = true }, Modifier.fillMaxWidth())
                    }
                }
                else -> {
                    val g = content.grammar(key.removePrefix("g:"))!!
                    val q = remember(key, round) { Sessions.grammarReview(g, rnd)!! }
                    Text("${g.p}  ${g.ko}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    QuestionView(app, q) { ok -> next(if (ok) Grade.GOOD else Grade.AGAIN) }
                    var show by remember(key, round) { mutableStateOf(false) }
                    TextButton(onClick = { show = !show }) { Text(if (show) "설명 숨기기" else "문법 설명 보기") }
                    if (show) GrammarLesson(app, g)
                }
            }
        }
    }
}

@Composable
private fun GradeButtons(app: AppState, key: String, isNew: Boolean, onGrade: (Grade) -> Unit) {
    if (isNew) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TonalButton("한 번 더", { onGrade(Grade.AGAIN) }, Modifier.weight(1f), color = Brand.Wrong)
            PrimaryButton("외웠어요", { onGrade(Grade.GOOD) }, Modifier.weight(1f))
            TonalButton("이미 알아요", { onGrade(Grade.EASY) }, Modifier.weight(1f), color = Brand.Right)
        }
        return
    }
    val base = app.card(key) ?: Card(key)
    val t = app.today()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Grade.AGAIN to "다시", Grade.HARD to "어려움", Grade.GOOD to "알맞음", Grade.EASY to "쉬움").forEach { (g, label) ->
            val days = Srs.review(base, g, t).interval
            // 알맞음은 남색으로 꽉 채우고, 나머지는 연한 바탕에 그 색 글씨
            val color = when (g) { Grade.AGAIN -> Brand.Wrong; Grade.HARD -> Brand.Grammar; Grade.GOOD -> Brand.Navy; Grade.EASY -> Brand.Right }
            val filled = g == Grade.GOOD
            Column(
                Modifier.weight(1f).height(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(if (filled) color else color.copy(alpha = 0.11f)).clickable { onGrade(g) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (filled) Color.White else color)
                Text(intervalLabel(days), fontSize = 11.sp, color = if (filled) Color.White.copy(alpha = 0.85f) else color)
            }
        }
    }
}

/** 새 문법: 설명 → 연습 문제 → 다음 문법. */
@Composable
fun GrammarSession(app: AppState, ids: List<String>, onClose: () -> Unit) {
    val content = app.content ?: return
    val items = remember(ids) { ids.mapNotNull { content.grammar(it) } }
    val rnd = remember { Random(System.nanoTime()) }
    var gi by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) } // 0 = 설명, 1.. = 연습 문제
    var right by remember { mutableIntStateOf(0) }
    val total = items.size.coerceAtLeast(1)

    SessionScaffold(app, "문법", gi.toFloat() / total, onClose, accent = Brand.Grammar) {
        val g = items.getOrNull(gi)
        if (g == null) {
            DoneView("문법", listOf("${items.size}개를 익혔어요. 내일부터 복습에 나와요."), onClose)
        } else if (step == 0) {
            Text("${gi + 1} / ${items.size}", style = MaterialTheme.typography.labelMedium)
            GrammarLesson(app, g)
            PrimaryButton(if (g.q.isEmpty()) "다음" else "연습 문제 풀기", { step = 1 }, Modifier.fillMaxWidth(), color = Brand.Grammar)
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
                val q = remember(g.id, step) { QuestionFactory.grammar(g, drill, rnd) }
                Text("${g.p} · 연습 ${step}/${g.q.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
    var i by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    SessionScaffold(
        app, "듣기", i.toFloat() / qs.size.coerceAtLeast(1), onClose,
        accent = Brand.Listen, count = if (i < qs.size) "${i + 1}/${qs.size}" else null,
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
    var i by remember { mutableIntStateOf(0) }
    var heard by remember { mutableStateOf<List<String>?>(null) }
    var noRecognizer by remember { mutableStateOf(false) }
    var passed by remember { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val list = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (res.resultCode == Activity.RESULT_OK && !list.isNullOrEmpty()) heard = list
    }
    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ja-JP")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "일본어로 말해 보세요")
        }
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            noRecognizer = true
        }
    }
    fun next(ok: Boolean) {
        if (ok) passed++
        app.log(AppState.LOG_SPEAK)
        heard = null
        i++
    }

    SessionScaffold(
        app, "말하기", i.toFloat() / items.size.coerceAtLeast(1), onClose,
        accent = Brand.Speak, count = if (i < items.size) "${i + 1}/${items.size}" else null,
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
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.padding(top = 8.dp).size(84.dp).clip(CircleShape).background(Brand.Speak).clickable { listen() },
                            contentAlignment = Alignment.Center,
                        ) { Text("🎤", fontSize = 34.sp) }
                        Text("눌러서 따라 말하기", fontSize = 13.sp, color = pal.sub)
                        TextButton(onClick = { next(false) }) { Text("건너뛰기", color = pal.sub) }
                    }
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
                SurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("${(score * 100).toInt()}점", fontSize = 34.sp, fontWeight = FontWeight.Black, color = if (ok) Brand.Right else Brand.Wrong)
                        Column {
                            Text(if (ok) "통과예요." else "조금 더 또렷하게 말해 보세요.", fontWeight = FontWeight.Bold, color = pal.ink)
                            Text("들린 말: ${h.first()}", fontSize = 13.5.sp, color = pal.sub)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalButton("다시 말하기", { listen() }, Modifier.weight(1f))
                        PrimaryButton("다음", { next(ok) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        val probe = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        if (context.packageManager.queryIntentActivities(probe, 0).isEmpty()) noRecognizer = true
    }
}

@Composable
fun ReadingSession(app: AppState, id: String, onClose: () -> Unit) {
    val content = app.content ?: return
    val r = content.reading(id) ?: return
    var step by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var showText by remember { mutableStateOf(false) }
    SessionScaffold(app, "독해", step.toFloat() / (r.qs.size + 1), onClose, accent = Brand.Read) {
        if (step == 0) {
            ReadingBody(app, r)
            PrimaryButton("문제 풀기", { step = 1 }, Modifier.fillMaxWidth(), color = Brand.Read)
        } else {
            val rq = r.qs.getOrNull(step - 1)
            if (rq == null) {
                LaunchedEffect(id) { app.markReadingDone(id) }
                DoneView("독해", listOf("${r.qs.size}문제 중 ${right}개 맞혔어요."), onClose)
            } else {
                Text("문제 $step / ${r.qs.size}", style = MaterialTheme.typography.labelMedium)
                Text(rq.q, style = MaterialTheme.typography.titleMedium)
                val q = remember(id, step) {
                    Question(QType.MEANING, Keys.reading(id), "", "", null, rq.opts, rq.a)
                }
                QuestionView(app, q) { ok -> if (ok) right++; step++; showText = false }
                TextButton(onClick = { showText = !showText }) { Text(if (showText) "본문 숨기기" else "본문 다시 보기") }
                if (showText) ReadingBody(app, r)
            }
        }
    }
}
