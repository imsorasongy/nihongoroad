package com.nihongoroad.core

/** 공부한 기록을 모은 값(레벨·배지 계산에 씀). */
data class Totals(
    val newVocab: Int = 0,
    val newKanji: Int = 0,
    val newGrammar: Int = 0,
    val reviews: Int = 0,
    val readings: Int = 0,
    val dialogues: Int = 0,
    val listens: Int = 0,
    val speaks: Int = 0,
    val aiTalks: Int = 0,
    val mocks: Int = 0,
    val mockPassed: Int = 0,
    val activeDays: Int = 0,
    val bestStreak: Int = 0,
    val vocabCards: Int = 0,
    val kanjiCards: Int = 0,
    val grammarCards: Int = 0,
)

data class LevelInfo(val level: Int, val xp: Int, val into: Int, val need: Int, val title: String) {
    val ratio: Float get() = if (need == 0) 0f else into.toFloat() / need
}

/** 경험치와 레벨. 경험치는 공부 기록에서 계산함(따로 저장하지 않음). */
object Xp {
    fun of(t: Totals): Int =
        t.newVocab * 10 + t.newKanji * 12 + t.newGrammar * 15 + t.reviews * 3 +
            t.readings * 40 + t.dialogues * 40 + t.listens * 3 + t.speaks * 4 + t.aiTalks * 5 + t.mocks * 80

    /** 레벨 l에서 l+1로 가는 데 드는 경험치. */
    fun need(l: Int): Int = 200 + 100 * l

    private val titles = listOf(
        1 to "첫걸음", 3 to "새싹 학습자", 6 to "초급 여행자", 13 to "통역 견습",
        20 to "일본 생활자", 30 to "일본어 능숙자", 45 to "통역사", 60 to "일본어 달인",
    )

    fun title(level: Int): String = titles.last { level >= it.first }.second

    /** 다음 칭호가 나오는 레벨(없으면 null). */
    fun nextTitleAt(level: Int): Int? = titles.firstOrNull { it.first > level }?.first

    fun level(xp: Int): LevelInfo {
        var l = 1
        var left = xp
        while (left >= need(l)) { left -= need(l); l++ }
        return LevelInfo(l, xp, left, need(l), title(l))
    }

    /** 날짜 목록에서 가장 길게 이어진 날 수. */
    fun bestStreak(days: Collection<Long>): Int {
        val s = days.toSortedSet()
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in s) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }
}

/** 배지 하나. value: 지금까지 한 양을 꺼내는 함수. */
class Badge(val id: String, val name: String, val desc: String, val target: Int, val value: (Totals) -> Int) {
    fun progress(t: Totals): Int = value(t).coerceAtMost(target)
    fun earned(t: Totals): Boolean = value(t) >= target
}

object Badges {
    val all: List<Badge> = listOf(
        Badge("first", "첫걸음", "처음으로 공부했어요", 1) { it.activeDays },
        Badge("streak3", "3일 연속", "3일 이어서 공부했어요", 3) { it.bestStreak },
        Badge("streak7", "7일 연속", "일주일 내내 공부했어요", 7) { it.bestStreak },
        Badge("streak30", "30일 연속", "한 달 동안 하루도 안 빠졌어요", 30) { it.bestStreak },
        Badge("streak100", "100일 연속", "100일 동안 이어서 공부했어요", 100) { it.bestStreak },
        Badge("vocab100", "단어 100", "단어 100개를 배웠어요", 100) { it.vocabCards },
        Badge("vocab500", "단어 500", "단어 500개를 배웠어요", 500) { it.vocabCards },
        Badge("vocab1000", "단어 1000", "단어 1000개를 배웠어요", 1000) { it.vocabCards },
        Badge("vocab3000", "단어 3000", "단어 3000개를 배웠어요", 3000) { it.vocabCards },
        Badge("kanji100", "한자 100", "한자 100자를 배웠어요", 100) { it.kanjiCards },
        Badge("kanji500", "한자 500", "한자 500자를 배웠어요", 500) { it.kanjiCards },
        Badge("grammar50", "문법 50", "문법 50개를 배웠어요", 50) { it.grammarCards },
        Badge("reading10", "독해 10편", "독해 10편을 읽었어요", 10) { it.readings },
        Badge("dialogue10", "대화 10개", "대화 10개를 연습했어요", 10) { it.dialogues },
        Badge("rina", "리나와 대화", "리나에게 일본어로 30번 말했어요", 30) { it.aiTalks },
        Badge("mock", "모의고사 합격", "모의고사에서 합격선을 넘었어요", 1) { it.mockPassed },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** 아직 못 받은 것 중 가장 가까운 배지. */
    fun next(t: Totals): Badge? = all.filter { !it.earned(t) }.maxByOrNull { it.progress(t).toDouble() / it.target }
}
