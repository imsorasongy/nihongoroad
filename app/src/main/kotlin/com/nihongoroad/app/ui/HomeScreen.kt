package com.nihongoroad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
    val Review = Brand.Navy
    val Vocab = Brand.Vocab
    val Kanji = Brand.Kanji
    val Grammar = Brand.Grammar
    val Listen = Brand.Listen
    val Speak = Brand.Speak
    val Read = Brand.Read
    val Dialogue = Brand.Dialogue
}

private class HomePalette(val bg: Color, val card: Color, val ink: Color, val sub: Color, val track: Color, val line: Color)

@Composable
private fun homePalette(): HomePalette = NightPalette.let { HomePalette(it.bg, it.card, it.ink, it.sub, it.track, it.line) }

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

    val mini = remember(v) { app.miniResult() }
    val doneMini = allDone && mini != null

    Column(Modifier.fillMaxSize().nightBg().verticalScroll(rememberScrollState())) {
        // 맨 위 장면: 저녁 골목 그림, 오늘 공부 요약, 깜빡이는 리나
        Box(Modifier.fillMaxWidth().height(196.dp + pad.calculateTopPadding()).clip(RectangleShape)) {
            Image(
                painterResource(R.drawable.scene_evening), null, contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0.4f, 0f), modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.horizontalGradient(0f to p.bg.copy(alpha = 0.95f), 0.3f to p.bg.copy(alpha = 0.95f), 0.7f to p.bg.copy(alpha = 0.35f), 1f to p.bg.copy(alpha = 0.1f)),
                ),
            )
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to p.bg)))
            QuietRina(Modifier.align(Alignment.BottomEnd).offset(x = 44.dp, y = 26.dp).size(210.dp))
            Column(
                Modifier.padding(start = 18.dp, top = pad.calculateTopPadding() + 10.dp).fillMaxWidth(0.6f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    date + if (streak > 0) " · 🔥 ${streak}일 연속" else "",
                    fontSize = 12.5.sp, color = p.sub, maxLines = 1, softWrap = false,
                )
                Text("오늘의 공부", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
                val (ja, ko) = when {
                    !allDone -> "今日もがんばろう！" to "오늘도 힘내자!"
                    mini == null -> "あと少し！" to "미니테스트만 하면 끝!"
                    else -> "おつかれさま！" to "오늘 목표 끝, 같이 쉬어요!"
                }
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)).background(Color.White).padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(ja, fontSize = 13.sp, color = Color(0xFF1F2230), fontWeight = FontWeight.SemiBold)
                    Text(ko, fontSize = 12.sp, color = Color(0xFF6B6F80))
                }
                val ratio = (studiedMin.toFloat() / settings.minutes).coerceIn(0f, 1f)
                Box(Modifier.padding(top = 2.dp).fillMaxWidth(0.9f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(ratio).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(Brand.Lantern, Brand.Sakura))))
                }
                Text(
                    "${studiedMin} / ${settings.minutes}분" + if (!allDone) " · 약 ${plan.estimateMinutes.coerceAtLeast(1)}분 남음" else "",
                    fontSize = 12.sp, color = p.sub, maxLines = 1,
                )
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            // VOICEVOX 목소리를 받는 중이면 알려 줌
            val vv = app.voicevox
            if (app.rinaVoicevox && vv.state == com.nihongoroad.app.Voicevox.State.DOWNLOADING) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("리나 목소리 받는 중… ${(vv.progress * 100).toInt()}%", fontSize = 12.5.sp, color = p.ink)
                    androidx.compose.material3.LinearProgressIndicator(progress = { vv.progress }, modifier = Modifier.fillMaxWidth())
                }
            }

            // 리나와 영상통화
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF3A2F7A), Color(0xFF5A3A6E))))
                    .border(1.dp, Brand.Sakura.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .clickable { onStart(Session.AiTalk) }.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    painterResource(R.drawable.seong_head), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(CircleShape).border(2.dp, Brand.Sakura, CircleShape).background(Color(0xFFEFE9DD)),
                )
                Text("리나와 영상통화", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp)) }
            }

            // 나의 일본어 길(제목 없이 그림만)
            RoadStrip(settings.level)

            // 오늘 할 것
            SectionHead("오늘 할 것", p)
            areas.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { a -> AreaTile(a, p, Modifier.weight(1f)) { a.start()?.let(onStart) } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            // 이어서 공부하기
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (doneMini) Brush.horizontalGradient(listOf(p.card, p.card)) else Brush.horizontalGradient(listOf(Color(0xFF5866E0), Color(0xFF8B5CF6))))
                    .clickable { if (allDone) onStart(Session.MiniTest) else next?.start?.invoke()?.let(onStart) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when { !allDone -> "▶  이어서 공부하기"; doneMini -> "↻  미니테스트 다시 (${mini!!.first}/${mini.second})"; else -> "✎  미니테스트" },
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(pad.calculateBottomPadding()))
    }
}

@Composable
private fun SectionHead(title: String, p: HomePalette) {
    Row(Modifier.fillMaxWidth().padding(top = 2.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
    }
}

/** 길 그림 위 쉼터 다섯 곳(그림 1536×448 좌표). */
private val stops = listOf(175f to 238f, 483f to 303f, 783f to 272f, 1040f to 210f, 1318f to 192f)

/** 나의 일본어 길: 저녁 돌길 그림 위에 N5~N1. 지나온 레벨은 파랗게, 지금 레벨은 등불색으로 빛남. */
@Composable
private fun RoadStrip(now: com.nihongoroad.core.Level) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1536f / 448f).clip(RoundedCornerShape(16.dp))) {
        Image(painterResource(R.drawable.scene_road), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        com.nihongoroad.core.Level.entries.forEachIndexed { i, lv ->
            val (x, y) = stops[i]
            val cur = lv == now
            val done = lv.ordinal < now.ordinal
            val d = if (cur) 36.dp else 30.dp
            var m = Modifier.offset(maxWidth * (x / 1536f) - d / 2, maxHeight * (y / 448f) - d * 0.62f).size(d)
            if (cur) m = m.shadow(10.dp, CircleShape, ambientColor = Brand.Sakura, spotColor = Brand.Lantern)
            m = m.clip(CircleShape)
            m = when {
                cur -> m.background(Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura))).border(2.dp, Color.White, CircleShape)
                done -> m.background(Color(0xFF5866E0)).border(1.5.dp, Color(0xFFAEB6FF), CircleShape)
                else -> m.background(Color(0xBF1B2044)).border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            }
            Box(m, contentAlignment = Alignment.Center) {
                Text(lv.label, fontSize = if (cur) 12.sp else 11.sp, fontWeight = FontWeight.Bold, color = if (done || cur) Color.White else Color(0xFFDDE0FF))
            }
        }
    }
}

private val areaIcons = mapOf(
    "복습" to R.drawable.ic_review, "단어" to R.drawable.ic_vocab, "한자" to R.drawable.ic_kanji, "문법" to R.drawable.ic_grammar,
    "듣기" to R.drawable.ic_listen, "말하기" to R.drawable.ic_speak, "대화" to R.drawable.ic_dialogue, "독해" to R.drawable.ic_read,
)

/** 오늘 할 것 한 칸: 그림 아이콘, 오른쪽 위 작은 진행 고리, 이름, 한 수/할 수. */
@Composable
private fun AreaTile(a: Area, p: HomePalette, modifier: Modifier, onClick: () -> Unit) {
    val r = if (a.total == 0) 0f else (a.done.toFloat() / a.total).coerceIn(0f, 1f)
    val full = a.total > 0 && a.left == 0
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(p.card).clickable(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(areaIcons[a.name] ?: R.drawable.ic_review), null, Modifier.size(44.dp))
            Text(a.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = p.ink, maxLines = 1)
        }
        Canvas(Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp)) {
            val w = 2.5.dp.toPx()
            val tl = Offset(w / 2, w / 2)
            val sz = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.15f), 0f, 360f, false, tl, sz, style = Stroke(w))
            if (r > 0f) drawArc(if (full) Brand.Right else a.color, -90f, 360f * r, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}
