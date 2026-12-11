package com.nihongoroad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.app.R
import com.nihongoroad.core.ItemKind
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Planner
import com.nihongoroad.core.Sessions
import kotlin.random.Random
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 홈 화면 색. 영역마다 색 하나. */
private object HomeColors {
    val Navy = Color(0xFF3B47B0)
    val Vermilion = Color(0xFFE0482A)
    val Review = Navy
    val Vocab = Color(0xFF2563EB)
    val Kanji = Color(0xFF7C3AED)
    val Grammar = Color(0xFFB45309)
    val Listen = Color(0xFF0D9488)
    val Speak = Color(0xFFEA580C)
    val Read = Color(0xFF475569)
    val Dialogue = Color(0xFFDB2777)
}

private class HomePalette(val bg: Color, val card: Color, val ink: Color, val sub: Color, val track: Color, val line: Color)

@Composable
private fun homePalette(): HomePalette = if (isSystemInDarkTheme()) {
    HomePalette(Color(0xFF15171D), Color(0xFF23262F), Color(0xFFECEDF2), Color(0xFFA3A7B5), Color(0xFF353947), Color(0xFF2E313B))
} else {
    HomePalette(Color(0xFFF6F4EF), Color.White, Color(0xFF1F2230), Color(0xFF6B6F80), Color(0xFFEEECE6), Color(0xFFF1EFEA))
}

/** 홈의 영역 한 줄. done은 오늘 한 수, total은 오늘 하루 양. */
private class Area(
    val name: String,
    val icon: String,
    val color: Color,
    val done: Int,
    val total: Int,
    /** 남은 것을 시작. 남은 게 없으면 더 공부하기. 할 것이 없으면 null을 돌려줌. */
    val start: () -> Session?,
) {
    val left: Int get() = (total - done).coerceAtLeast(0)
}

/** 받침이 있으면 '은', 없으면 '는'. */
private fun topic(word: String): String {
    val c = word.lastOrNull() ?: return "는"
    return if (c in '가'..'힣' && (c - '가') % 28 != 0) "은" else "는"
}

@Composable
fun HomeScreen(app: AppState, pad: PaddingValues, onStart: (Session) -> Unit) {
    val content = app.content ?: return
    val v = app.version
    val settings = app.settings
    val plan = remember(v, settings) { app.plan() } ?: return
    val progress = remember(v) { app.progress() }
    val log = remember(v) { app.todayLog() }
    val streak = remember(v) { app.streak() }
    val studiedMin = (log[AppState.LOG_SECONDS] ?: 0) / 60
    val date = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)) }
    val p = homePalette()

    val newDone = { k: ItemKind -> progress.newToday[k] ?: 0 }
    val areas = listOf(
        Area("복습", "↻", HomeColors.Review, progress.reviewsToday, progress.reviewsToday + plan.reviews.size) {
            plan.reviews.takeIf { it.isNotEmpty() }?.let { Session.Cards("복습", it.map { c -> c.key }) }
        },
        Area("단어", "あ", HomeColors.Vocab, newDone(ItemKind.VOCAB), newDone(ItemKind.VOCAB) + plan.newVocab.size) {
            val list = plan.newVocab.ifEmpty { Planner.pickNew(content, settings, progress, 10, { it.vocab }, { it.id }) }
            list.takeIf { it.isNotEmpty() }?.let { Session.Cards("단어", it.map { x -> x.id }) }
        },
        Area("한자", "字", HomeColors.Kanji, newDone(ItemKind.KANJI), newDone(ItemKind.KANJI) + plan.newKanji.size) {
            val list = plan.newKanji.ifEmpty { Planner.pickNew(content, settings, progress, 5, { it.kanji }, { it.id }) }
            list.takeIf { it.isNotEmpty() }?.let { Session.Cards("한자", it.map { x -> x.id }) }
        },
        Area("문법", "文", HomeColors.Grammar, newDone(ItemKind.GRAMMAR), newDone(ItemKind.GRAMMAR) + plan.newGrammar.size) {
            val list = plan.newGrammar.ifEmpty { Planner.pickNew(content, settings, progress, 1, { it.grammar }, { Keys.grammar(it.id) }) }
            list.takeIf { it.isNotEmpty() }?.let { Session.GrammarNew(it.map { x -> x.id }) }
        },
        Area("듣기", "耳", HomeColors.Listen, progress.listeningToday, plan.listening) {
            val left = plan.listening - progress.listeningToday
            Session.Listening(if (left > 0) left else 10)
        },
        Area("말하기", "口", HomeColors.Speak, progress.speakingToday, plan.speaking) {
            val left = plan.speaking - progress.speakingToday
            Session.Speaking(if (left > 0) left else 5)
        },
        Area("대화", "話", HomeColors.Dialogue, newDone(ItemKind.DIALOGUE), newDone(ItemKind.DIALOGUE) + plan.dialogue.size) {
            val d = plan.dialogue.firstOrNull() ?: Sessions.nextDialogue(content, settings, progress, Random(System.nanoTime()))
            d?.let { Session.DialogueS(it.id) }
        },
        Area("독해", "読", HomeColors.Read, newDone(ItemKind.READING), newDone(ItemKind.READING) + plan.reading.size) {
            val r = plan.reading.firstOrNull() ?: Planner.levelOrder(settings).asSequence()
                .flatMap { content[it].reading.asSequence() }
                .firstOrNull { !app.isReadingDone(it.id) }
            r?.let { Session.ReadingS(it.id) }
        },
    )
    val next = areas.firstOrNull { it.left > 0 }
    val allDone = next == null
    val finished = areas.filter { it.total > 0 && it.left == 0 }

    Column(
        Modifier.fillMaxSize().background(p.bg).padding(pad).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 날짜, 제목, 연속 학습일
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("$date · ${settings.level.label} 과정", fontSize = 12.5.sp, color = p.sub)
                Text("오늘의 ${settings.minutes}분", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.ink)
            }
            if (streak > 0) {
                Text(
                    "🔥 ${streak}일", color = HomeColors.Vermilion, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
                        .background(HomeColors.Vermilion.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // 얼굴과 말풍선
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painterResource(R.drawable.seong_head), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFEFE9DD)).border(2.dp, p.card, CircleShape),
            )
            val text = if (allDone) {
                buildAnnotatedString { append("오늘 목표를 다 했어요!\n수고했어요. 같이 쉬어요!") }
            } else {
                buildAnnotatedString {
                    append("오늘 목표까지 ")
                    withStyle(SpanStyle(color = HomeColors.Navy, fontWeight = FontWeight.Bold)) { append("${plan.estimateMinutes.coerceAtLeast(1)}분") }
                    append(" 남았어요!\n이것만 다 하고 같이 쉬어요!")
                }
            }
            Text(
                text, fontSize = 14.sp, lineHeight = 20.sp, color = p.ink,
                modifier = Modifier.clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).background(p.card)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
            )
        }

        // 진행 링과 이어서 하기
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val ratio = (studiedMin.toFloat() / settings.minutes).coerceIn(0f, 1f)
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(104.dp)) {
                    val w = 11.dp.toPx()
                    val tl = Offset(w / 2, w / 2)
                    val sz = Size(size.width - w, size.height - w)
                    drawArc(HomeColors.Navy.copy(alpha = 0.12f), 0f, 360f, false, tl, sz, style = Stroke(w))
                    drawArc(HomeColors.Navy, -90f, 360f * ratio, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)) { append("$studiedMin") }
                            withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.sub)) { append("/${settings.minutes}분") }
                        },
                    )
                    Text("${(ratio * 100).toInt()}% 완료", fontSize = 11.sp, color = p.sub)
                }
            }
            Column(Modifier.weight(1f)) {
                val status = when {
                    allDone -> "오늘 계획을 다 했어요. 더 하고 싶으면 아래 줄을 눌러요."
                    finished.isEmpty() -> "아래 줄을 눌러 원하는 것부터 해도 돼요."
                    else -> finished.joinToString(", ") { it.name }.let { it + topic(it) + " 다 했어요." }
                }
                Text(status, fontSize = 13.sp, color = p.sub, lineHeight = 18.sp)
                if (!allDone) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { next?.start?.invoke()?.let(onStart) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HomeColors.Navy, contentColor = Color.White),
                    ) { Text("▶ 이어서 하기", fontSize = 15.5.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }

        // 영역별 진행 막대. 줄을 누르면 그 영역부터 시작
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card).padding(horizontal = 14.dp, vertical = 6.dp)) {
            areas.forEachIndexed { i, a ->
                AreaRow(a, p) { a.start()?.let(onStart) }
                if (i < areas.lastIndex) HorizontalDivider(color = p.line)
            }
        }
    }
}

@Composable
private fun AreaRow(a: Area, p: HomePalette, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(a.color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Text(a.icon, color = a.color, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        Column(Modifier.weight(1f)) {
            Row {
                Text(a.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.ink, modifier = Modifier.weight(1f))
                Text("${a.done} / ${a.total}", fontSize = 12.5.sp, color = p.sub)
            }
            Spacer(Modifier.height(6.dp))
            val r = if (a.total == 0) 0f else (a.done.toFloat() / a.total).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.track)) {
                Box(Modifier.fillMaxWidth(r).height(5.dp).clip(RoundedCornerShape(3.dp)).background(a.color))
            }
        }
        Text("›", fontSize = 18.sp, color = p.sub.copy(alpha = 0.6f), modifier = Modifier.width(10.dp))
    }
}
