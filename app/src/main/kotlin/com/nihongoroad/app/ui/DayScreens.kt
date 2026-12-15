package com.nihongoroad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Content
import com.nihongoroad.core.DayPack
import com.nihongoroad.core.DayStep
import com.nihongoroad.core.Days
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Progress
import com.nihongoroad.core.SourceLine

/**
 * 오늘 글에서 그 말이 나온 문장. f 부분을 색으로 표시하고(단어는 밑줄, 문법은 칠함) 해석을 붙임.
 * 누르면 문장을 읽어 줌.
 */
@Composable
fun SourceCard(app: AppState, src: SourceLine, f: String, color: Color) {
    val pal = palette()
    val content = app.content
    val who = if (src.fromDialogue) {
        val d = app.dayPack()?.let { content?.dialogue(it.d) }
        "오늘 대화에서" + (src.speaker?.let { s -> d?.sp?.getOrNull(s)?.ko?.let { " · $it" } } ?: "")
    } else "오늘 독해에서"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF161A38)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeakerIcon({ app.tts.speak(src.text) })
            Text(who, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8E9BFF))
        }
        val at = src.text.indexOf(f)
        Text(
            buildAnnotatedString {
                if (at < 0) append(src.text) else {
                    append(src.text.substring(0, at))
                    val st = if (color == Brand.Grammar) SpanStyle(color = color, fontWeight = FontWeight.Bold, background = color.copy(alpha = 0.16f))
                    else SpanStyle(color = Color(0xFF9DBBFF), fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
                    withStyle(st) { append(f) }
                    append(src.text.substring(at + f.length))
                }
            },
            fontSize = 17.sp, lineHeight = 25.sp, color = pal.ink,
        )
        if (src.ko.isNotBlank()) Text(src.ko, fontSize = 12.5.sp, color = pal.sub)
    }
}

/** 하루 단계마다 열 학습 화면. 할 것이 없으면 null(그 단계는 마친 것으로 침). */
object DayPlanUi {
    // 하루 새 단어 수는 고정(공부 시간 설정은 없앰)
    fun wordLimit(@Suppress("UNUSED_PARAMETER") minutes: Int) = 15

    fun session(app: AppState, content: Content, pack: DayPack, step: DayStep, progress: Progress, reviews: List<String>): Session? = when (step) {
        DayStep.REVIEW -> reviews.takeIf { it.isNotEmpty() }?.let { Session.Cards("복습", it, DayStep.REVIEW) }
        DayStep.DIALOGUE -> Session.DialogueS(pack.d, DayStep.DIALOGUE, mode = 1)
        DayStep.READING -> Session.ReadingS(pack.r, DayStep.READING)
        DayStep.GRAMMAR -> {
            val list = Days.grammar(content, pack, progress)
            list.takeIf { it.isNotEmpty() }?.let { gs ->
                Session.GrammarNew(
                    gs.map { it.id }, DayStep.GRAMMAR,
                    gs.mapNotNull { g -> Days.source(content, pack, g.f, g.`in`)?.let { g.id to (it to g.f) } }.toMap(),
                )
            }
        }
        DayStep.WORDS -> {
            val ws = Days.newWords(content, pack, progress, wordLimit(app.settings.minutes))
            ws.takeIf { it.isNotEmpty() }?.let {
                Session.Cards(
                    "단어", ws.map { w -> w.id }, DayStep.WORDS,
                    ws.mapNotNull { w -> Days.source(content, pack, w.f, w.`in`)?.let { w.id to (it to w.f) } }.toMap(),
                )
            }
        }
        DayStep.SPEAK -> Session.DialogueS(pack.d, DayStep.SPEAK, mode = 2)
        DayStep.REREAD -> Session.ReadingS(pack.r, DayStep.REREAD, again = true)
        DayStep.EXTRA -> Days.extraWords(content, app.settings.level, progress, 10)
            .takeIf { it.isNotEmpty() }?.let { Session.Cards("추가 단어", it.map { v -> v.id }, DayStep.EXTRA) }
    }

    @Suppress("unused")
    private fun keyOf(id: String) = Keys.grammar(id)
}
