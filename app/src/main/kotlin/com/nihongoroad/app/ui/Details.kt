package com.nihongoroad.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import com.nihongoroad.core.ReadingPages
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Grammar
import com.nihongoroad.core.Kanji
import com.nihongoroad.core.Kana
import com.nihongoroad.core.QuestionFactory
import com.nihongoroad.core.Reading
import com.nihongoroad.core.Vocab

val posLabel = mapOf(
    "n" to "명사", "vs" to "명사·する동사", "v1" to "1그룹 동사(5단)", "v2" to "2그룹 동사(1단)",
    "v3" to "3그룹 동사(불규칙)", "adj-i" to "い형용사", "adj-na" to "な형용사", "adv" to "부사",
    "pron" to "대명사", "conj" to "접속사", "int" to "감탄사", "exp" to "표현", "num" to "수사",
    "ctr" to "조수사", "suf" to "접미사", "pre" to "접두사",
)

/** 단어 뒷면/상세. */
@Composable
fun VocabBack(app: AppState, v: Vocab, head: Boolean = true) {
    Prefetch(app, v.id) { speakTextsOf(v).map { it to null } }
    if (head) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ReadingLine(v.r)
        Text(v.ko, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        posLabel[v.pos]?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (v.ex.isNotBlank()) {
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeakerIcon({ app.tts.speak(v.ex) })
                Text(v.ex, fontSize = 18.sp, modifier = Modifier.weight(1f))
            }
            Text(v.exr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v.exko)
        }
    }
    val content = app.content ?: return
    // 단어 안의 한자: 뜻과 음을 바로 보여 줌
    val kanji = remember(v.id) { content.kanjiIn(v.w) }
    if (kanji.isNotEmpty()) {
        InfoCard {
            Text("단어 속 한자", fontWeight = FontWeight.Bold)
            kanji.forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(k.k, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Column(Modifier.weight(1f)) {
                        Text(k.ko, fontWeight = FontWeight.SemiBold)
                        Text(
                            "음 " + k.on.joinToString("、").ifBlank { "-" } + " · 훈 " + k.kun.joinToString("、").ifBlank { "-" },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    WeakCard(app, v.id, kanji.map { it.k.first() }, exclude = v.id)
}

/**
 * 자주 틀리는 항목이면 알려 주고, 같은 한자가 들어간 단어(배운 것 먼저)를 같이 보여 줌.
 */
@Composable
private fun WeakCard(app: AppState, key: String, chars: List<Char>, exclude: String) {
    val content = app.content ?: return
    val lapses = app.card(key)?.lapses ?: 0
    if (lapses < com.nihongoroad.core.Sessions.WEAK_LAPSES) return
    val related = remember(key) {
        val all = chars.flatMap { content.vocabWith(it) }.filter { it.id != exclude }.distinctBy { it.id }
        (all.filter { app.card(it.id) != null } + all).distinctBy { it.id }.take(4)
    }
    InfoCard {
        Text("⚠ 자주 틀리는 항목이에요 (${lapses}번)", fontWeight = FontWeight.Bold, color = Brand.Wrong)
        if (related.isNotEmpty()) {
            Text("같은 한자가 들어간 단어와 묶어서 외워 보세요.", style = MaterialTheme.typography.bodySmall)
            related.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(w.w, fontSize = 17.sp)
                    Text(w.r, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(w.ko, modifier = Modifier.weight(1f), maxLines = 1)
                    PillButton("▶", Brand.Navy) { app.tts.speak(com.nihongoroad.app.wordSay(w.w, w.r)) }
                }
            }
        }
    }
}

@Composable
fun KanjiBack(app: AppState, k: Kanji) {
    Prefetch(app, k.id) { speakTextsOf(k).map { it to null } }
    // 일본어 읽기(음독·훈독)를 먼저 크게, 뜻은 그 아래. 한국 한자음은 참고로 작게.
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("음독", fontWeight = FontWeight.Bold, color = Brand.Kanji, fontSize = 14.sp)
            Text(k.on.joinToString("、").ifBlank { "-" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (k.on.isNotEmpty()) PillButton("▶", Brand.Navy) { app.tts.speak(Kana.toHiragana(k.on.joinToString("、"))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("훈독", fontWeight = FontWeight.Bold, color = Brand.Kanji, fontSize = 14.sp)
            Text(
                k.kun.joinToString("、") { QuestionFactory.kun(it) }.ifBlank { "-" },
                fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            if (k.kun.isNotEmpty()) PillButton("▶", Brand.Navy) { app.tts.speak(k.kun.joinToString("、") { it.trim('-').replace(".", "") }) }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(k.m.ifBlank { k.ko }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(
            listOfNotNull("한국 한자음 ${k.ko}", if (k.st > 0) "${k.st}획" else null).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (k.w.isNotEmpty()) {
        InfoCard {
            Text("이 한자가 들어간 말", fontWeight = FontWeight.Bold)
            k.w.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeakerIcon({ app.tts.speak(com.nihongoroad.app.wordSay(w.getOrElse(0) { "" }, w.getOrElse(1) { "" })) }, 30.dp)
                    Text(w.getOrElse(0) { "" }, fontSize = 18.sp)
                    Text(w.getOrElse(1) { "" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(w.getOrElse(2) { "" }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    // 이미 배운 단어 중 이 한자가 들어간 것: 한자를 아는 단어에 묶어 기억하게 함
    val content = app.content ?: return
    val learned = remember(k.id) {
        content.vocabWith(k.k.first()).filter { it.w != k.k && app.card(it.id) != null }.take(5)
    }
    if (learned.isNotEmpty()) {
        InfoCard {
            Text("내가 배운 단어 속 ${k.k}", fontWeight = FontWeight.Bold)
            learned.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeakerIcon({ app.tts.speak(com.nihongoroad.app.wordSay(w.w, w.r)) }, 30.dp)
                    Text(w.w, fontSize = 18.sp)
                    Text(w.r, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(w.ko, modifier = Modifier.weight(1f), maxLines = 1)
                }
            }
        }
    }
    WeakCard(app, k.id, listOf(k.k.first()), exclude = "")
}

@Composable
fun GrammarLesson(app: AppState, g: Grammar) {
    Prefetch(app, g.id) { speakTextsOf(g).map { it to null } }
    Text(g.p, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text(g.ko, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    if (g.form.isNotBlank()) InfoCard { Text("접속", fontWeight = FontWeight.Bold); Text(g.form) }
    Text(g.exp, lineHeight = 24.sp)
    HorizontalDivider()
    Text("예문", fontWeight = FontWeight.Bold)
    g.ex.forEach { e -> GrammarExample(app, e) }
}

/** 문법 설명만(예문 빼고). 한 쪽씩 넘기는 문법 공부의 첫 쪽. */
@Composable
fun GrammarExplain(app: AppState, g: Grammar) {
    Prefetch(app, g.id) { speakTextsOf(g).map { it to null } }
    Text(g.p, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text(g.ko, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    if (g.form.isNotBlank()) InfoCard { Text("접속", fontWeight = FontWeight.Bold); Text(g.form) }
    Text(g.exp, lineHeight = 24.sp)
}

/** 예문 하나: 문장 옆에 스피커. big이면 한 쪽에 크게. */
@Composable
fun GrammarExample(app: AppState, e: com.nihongoroad.core.Example, big: Boolean = false) {
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(e.jp, fontSize = if (big) 24.sp else 18.sp, lineHeight = if (big) 34.sp else 26.sp, modifier = Modifier.weight(1f))
            SpeakerIcon({ app.tts.speak(e.jp) }, if (big) 40.dp else 34.dp)
        }
        if (e.kana.isNotBlank() && e.kana != e.jp) {
            Text(e.kana, style = if (big) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(e.ko, fontSize = if (big) 17.sp else 14.sp)
    }
}

/** 독해 본문과 어휘. */
@Composable
fun ReadingBody(app: AppState, r: Reading, finishLabel: String? = null, onFinish: (() -> Unit)? = null) {
    // 본문을 한 쪽씩 보여 줌. 옆으로 밀거나 아래 버튼으로 넘김.
    val pages = remember(r.id) { ReadingPages.split(r.jp) }
    // 지금 쪽부터, 그다음 쪽들을 미리 만들어 둠
    var page by remember(r.id) { mutableIntStateOf(0) }
    Prefetch(app, r.id to page) { pages.drop(page).take(2).map { it.joinToString("") to null } }
    var showKo by remember(r.id) { mutableStateOf(false) }
    var showGloss by remember(r.id) { mutableStateOf(false) }
    val last = pages.lastIndex
    val p = palette()
    fun go(to: Int) {
        val t = to.coerceIn(0, last)
        if (t != page) { app.tts.stop(); page = t }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(r.t, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        // 이 쪽 듣기(문법 예문과 같은 스피커). 읽는 중이면 멈추기.
        SpeakerIcon({ if (app.tts.speaking) app.tts.stop() else app.tts.speak(pages[page].joinToString("")) }, 40.dp, stop = app.tts.speaking)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(if (showKo) "번역 숨기기" else "번역", Brand.Read) { showKo = !showKo }
        if (r.gl.isNotEmpty()) PillButton(if (showGloss) "어휘 숨기기" else "어휘", Brand.Read) { showGloss = !showGloss }
    }
    var drag by remember { mutableFloatStateOf(0f) }
    SurfaceCard(
        Modifier.fillMaxWidth().pointerInput(r.id, last) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { if (drag < -80f) go(page + 1) else if (drag > 80f) go(page - 1) },
            ) { _, dx -> drag += dx }
        },
    ) {
        AnimatedContent(page, transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
        }, label = "page") { i ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pages[i].forEach { TappableText(app, it, r.gl) }
            }
        }
    }
    // 학습 중(onFinish가 있을 때)에는 쪽 넘기기 버튼을 화면 아래에 고정
    val nav: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page > 0) TonalButton("‹ 이전", { go(page - 1) }, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            if (page < last) {
                PrimaryButton("다음 쪽 ›", { go(page + 1) }, Modifier.weight(1f), color = Brand.Read)
            } else if (onFinish != null) {
                PrimaryButton(finishLabel ?: "다음", { app.tts.stop(); onFinish() }, Modifier.weight(1f), color = Brand.Read)
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
    if (onFinish != null) PinnedBottom(nav) else if (pages.size > 1) nav()
    if (showGloss && r.gl.isNotEmpty()) ShowBelow {
        InfoCard {
            Text("어휘", fontWeight = FontWeight.Bold)
            r.gl.forEach { g -> Text("${g.getOrElse(0) { "" }}（${g.getOrElse(1) { "" }}）  ${g.getOrElse(2) { "" }}") }
        }
    }
    if (showKo) ShowBelow {
        InfoCard {
            Text("번역(전체)", fontWeight = FontWeight.Bold)
            r.ko.split("\n").filter { it.isNotBlank() }.forEach { Text(it) }
        }
    }
}
