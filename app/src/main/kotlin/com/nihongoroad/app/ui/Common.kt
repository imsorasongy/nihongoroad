@file:OptIn(ExperimentalMaterial3Api::class)

package com.nihongoroad.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Kana
import com.nihongoroad.core.Question

/** 학습 화면 틀: 위에 제목, 진행 막대, 닫기. 머문 시간을 공부 시간으로 기록. */
@Composable
fun SessionScaffold(
    app: AppState,
    title: String,
    progress: Float?,
    onClose: () -> Unit,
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "닫기") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (progress != null) {
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SpeakButton(app: AppState, text: String, label: String = "듣기") {
    OutlinedButton(onClick = { app.tts.speak(text) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(4.dp))
        Text(label)
    }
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
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun BigText(text: String) {
    val size = when {
        text.length <= 4 -> 56
        text.length <= 10 -> 36
        else -> 24
    }
    Text(
        text,
        fontSize = size.sp,
        lineHeight = (size * 1.3f).sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 객관식 문제 하나. 고르면 정답/오답을 보여 주고 '다음'을 누르면 onNext(맞았는지).
 */
@Composable
fun QuestionView(app: AppState, q: Question, onNext: (Boolean) -> Unit) {
    var chosen by remember(q) { mutableStateOf<Int?>(null) }
    val audio = q.audio
    LaunchedEffect(q) { audio?.let { app.tts.speak(it) } }

    if (audio != null) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Button(onClick = { app.tts.speak(audio) }, modifier = Modifier.height(64.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("다시 듣기", fontSize = 18.sp)
            }
        }
        if (!app.tts.ready) {
            Text(
                "일본어 음성을 쓸 수 없어요. 들려줄 문장은 이거예요.\n$audio",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    if (q.prompt.isNotBlank()) BigText(q.prompt)
    if (q.sub.isNotBlank()) {
        Text(q.sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(4.dp))
    q.options.forEachIndexed { i, opt ->
        val c = chosen
        val color = when {
            c == null -> MaterialTheme.colorScheme.outline
            i == q.answer -> Good
            i == c -> Bad
            else -> MaterialTheme.colorScheme.outlineVariant
        }
        OutlinedButton(
            onClick = { if (chosen == null) chosen = i },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(if (c != null && (i == q.answer || i == c)) 2.dp else 1.dp, color),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (c != null && i == q.answer) Good else if (c == i) Bad else MaterialTheme.colorScheme.onSurface,
            ),
        ) { Text(opt, fontSize = 17.sp, modifier = Modifier.padding(vertical = 6.dp), textAlign = TextAlign.Center) }
    }
    val c = chosen
    if (c != null) {
        val ok = c == q.answer
        Text(if (ok) "정답이에요" else "아쉬워요. 정답은 「${q.options[q.answer]}」", color = if (ok) Good else Bad, fontWeight = FontWeight.Bold)
        if (q.explain.isNotBlank()) InfoCard { Text(q.explain) }
        if (audio != null && q.explain.isBlank()) Text(audio)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (audio != null) SpeakButton(app, audio)
            Button(onClick = { onNext(ok) }, modifier = Modifier.weight(1f)) { Text("다음") }
        }
    }
}

@Composable
fun DoneView(title: String, lines: List<String>, onClose: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Text("おつかれさま！", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    lines.forEach { Text(it, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    Spacer(Modifier.height(12.dp))
    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("돌아가기") }
}

/** 화면 상태를 회전에도 유지하고 싶을 때 쓰는 간단한 정수 상태. */
@Composable
fun rememberIndex(key: Any?): androidx.compose.runtime.MutableIntState =
    rememberSaveable(key) { androidx.compose.runtime.mutableIntStateOf(0) }
