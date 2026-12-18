package com.nihongoroad.core

import kotlin.math.roundToInt

/** 하루 공부 시간에 따른 하루 최대치. 실제 양은 Planner가 고른 시간에 맞춰 이 안에서 정함. */
data class Quota(
    val newVocab: Int,
    val newKanji: Int,
    val newGrammar: Int,
    val reviewCap: Int,
    val listening: Int,
    val speaking: Int,
    val reading: Int,
    val dialogue: Int,
) {
    companion object {
        private val table = sortedMapOf(
            30 to Quota(20, 6, 2, 80, 10, 6, 1, 1),
            45 to Quota(28, 9, 2, 120, 12, 8, 1, 1),
            60 to Quota(35, 12, 3, 150, 15, 10, 1, 1),
            90 to Quota(45, 16, 4, 200, 20, 12, 2, 2),
            120 to Quota(55, 20, 5, 250, 25, 15, 2, 2),
        )

        fun forMinutes(minutes: Int): Quota {
            val m = minutes.coerceIn(30, 120)
            return table.headMap(m + 1).values.last()
        }
    }
}

/** 항목 하나에 걸리는 시간(초). 독해·대화는 레벨별 기본 시간에 readFactor·dialogueFactor를 곱함. */
data class Pace(
    val vocab: Double = 25.0,
    val kanji: Double = 35.0,
    val grammar: Double = 180.0,
    val review: Double = 8.0,
    val listen: Double = 20.0,
    val speak: Double = 30.0,
    val readFactor: Double = 1.0,
    val dialogueFactor: Double = 1.0,
    /** 실제 기록으로 맞춘 값인지. */
    val learned: Boolean = false,
) {
    fun reading(level: Level?): Double = readBase(level) * readFactor
    fun dialogue(level: Level?): Double = dialogueBase(level) * dialogueFactor

    companion object {
        val DEFAULT = Pace()

        /** 독해 한 편 기본 시간: N5 3분 ~ N1 8분. */
        fun readBase(level: Level?): Double = when (level) {
            Level.N5, null -> 180.0
            Level.N4 -> 240.0
            Level.N3 -> 300.0
            Level.N2 -> 360.0
            Level.N1 -> 480.0
        }

        /** 대화 하나(듣기·문제·역할 말하기) 기본 시간: N5 4분 ~ N1 7분. */
        fun dialogueBase(level: Level?): Double = when (level) {
            Level.N5, null -> 240.0
            Level.N4 -> 270.0
            Level.N3 -> 300.0
            Level.N2 -> 360.0
            Level.N1 -> 420.0
        }

        /** 이만큼 쓴 날이 있어야 속도를 배움(약 일주일). */
        const val MIN_DAYS = 5

        /**
         * 실제 기록으로 속도를 맞춤.
         * samples: 종류(vocab, kanji, grammar, review, listen, speak, read) → (걸린 초, 항목 수).
         * 독해(read)와 대화(dialogue)의 항목 수는 기본 시간(초)의 합. 기록이 적은 종류는 기본값을 쓰고,
         * 기본값의 절반~두 배 안에서만 바꿈.
         */
        fun learn(samples: Map<String, Pair<Long, Int>>, activeDays: Int): Pace {
            if (activeDays < MIN_DAYS) return DEFAULT
            val d = DEFAULT
            fun fit(kind: String, base: Double, minCount: Int): Double {
                val (secs, n) = samples[kind] ?: return base
                if (n < minCount || secs <= 0) return base
                return (secs.toDouble() / n).coerceIn(base * 0.5, base * 2.0)
            }
            val read = samples["read"]?.let { (secs, baseSum) ->
                if (baseSum >= 2 * 180 && secs > 0) (secs.toDouble() / baseSum).coerceIn(0.5, 2.0) else null
            } ?: 1.0
            val dlg = samples["dialogue"]?.let { (secs, baseSum) ->
                if (baseSum >= 2 * 240 && secs > 0) (secs.toDouble() / baseSum).coerceIn(0.5, 2.0) else null
            } ?: 1.0
            return Pace(
                vocab = fit("vocab", d.vocab, 30),
                kanji = fit("kanji", d.kanji, 15),
                grammar = fit("grammar", d.grammar, 4),
                review = fit("review", d.review, 50),
                listen = fit("listen", d.listen, 20),
                speak = fit("speak", d.speak, 15),
                readFactor = read,
                dialogueFactor = dlg,
                learned = true,
            )
        }
    }
}

data class Settings(
    val minutes: Int = 60,
    val level: Level = Level.N5,
    val includeLower: Boolean = false,
)

/** 플래너가 보는 진도. */
data class Progress(
    val cards: Map<String, Card> = emptyMap(),
    val doneReadings: Set<String> = emptySet(),
    val doneDialogues: Set<String> = emptySet(),
    /** 오늘 이미 새로 시작한 항목 수(종류별). */
    val newToday: Map<ItemKind, Int> = emptyMap(),
    /** 오늘 이미 한 복습·듣기·말하기 수. */
    val reviewsToday: Int = 0,
    val listeningToday: Int = 0,
    val speakingToday: Int = 0,
)

data class DayPlan(
    val reviews: List<Card>,
    val newVocab: List<Vocab>,
    val newKanji: List<Kanji>,
    val newGrammar: List<Grammar>,
    /** 오늘 하루 듣기·말하기 문제 수(이미 한 것 포함). */
    val listening: Int,
    val speaking: Int,
    val reading: List<Reading>,
    /** 남은 계획에 걸릴 시간(분). */
    val estimateMinutes: Int,
    /** 오늘 남은 대화. */
    val dialogue: List<Dialogue> = emptyList(),
) {
    val isEmpty: Boolean
        get() = reviews.isEmpty() && newVocab.isEmpty() && newKanji.isEmpty() &&
            newGrammar.isEmpty() && reading.isEmpty() && dialogue.isEmpty()
}

object Planner {
    /** 새 항목을 고를 레벨 순서: 아래 레벨 포함이면 N5부터, 아니면 학습 레벨부터 N1까지. */
    fun levelOrder(settings: Settings): List<Level> =
        Level.entries.filter { settings.includeLower || it >= settings.level }

    fun <T> pickNew(
        content: Content,
        settings: Settings,
        progress: Progress,
        count: Int,
        items: (LevelContent) -> List<T>,
        key: (T) -> String,
    ): List<T> {
        if (count <= 0) return emptyList()
        val out = ArrayList<T>(count)
        for (lv in levelOrder(settings)) {
            for (it in items(content[lv])) {
                if (out.size >= count) return out
                if (key(it) !in progress.cards) out += it
            }
        }
        return out
    }

    /** 하루 양(이미 한 것 포함). */
    private data class DayAmount(
        val vocab: Int, val kanji: Int, val grammar: Int, val listening: Int, val speaking: Int, val reading: Int, val dialogue: Int,
    )

    /** 정답률에 따른 새 항목 배율. */
    fun newFactor(accuracy: Double?): Double = when {
        accuracy == null -> 1.0
        accuracy < 0.8 -> 0.7
        accuracy > 0.9 -> 1.2
        else -> 1.0
    }

    /**
     * 복습을 먼저 넣고, 남은 시간을 새 항목·듣기·말하기·독해·대화로 채움.
     * 모두 하루 최대치(Quota) 안에서, 시간이 모자라면 같은 비율로 줄임.
     * 하루 양은 오늘 이미 한 것까지 합쳐 계산하므로 공부하는 중에 양이 늘어나지 않음.
     */
    fun plan(content: Content, settings: Settings, progress: Progress, today: Long, pace: Pace = Pace.DEFAULT, accuracy: Double? = null): DayPlan {
        val q0 = Quota.forMinutes(settings.minutes)
        // 최근 사흘 정답률이 80% 아래면 새 항목을 줄이고, 90% 위면 조금 늘림(80~90%에 머물게)
        val nf = newFactor(accuracy)
        fun scaleNew(n: Int) = if (n == 0) 0 else maxOf(1, (n * nf).roundToInt())
        val q = q0.copy(newVocab = scaleNew(q0.newVocab), newKanji = scaleNew(q0.newKanji), newGrammar = if (nf < 1.0) maxOf(1, q0.newGrammar - 1) else q0.newGrammar)
        val budget = settings.minutes * 60.0
        val dueTotal = progress.cards.values.count { it.due <= today }
        // 복습은 고른 시간의 60%까지 먼저 넣음
        val reviewCap = maxOf(q.reviewCap, (budget * 0.6 / pace.review).toInt())
        val reviews = Srs.dueCards(progress.cards.values, today, (reviewCap - progress.reviewsToday).coerceAtLeast(0))
        // 밀린 복습이 하루 몫을 넘으면 새 항목을 절반으로 줄여서 복습이 쌓이지 않게 함
        val half = { n: Int -> if (dueTotal > reviewCap) (n + 1) / 2 else n }
        val done = { kind: ItemKind -> progress.newToday[kind] ?: 0 }

        val readTodayDone = done(ItemKind.READING)
        val readCandidates = levelOrder(settings).asSequence()
            .flatMap { content[it].reading.asSequence() }
            .filter { Keys.reading(it.id) !in progress.doneReadings }
            .take(half(q.reading))
            .toList()
        // 오늘 이미 읽은 글은 후보에서 빠졌으므로 학습 레벨 기준 시간으로 셈
        val readSecs = { n: Int ->
            minOf(n, readTodayDone) * pace.reading(settings.level) +
                readCandidates.take((n - readTodayDone).coerceAtLeast(0)).sumOf { pace.reading(content.levelOf(Keys.reading(it.id))) }
        }

        val dlgTodayDone = done(ItemKind.DIALOGUE)
        val dlgCandidates = levelOrder(settings).asSequence()
            .flatMap { content[it].dialogue.asSequence() }
            .filter { Keys.dialogue(it.id) !in progress.doneDialogues }
            .take(half(q.dialogue))
            .toList()
        val dlgSecs = { n: Int ->
            minOf(n, dlgTodayDone) * pace.dialogue(settings.level) +
                dlgCandidates.take((n - dlgTodayDone).coerceAtLeast(0)).sumOf { pace.dialogue(content.levelOf(Keys.dialogue(it.id))) }
        }
        // 30분 계획은 독해와 대화를 하루씩 번갈아 함(둘 다 넣으면 시간이 넘침).
        // 오늘 이미 한 쪽이 있거나 한쪽이 다 떨어졌으면 그쪽을 따름.
        val alternate = settings.minutes < 45
        val readingDay = when {
            readTodayDone > 0 -> true
            dlgTodayDone > 0 -> false
            readCandidates.isEmpty() -> false
            dlgCandidates.isEmpty() -> true
            else -> today % 2 == 0L
        }
        val maxRead = if (alternate && !readingDay) 0 else half(q.reading)
        val maxDlg = if (alternate && readingDay) 0 else half(q.dialogue)

        val max = DayAmount(half(q.newVocab), half(q.newKanji), half(q.newGrammar), q.listening, q.speaking, maxRead, maxDlg)
        fun cost(a: DayAmount): Double =
            a.vocab * pace.vocab + a.kanji * pace.kanji + a.grammar * pace.grammar +
                a.listening * pace.listen + a.speaking * pace.speak + readSecs(a.reading) + dlgSecs(a.dialogue)
        val room = budget - (progress.reviewsToday + reviews.size) * pace.review
        var amount = max
        if (cost(max) > room) {
            var f = (room / cost(max)).coerceIn(0.0, 1.0)
            while (true) {
                fun sc(n: Int) = (n * f).roundToInt()
                amount = DayAmount(
                    sc(max.vocab), sc(max.kanji), sc(max.grammar), sc(max.listening), sc(max.speaking),
                    (max.reading * f).toInt(), (max.dialogue * f).toInt(),
                )
                if (cost(amount) <= room || f <= 0.0) break
                f = (f - 0.02).coerceAtLeast(0.0)
            }
            // 줄이고 남은 시간에 하나씩 더 넣음(문법·단어·한자·듣기·말하기·독해·대화 차례)
            var added = true
            while (added) {
                added = false
                val tries = listOf(
                    amount.copy(grammar = amount.grammar + 1).takeIf { amount.grammar < max.grammar },
                    amount.copy(vocab = amount.vocab + 1).takeIf { amount.vocab < max.vocab },
                    amount.copy(kanji = amount.kanji + 1).takeIf { amount.kanji < max.kanji },
                    amount.copy(listening = amount.listening + 1).takeIf { amount.listening < max.listening },
                    amount.copy(speaking = amount.speaking + 1).takeIf { amount.speaking < max.speaking },
                    amount.copy(reading = amount.reading + 1).takeIf { amount.reading < max.reading },
                    amount.copy(dialogue = amount.dialogue + 1).takeIf { amount.dialogue < max.dialogue },
                )
                for (t in tries) if (t != null && cost(t) <= room) { amount = t; added = true }
            }
        }

        val left = { kind: ItemKind, n: Int -> (n - done(kind)).coerceAtLeast(0) }
        val vocab = pickNew(content, settings, progress, left(ItemKind.VOCAB, amount.vocab), { it.vocab }, { it.id })
        val kanji = pickNew(content, settings, progress, left(ItemKind.KANJI, amount.kanji), { it.kanji }, { it.id })
        val grammar = pickNew(content, settings, progress, left(ItemKind.GRAMMAR, amount.grammar), { it.grammar }, { Keys.grammar(it.id) })
        val reading = readCandidates.take(left(ItemKind.READING, amount.reading))
        val dialogue = dlgCandidates.take(left(ItemKind.DIALOGUE, amount.dialogue))
        val secs = vocab.size * pace.vocab + kanji.size * pace.kanji + grammar.size * pace.grammar +
            reviews.size * pace.review +
            (amount.listening - progress.listeningToday).coerceAtLeast(0) * pace.listen +
            (amount.speaking - progress.speakingToday).coerceAtLeast(0) * pace.speak +
            reading.sumOf { pace.reading(content.levelOf(Keys.reading(it.id))) } +
            dialogue.sumOf { pace.dialogue(content.levelOf(Keys.dialogue(it.id))) }
        return DayPlan(reviews, vocab, kanji, grammar, amount.listening, amount.speaking, reading, ((secs + 59) / 60).toInt(), dialogue)
    }
}

/** 레벨별 진도 통계. */
data class LevelStats(
    val level: Level,
    val vocabTotal: Int, val vocabStarted: Int, val vocabLearned: Int,
    val kanjiTotal: Int, val kanjiStarted: Int, val kanjiLearned: Int,
    val grammarTotal: Int, val grammarStarted: Int, val grammarLearned: Int,
    val readingTotal: Int, val readingDone: Int,
    val dialogueTotal: Int = 0, val dialogueDone: Int = 0,
) {
    val percent: Int
        get() {
            val total = vocabTotal + kanjiTotal + grammarTotal + readingTotal + dialogueTotal
            val done = vocabLearned + kanjiLearned + grammarLearned + readingDone + dialogueDone
            return if (total == 0) 0 else done * 100 / total
        }
}

object Stats {
    fun level(content: Content, progress: Progress, lv: Level): LevelStats {
        val c = content[lv]
        fun started(keys: List<String>) = keys.count { it in progress.cards }
        fun learned(keys: List<String>) = keys.count { progress.cards[it]?.learned == true }
        val v = c.vocab.map { it.id }
        val k = c.kanji.map { it.id }
        val g = c.grammar.map { Keys.grammar(it.id) }
        return LevelStats(
            lv, v.size, started(v), learned(v), k.size, started(k), learned(k),
            g.size, started(g), learned(g),
            c.reading.size, c.reading.count { Keys.reading(it.id) in progress.doneReadings },
            c.dialogue.size, c.dialogue.count { Keys.dialogue(it.id) in progress.doneDialogues },
        )
    }
}
