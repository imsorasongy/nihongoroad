package com.nihongoroad.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Grade { AGAIN, HARD, GOOD, EASY }

/** 간격 반복 카드 상태. 날짜는 epoch day(1970-01-01부터 센 날 수). */
data class Card(
    val key: String,
    val reps: Int = 0,
    val lapses: Int = 0,
    val ease: Double = 2.5,
    val interval: Int = 0,
    val due: Long = 0,
    val last: Long = 0,
) {
    val learned: Boolean get() = interval >= Srs.LEARNED_DAYS
    val mature: Boolean get() = interval >= Srs.MATURE_DAYS
}

/** SM-2를 단순하게 줄인 복습 일정 계산. */
object Srs {
    const val MIN_EASE = 1.3
    const val MAX_INTERVAL = 365
    const val LEARNED_DAYS = 7
    const val MATURE_DAYS = 21

    fun review(card: Card, grade: Grade, today: Long): Card {
        var ease = card.ease
        var lapses = card.lapses
        val interval: Int = when (grade) {
            Grade.AGAIN -> { lapses += 1; ease -= 0.2; 1 } // 까먹었으면 다음 날 다시
            Grade.HARD -> { ease -= 0.15; max(1, (card.interval * 1.2).roundToInt()) }
            Grade.GOOD -> goodInterval(card)
            Grade.EASY -> { ease += 0.15; max(goodInterval(card) + 1, (goodInterval(card) * 1.3).roundToInt()) }
        }
        ease = max(MIN_EASE, ease)
        val capped = min(MAX_INTERVAL, interval)
        return card.copy(
            reps = card.reps + 1,
            lapses = lapses,
            ease = ease,
            interval = capped,
            due = today + capped,
            last = today,
        )
    }

    private fun goodInterval(card: Card): Int = when {
        card.interval <= 0 -> if (card.reps == 0) 1 else 1
        card.interval == 1 -> 3
        else -> (card.interval * card.ease).roundToInt()
    }

    /** 오늘 복습할 카드: 기한이 지난 것부터, 그다음 간격이 짧은 것부터. */
    fun dueCards(cards: Collection<Card>, today: Long, limit: Int): List<Card> =
        cards.asSequence()
            .filter { it.due <= today }
            .sortedWith(compareBy<Card>({ it.due }, { it.interval }))
            .take(limit)
            .toList()
}
