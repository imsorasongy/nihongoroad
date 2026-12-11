package com.nihongoroad.app.ui

import androidx.compose.foundation.clickable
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
}

@Composable
fun LibraryScreen(app: AppState, pad: PaddingValues, onOpen: (Detail) -> Unit) {
    val content = app.content ?: return
    val v = app.version
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var level by rememberSaveable { mutableStateOf(app.settings.level) }
    var query by rememberSaveable { mutableStateOf("") }

    val rows = remember(tab, level, query, v) {
        val c = content[level]
        val list: List<Row4> = when (tab) {
            0 -> c.vocab.map { Row4(it.id, it.w, if (it.w != it.r) it.r else "", it.ko, it) }
            1 -> c.kanji.map { Row4(it.id, it.k, (it.on + it.kun).take(3).joinToString("、"), it.ko, it) }
            2 -> c.grammar.map { Row4(Keys.grammar(it.id), it.p, "${it.u}과", it.ko, it) }
            else -> c.reading.map { Row4(Keys.reading(it.id), it.t, "", "${it.qs.size}문제", it) }
        }
        val q = query.trim()
        if (q.isEmpty()) list else {
            val hq = Kana.toHiragana(q)
            list.filter { it.main.contains(q) || it.sub.contains(hq) || it.ko.contains(q) || it.main.contains(hq) }
        }
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        TabRow(selectedTabIndex = tab) {
            listOf("단어", "한자", "문법", "독해").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LevelChips(level) { level = it }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text("검색 (일본어, 읽기, 한국어 뜻)") }, modifier = Modifier.fillMaxWidth(),
            )
            Text("${rows.size}개", style = MaterialTheme.typography.labelMedium)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.key }) { r ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onOpen(
                            when (val x = r.item) {
                                is Vocab -> Detail.V(x)
                                is Kanji -> Detail.K(x)
                                is Grammar -> Detail.G(x)
                                else -> Detail.R(x as Reading)
                            }
                        )
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.main, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (r.sub.isNotBlank()) Text(r.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(r.ko, modifier = Modifier.weight(1.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(status(app, r.key), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
            }
        }
    }
}

private fun status(app: AppState, key: String): String {
    if (key.startsWith("r:")) return if (app.isReadingDone(key.removePrefix("r:"))) "읽음" else ""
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
    }
    SessionScaffold(app, title, null, onClose) {
        when (d) {
            is Detail.V -> { BigText(d.v.w); VocabBack(app, d.v) }
            is Detail.K -> { BigText(d.k.k); KanjiBack(app, d.k) }
            is Detail.G -> GrammarLesson(app, d.g)
            is Detail.R -> ReadingBody(app, d.r)
        }
        app.content?.levelOf(
            when (d) {
                is Detail.V -> d.v.id
                is Detail.K -> d.k.id
                is Detail.G -> Keys.grammar(d.g.id)
                is Detail.R -> Keys.reading(d.r.id)
            }
        )?.let { lv: Level -> Text("JLPT ${lv.label}", style = MaterialTheme.typography.labelMedium) }
    }
}
