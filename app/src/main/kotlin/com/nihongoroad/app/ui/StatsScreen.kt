package com.nihongoroad.app.ui

import androidx.compose.foundation.Image
import com.nihongoroad.app.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.Canvas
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
fun StatsScreen(app: AppState, pad: PaddingValues, onOpen: (Detail) -> Unit = {}, onStart: (Session) -> Unit = {}) {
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
    val maxMin = (mins.maxOrNull() ?: 0).coerceAtLeast(30)

    Column(
        Modifier.fillMaxSize().nightBg().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text("통계", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, modifier = Modifier.padding(horizontal = 4.dp))
        WeakList(app, onStart)
        LevelCard(app)
        // 숫자 네 칸: 그림, 숫자, 이름이 같은 높이에 줄 맞춰 놓임
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi(R.drawable.badge_streak7, "${streak}일", "연속", Modifier.weight(1f))
            Kpi(R.drawable.badge_first, if (total >= 3600) "${total / 3600}시간" else "${total / 60}분", "총 공부", Modifier.weight(1f))
            Kpi(R.drawable.ic_vocab, "${levels.sumOf { it.vocabLearned }}", "익힌 단어", Modifier.weight(1f))
            Kpi(R.drawable.ic_kanji, "${levels.sumOf { it.kanjiLearned }}", "익힌 한자", Modifier.weight(1f))
        }

        // 최근 14일 막대
        SurfaceCard(padding = 12.dp) {
            Header("최근 14일", "하루 평균 ${mins.average().toInt()}분")
            Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                mins.forEachIndexed { i, m ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight((m.toFloat() / maxMin).coerceIn(0.02f, 0.85f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(if (i == 13) Brush.verticalGradient(listOf(Brand.Lantern, Brand.Sakura)) else Brush.verticalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF5866E0)))),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text(LocalDate.ofEpochDay(today - 13).let { "${it.monthValue}/${it.dayOfMonth}" }, fontSize = 11.sp, color = p.sub, modifier = Modifier.weight(1f))
                Text("오늘", fontSize = 11.sp, color = p.sub, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }

        // 레벨별 진도: 고리 다섯 개
        SurfaceCard(padding = 12.dp) {
            Header("레벨별 진도", "익힘 기준")
            Row(Modifier.fillMaxWidth()) {
                levels.forEachIndexed { i, st ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                            val c = ringColors[i]
                            Canvas(Modifier.size(42.dp)) {
                                val w = 4.dp.toPx()
                                val tl = Offset(w / 2, w / 2)
                                val sz = Size(size.width - w, size.height - w)
                                drawArc(Color.White.copy(alpha = 0.1f), 0f, 360f, false, tl, sz, style = Stroke(w))
                                if (st.percent > 0) drawArc(c, -90f, 360f * st.percent / 100f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
                            }
                            Text(st.level.label, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
                        }
                        Text("${st.percent}%", fontSize = 12.sp, color = p.sub, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }
        BadgeRow(app) { onOpen(Detail.AllBadges) }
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

private val ringColors = listOf(Color(0xFF2DD4BF), Color(0xFF5B8DFF), Color(0xFFFF7AA8), Color(0xFFA57BFF), Color(0xFF94A3B8))

/** 숫자 칸 하나: 그림, 숫자, 이름. 모든 칸의 높이와 줄이 같음. */
@Composable
private fun Kpi(icon: Int, value: String, label: String, modifier: Modifier) {
    val p = palette()
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(p.card).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 그림·숫자·이름 줄마다 높이를 정해 두어 네 칸이 똑같이 맞음
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { Image(painterResource(icon), null, Modifier.size(28.dp)) }
        Box(Modifier.padding(top = 2.dp).height(22.dp), contentAlignment = Alignment.Center) {
            Text(value, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = p.sub, maxLines = 1) }
    }
}

/** 레벨 카드: Lv 동그라미, 칭호, XP와 등불색 막대. */
@Composable
private fun LevelCard(app: AppState) {
    val p = palette()
    val totals = remember(app.version) { app.totals() }
    val info = remember(totals) { app.levelInfo(totals) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF3A2F7A), p.card))).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura))), contentAlignment = Alignment.Center) {
            Text("Lv${info.level}", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 15.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(info.title, fontSize = 12.sp, color = p.sub)
            Text("%,d / %,d XP".format(info.into, info.need), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = p.ink, style = TextStyle(fontFeatureSettings = "tnum"))
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(info.ratio).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(listOf(Brand.Lantern, Brand.Sakura))))
            }
        }
    }
}

/** 배지: 받은 것은 그림만, 남은 자리는 자물쇠 그림만. */
@Composable
private fun BadgeRow(app: AppState, onAll: () -> Unit) {
    val p = palette()
    val v = app.version
    val earned = remember(v) { Badges.all.mapNotNull { b -> app.badgeDay(b.id)?.let { b to it } }.sortedByDescending { it.second } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("배지", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
            Text("${earned.size} / ${Badges.all.size} · 모두 보기 ›", fontSize = 12.sp, color = p.sub)
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = earned.take(5)
            shown.forEach { (b, _) -> Image(painterResource(badgeRes(b.id)), null, Modifier.size(44.dp)) }
            repeat(6 - shown.size) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Lock, null, tint = Brand.Lantern.copy(alpha = 0.8f), modifier = Modifier.size(20.dp)) }
            }
        }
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
