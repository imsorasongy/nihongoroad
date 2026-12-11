package com.nihongoroad.core

/** 하루 공부 시간에 따른 분량. */
data class Quota(
    val newVocab: Int,
    val newKanji: Int,
    val newGrammar: Int,
    val reviewCap: Int,
    val listening: Int,
    val speaking: Int,
    val reading: Int,
) {
    /** 대략 걸리는 시간(초). 복습은 실제 개수로 계산. */
    fun estimateSeconds(reviews: Int): Int =
        newVocab * 40 + newKanji * 50 + newGrammar * 240 + reviews * 10 +
            listening * 30 + speaking * 40 + reading * 360

    companion object {
        private val table = sortedMapOf(
            30 to Quota(10, 4, 1, 80, 5, 5, 0),
            45 to Quota(15, 6, 1, 120, 6, 6, 1),
            60 to Quota(20, 8, 2, 150, 8, 8, 1),
            90 to Quota(25, 10, 2, 200, 10, 10, 1),
            120 to Quota(30, 12, 3, 250, 12, 12, 2),
        )

        fun forMinutes(minutes: Int): Quota {
            val m = minutes.coerceIn(30, 120)
            return table.headMap(m + 1).values.last()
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
    /** 오늘 이미 새로 시작한 항목 수(종류별). */
    val newToday: Map<ItemKind, Int> = emptyMap(),
)

data class DayPlan(
    val reviews: List<Card>,
    val newVocab: List<Vocab>,
    val newKanji: List<Kanji>,
    val newGrammar: List<Grammar>,
    val listening: Int,
    val speaking: Int,
    val reading: List<Reading>,
    val estimateMinutes: Int,
) {
    val isEmpty: Boolean
        get() = reviews.isEmpty() && newVocab.isEmpty() && newKanji.isEmpty() &&
            newGrammar.isEmpty() && reading.isEmpty()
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

    fun plan(content: Content, settings: Settings, progress: Progress, today: Long): DayPlan {
        val q = Quota.forMinutes(settings.minutes)
        val dueTotal = progress.cards.values.count { it.due <= today }
        // 밀린 복습이 하루 몫을 넘으면 새 항목을 절반으로 줄여서 복습이 쌓이지 않게 함
        val scale = { n: Int -> if (dueTotal > q.reviewCap) (n + 1) / 2 else n }
        val left = { kind: ItemKind, n: Int -> (scale(n) - (progress.newToday[kind] ?: 0)).coerceAtLeast(0) }
        val reviews = Srs.dueCards(progress.cards.values, today, q.reviewCap)
        val vocab = pickNew(content, settings, progress, left(ItemKind.VOCAB, q.newVocab), { it.vocab }, { it.id })
        val kanji = pickNew(content, settings, progress, left(ItemKind.KANJI, q.newKanji), { it.kanji }, { it.id })
        val grammar = pickNew(content, settings, progress, left(ItemKind.GRAMMAR, q.newGrammar), { it.grammar }, { Keys.grammar(it.id) })
        val reading = levelOrder(settings).asSequence()
            .flatMap { content[it].reading.asSequence() }
            .filter { Keys.reading(it.id) !in progress.doneReadings }
            .take(left(ItemKind.READING, q.reading))
            .toList()
        val secs = vocab.size * 40 + kanji.size * 50 + grammar.size * 240 + reviews.size * 10 +
            q.listening * 30 + q.speaking * 40 + reading.size * 360
        return DayPlan(reviews, vocab, kanji, grammar, q.listening, q.speaking, reading, (secs + 59) / 60)
    }
}

/** 레벨별 진도 통계. */
data class LevelStats(
    val level: Level,
    val vocabTotal: Int, val vocabStarted: Int, val vocabLearned: Int,
    val kanjiTotal: Int, val kanjiStarted: Int, val kanjiLearned: Int,
    val grammarTotal: Int, val grammarStarted: Int, val grammarLearned: Int,
    val readingTotal: Int, val readingDone: Int,
) {
    val percent: Int
        get() {
            val total = vocabTotal + kanjiTotal + grammarTotal + readingTotal
            val done = vocabLearned + kanjiLearned + grammarLearned + readingDone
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
        )
    }
}
