package com.nihongoroad.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Grade { AGAIN, HARD, GOOD, EASY }

/**
 * 간격 반복 카드 상태. 날짜는 epoch day(1970-01-01부터 센 날 수).
 * stab: 기억 안정성(이만큼 지나면 기억날 확률이 90%로 떨어지는 날 수), diff: 어려움(1~10). 0이면 아직 계산 전.
 * ease는 옛 방식(SM-2) 값으로, 처음 FSRS로 계산할 때 어려움을 정하는 데만 씀.
 */
data class Card(
    val key: String,
    val reps: Int = 0,
    val lapses: Int = 0,
    val ease: Double = 2.5,
    val interval: Int = 0,
    val due: Long = 0,
    val last: Long = 0,
    val stab: Double = 0.0,
    val diff: Double = 0.0,
) {
    val learned: Boolean get() = interval >= Srs.LEARNED_DAYS
    val mature: Boolean get() = interval >= Srs.MATURE_DAYS
}

/**
 * FSRS(Anki 23.10부터 쓰는 방식) 복습 일정 계산.
 * 항목마다 안정성·어려움을 두고, 기억날 확률이 90%로 떨어지는 날에 다시 보게 함.
 * 가중치는 FSRS-4.5 기본값.
 */
object Srs {
    const val MIN_EASE = 1.3
    const val MAX_INTERVAL = 365
    const val LEARNED_DAYS = 7
    const val MATURE_DAYS = 21
    const val RETAIN = 0.9

    private val w = doubleArrayOf(
        0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031, 1.6474,
        0.1367, 1.0461, 2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755,
    )
    private const val DECAY = -0.5
    private const val FACTOR = 19.0 / 81.0

    private fun g(grade: Grade) = grade.ordinal + 1

    /** 지금 기억날 확률(0~1). */
    fun retrievability(card: Card, today: Long): Double {
        val (s, _) = state(card)
        if (s <= 0.0) return 0.0
        val t = (today - card.last).coerceAtLeast(0).toDouble()
        return (1 + FACTOR * t / s).pow(DECAY)
    }

    private fun initD(grade: Grade) = (w[4] - (g(grade) - 3) * w[5]).coerceIn(1.0, 10.0)

    /** 카드의 안정성·어려움. 옛 방식 카드는 간격과 ease로 옮겨 옴. */
    fun state(card: Card): Pair<Double, Double> {
        if (card.stab > 0.0) return card.stab to card.diff.coerceIn(1.0, 10.0)
        if (card.reps == 0 && card.interval == 0) return 0.0 to 0.0
        // ease 2.5 → 어려움 5, 1.3 → 10
        val d = (5.0 + (2.5 - card.ease) * 4.2).coerceIn(1.0, 10.0)
        return max(card.interval, 1).toDouble() to d
    }

    fun review(card: Card, grade: Grade, today: Long): Card {
        val (s0, d0) = state(card)
        val s: Double
        val d: Double
        var lapses = card.lapses
        if (s0 <= 0.0) {
            s = w[g(grade) - 1]
            d = initD(grade)
            if (grade == Grade.AGAIN) lapses += 1
        } else {
            val r = retrievability(card, today)
            val dNew = d0 - w[6] * (g(grade) - 3)
            d = (w[7] * initD(Grade.EASY) + (1 - w[7]) * dNew).coerceIn(1.0, 10.0)
            s = if (grade == Grade.AGAIN) {
                lapses += 1
                min(s0, w[11] * d0.pow(-w[12]) * ((s0 + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r)))
            } else {
                val hard = if (grade == Grade.HARD) w[15] else 1.0
                val easy = if (grade == Grade.EASY) w[16] else 1.0
                s0 * (exp(w[8]) * (11 - d0) * s0.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * hard * easy + 1)
            }
        }
        // 기억날 확률이 90%가 되는 날. 하루 단위라 틀리면 다음 날.
        val full = if (grade == Grade.AGAIN) 1 else min(MAX_INTERVAL, max(1, (s / FACTOR * (RETAIN.pow(1 / DECAY) - 1)).roundToInt()))
        // 처음 본 날은 같은 날 연습 단계가 없으니 이틀 안에 한 번 더 봄
        val ivl = if (s0 <= 0.0) min(full, 2) else full
        return card.copy(
            reps = card.reps + 1,
            lapses = lapses,
            interval = ivl,
            due = today + ivl,
            last = today,
            stab = max(0.1, s),
            diff = d,
        )
    }

    /** 오늘 복습할 카드: 기억날 확률이 낮은 것부터. */
    fun dueCards(cards: Collection<Card>, today: Long, limit: Int): List<Card> =
        cards.asSequence()
            .filter { it.due <= today }
            .sortedWith(compareBy<Card>({ retrievability(it, today) }, { it.due }))
            .take(limit)
            .toList()
}
