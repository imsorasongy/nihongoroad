package com.nihongoroad.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.nihongoroad.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Dialogue
import com.nihongoroad.core.Grammar
import com.nihongoroad.core.Kana
import com.nihongoroad.core.Kanji
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Level
import com.nihongoroad.core.Reading
import com.nihongoroad.core.Vocab

private data class Row4(val key: String, val main: String, val sub: String, val ko: String, val item: Any)

/** 라이브러리에서 연 상세 화면. */
sealed interface Detail {
    /** list: 옆으로 밀어 넘길 목록(라이브러리에서 연 경우 그 목록). */
    data class V(val v: Vocab, val list: List<Vocab> = emptyList()) : Detail
    data class K(val k: Kanji, val list: List<Kanji> = emptyList()) : Detail
    data class G(val g: Grammar, val list: List<Grammar> = emptyList()) : Detail
    data class R(val r: Reading) : Detail
    data class D(val d: Dialogue) : Detail
    data object Book : Detail
    data object AllBadges : Detail
}

@Composable
fun LibraryScreen(app: AppState, pad: PaddingValues, onOpen: (Detail) -> Unit) {
    val content = app.content ?: return
    val v = app.version
    val p = palette()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var level by rememberSaveable { mutableStateOf(app.settings.level) }
    var query by rememberSaveable { mutableStateOf("") }

    val all = remember(tab, level, v) {
        val c = content[level]
        when (tab) {
            0 -> c.vocab.map { Row4(it.id, it.w, if (it.w != it.r) it.r else "", it.ko, it) }
            1 -> c.kanji.map { Row4(it.id, it.k, (it.on + it.kun).take(3).joinToString("、"), it.ko, it) }
            2 -> c.grammar.map { Row4(Keys.grammar(it.id), it.p, "${it.u}과", it.ko, it) }
            3 -> c.reading.map { Row4(Keys.reading(it.id), it.t, "", "${it.qs.size}문제", it) }
            else -> c.dialogue.map { Row4(Keys.dialogue(it.id), it.t, it.sp.joinToString(" · ") { s -> s.ko }, it.ln.first().jp, it) }
        }
    }
    val rows = remember(all, query) {
        val q = query.trim()
        if (q.isEmpty()) all else {
            val hq = Kana.toHiragana(q)
            all.filter { it.main.contains(q) || it.sub.contains(hq) || it.ko.contains(q) || it.main.contains(hq) }
        }
    }
    val learnedCount = remember(all, v) { all.count { status(app, it.key) in setOf("익힘", "탄탄", "읽음", "연습함") } }
    val studying = remember(all, v) { all.count { status(app, it.key) == "학습 중" } }

    // 위(제목·찾기·레벨·그림 칸)는 고정, 아래 목록만 스크롤
    Column(Modifier.fillMaxSize().nightBg().padding(pad)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("라이브러리", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("일본어, 읽기, 한국어 뜻으로 찾기") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.card, focusedContainerColor = p.card, unfocusedBorderColor = p.line),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentRow(Level.entries.map { it.label }, level.ordinal, { level = Level.entries[it] })
                // 그림 칸: 단어·한자·문법·독해·대화·내 단어장 (그림과 이름만)
                val tiles = listOf(
                    "단어" to R.drawable.ic_vocab, "한자" to R.drawable.ic_kanji, "문법" to R.drawable.ic_grammar,
                    "독해" to R.drawable.ic_read, "대화" to R.drawable.ic_dialogue, "내 단어장" to R.drawable.ic_review,
                )
                tiles.chunked(3).forEachIndexed { ri, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { ci, (name, icon) ->
                            val i = ri * 3 + ci
                            val on = i == tab
                            var m = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(p.card)
                            if (on) m = m.border(1.5.dp, Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura)), RoundedCornerShape(16.dp))
                            Column(
                                m.clickable { if (i == 5) onOpen(Detail.Book) else tab = i }.padding(top = 7.dp, bottom = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Image(painterResource(icon), null, Modifier.size(42.dp))
                                Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else p.ink)
                            }
                        }
                    }
                }
                Text(
                    if (tab == 3) "${rows.size}편 · 읽음 $learnedCount" else if (tab == 4) "${rows.size}개 · 연습함 $learnedCount" else "${rows.size}개 · 익힘 $learnedCount · 학습 중 $studying",
                    fontSize = 12.sp, color = p.sub, modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(rows, key = { it.key }) { r ->
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(p.card).clickable {
                    onOpen(
                        when (val x = r.item) {
                            is Vocab -> Detail.V(x, rows.mapNotNull { it.item as? Vocab })
                            is Kanji -> Detail.K(x, rows.mapNotNull { it.item as? Kanji })
                            is Grammar -> Detail.G(x, rows.mapNotNull { it.item as? Grammar })
                            is Reading -> Detail.R(x)
                            else -> Detail.D(x as Dialogue)
                        }
                    )
                }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.main, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.sub.isNotBlank()) Text(r.sub, fontSize = 12.sp, color = p.sub)
                }
                Text(r.ko, fontSize = 14.sp, color = p.ink, modifier = Modifier.weight(1.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusTag(status(app, r.key))
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.line)
        }
        }
    }
}

@Composable
private fun StatusTag(s: String) {
    if (s.isEmpty()) return
    val (bg, fg) = when (s) {
        "탄탄" -> Color(0xFF8E9BFF).copy(alpha = 0.16f) to Color(0xFF8E9BFF)
        "익힘", "읽음", "연습함" -> Brand.Right.copy(alpha = 0.12f) to Brand.Right
        else -> Brand.Lantern.copy(alpha = 0.14f) to Brand.Lantern
    }
    Text(s, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = fg,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp))
}

private fun status(app: AppState, key: String): String {
    if (key.startsWith("r:")) return if (app.isReadingDone(key.removePrefix("r:"))) "읽음" else ""
    if (key.startsWith("d:")) return if (app.isDialogueDone(key.removePrefix("d:"))) "연습함" else ""
    val c = app.card(key) ?: return ""
    return when {
        c.mature -> "탄탄"
        c.learned -> "익힘"
        else -> "학습 중"
    }
}

/** 단어·한자·문법은 옆으로 밀면 목록의 앞뒤 항목으로 넘어감. */
@Composable
fun DetailScreen(app: AppState, d: Detail, onClose: () -> Unit) {
    val items: List<Detail> = remember(d) {
        when (d) {
            is Detail.V -> d.list.map { Detail.V(it) }
            is Detail.K -> d.list.map { Detail.K(it) }
            is Detail.G -> d.list.map { Detail.G(it) }
            else -> emptyList()
        }
    }
    val start = remember(d) {
        when (d) {
            is Detail.V -> d.list.indexOf(d.v)
            is Detail.K -> d.list.indexOf(d.k)
            is Detail.G -> d.list.indexOf(d.g)
            else -> -1
        }
    }
    if (items.size < 2 || start < 0) { DetailPage(app, d, onClose, null); return }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = start) { items.size }
    LaunchedEffect(pager.currentPage) { app.tts.stop() }
    // 옆으로 넘길 다음 몇 개도 미리 만들어 둠
    Prefetch(app, pager.currentPage) {
        (pager.currentPage + 1..(pager.currentPage + 3).coerceAtMost(items.lastIndex)).flatMap { i ->
            when (val x = items[i]) { is Detail.V -> speakTextsOf(x.v); is Detail.K -> speakTextsOf(x.k); is Detail.G -> speakTextsOf(x.g); else -> emptyList() }
        }.map { it to null }
    }
    androidx.compose.foundation.pager.HorizontalPager(pager, key = { it }) { i ->
        DetailPage(app, items[i], onClose, null)
    }
}

@Composable
private fun DetailPage(app: AppState, d: Detail, onClose: () -> Unit, count: String?) {
    val title = when (d) {
        is Detail.V -> "단어"
        is Detail.K -> "한자"
        is Detail.G -> "문법"
        is Detail.R -> "독해"
        is Detail.D -> "대화"
        else -> ""
    }
    val star: (@Composable () -> Unit)? = when (d) {
        is Detail.K -> { { StarButton(app, d.k.id) } }
        else -> null
    }
    SessionScaffold(app, title, null, onClose, count = count, actions = star) {
        when (d) {
            is Detail.V -> {
                // 단어 카드와 같은 모양: 그림 / 읽기 / 스피커·단어·별표 / 뜻
                val say = com.nihongoroad.app.wordSay(d.v.w, d.v.r)
                androidx.compose.runtime.LaunchedEffect(d.v.id) { app.voicevox.warm(say) }
                PicWordHead(d.v.id, d.v.w, d.v.r, d.v.ko, { app.tts.speak(say) }) { StarButton(app, d.v.id) }
                VocabBack(app, d.v, head = false)
            }
            is Detail.K -> { BigText(d.k.k); KanjiBack(app, d.k) }
            is Detail.G -> GrammarLesson(app, d.g)
            is Detail.R -> ReadingBody(app, d.r)
            is Detail.D -> DialogueDetail(app, d.d)
            else -> {}
        }
        app.content?.levelOf(
            when (d) {
                is Detail.V -> d.v.id
                is Detail.K -> d.k.id
                is Detail.G -> Keys.grammar(d.g.id)
                is Detail.R -> Keys.reading(d.r.id)
                is Detail.D -> Keys.dialogue(d.d.id)
                else -> ""
            }
        )?.let { lv: Level -> Text("JLPT ${lv.label}", style = MaterialTheme.typography.labelMedium) }
    }
}
