package com.nihongoroad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Content
import com.nihongoroad.core.ItemKind
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Practice
import com.nihongoroad.core.Progress
import com.nihongoroad.core.Question
import com.nihongoroad.core.Similar
import com.nihongoroad.core.Slip
import com.nihongoroad.core.WeakSpot
import kotlin.random.Random

/**
 * 틀린 문제를 그날 안에 다른 모양으로 다시 냄: 다섯 문제 뒤에 한 번, 또 틀리면 맨 끝에 한 번 더.
 * 다시 낸 문제인지(retry) 표시해 두어 점수와 복습 계산에서 따로 다룸.
 */
class RetryQueue(initial: List<Question>) {
    val list = mutableStateListOf<Question>().apply { addAll(initial) }
    val original = initial.size
    private val tries = HashMap<String, Int>()
    val retried = HashSet<Question>()

    fun onWrong(content: Content, i: Int, q: Question, progress: Progress, rnd: Random, pics: Set<String> = emptySet()) {
        val n = tries[q.key] ?: 0
        if (n >= 2) return
        val again = Practice.retry(content, q, progress, rnd, pics) ?: return
        tries[q.key] = n + 1
        retried += again
        val at = if (n == 0) minOf(i + 1 + 5, list.size) else list.size
        list.add(at, again)
    }
}

/** 틀린 것 다시 보기: 다음 날 → 3일 → 일주일 뒤에, 매번 다른 모양의 문제로. 세 번 이어서 맞히면 끝. */
@Composable
fun GhostSession(app: AppState, onClose: () -> Unit) {
    val content = app.content ?: return
    val ctx = LocalContext.current
    val rnd = remember { Random(System.nanoTime()) }
    val recall = remember { app.recallKeys() }
    val qs = remember {
        val progress = app.progress()
        val pics = WordPics.ids(ctx).keys
        app.ghostDue().shuffled(rnd).take(20).mapNotNull { Practice.variant(content, it, progress, rnd, pics, recall = it in recall) }
    }
    var i by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    SessionScaffold(app, "틀린 것 다시 보기", i.toFloat() / qs.size.coerceAtLeast(1), onClose, accent = Brand.Sakura, page = i) {
        val q = qs.getOrNull(i)
        if (q == null) {
            DoneView("다시 보기", if (qs.isEmpty()) listOf("오늘 다시 볼 것이 없어요.") else listOf(
                "${qs.size}개 중 ${right}개 맞혔어요.",
                "맞힌 것은 며칠 뒤에 한 번 더, 틀린 것은 내일 다시 나와요.",
            ), onClose)
        } else {
            if (i == 0) Text("지난번에 틀린 것을 다른 문제로 다시 풀어요.", fontSize = 13.sp, color = palette().sub)
            QuestionView(app, q) { ok ->
                if (ok) right++
                app.ghostResult(q.key, ok)
                i++
            }
        }
    }
}

/** 약점 하나를 겨냥한 연습 10문제. 틀린 것은 그 자리에서 다른 모양으로 한 번 더. */
@Composable
fun PracticeSession(app: AppState, slipName: String, onClose: () -> Unit) {
    val content = app.content ?: return
    val ctx = LocalContext.current
    val rnd = remember { Random(System.nanoTime()) }
    val spot = remember { app.weakSpots().firstOrNull { it.slip.name == slipName } }
    val progress = remember { app.progress() }
    val pics = remember { WordPics.ids(ctx).keys }
    val queue = remember { RetryQueue(spot?.let { Practice.forSpot(content, it, progress, app.settings.level, rnd, 10, pics) }.orEmpty()) }
    Prefetch(app, queue) { queue.list.mapNotNull { it.audio }.map { it to null } }
    var i by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    val qs = queue.list
    SessionScaffold(app, "약점 연습", i.toFloat() / qs.size.coerceAtLeast(1), onClose, accent = Brand.Sakura, page = i) {
        val q = qs.getOrNull(i)
        if (spot == null || qs.isEmpty()) {
            DoneView("약점 연습", listOf("연습할 문제를 만들지 못했어요."), onClose)
        } else if (q == null) {
            LaunchedEffect(Unit) { app.log(AppState.LOG_PRACTICE) }
            DoneView("약점 연습 · ${spot.slip.label}", listOf("${queue.original}문제 중 ${right}개 맞혔어요."), onClose)
        } else {
            if (i == 0) SurfaceCard {
                Text(spotTitle(spot), fontWeight = FontWeight.Bold, color = palette().ink)
                Text(practiceHow(spot.slip), fontSize = 13.sp, color = palette().sub)
            }
            QuestionView(app, q) { ok ->
                if (ok && q !in queue.retried) right++
                if (!ok) queue.onWrong(content, i, q, progress, rnd, pics)
                i++
            }
        }
    }
}

/** 약점 제목 한 줄. */
fun spotTitle(s: WeakSpot): String = when (s.slip) {
    Slip.LONG -> "장음을 자주 놓쳐요"
    Slip.YOON -> "작은 ゃ·ゅ·ょ를 자주 놓쳐요"
    Slip.DAKU -> "탁음(゛゜)을 자주 헷갈려요"
    Slip.SOKU -> "작은 っ를 자주 놓쳐요"
    Slip.ONKUN -> "음독과 훈독을 자주 바꿔 읽어요"
    Slip.OTHER_READING -> "같은 한자의 다른 읽기와 헷갈려요"
    Slip.SHAPE -> "모양이 비슷한 한자를 헷갈려요"
    Slip.SOUND -> "소리가 비슷한 말을 헷갈려요"
    Slip.SAME_KANJI -> "같은 한자가 든 다른 단어와 헷갈려요"
    Slip.SYNONYM -> "뜻이 비슷한 말을 헷갈려요"
    Slip.GRAMMAR -> "비슷한 문형을 헷갈려요"
    Slip.CONJ -> "활용 형태를 자주 틀려요"
    Slip.PARTICLE -> "조사를 자주 헷갈려요"
    Slip.NUMBER -> "숫자·시각을 자주 잘못 들어요"
    Slip.UNKNOWN -> ""
}

/** 연습 방법 설명. */
fun practiceHow(slip: Slip): String = when (slip) {
    Slip.LONG, Slip.YOON, Slip.DAKU, Slip.SOKU -> "두 소리 중 들린 쪽을 골라요. 귀로 구별할 수 있어야 읽기도 맞아요."
    Slip.ONKUN, Slip.OTHER_READING -> "틀린 한자가 든 단어들을 이어서 읽어요. 단어마다 어느 읽기를 쓰는지 봐 두세요."
    Slip.SHAPE -> "비슷한 한자가 든 단어를 섞어서 읽고 골라요. 다른 부분을 눈여겨보세요."
    Slip.NUMBER -> "숫자·시각이 든 문장을 듣고 뜻을 골라요."
    else -> "헷갈린 둘을 번갈아 풀어요. 섞어서 풀면 차이가 눈에 들어와요."
}

/** 여러 번 틀린 것: 같은 카드를 다시 돌리지 않고 다른 방법(그림·다른 글 속 문장·헷갈린 것과 비교)으로 다시 익힘. */
@Composable
fun LeechSession(app: AppState, onClose: () -> Unit) {
    val content = app.content ?: return
    val cards = remember { app.leeches() }
    val rows = remember { app.recentAttempts() }
    var i by remember { mutableIntStateOf(0) }
    val p = palette()
    SessionScaffold(app, "외우는 방법 바꾸기", i.toFloat() / cards.size.coerceAtLeast(1), onClose, accent = Brand.Kanji, page = i) {
        val card = cards.getOrNull(i)
        if (card == null) {
            DoneView("외우는 방법 바꾸기", if (cards.isEmpty()) listOf("오늘 다시 익힐 것이 없어요.") else listOf("${cards.size}개를 새로 익혔어요. 내일 복습에 다시 나와요."), onClose)
            return@SessionScaffold
        }
        val key = card.key
        Text("${card.lapses}번 틀렸어요. 이번에는 다른 길로 익혀 봐요.", fontSize = 13.sp, color = p.sub)
        // 이 항목에서 실제로 고른 오답들
        val wrongs = rows.filter { it.key == key && !it.ok }.map { it.given }.filter { it.isNotBlank() }.distinct().take(4)
        when (Keys.kind(key)) {
            ItemKind.VOCAB -> {
                val v = content.vocab(key) ?: run { i++; return@SessionScaffold }
                PicWordHead(v.id, v.w, v.r, v.ko, { app.tts.speak(com.nihongoroad.app.wordSay(v.w, v.r)) })
                VocabBack(app, v, head = false)
                // 다른 글에서 이 단어가 쓰인 문장
                val lines = remember(key) {
                    (content.allDialogue.flatMap { d -> d.ln.map { it.jp to it.ko } } + content.allReading.flatMap { r -> r.jp.split('。').map { "$it。" to "" } })
                        .filter { v.w.length >= 2 && it.first.contains(v.w) && it.first != v.ex }.take(2)
                }
                if (lines.isNotEmpty()) SurfaceCard {
                    Text("다른 글에서는 이렇게 써요", fontWeight = FontWeight.Bold, color = p.ink)
                    lines.forEach { (jp, ko) -> Text(jp, color = p.ink); if (ko.isNotBlank()) Text(ko, fontSize = 13.sp, color = p.sub) }
                }
                val ks = content.kanjiIn(v.w)
                if (ks.isNotEmpty()) SurfaceCard {
                    Text("한자 하나씩", fontWeight = FontWeight.Bold, color = p.ink)
                    ks.forEach { Text(com.nihongoroad.core.QuestionFactory.kanjiLine(it), fontSize = 13.5.sp, color = p.sub) }
                }
            }
            ItemKind.KANJI -> {
                val k = content.kanji(key) ?: run { i++; return@SessionScaffold }
                BigText(k.k)
                KanjiBack(app, k)
                val sims = Similar.of(k.k.first()).mapNotNull { content.kanjiOf(it) }
                if (sims.isNotEmpty()) SurfaceCard {
                    Text("모양이 비슷한 한자와 비교", fontWeight = FontWeight.Bold, color = p.ink)
                    sims.forEach { Text(com.nihongoroad.core.QuestionFactory.kanjiLine(it), fontSize = 13.5.sp, color = p.sub) }
                }
            }
            ItemKind.GRAMMAR -> {
                val g = content.grammar(key.removePrefix("g:")) ?: run { i++; return@SessionScaffold }
                GrammarLesson(app, g)
                val others = rows.filter { it.key == key && !it.ok && it.other.startsWith("g:") }.mapNotNull { content.grammar(it.other.removePrefix("g:")) }.distinctBy { it.id }
                if (others.isNotEmpty()) SurfaceCard {
                    Text("헷갈린 문형과 비교", fontWeight = FontWeight.Bold, color = p.ink)
                    Text("${g.p}: ${g.ko}", fontSize = 14.sp, color = p.ink)
                    others.forEach { o -> Text("${o.p}: ${o.ko}", fontSize = 14.sp, color = p.sub); o.ex.firstOrNull()?.let { Text("  ${it.jp}", fontSize = 13.sp, color = p.sub) } }
                }
            }
            else -> { i++; return@SessionScaffold }
        }
        if (wrongs.isNotEmpty()) SurfaceCard {
            Text("내가 골랐던 오답", fontWeight = FontWeight.Bold, color = p.ink)
            Text(wrongs.joinToString("  ·  "), fontSize = 14.sp, color = Brand.Wrong)
        }
        PinnedBottom { PrimaryButton("다시 익혔어요", { app.leechDone(key); i++ }, Modifier.fillMaxWidth(), color = Brand.Kanji) }
    }
}

/** 약점 목록(통계 화면). 줄마다 연습 버튼. */
@Composable
fun WeakList(app: AppState, onStart: (Session) -> Unit) {
    val v = app.version
    val spots = remember(v) { app.weakSpots() }
    val leeches = remember(v) { app.leeches() }
    val content = app.content
    val p = palette()
    SurfaceCard {
        Text("내 약점", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.ink)
        Text("최근 2주 동안 같은 까닭으로 두 번 넘게 틀린 것", fontSize = 12.5.sp, color = p.sub)
        if (spots.isEmpty()) Text("아직 눈에 띄는 약점이 없어요. 문제를 더 풀면 여기에 모여요.", fontSize = 13.5.sp, color = p.sub)
        spots.take(6).forEach { s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(spotTitle(s), fontWeight = FontWeight.SemiBold, color = p.ink, fontSize = 14.5.sp)
                    Text("${s.line} · ${s.example}", fontSize = 12.5.sp, color = p.sub, maxLines = 1)
                }
                PillButton("연습 ›", Brand.Sakura) { onStart(Session.PracticeS(s.slip.name)) }
            }
        }
        if (leeches.isNotEmpty() && content != null) {
            Text("외우는 방법을 바꿀 것 (${leeches.size}개)", fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.padding(top = 6.dp))
            Text(leeches.joinToString("  ") { c -> content.vocab(c.key)?.w ?: content.kanji(c.key)?.k ?: content.grammar(c.key.removePrefix("g:"))?.p ?: "" } +
                "  · 여섯 번 넘게 틀림", fontSize = 13.5.sp, color = p.sub)
            PillButton("다른 방법으로 익히기 ›", Brand.Kanji) { onStart(Session.LeechS) }
        }
    }
}
