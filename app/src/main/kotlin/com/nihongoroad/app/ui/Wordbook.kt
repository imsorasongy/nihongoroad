package com.nihongoroad.app.ui

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Kana
import com.nihongoroad.core.Romaji
import com.nihongoroad.core.Sessions
import com.nihongoroad.core.Vocab
import com.nihongoroad.core.WordFinder

// ───── 글 속 낱말 누르기 ─────

/** 앱 전체에서 하나만 만드는 낱말 찾기(단어 목록이 커서). */
private var finderCache: Pair<Any, WordFinder>? = null
private fun finder(app: AppState): WordFinder? {
    val c = app.content ?: return null
    finderCache?.let { if (it.first === c) return it.second }
    return WordFinder(c).also { finderCache = c to it }
}

/**
 * 낱말을 누를 수 있는 일본어 글. 누르면 뜻 팝업이 뜸.
 * glosses: 독해 본문의 어휘 목록([단어, 읽기, 뜻]).
 */
@Composable
fun TappableText(
    app: AppState, text: String, glosses: List<List<String>> = emptyList(),
    fontSize: TextUnit = 18.sp, lineHeight: TextUnit = 30.sp, color: Color = palette().ink,
) {
    var open by remember { mutableStateOf<WordFinder.Hit?>(null) }
    val annotated: AnnotatedString = remember(text, glosses) {
        val hits = finder(app)?.find(text, glosses).orEmpty()
        buildAnnotatedString {
            var i = 0
            for (h in hits) {
                if (h.start > i) append(text.substring(i, h.start))
                withLink(LinkAnnotation.Clickable("w${h.start}") { open = h }) {
                    // 독해 어휘 목록에 있는 단어는 밑줄로 표시(누르면 뜻이 나온다는 걸 알 수 있게)
                    if (h.gloss != null) withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(text.substring(h.start, h.end)) }
                    else append(text.substring(h.start, h.end))
                }
                i = h.end
            }
            if (i < text.length) append(text.substring(i))
        }
    }
    Text(annotated, fontSize = fontSize, lineHeight = lineHeight, color = color)
    open?.let { WordPopup(app, it) { open = null } }
}

/** 낱말 뜻 팝업: 단어, 읽기, 뜻, 품사·레벨, 한자 음훈, 듣기, 복습에 넣기, 단어장. */
@Composable
fun WordPopup(app: AppState, hit: WordFinder.Hit, onClose: () -> Unit) {
    val content = app.content ?: return
    val p = palette()
    val v = hit.vocab
    val k = hit.kanji
    val g = hit.gloss
    val word = v?.w ?: g?.getOrNull(0) ?: k?.k ?: return
    val reading = v?.r ?: g?.getOrNull(1) ?: k?.let { (it.on + it.kun.map { s -> s.replace(".", "") }).take(3).joinToString("、") } ?: ""
    val meaning = g?.getOrNull(2)?.takeIf { it.isNotBlank() } ?: v?.ko ?: k?.let { it.m.ifBlank { it.ko } } ?: ""
    val key = v?.id ?: k?.id
    val v0 = app.version
    var added by remember { mutableStateOf(false) }
    val say = if (reading.isNotBlank() && k == null) com.nihongoroad.app.wordSay(word, reading) else word
    // 팝업이 열리자마자 이 단어 소리부터 만들어 둠(스피커를 누르면 바로 나오게)
    LaunchedEffect(say) { app.voicevox.warm(say) }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(word, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = p.ink)
                    if (reading.isNotBlank() && reading != word) Text(reading, fontSize = 15.sp, color = p.sub, modifier = Modifier.padding(bottom = 5.dp))
                }
                SpeakerIcon({ app.tts.speak(say) }, 40.dp)
            }
            Text(meaning, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
            val tags = listOfNotNull(
                v?.pos?.let { posLabel[it] },
                key?.let { content.levelOf(it)?.label?.let { l -> "JLPT $l" } },
                if (k != null) "한자" else null,
            )
            if (tags.isNotEmpty()) Text(tags.joinToString(" · "), fontSize = 12.sp, color = p.sub)
            val kanji = remember(word) { content.kanjiIn(word) }
            if (kanji.isNotEmpty()) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.chip).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                kanji.forEach { kj -> Text("${kj.k}  ${kj.ko}", fontSize = 14.sp, color = p.ink) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val inReview = key != null && app.card(key) != null
                PillButton(if (added) "✓ 복습에 넣음" else if (inReview) "복습 중" else "+ 복습에 넣기", Brand.Right) {
                    if (added || inReview) return@PillButton
                    if (key != null) app.addToReview(key) else app.addMyWord(word, reading, meaning)
                    added = true
                }
                // 앱 단어 목록에 없는 단어도 내 단어로 만들어 단어장에 넣음
                var mine by remember(word) { mutableStateOf<String?>(null) }
                val sk = key ?: mine ?: app.myWords.firstOrNull { it.w == word.trim() }?.id
                val on = sk != null && app.isStarred(sk)
                PillButton(if (on) "★ 단어장" else "☆ 단어장", Color(0xFFB7860B)) {
                    val id = sk ?: app.addMyWord(word, reading, meaning).also { mine = it }
                    app.toggleStar(id)
                }
            }
        }
    }
}

// ───── 로마자로 쳐도 가나로 바뀌는 칸 ─────

@Composable
fun KanaField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, big: Boolean = false) {
    var tf by remember { mutableStateOf(TextFieldValue(value)) }
    if (tf.text != value) tf = TextFieldValue(value, TextRange(value.length))
    val p = palette()
    OutlinedTextField(
        value = tf,
        onValueChange = { n ->
            val k = Romaji.toKana(n.text)
            tf = if (k == n.text) n else TextFieldValue(k, TextRange(k.length))
            onChange(k)
        },
        label = { Text(label) }, singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = if (big) 22.sp else 16.sp, color = p.ink),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.card, focusedContainerColor = p.card),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun PlainField(value: String, onChange: (String) -> Unit, label: String) {
    val p = palette()
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.card, focusedContainerColor = p.card),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 내 단어 추가 창. */
@Composable
fun AddWordDialog(app: AppState, onClose: () -> Unit) {
    var w by remember { mutableStateOf("") }
    var r by remember { mutableStateOf("") }
    var ko by remember { mutableStateOf("") }
    var ex by remember { mutableStateOf("") }
    val p = palette()
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.card).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("내 단어 추가", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
            PlainField(w, { w = it }, "일본어")
            KanaField(r, { r = it }, "읽기 (로마자로 쳐도 돼요)")
            PlainField(ko, { ko = it }, "뜻")
            PlainField(ex, { ex = it }, "예문 (없어도 돼요)")
            val ok = w.isNotBlank() && ko.isNotBlank()
            PrimaryButton("추가하고 복습에 넣기", {
                app.addMyWord(w, Romaji.finish(r).ifBlank { w }, ko, ex)
                onClose()
            }, Modifier.fillMaxWidth(), enabled = ok)
        }
    }
}

// ───── 내 단어장 화면 ─────

private class BookRow(val key: String, val main: String, val sub: String, val ko: String)

@Composable
fun WordbookScreen(app: AppState, onClose: () -> Unit, onOpen: (Detail) -> Unit, onStart: (Session) -> Unit) {
    val content = app.content ?: return
    val v = app.version
    val p = palette()
    var tab by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    fun rowOf(key: String): BookRow? {
        content.vocab(key)?.let { return BookRow(key, it.w, if (it.r != it.w) it.r else "", it.ko) }
        content.kanji(key)?.let { return BookRow(key, it.k, (it.on + it.kun).take(2).joinToString("、"), it.ko) }
        return null
    }
    val starred = remember(v) { app.starred().mapNotNull { rowOf(it) } }
    val mine = remember(v) { app.myWords.map { BookRow(it.id, it.w, if (it.r != it.w) it.r else "", it.ko) } }
    val weak = remember(v) { Sessions.weak(app.progress(), 100).mapNotNull { rowOf(it.key) } }
    val rows = when (tab) { 0 -> starred; 1 -> mine; else -> weak }
    SessionScaffold(app, "내 단어장", null, onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("별표 ${starred.size}", "내 단어 ${mine.size}", "자주 틀림 ${weak.size}").forEachIndexed { i, t ->
                val on = tab == i
                Text(
                    t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else p.sub,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Brand.Navy else p.chip).clickable { tab = i }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        if (rows.isEmpty()) {
            Text(
                when (tab) {
                    0 -> "단어 화면이나 글 속 낱말 팝업에서 ☆를 누르면 여기에 모여요."
                    1 -> "아래 ＋ 버튼으로 나만의 단어를 넣어 보세요."
                    else -> "자주 틀리는 단어가 아직 없어요."
                },
                fontSize = 14.sp, color = p.sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
            )
        }
        SurfaceCard(padding = 4.dp) {
            rows.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        content.vocab(r.key)?.let { onOpen(Detail.V(it)) } ?: content.kanji(r.key)?.let { onOpen(Detail.K(it)) }
                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.main, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink, maxLines = 1)
                        if (r.sub.isNotBlank()) Text(r.sub, fontSize = 12.sp, color = p.sub)
                    }
                    Text(r.ko, fontSize = 14.sp, color = p.ink, modifier = Modifier.weight(1.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (tab == 1) {
                        Text("✕", color = p.sub, modifier = Modifier.clickable { app.deleteMyWord(r.key) }.padding(6.dp))
                    } else {
                        val on = app.isStarred(r.key)
                        Text(if (on) "★" else "☆", fontSize = 20.sp, color = Color(0xFFE0A100), modifier = Modifier.clickable { app.toggleStar(r.key) }.padding(4.dp))
                    }
                }
            }
        }
        PinnedBottom {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(
                    "단어장만 복습하기 (${rows.size})", { onStart(Session.Cards("단어장", rows.map { it.key })) },
                    Modifier.weight(1f), enabled = rows.isNotEmpty(),
                )
                Box(
                    Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(Brand.Vermilion).clickable { adding = true },
                    contentAlignment = Alignment.Center,
                ) { Text("＋", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (adding) AddWordDialog(app) { adding = false; tab = 1 }
}

/** 단어 상세 위의 별표 버튼. */
@Composable
fun StarButton(app: AppState, key: String) {
    app.version
    val on = app.isStarred(key)
    Text(
        if (on) "★" else "☆", fontSize = 24.sp, color = Color(0xFFE0A100),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { app.toggleStar(key) }.padding(6.dp),
    )
}

/** 입력식 답 비교: 가나로 맞춰서 비교. */
fun sameKana(a: String, b: String): Boolean {
    fun n(s: String) = Kana.toHiragana(Romaji.finish(s.trim())).filter { it != ' ' && it != '　' && it != '～' && it != '~' && it != '・' }
    return n(a).isNotEmpty() && n(a) == n(b)
}

/** 입력식으로 낼 수 있는 문제면 맞는 답(가나)들을, 아니면 null. */
fun typingAnswers(app: AppState, right: String, key: String): List<String>? {
    // 단어·한자 문제만(독해·대화·문법 문제는 객관식 그대로)
    if (!(key.startsWith("v:") || key.startsWith("k:") || key.startsWith("u:"))) return null
    val isKana = right.isNotBlank() && right.all { Kana.isKana(it) || it in "～・ " }
    val v: Vocab? = app.content?.vocab(key)
    return when {
        isKana -> listOf(right)
        v != null && v.w == right -> listOf(v.r)
        else -> null
    }
}
