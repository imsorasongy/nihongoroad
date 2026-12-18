package com.nihongoroad.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Level
import com.nihongoroad.core.Mock
import java.time.LocalDate
import kotlin.random.Random

/** 아래 메뉴의 모의고사 탭: 레벨 고르기, 과목 구성, 지난 기록, 시작. */
@Composable
fun MockScreen(app: AppState, pad: PaddingValues, onStart: (Session) -> Unit) {
    val p = palette()
    app.version
    var level by rememberSaveable { mutableStateOf(app.settings.level) }
    val records = remember(level, app.version) { app.mockRecords(level) }
    Column(
        Modifier.fillMaxSize().nightBg().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("모의고사", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))
        SegmentRow(Level.entries.map { it.label }, level.ordinal, { level = Level.entries[it] })
        SurfaceCard {
            Text("${level.label} · ${Mock.minutes(level)}분 · ${Mock.counts.sum()}문제", fontWeight = FontWeight.Bold, color = p.ink)
            Mock.sections.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth()) {
                    Text(s, color = p.ink, modifier = Modifier.weight(1f))
                    Text("${Mock.counts[i]}", color = p.sub)
                }
            }
            Text("합격선 60점, 과목마다 1/3 이상", fontSize = 12.sp, color = p.sub)
        }
        SurfaceCard {
            Text("지난 기록", fontWeight = FontWeight.Bold, color = p.ink)
            if (records.isEmpty()) Text("아직 본 적이 없어요.", fontSize = 13.sp, color = p.sub)
            records.forEach { (day, score, pass) ->
                val d = LocalDate.ofEpochDay(day)
                Row(Modifier.fillMaxWidth()) {
                    Text("${d.monthValue}월 ${d.dayOfMonth}일", color = p.ink, modifier = Modifier.weight(1f))
                    Text(if (pass) "${score}점 합격권" else "${score}점", color = if (pass) Brand.Right else p.sub, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        PrimaryButton("시작하기", { onStart(Session.MockS(level)) }, Modifier.fillMaxWidth())
    }
}

/** 모의고사 풀기: 시간을 재고, 답은 끝에 한꺼번에 채점. */
@Composable
fun MockSession(app: AppState, level: Level, onClose: () -> Unit, onStart: (Session) -> Unit) {
    val content = app.content ?: return
    val qs = remember { Mock.build(content, level, Random(System.nanoTime())) }
    Prefetch(app, qs) { qs.mapNotNull { it.q.audio }.map { it to null } }
    val answers = remember { mutableStateListOf<Int?>().apply { repeat(qs.size) { add(null) } } }
    var i by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(Mock.minutes(level) * 60) }
    var finished by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    val p = palette()
    LaunchedEffect(finished) {
        while (!finished && left > 0) { kotlinx.coroutines.delay(1000); left-- }
        if (left <= 0) finished = true
    }
    if (finished) {
        val result = remember { Mock.grade(qs, answers) }
        LaunchedEffect(Unit) {
            // 문제마다 기록(안 푼 문제는 빼고), 과목별 점수도 함께 저장
            qs.forEachIndexed { k, mq -> answers[k]?.let { a -> app.recordAnswer(mq.q, a, mq.q.options[a], a == mq.q.answer, 0, "mock") } }
            app.saveMock(level, result.score, result.passed, result.bySection.joinToString(",") { (r, n) -> "$r/$n" })
        }
        SessionScaffold(app, "결과", null, onClose) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${result.score}점", fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
                Text(
                    if (result.passed) "합격권" else "조금 더!", fontWeight = FontWeight.Bold, color = if (result.passed) Brand.Right else Brand.Wrong,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background((if (result.passed) Brand.Right else Brand.Wrong).copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            SurfaceCard {
                result.bySection.forEachIndexed { s, (r, n) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(Mock.sections[s], color = p.ink, modifier = Modifier.weight(1f))
                        Box(Modifier.width(90.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.track)) {
                            Box(Modifier.fillMaxWidth(if (n == 0) 0f else r.toFloat() / n).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brand.Right))
                        }
                        Text("  $r/$n", color = p.sub, fontSize = 13.sp)
                    }
                }
            }
            val wrong = qs.indices.filter { answers[it] != qs[it].q.answer }
            if (review) SurfaceCard {
                Text("틀린 문제", fontWeight = FontWeight.Bold, color = p.ink)
                wrong.forEach { k ->
                    val q = qs[k].q
                    Text(q.audio ?: q.prompt, color = p.ink, fontSize = 15.sp)
                    Text("정답: ${q.options[q.answer]}" + (answers[k]?.let { "  · 고른 답: ${q.options[it]}" } ?: "  · 못 고름"), fontSize = 13.sp, color = p.sub)
                }
            }
            PinnedBottom {
                if (wrong.isNotEmpty() && !review) PrimaryButton("틀린 ${wrong.size}문제 다시 보기", { review = true }, Modifier.fillMaxWidth())
                if (wrong.isNotEmpty()) {
                    var added by remember { mutableStateOf(false) }
                    TonalButton(if (added) "✓ 복습에 넣었어요" else "틀린 단어·문법 복습에 넣기", {
                        if (!added) wrong.map { qs[it].q.key }.filter { !it.startsWith("r:") }.distinct().forEach { app.addToReview(it) }
                        added = true
                    }, Modifier.fillMaxWidth())
                }
                DoneCheer()
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("닫기", color = p.sub) }
            }
        }
        return
    }
    val mq = qs.getOrNull(i)
    val mm = left / 60
    val ss = left % 60
    SessionScaffold(
        app, Mock.sections[mq?.section ?: 0], i.toFloat() / qs.size.coerceAtLeast(1), onClose,
        count = "%d:%02d".format(mm, ss), accent = if (left < 300) Brand.Wrong else Brand.Navy, page = i,
    ) {
        if (mq == null) { finished = true; return@SessionScaffold }
        Text("${i + 1} / ${qs.size}", fontSize = 12.sp, color = p.sub)
        mq.passage?.let { SurfaceCard { Text(it, fontSize = 16.sp, lineHeight = 26.sp, color = p.ink) } }
        val q = mq.q
        if (q.audio != null) {
            LaunchedEffect(i) { app.tts.speak(q.audio!!) }
            PillButton("▶ 다시 듣기", Brand.Listen) { app.tts.speak(q.audio!!) }
        }
        if (q.prompt.isNotBlank()) BigText(q.prompt)
        if (q.sub.isNotBlank()) Text(q.sub, fontWeight = FontWeight.Bold, color = p.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        q.options.forEachIndexed { k, opt ->
            val on = answers[i] == k
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) Brand.Navy.copy(alpha = 0.1f) else p.card)
                    .border(BorderStroke(1.5.dp, if (on) Brand.Navy else Color(0x22000000)), RoundedCornerShape(14.dp))
                    .clickable { answers[i] = k }.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Brand.Navy else p.chip), contentAlignment = Alignment.Center) {
                    Text("${k + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else p.sub)
                }
                Text(opt, fontSize = 16.sp, color = p.ink, modifier = Modifier.weight(1f))
            }
        }
        PinnedBottom {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (i > 0) TonalButton("‹ 이전", { app.tts.stop(); i-- }, Modifier.weight(1f))
                if (i < qs.lastIndex) PrimaryButton("다음 ›", { app.tts.stop(); i++ }, Modifier.weight(1f))
                else PrimaryButton("채점하기", { app.tts.stop(); finished = true }, Modifier.weight(1f), color = Brand.Right)
            }
        }
    }
}

/** 결과 화면에서도 레벨업·배지를 확인. */
@Composable
private fun DoneCheer() {
    val cheer = LocalCheer.current
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(700); cheer?.invoke() }
}
