package com.nihongoroad.app.ui

import androidx.compose.foundation.layout.Arrangement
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
fun VocabBack(app: AppState, v: Vocab) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ReadingLine(v.r)
        Text(v.ko, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        posLabel[v.pos]?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        SpeakButton(app, v.r)
    }
    if (v.ex.isNotBlank()) {
        InfoCard {
            Text(v.ex, fontSize = 18.sp)
            Text(v.exr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v.exko)
            SpeakButton(app, v.ex, "예문 듣기")
        }
    }
}

@Composable
fun KanjiBack(app: AppState, k: Kanji) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(k.ko, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(k.m, textAlign = TextAlign.Center)
        if (k.st > 0) Text("${k.st}획", style = MaterialTheme.typography.labelMedium)
    }
    InfoCard {
        Text("음독  " + k.on.joinToString("、").ifBlank { "-" })
        Text("훈독  " + k.kun.joinToString("、").ifBlank { "-" })
    }
    if (k.w.isNotEmpty()) {
        InfoCard {
            Text("이 한자가 들어간 말", fontWeight = FontWeight.Bold)
            k.w.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(w.getOrElse(0) { "" }, fontSize = 18.sp)
                    Text(w.getOrElse(1) { "" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(w.getOrElse(2) { "" }, modifier = Modifier.weight(1f))
                    TextButton(onClick = { app.tts.speak(w.getOrElse(1) { "" }) }) { Text("듣기") }
                }
            }
        }
    }
}

@Composable
fun GrammarLesson(app: AppState, g: Grammar) {
    Text(g.p, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text(g.ko, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    if (g.form.isNotBlank()) InfoCard { Text("접속", fontWeight = FontWeight.Bold); Text(g.form) }
    Text(g.exp, lineHeight = 24.sp)
    HorizontalDivider()
    Text("예문", fontWeight = FontWeight.Bold)
    g.ex.forEach { e ->
        InfoCard {
            Text(e.jp, fontSize = 18.sp)
            if (e.kana.isNotBlank() && e.kana != e.jp) {
                Text(e.kana, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(e.ko)
            SpeakButton(app, e.jp)
        }
    }
}

/** 독해 본문과 어휘. */
@Composable
fun ReadingBody(app: AppState, r: Reading) {
    var showKo by remember(r.id) { mutableStateOf(false) }
    Text(r.t, style = MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpeakButton(app, r.jp, "본문 듣기")
        TextButton(onClick = { showKo = !showKo }) { Text(if (showKo) "번역 숨기기" else "번역 보기") }
    }
    r.jp.split("\n").filter { it.isNotBlank() }.forEach {
        Text(it, fontSize = 18.sp, lineHeight = 30.sp)
    }
    if (r.gl.isNotEmpty()) {
        InfoCard {
            Text("어휘", fontWeight = FontWeight.Bold)
            r.gl.forEach { g -> Text("${g.getOrElse(0) { "" }}（${g.getOrElse(1) { "" }}）  ${g.getOrElse(2) { "" }}") }
        }
    }
    if (showKo) InfoCard { r.ko.split("\n").filter { it.isNotBlank() }.forEach { Text(it) } }
}
