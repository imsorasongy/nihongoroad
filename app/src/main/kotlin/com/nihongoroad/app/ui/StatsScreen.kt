package com.nihongoroad.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import com.nihongoroad.core.Badges
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongoroad.app.AppState
import com.nihongoroad.core.Level
import com.nihongoroad.core.Stats
import java.time.LocalDate

@Composable
fun StatsScreen(app: AppState, pad: PaddingValues, onOpen: (Detail) -> Unit = {}) {
    val content = app.content ?: return
    val v = app.version
    val p = palette()
    val today = app.today()
    val todayDate = LocalDate.ofEpochDay(today)
    val monthStart = todayDate.withDayOfMonth(1)
    val logs = remember(v) { app.store.logsSince(minOf(today - 13, monthStart.toEpochDay())) }
    val total = remember(v) { app.store.totalSeconds() }
    val streak = remember(v) { app.streak() }
    val progress = remember(v) { app.progress() }
    val levels = remember(v) { Level.entries.map { Stats.level(content, progress, it) } }
    val minutesOn = { day: Long -> (logs[day]?.get(AppState.LOG_SECONDS) ?: 0) / 60 }
    val mins = (0..13).map { i -> minutesOn(today - 13 + i) }
    val goal = app.settings.minutes
    val maxMin = (mins.maxOrNull() ?: 0).coerceAtLeast(goal)

    Column(
        Modifier.fillMaxSize().background(p.bg).padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("통계", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))
        LevelAndBadges(app) { onOpen(Detail.AllBadges) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("연속", "$streak", "일", Brand.Vermilion, Modifier.weight(1f))
            Tile("오늘", "${mins.last()}", "분", p.ink, Modifier.weight(1f))
            Tile("총 공부", if (total >= 3600) "${total / 3600}" else "${total / 60}", if (total >= 3600) "시간" else "분", p.ink, Modifier.weight(1f))
        }

        // 이번 달 학습 달력: 오래 공부한 날일수록 진하게
        SurfaceCard {
            Header("${todayDate.monthValue}월 학습 달력", "진할수록 오래 공부한 날")
            val lead = monthStart.dayOfWeek.value % 7 // 일요일 = 0
            val days = todayDate.lengthOfMonth()
            Row(Modifier.fillMaxWidth()) {
                listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                    Text(it, fontSize = 10.5.sp, color = p.sub, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            val cells = lead + days
            for (week in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (dow in 0 until 7) {
                        val d = week * 7 + dow - lead + 1
                        Box(Modifier.weight(1f).aspectRatio(1f)) {
                            if (d in 1..days) {
                                val day = monthStart.plusDays((d - 1).toLong()).toEpochDay()
                                val m = minutesOn(day)
                                val color = when {
                                    day > today || m == 0 -> p.track
                                    m * 3 < goal -> Brand.Navy.copy(alpha = 0.25f)
                                    m < goal -> Brand.Navy.copy(alpha = 0.55f)
                                    else -> Brand.Navy
                                }
                                var mod = Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)).background(color)
                                if (day == today) mod = mod.border(2.dp, Brand.Vermilion, RoundedCornerShape(7.dp))
                                Box(mod, contentAlignment = Alignment.Center) {
                                    Text("$d", fontSize = 9.sp, color = if (m >= goal && day <= today) Color.White else p.sub)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(1.dp))
            }
        }

        // 최근 14일 막대
        SurfaceCard {
            Header("최근 14일", "분")
            Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                mins.forEachIndexed { i, m ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (m > 0) Text("$m", fontSize = 9.sp, color = p.sub)
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight((m.toFloat() / maxMin).coerceIn(0.02f, 0.85f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(if (i == 13) Brand.Vermilion else Brand.Navy.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text(LocalDate.ofEpochDay(today - 13).let { "${it.monthValue}/${it.dayOfMonth}" }, fontSize = 11.sp, color = p.sub, modifier = Modifier.weight(1f))
                Text("오늘", fontSize = 11.sp, color = p.sub, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }

        // 레벨별 진도
        SurfaceCard {
            Header("레벨별 진도", "익힘 기준")
            levels.forEach { s ->
                Column(Modifier.padding(bottom = 4.dp)) {
                    Row {
                        Text(s.level.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.ink, modifier = Modifier.weight(1f))
                        Text("${s.percent}%", fontSize = 12.sp, color = p.sub)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.track)) {
                        Box(Modifier.fillMaxWidth(s.percent / 100f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brand.Navy))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "단어 ${s.vocabLearned}/${s.vocabTotal} · 한자 ${s.kanjiLearned}/${s.kanjiTotal} · 문법 ${s.grammarLearned}/${s.grammarTotal} · 독해 ${s.readingDone}/${s.readingTotal} · 대화 ${s.dialogueDone}/${s.dialogueTotal}",
                        fontSize = 11.sp, color = p.sub,
                    )
                }
            }
            Text("'익힘'은 복습 간격이 7일 이상이 된 항목이에요.", fontSize = 11.5.sp, color = p.sub)
        }
    }
}

@Composable
private fun Header(title: String, note: String) {
    val p = palette()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
        Text(note, fontSize = 12.sp, color = p.sub)
    }
}

@Composable
private fun Tile(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    val p = palette()
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(p.card).padding(14.dp)) {
        Text(label, fontSize = 12.sp, color = p.sub)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = color)) { append(value) }
                withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.sub)) { append(unit) }
            },
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** 레벨 카드와 최근 배지. */
@Composable
private fun LevelAndBadges(app: AppState, onAll: () -> Unit) {
    val p = palette()
    val v = app.version
    val totals = remember(v) { app.totals() }
    val info = remember(totals) { app.levelInfo(totals) }
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFFEEEDFE)), contentAlignment = Alignment.Center) {
                Text("Lv${info.level}", fontWeight = FontWeight.ExtraBold, color = Color(0xFF534AB7), fontSize = 15.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(info.title, fontWeight = FontWeight.Bold, color = p.ink)
                Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(p.track)) {
                    Box(Modifier.fillMaxWidth(info.ratio).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF7F77DD)))
                }
                Text("%,d / %,d XP".format(info.into, info.need), fontSize = 11.5.sp, color = p.sub)
            }
        }
    }
    val earned = remember(v) { Badges.all.mapNotNull { b -> app.badgeDay(b.id)?.let { b to it } }.sortedByDescending { it.second } }
    SurfaceCard {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll), verticalAlignment = Alignment.CenterVertically) {
            Text("배지 ${earned.size}/${Badges.all.size}", fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
            Text("모두 보기 ›", fontSize = 13.sp, color = Brand.Navy, fontWeight = FontWeight.SemiBold)
        }
        if (earned.isEmpty()) {
            Text("공부를 마치면 배지를 받을 수 있어요.", fontSize = 13.sp, color = p.sub)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val shown = earned.take(4)
                shown.forEach { (b, _) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(badgeRes(b.id)), null, Modifier.size(60.dp))
                        Text(b.name, fontSize = 11.sp, color = p.sub, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
                repeat(4 - shown.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Badges.next(totals)?.let { n -> Text("다음 배지: ${n.name} (${n.progress(totals)}/${n.target})", fontSize = 12.5.sp, color = p.sub) }
    }
}

/** 배지 16개 전체: 받은 것은 색과 날짜, 못 받은 것은 흐리게 진행 정도. */
@Composable
fun BadgesScreen(app: AppState, onClose: () -> Unit) {
    val p = palette()
    val totals = remember(app.version) { app.totals() }
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val got = Badges.all.count { app.badgeDay(it.id) != null }
    SessionScaffold(app, "배지 $got/${Badges.all.size}", null, onClose) {
        Badges.all.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val day = app.badgeDay(b.id)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(p.card).padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painterResource(badgeRes(b.id)), null, Modifier.size(72.dp).alpha(if (day != null) 1f else 0.35f),
                            colorFilter = if (day != null) null else gray,
                        )
                        Text(b.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.ink, textAlign = TextAlign.Center, maxLines = 1)
                        val unit = if (b.id.startsWith("streak")) "일" else ""
                        Text(
                            if (day != null) LocalDate.ofEpochDay(day).let { "${it.monthValue}월 ${it.dayOfMonth}일" } else "${b.progress(totals)}/${b.target}$unit",
                            fontSize = 11.sp, color = p.sub,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
