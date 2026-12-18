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
import com.nihongoroad.core.DayPack
import com.nihongoroad.core.DayStep
import com.nihongoroad.core.Level
import com.nihongoroad.core.Pace
import com.nihongoroad.core.Planner
import com.nihongoroad.core.Progress
import com.nihongoroad.core.Settings
import com.nihongoroad.core.Srs
import com.nihongoroad.core.Badge
import com.nihongoroad.core.Badges
import com.nihongoroad.core.LevelInfo
import com.nihongoroad.core.Totals
import com.nihongoroad.core.Vocab
import com.nihongoroad.core.Xp
import com.nihongoroad.core.Question
import com.nihongoroad.core.Why
import com.nihongoroad.core.Slip
import com.nihongoroad.core.Diagnose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 앱 전체 상태. 화면은 version이 바뀌면 다시 그림. */
class AppState(private val context: Context) {
    val store = ProgressStore(context)
    val tts = Tts(context, store.get("voice"))
    /** AI 대화에서 리나 목소리를 VOICEVOX로(폰 안에서 만듦). */
    val voicevox = Voicevox(context, tts).also { tts.external = it }
    /** VOICEVOX 목소리를 쓸지. 처음부터 켜져 있음(끄면 폰 TTS). */
    var rinaVoicevox by mutableStateOf(store.get("rinaVv") != "0")
        private set
    fun updateRinaVoicevox(on: Boolean) {
        rinaVoicevox = on
        tts.useExternal = on
        store.put("rinaVv", if (on) "1" else "0")
        if (on) voicevox.prepare()
    }
    init {
        tts.useExternal = rinaVoicevox
        // 켜져 있으면 앱을 열 때 목소리를 준비(처음이면 내려받기)
        if (rinaVoicevox) voicevox.prepare()
    }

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
        stars = withContext(Dispatchers.IO) { store.stars() }
        val mine = withContext(Dispatchers.IO) { store.myWords() }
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
        typing = store.get("typing") == "1"
        learnPace()
        content = loaded.first
        applyMyWords(mine)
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

    fun plan(): DayPlan? = content?.let { Planner.plan(it, settings, progress(), today(), pace, com.nihongoroad.core.Weakness.accuracy(recentAttempts(), today())) }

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

    /** 미니테스트에서 틀린 항목: '까먹었어요'처럼 계산해서 내일 다시 나오게 함. 오늘 한 양에는 안 셈. */
    fun relearn(key: String) {
        val t = today()
        val old = cards[key] ?: return
        val next = Srs.review(old, Grade.AGAIN, t)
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

    // ── 하루 묶음(오늘의 대화 + 오늘의 독해) ──────────────────────────
    private fun dayKey(lv: Level) = "day_${lv.label}"
    private fun dayDoneKey(lv: Level) = "dayDoneAt_${lv.label}"
    private fun stepsKey(lv: Level, day: Int) = "dsteps_${lv.label}_$day"

    /** 지금 학습 레벨에서 몇째 날인지(1부터). 하루를 다 마친 다음 날이 되면 저절로 다음 날로 넘어감. */
    fun dayNo(): Int {
        val lv = settings.level
        val days = content?.get(lv)?.days?.size ?: 0
        var n = store.get(dayKey(lv))?.toIntOrNull() ?: 1
        val doneAt = store.get(dayDoneKey(lv))?.toLongOrNull()
        if (doneAt != null && doneAt < today() && n < days) {
            n++
            store.put(dayKey(lv), n.toString())
            store.put(dayDoneKey(lv), "")
        }
        return n.coerceIn(1, days.coerceAtLeast(1))
    }

    fun dayPack(): DayPack? = content?.get(settings.level)?.days?.getOrNull(dayNo() - 1)
    fun dayCount(): Int = content?.get(settings.level)?.days?.size ?: 0

    fun stepsDone(): Set<DayStep> {
        val raw = store.get(stepsKey(settings.level, dayNo())).orEmpty()
        return raw.split(',').mapNotNull { n -> DayStep.entries.firstOrNull { it.name == n } }.toSet()
    }

    /** 리나와 복습 통화에서 쓸 표현과 글. 아직 배운 것이 없으면 null. */
    fun talkReview(): com.nihongoroad.core.TalkReview? = content?.let { c ->
        com.nihongoroad.core.TalkReviews.pick(c, c[settings.level].days, dayNo(), stepsDone(), cards, exact = aiConfig.provider == AiProvider.PHONE,
            extra = (recallKeys() + weakSpots().flatMap { s -> s.pairs.map { it.first } }).filter { it.startsWith("v:") }.distinct())
    }

    /** 하루 단계 하나를 마침. 핵심 단계를 다 마치면 그날을 끝낸 날로 기록. */
    fun markStep(step: DayStep) {
        val lv = settings.level
        val day = dayNo()
        val now = stepsDone() + step
        store.put(stepsKey(lv, day), now.joinToString(",") { it.name })
        if (DayStep.core.all { it in now } && store.get(dayDoneKey(lv)).isNullOrBlank()) store.put(dayDoneKey(lv), today().toString())
        version++
    }

    /** 하루를 다 마친 뒤 다음 날 것을 바로 시작. */
    fun nextDayNow() {
        val lv = settings.level
        val n = dayNo()
        if (n < dayCount()) {
            store.put(dayKey(lv), (n + 1).toString())
            store.put(dayDoneKey(lv), "")
            version++
        }
    }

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
        content?.setUserVocab(myWords, s.level)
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

    // ───── 단어장: 별표, 내 단어 ─────
    private var stars: MutableMap<String, Long> = LinkedHashMap()
    fun starred(): List<String> = stars.keys.toList()
    fun isStarred(key: String) = key in stars
    fun toggleStar(key: String) {
        val on = key !in stars
        if (on) stars[key] = System.currentTimeMillis() else stars.remove(key)
        store.setStar(key, on, System.currentTimeMillis())
        version++
    }

    var myWords by mutableStateOf<List<Vocab>>(emptyList())
        private set

    private fun applyMyWords(list: List<Vocab>) {
        myWords = list
        content?.setUserVocab(list, settings.level)
    }

    /** 내 단어 추가. 바로 복습에 들어감. 같은 단어가 이미 있으면 그 키를 돌려줌. */
    fun addMyWord(w: String, r: String, ko: String, ex: String = ""): String {
        myWords.firstOrNull { it.w == w.trim() }?.let { return it.id }
        val v = Vocab("u:" + System.currentTimeMillis().toString(36), w.trim(), r.trim(), ko.trim(), "", ex.trim())
        store.addMyWord(v, System.currentTimeMillis())
        applyMyWords(listOf(v) + myWords)
        addToReview(v.id)
        return v.id
    }

    fun deleteMyWord(id: String) {
        store.deleteMyWord(id)
        cards.remove(id)
        stars.remove(id)
        applyMyWords(myWords.filter { it.id != id })
        version++
    }

    /** 복습에 넣기: 아직 카드가 없으면 오늘 복습할 카드로 만듦. 이미 있으면 내일 다시 나오게 함. */
    fun addToReview(key: String) {
        val t = today()
        val old = cards[key]
        val next = old?.copy(due = minOf(old.due, t)) ?: Card(key, due = t, last = t)
        cards[key] = next
        store.saveCard(next, t)
        version++
    }

    // ───── 문제 푸는 방식: 객관식 / 입력식 ─────
    var typing by mutableStateOf(false)
        private set
    fun updateTyping(on: Boolean) {
        typing = on
        store.put("typing", if (on) "1" else "0")
    }

    // ───── 레벨과 배지 ─────
    fun totals(): Totals {
        val t = store.totals()
        val days = store.activeDays()
        val keys = cards.keys
        return Totals(
            newVocab = t[LOG_NEW_V] ?: 0, newKanji = t[LOG_NEW_K] ?: 0, newGrammar = t[LOG_NEW_G] ?: 0,
            reviews = t[LOG_REVIEW] ?: 0, readings = t[LOG_READ] ?: 0, dialogues = t[LOG_DIALOGUE] ?: 0,
            listens = t[LOG_LISTEN] ?: 0, speaks = t[LOG_SPEAK] ?: 0, aiTalks = t[LOG_AI] ?: 0,
            mocks = t[LOG_MOCK] ?: 0, mockPassed = store.mockPassedCount(),
            activeDays = days.size, bestStreak = Xp.bestStreak(days),
            vocabCards = keys.count { it.startsWith("v:") || it.startsWith("u:") },
            kanjiCards = keys.count { it.startsWith("k:") }, grammarCards = keys.count { it.startsWith("g:") },
        )
    }

    fun levelInfo(t: Totals = totals()): LevelInfo = Xp.level(Xp.of(t))

    /** 배지를 받은 날(못 받았으면 null). */
    fun badgeDay(id: String): Long? = store.get("badge_$id")?.toLongOrNull()

    /** 축하할 일: 레벨업 또는 새 배지. */
    sealed interface Cheer {
        data class LevelUp(val from: Int, val info: LevelInfo) : Cheer
        data class NewBadge(val badge: Badge) : Cheer
    }

    /**
     * 공부를 마칠 때 부름. 새로 오른 레벨과 새로 받은 배지를 돌려주고 '본 것'으로 기록.
     * 이 기능이 생기기 전 기록은 처음 한 번 조용히 기록만 함(한꺼번에 축하가 쏟아지지 않게).
     */
    fun takeCheers(): List<Cheer> {
        val t = totals()
        val info = levelInfo(t)
        val earned = Badges.all.filter { it.earned(t) }
        if (store.get("gamifyInit") == null) {
            store.put("gamifyInit", "1")
            store.put("seenLevel", info.level.toString())
            earned.forEach { store.put("badge_${it.id}", today().toString()) }
            return emptyList()
        }
        val out = ArrayList<Cheer>()
        val seen = store.get("seenLevel")?.toIntOrNull() ?: 1
        if (info.level > seen) {
            out += Cheer.LevelUp(seen, info)
            store.put("seenLevel", info.level.toString())
        }
        earned.filter { badgeDay(it.id) == null }.forEach {
            store.put("badge_${it.id}", today().toString())
            out += Cheer.NewBadge(it)
        }
        if (out.isNotEmpty()) version++
        return out
    }

    // ───── 푼 문제 기록(틀린 까닭 찾기) ─────
    /**
     * 객관식이나 입력식 문제 하나를 푼 기록. 틀렸으면 까닭을 찾아 함께 남기고 그 까닭을 돌려줌.
     * chosen: 고른 보기 번호(입력식이면 null), given: 고른 답이나 쓴 답.
     */
    fun recordAnswer(q: Question, chosen: Int?, given: String, ok: Boolean, ms: Long, src: String = paceKind ?: "", alts: List<String> = emptyList()): Why? {
        val why = if (ok) null else Diagnose.why(q, given, chosen, content).let { w ->
            // 입력식: 정답 표기가 한자면 읽기들과 비교해서 소리 착각을 찾음
            if (w.slip != Slip.UNKNOWN) w else alts.firstNotNullOfOrNull { Diagnose.kana(it, given) }?.let { Why(it) } ?: w
        }
        store.addAttempt(
            com.nihongoroad.app.data.Attempt(
                System.currentTimeMillis(), today(), q.key, q.type.name, Diagnose.skillOf(q), ok,
                given, q.options.getOrNull(q.answer).orEmpty(), why?.slip?.name.orEmpty(), why?.note.orEmpty(),
                Diagnose.tested(q).joinToString(",") { it.name }, ms, src, why?.with.orEmpty(),
            )
        )
        // 틀린 단어·한자·문법은 '다시 보기'에 넣음(다음 날 → 3일 → 일주일)
        val k = q.key
        if (!ok && src != "ghost" && src != "practice" && (k.startsWith("v:") || k.startsWith("k:") || k.startsWith("g:") || k.startsWith("u:"))) {
            store.setGhost(k, 0, today() + 1)
        }
        attemptsCache = null
        return why
    }

    // ───── 틀린 것 다시 보기 ─────
    /** 오늘 다시 볼 항목. */
    fun ghostDue(): List<String> = store.ghosts().filter { it.value.second <= today() }.keys.toList()

    /** 다시 보기 결과: 맞히면 다음 단계(1 → 3 → 7일), 세 번 맞히면 끝. 틀리면 처음부터. */
    fun ghostResult(key: String, ok: Boolean) {
        val (stage, _) = store.ghosts()[key] ?: (0 to 0L)
        if (!ok) store.setGhost(key, 0, today() + 1)
        else if (stage + 1 >= GHOST_DAYS.size) store.deleteGhost(key)
        else store.setGhost(key, stage + 1, today() + GHOST_DAYS[stage + 1])
        version++
    }

    // ───── 약점 분석 ─────
    private var attemptsCache: Pair<Long, List<com.nihongoroad.core.AttemptRow>>? = null
    /** 최근 2주 기록. */
    fun recentAttempts(): List<com.nihongoroad.core.AttemptRow> {
        attemptsCache?.takeIf { it.first == today() }?.let { return it.second }
        val rows = store.attemptsSince(today() - 13)
        attemptsCache = today() to rows
        return rows
    }
    fun weakSpots(): List<com.nihongoroad.core.WeakSpot> = com.nihongoroad.core.Weakness.analyze(recentAttempts())
    fun recallKeys(): Set<String> = com.nihongoroad.core.Weakness.recallKeys(recentAttempts())

    // ───── 거머리(여러 번 틀린 것): 외우는 방법 바꾸기 ─────
    private fun leechHandled(): Map<String, Long> = store.get("leeches").orEmpty().split(';').mapNotNull { e ->
        e.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1].toLongOrNull() ?: 0L) }
    }.toMap()

    /** 오늘 다시 익힐 것(일주일 안에 이미 한 것은 빼고 하루 세 개까지). */
    fun leeches(): List<Card> {
        val recent = leechHandled().filter { today() - it.value < 7 }.keys
        val doneToday = leechHandled().count { it.value == today() }
        return com.nihongoroad.core.Weakness.leeches(progress(), recent, (3 - doneToday).coerceAtLeast(0))
    }

    /** 다른 방법으로 다시 익힘: 내일 다시 보게 하고, 열 번 넘게 틀린 것은 단어장에도 모아 둠. */
    fun leechDone(key: String) {
        val t = today()
        cards[key]?.let { c ->
            val next = c.copy(due = t + 1, interval = 1, last = t, stab = maxOf(1.0, minOf(c.stab, 1.0)))
            cards[key] = next
            store.saveCard(next, t)
            if (c.lapses >= 10 && key !in stars) toggleStar(key)
        }
        val m = leechHandled().filter { t - it.value < 30 } + (key to t)
        store.put("leeches", m.entries.joinToString(";") { "${it.key}=${it.value}" })
        version++
    }

    /** 말하기 기록: 목표 문장, 알아들은 말, 점수(0~100). */
    fun recordSpeak(key: String, target: String, heard: String, score: Int, ok: Boolean, src: String) {
        store.addAttempt(com.nihongoroad.app.data.Attempt(System.currentTimeMillis(), today(), key, "SPEAK", "SPEAK", ok, heard, target, "", score.toString(), "", 0, src))
    }

    // ───── AI 회화와 약점 ─────
    /** 이번 통화에서 다룰 약점(한두 개). */
    fun talkWeaks(): List<com.nihongoroad.core.TalkWeak> = content?.let { com.nihongoroad.core.TalkWeaks.pick(it, weakSpots(), ghostDue()) }.orEmpty()

    /**
     * 회화에서 고쳐 받은 것. 말 실수는 까닭과 함께 기록해서 내 약점과 약점 연습으로 이어지게 하고,
     * 발음이 다르게 들린 것은 실수로 세지 않음(말하기 기록으로만 남김).
     */
    fun recordTalkFix(fix: com.nihongoroad.core.AiFix, said: String) {
        store.addAttempt(com.nihongoroad.app.data.Attempt(
            System.currentTimeMillis(), today(), "talk", if (fix.sound) "SPEAK" else "TALK", "SPEAK", false, fix.wrong, fix.right,
            fix.slip.name, fix.why, "", 0, com.nihongoroad.core.TALK_SRC, said,
        ))
        attemptsCache = null
    }

    /** 회화에서 약점을 맞게 씀: 기록하고, 복습 카드는 '알맞음', 다시 보기는 한 단계 넘김. 올린 항목을 돌려줌. */
    fun creditTalkWeak(w: com.nihongoroad.core.TalkWeak, said: String): List<String> {
        val c = content ?: return emptyList()
        val keys = com.nihongoroad.core.TalkWeaks.creditKeys(c, w, said)
        val ghosts = store.ghosts()
        (keys.ifEmpty { listOf("talk") }).forEach { k ->
            store.addAttempt(com.nihongoroad.app.data.Attempt(
                System.currentTimeMillis(), today(), k, "TALK", "SPEAK", true, said, "", "", "", w.slip.name, 0, com.nihongoroad.core.TALK_SRC,
            ))
            if (cards[k] != null) grade(k, Grade.GOOD)
            if (k in ghosts) ghostResult(k, true)
        }
        attemptsCache = null
        version++
        return keys
    }

    /** 최근 days일 동안 이 까닭으로 틀린 횟수. */
    fun slipCount(slip: Slip, days: Int = 14): Int = store.slipCount(slip.name, today() - days + 1)

    // ───── 모의고사 ─────
    fun mockRecords(level: Level) = store.mocks(level.label)
    fun saveMock(level: Level, score: Int, passed: Boolean, sections: String = "") {
        store.addMock(today(), level.label, score, passed, sections)
        log(LOG_MOCK)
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
        val GHOST_DAYS = listOf(1, 3, 7)
        const val LOG_NEW_V = "new_v"
        const val LOG_NEW_K = "new_k"
        const val LOG_NEW_G = "new_g"
        const val LOG_REVIEW = "rev"
        const val LOG_READ = "read"
        const val LOG_LISTEN = "listen"
        const val LOG_SPEAK = "speak"
        const val LOG_DIALOGUE = "dlg"
        const val LOG_SECONDS = "sec"
        const val LOG_AI = "ai"
        const val LOG_MOCK = "mock"
        const val LOG_PRACTICE = "practice"
        const val PACE_WINDOW_DAYS = 14
        val PACE_KINDS = listOf("vocab", "kanji", "grammar", "review", "listen", "speak", "read", "dialogue")
    }
}
