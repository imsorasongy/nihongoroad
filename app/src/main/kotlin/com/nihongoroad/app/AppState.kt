package com.nihongoroad.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nihongoroad.app.data.ProgressStore
import com.nihongoroad.core.Card
import com.nihongoroad.core.Content
import com.nihongoroad.core.ContentParser
import com.nihongoroad.core.DayPlan
import com.nihongoroad.core.Grade
import com.nihongoroad.core.ItemKind
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Level
import com.nihongoroad.core.Planner
import com.nihongoroad.core.Progress
import com.nihongoroad.core.Settings
import com.nihongoroad.core.Srs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 앱 전체 상태. 화면은 version이 바뀌면 다시 그림. */
class AppState(private val context: Context) {
    val store = ProgressStore(context)
    val tts = Tts(context)

    var content by mutableStateOf<Content?>(null)
        private set
    var settings by mutableStateOf(Settings())
        private set
    var onboarded by mutableStateOf(false)
        private set
    var ttsRate by mutableStateOf(1.0f)
        private set
    /** 진도가 바뀔 때마다 올라감. */
    var version by mutableIntStateOf(0)
        private set

    private var cards: MutableMap<String, Card> = HashMap()
    private var done: MutableSet<String> = HashSet()

    fun today(): Long = LocalDate.now().toEpochDay()

    suspend fun load() {
        val loaded = withContext(Dispatchers.IO) {
            val c = ContentParser.load { name ->
                context.assets.open("content/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            Triple(c, store.loadCards(), store.doneKeys())
        }
        cards = loaded.second
        done = loaded.third
        settings = Settings(
            minutes = store.get("minutes")?.toIntOrNull() ?: 60,
            level = Level.parse(store.get("level") ?: "N5"),
            includeLower = store.get("includeLower") == "1",
        )
        ttsRate = store.get("ttsRate")?.toFloatOrNull() ?: 1.0f
        tts.rate = ttsRate
        onboarded = store.get("onboarded") == "1"
        content = loaded.first
        version++
    }

    fun card(key: String): Card? = cards[key]

    fun progress(): Progress {
        val log = store.logsSince(today())[today()].orEmpty()
        return Progress(
            cards = HashMap(cards),
            doneReadings = HashSet(done),
            newToday = mapOf(
                ItemKind.VOCAB to (log[LOG_NEW_V] ?: 0),
                ItemKind.KANJI to (log[LOG_NEW_K] ?: 0),
                ItemKind.GRAMMAR to (log[LOG_NEW_G] ?: 0),
                ItemKind.READING to (log[LOG_READ] ?: 0),
            ),
        )
    }

    fun todayLog(): Map<String, Int> = store.logsSince(today())[today()].orEmpty()

    fun plan(): DayPlan? = content?.let { Planner.plan(it, settings, progress(), today()) }

    /** 카드에 점수를 매김. 처음 보는 항목이면 새 항목으로 기록. */
    fun grade(key: String, grade: Grade): Card {
        val t = today()
        val old = cards[key]
        if (old == null) {
            when (Keys.kind(key)) {
                ItemKind.VOCAB -> log(LOG_NEW_V)
                ItemKind.KANJI -> log(LOG_NEW_K)
                ItemKind.GRAMMAR -> log(LOG_NEW_G)
                ItemKind.READING -> {}
            }
        } else {
            log(LOG_REVIEW)
        }
        val next = Srs.review(old ?: Card(key), grade, t)
        cards[key] = next
        store.saveCard(next, t)
        version++
        return next
    }

    fun markReadingDone(id: String) {
        val key = Keys.reading(id)
        if (done.add(key)) {
            store.markDone(key, today())
            log(LOG_READ)
            version++
        }
    }

    fun isReadingDone(id: String) = Keys.reading(id) in done

    fun log(kind: String, n: Int = 1) {
        store.addLog(today(), kind, n)
        version++
    }

    fun addStudySeconds(seconds: Long) {
        if (seconds <= 0) return
        log(LOG_SECONDS, seconds.coerceAtMost(45 * 60).toInt())
        version++
    }

    fun updateSettings(s: Settings) {
        settings = s
        store.put("minutes", s.minutes.toString())
        store.put("level", s.level.label)
        store.put("includeLower", if (s.includeLower) "1" else "0")
        version++
    }

    fun updateTtsRate(r: Float) {
        ttsRate = r
        tts.rate = r
        store.put("ttsRate", r.toString())
    }

    fun finishOnboarding(level: Level, minutes: Int) {
        updateSettings(settings.copy(level = level, minutes = minutes))
        store.put("onboarded", "1")
        store.put("placementLevel", level.label)
        onboarded = true
    }

    fun restartOnboarding() {
        store.put("onboarded", "0")
        onboarded = false
    }

    fun resetProgress() {
        store.resetProgress()
        cards.clear()
        done.clear()
        version++
    }

    /** 연속 학습 일수(오늘 아직 안 했으면 어제까지 센 값). */
    fun streak(): Int {
        val days = store.activeDays().toSet()
        var d = today()
        if (d !in days) d -= 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }

    companion object {
        const val LOG_NEW_V = "new_v"
        const val LOG_NEW_K = "new_k"
        const val LOG_NEW_G = "new_g"
        const val LOG_REVIEW = "rev"
        const val LOG_READ = "read"
        const val LOG_LISTEN = "listen"
        const val LOG_SPEAK = "speak"
        const val LOG_SECONDS = "sec"
    }
}
