package com.nihongoroad.core

import kotlin.random.Random

/** 모의고사 과목. passage: 독해 문제일 때 함께 보여 줄 본문. */
data class MockQ(val section: Int, val q: Question, val passage: String? = null)

/** JLPT 흉내 모의고사. 실제 시험과 같은 합격 기준(전체 60%, 과목마다 1/3 이상)으로 채점. */
object Mock {
    val sections = listOf("문자·어휘", "문법", "독해", "청해")
    val counts = listOf(15, 10, 4, 8)

    fun minutes(level: Level): Int = when (level) {
        Level.N5 -> 30; Level.N4 -> 35; Level.N3 -> 40; Level.N2 -> 45; Level.N1 -> 50
    }

    fun build(content: Content, level: Level, rnd: Random): List<MockQ> {
        val lv = content[level]
        val out = ArrayList<MockQ>()
        // 문자·어휘: 읽기, 뜻, 예문 빈칸, 한자 읽기를 섞음
        val vocab = lv.vocab.shuffled(rnd)
        var vi = 0
        var guard = 0
        while (out.count { it.section == 0 } < counts[0] && guard++ < 400) {
            val v = vocab.getOrNull(vi++ % vocab.size.coerceAtLeast(1)) ?: break
            val q = when (vi % 4) {
                0 -> QuestionFactory.reading(v, lv.vocab, rnd, content)
                1 -> QuestionFactory.cloze(v, lv.vocab, rnd, content)
                2 -> QuestionFactory.reverse(v, lv.vocab, rnd, content)
                else -> lv.kanji.randomOrNull(rnd)?.let { QuestionFactory.kanji(it, lv.kanji, rnd, content) }
            }
            if (q != null && out.none { it.q.key == q.key }) out += MockQ(0, q)
        }
        // 문법
        lv.grammar.filter { it.q.isNotEmpty() }.shuffled(rnd).take(counts[1]).forEach { g ->
            out += MockQ(1, QuestionFactory.grammar(g, g.q.random(rnd), rnd, content.allGrammar))
        }
        // 독해: 본문 두 편에서 두 문제씩
        lv.reading.filter { it.qs.size >= 2 }.shuffled(rnd).take(2).forEach { r ->
            r.qs.shuffled(rnd).take(2).forEach { rq ->
                val idx = rq.opts.indices.shuffled(rnd)
                out += MockQ(
                    2, Question(QType.MEANING, Keys.reading(r.id), rq.q, "", null, idx.map { rq.opts[it] }, idx.indexOf(rq.a)),
                    passage = r.jp,
                )
            }
        }
        // 청해
        var li = 0
        guard = 0
        while (out.count { it.section == 3 } < counts[3] && guard++ < 200) {
            val v = vocab.randomOrNull(rnd) ?: break
            val q = when (li++ % 3) {
                0 -> QuestionFactory.listenSentence(v, lv.vocab, rnd)
                1 -> lv.grammar.randomOrNull(rnd)?.let { QuestionFactory.listenGrammar(it, lv.grammar, rnd) }
                else -> QuestionFactory.listenWord(v, lv.vocab, rnd, content)
            }
            if (q != null && out.none { it.q.audio == q.audio }) out += MockQ(3, q)
        }
        return out
    }

    data class Result(val score: Int, val bySection: List<Pair<Int, Int>>, val passed: Boolean)

    /** answers: 문제마다 고른 번호(안 골랐으면 null). */
    fun grade(qs: List<MockQ>, answers: List<Int?>): Result {
        val by = sections.indices.map { s ->
            val idx = qs.indices.filter { qs[it].section == s }
            idx.count { answers.getOrNull(it) == qs[it].q.answer } to idx.size
        }
        val right = by.sumOf { it.first }
        val total = by.sumOf { it.second }.coerceAtLeast(1)
        val score = (right * 100 + total / 2) / total
        val each = by.all { (r, n) -> n == 0 || r * 3 >= n }
        return Result(score, by, score >= 60 && each)
    }
}
