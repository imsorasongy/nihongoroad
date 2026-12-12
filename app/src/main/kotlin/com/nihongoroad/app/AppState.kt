package com.nihongoroad.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nihongoroad.app.data.ProgressStore
import com.nihongoroad.core.AiConfig
import com.nihongoroad.core.AiProvider
import com.nihongoroad.core.Card
import com.nihongoroad.core.Content
import com.nihongoroad.core.ContentParser
import com.nihongoroad.core.DayPlan
import com.nihongoroad.core.Grade
import com.nihongoroad.core.ItemKind
import com.nihongoroad.core.Keys
import com.nihongoroad.core.Level
import com.nihongoroad.core.Pace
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
    val tts = Tts(context, store.get("voice"))

    var content by mutableStateOf<Content?>(null)
        private set
    var settings by mutableStateOf(Settings())
        private set
    var onboarded by mutableStateOf(false)
        private set
    var ttsRate by mutableStateOf(1.0f)
        private set

    // AI 대화 연결. 키는 백업에서 빠지는 따로 된 저장소(ai.xml)에만 둠
    private val aiPrefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    var aiConfig by mutableStateOf(aiFor(AiProvider.parse(aiPrefs.getString("provider", null))))
        private set
    /** 성리나 대화 자막: 0 끔, 1 일본어, 2 일본어+한국어. */
    var aiSubtitle by mutableIntStateOf(store.get("aiSub")?.toIntOrNull() ?: 0)
        private set

    /** 연결별로 따로 저장해 둔 키·모델. */
    fun aiFor(p: AiProvider): AiConfig = AiConfig(
        p,
        aiPrefs.getString("key_${p.name}", "").orEmpty(),
        aiPrefs.getString("model_${p.name}", null) ?: p.defaultModel,
        aiPrefs.getString("base_${p.name}", null) ?: p.defaultBase,
    )

    fun updateAi(c: AiConfig) {
        aiPrefs.edit()
            .putString("provider", c.provider.name)
            .putString("key_${c.provider.name}", c.key.trim())
            .putString("model_${c.provider.name}", c.model.trim())
            .putString("base_${c.provider.name}", c.base.trim())
            .apply()
        aiConfig = c
    }

    /** 성리나가 부를 내 이름(비우면 대화에서 물어봄). */
    var myName by mutableStateOf(store.get("myName").orEmpty())
        private set
    fun updateMyName(n: String) {
        myName = n
        store.put("myName", n.trim())
    }
    fun updateAiSubtitle(mode: Int) {
        aiSubtitle = mode
        store.put("aiSub", mode.toString())
    }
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
        learnPace()
        content = loaded.first
        loaded.first.levels.values.forEach { c ->
            fun put(jp: String, kana: String) { if (jp.isNotBlank() && kana.isNotBlank()) tts.readings[jp.trim()] = kana }
            c.vocab.forEach { put(it.ex, it.exr) }
            c.grammar.forEach { g -> g.ex.forEach { put(it.jp, it.kana) } }
            c.dialogue.forEach { d -> d.ln.forEach { put(it.jp, it.kana) } }
        }
        version++
    }

    fun card(key: String): Card? = cards[key]

    fun progress(): Progress {
        val log = store.logsSince(today())[today()].orEmpty()
        return Progress(
            cards = HashMap(cards),
            doneReadings = done.filterTo(HashSet()) { !it.startsWith("d:") },
            doneDialogues = done.filterTo(HashSet()) { it.startsWith("d:") },
            newToday = mapOf(
                ItemKind.VOCAB to (log[LOG_NEW_V] ?: 0),
                ItemKind.KANJI to (log[LOG_NEW_K] ?: 0),
                ItemKind.GRAMMAR to (log[LOG_NEW_G] ?: 0),
                ItemKind.READING to (log[LOG_READ] ?: 0),
                ItemKind.DIALOGUE to (log[LOG_DIALOGUE] ?: 0),
            ),
            reviewsToday = log[LOG_REVIEW] ?: 0,
            listeningToday = log[LOG_LISTEN] ?: 0,
            speakingToday = log[LOG_SPEAK] ?: 0,
        )
    }

    fun todayLog(): Map<String, Int> = store.logsSince(today())[today()].orEmpty()

    fun plan(): DayPlan? = content?.let { Planner.plan(it, settings, progress(), today(), pace) }

    /** 항목 하나에 걸리는 시간. 일주일쯤 쓰면 실제 기록으로 맞춤. */
    var pace: Pace = Pace.DEFAULT
        private set

    private fun learnPace() {
        val from = today() - PACE_WINDOW_DAYS + 1
        val logs = store.logsSince(from)
        val activeDays = logs.values.count { (it[LOG_SECONDS] ?: 0) > 0 }
        val samples = PACE_KINDS.associateWith { kind ->
            logs.values.sumOf { (it["pt_$kind"] ?: 0).toLong() } to logs.values.sumOf { it["pn_$kind"] ?: 0 }
        }
        pace = Pace.learn(samples, activeDays)
    }

    // 학습 화면 하나에서 걸린 시간과 한 항목 수를 재서 속도를 배움
    private var paceKind: String? = null
    private var paceStart = 0L
    private val paceKeys = HashSet<String>()
    private var paceCount = 0

    /** 학습 화면을 열 때. kind: vocab, kanji, grammar, review, listen, speak, read, dialogue. */
    fun beginPace(kind: String) {
        paceKind = kind
        paceStart = System.currentTimeMillis()
        paceKeys.clear()
        paceCount = 0
    }

    /** 학습 화면을 닫을 때. 한 항목이 있으면 걸린 시간과 항목 수를 기록. */
    fun endPace() {
        val kind = paceKind ?: return
        paceKind = null
        val secs = ((System.currentTimeMillis() - paceStart) / 1000).coerceAtMost(45 * 60).toInt()
        val n = paceKeys.size + paceCount
        if (secs > 0 && n > 0) {
            store.addLog(today(), "pt_$kind", secs)
            store.addLog(today(), "pn_$kind", n)
            learnPace()
            version++
        }
    }

    /** 카드에 점수를 매김. 처음 보는 항목이면 새 항목으로 기록. */
    fun grade(key: String, grade: Grade): Card {
        if (paceKind != null) paceKeys += key
        val t = today()
        val old = cards[key]
        if (old == null) {
            when (Keys.kind(key)) {
                ItemKind.VOCAB -> log(LOG_NEW_V)
                ItemKind.KANJI -> log(LOG_NEW_K)
                ItemKind.GRAMMAR -> log(LOG_NEW_G)
                ItemKind.READING, ItemKind.DIALOGUE -> {}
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

    /** 미니테스트에서 틀린 항목: 내일 복습에 다시 나오게 함(간격을 1일로). 오늘 한 양에는 안 셈. */
    fun relearn(key: String) {
        val t = today()
        val old = cards[key] ?: return
        val next = old.copy(lapses = old.lapses + 1, interval = 1, due = t + 1, ease = maxOf(Srs.MIN_EASE, old.ease - 0.15), last = t)
        cards[key] = next
        store.saveCard(next, t)
        version++
    }

    /** 오늘 미니테스트 결과(맞힌 수 to 문제 수). 안 봤으면 null. */
    fun miniResult(): Pair<Int, Int>? = store.get("mini")?.split(':')?.takeIf { it.size == 3 && it[0].toLongOrNull() == today() }
        ?.let { (it[1].toIntOrNull() ?: 0) to (it[2].toIntOrNull() ?: 0) }

    fun saveMiniResult(right: Int, total: Int) {
        store.put("mini", "${today()}:$right:$total")
        version++
    }

    fun markReadingDone(id: String) {
        val key = Keys.reading(id)
        if (done.add(key)) {
            // 독해는 레벨마다 길이가 달라서 기본 시간(초)을 항목 수 대신 기록
            if (paceKind == "read") paceCount += Pace.readBase(content?.levelOf(key)).toInt()
            store.markDone(key, today())
            log(LOG_READ)
            version++
        }
    }

    fun isReadingDone(id: String) = Keys.reading(id) in done

    /** 대화 하나를 끝냄. 처음 끝낸 대화만 오늘 한 양에 셈(다시 연습한 것은 시간만 기록). */
    fun markDialogueDone(id: String) {
        val key = Keys.dialogue(id)
        if (paceKind == "dialogue") paceCount += Pace.dialogueBase(content?.levelOf(key)).toInt()
        if (done.add(key)) {
            store.markDone(key, today())
            log(LOG_DIALOGUE)
        }
        version++
    }

    fun isDialogueDone(id: String) = Keys.dialogue(id) in done

    fun log(kind: String, n: Int = 1) {
        if (paceKind != null && (kind == LOG_LISTEN || kind == LOG_SPEAK)) paceCount += n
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

    /** 기본 목소리를 바꾸고 저장. null이면 엔진 기본값. */
    fun updateVoice(name: String?) {
        tts.voiceName = name
        store.put("voice", name ?: "")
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
        pace = Pace.DEFAULT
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
        const val LOG_DIALOGUE = "dlg"
        const val LOG_SECONDS = "sec"
        const val PACE_WINDOW_DAYS = 14
        val PACE_KINDS = listOf("vocab", "kanji", "grammar", "review", "listen", "speak", "read", "dialogue")
    }
}
