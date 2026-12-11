package com.nihongoroad.app.ui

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
    data class V(val v: Vocab) : Detail
    data class K(val k: Kanji) : Detail
    data class G(val g: Grammar) : Detail
    data class R(val r: Reading) : Detail
    data class D(val d: Dialogue) : Detail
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

    LazyColumn(Modifier.fillMaxSize().background(p.bg).padding(pad), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("라이브러리", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))
                // 단어·한자·문법·독해 탭
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.track).padding(4.dp)) {
                    listOf("단어", "한자", "문법", "독해", "대화").forEachIndexed { i, t ->
                        val on = tab == i
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) p.card else Color.Transparent)
                                .clickable { tab = i }.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) p.ink else p.sub) }
                    }
                }
                SegmentRow(Level.entries.map { it.label }, level.ordinal, { level = Level.entries[it] })
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("일본어, 읽기, 한국어 뜻으로 찾기") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.card, focusedContainerColor = p.card, unfocusedBorderColor = p.line),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (tab == 3) "${rows.size}편 · 읽음 $learnedCount" else if (tab == 4) "${rows.size}개 · 연습함 $learnedCount" else "${rows.size}개 · 익힘 $learnedCount · 학습 중 $studying",
                    fontSize = 12.sp, color = p.sub, modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
        items(rows, key = { it.key }) { r ->
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(p.card).clickable {
                    onOpen(
                        when (val x = r.item) {
                            is Vocab -> Detail.V(x)
                            is Kanji -> Detail.K(x)
                            is Grammar -> Detail.G(x)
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

@Composable
private fun StatusTag(s: String) {
    if (s.isEmpty()) return
    val (bg, fg) = when (s) {
        "탄탄" -> Brand.Navy.copy(alpha = 0.11f) to Brand.Navy
        "익힘", "읽음", "연습함" -> Brand.Right.copy(alpha = 0.12f) to Brand.Right
        else -> Color(0xFF5B6475).copy(alpha = 0.12f) to Color(0xFF5B6475)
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

@Composable
fun DetailScreen(app: AppState, d: Detail, onClose: () -> Unit) {
    val title = when (d) {
        is Detail.V -> "단어"
        is Detail.K -> "한자"
        is Detail.G -> "문법"
        is Detail.R -> "독해"
        is Detail.D -> "대화"
    }
    SessionScaffold(app, title, null, onClose) {
        when (d) {
            is Detail.V -> { BigText(d.v.w); VocabBack(app, d.v) }
            is Detail.K -> { BigText(d.k.k); KanjiBack(app, d.k) }
            is Detail.G -> GrammarLesson(app, d.g)
            is Detail.R -> ReadingBody(app, d.r)
            is Detail.D -> DialogueDetail(app, d.d)
        }
        app.content?.levelOf(
            when (d) {
                is Detail.V -> d.v.id
                is Detail.K -> d.k.id
                is Detail.G -> Keys.grammar(d.g.id)
                is Detail.R -> Keys.reading(d.r.id)
                is Detail.D -> Keys.dialogue(d.d.id)
            }
        )?.let { lv: Level -> Text("JLPT ${lv.label}", style = MaterialTheme.typography.labelMedium) }
    }
}
