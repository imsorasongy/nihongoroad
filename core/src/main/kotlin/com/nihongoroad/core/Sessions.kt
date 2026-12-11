package com.nihongoroad.core

import kotlin.random.Random

/** 듣기와 말하기 연습 거리를 고름. 이미 배운 것 위주로, 모자라면 지금 레벨에서 채움. */
object Sessions {
    private fun startedVocab(content: Content, progress: Progress): List<Vocab> =
        progress.cards.keys.asSequence().filter { it.startsWith("v:") }.mapNotNull { content.vocab(it) }.toList()

    private fun startedGrammar(content: Content, progress: Progress): List<Grammar> =
        progress.cards.keys.asSequence().filter { it.startsWith("g:") }
            .mapNotNull { content.grammar(it.removePrefix("g:")) }.toList()

    private fun fill(learned: List<Vocab>, fallback: List<Vocab>, n: Int, rnd: Random): List<Vocab> {
        val out = learned.shuffled(rnd).take(n).toMutableList()
        if (out.size < n) out += fallback.filter { it !in out }.take(n - out.size)
        return out
    }

    fun listening(content: Content, settings: Settings, progress: Progress, n: Int, rnd: Random): List<Question> {
        val lv = content[settings.level]
        val vocab = fill(startedVocab(content, progress), lv.vocab, n * 2, rnd)
        val pool = lv.vocab
        val grammar = startedGrammar(content, progress).ifEmpty { lv.grammar.take(10) }
        val out = mutableListOf<Question>()
        var i = 0
        for (v in vocab) {
            if (out.size >= n) break
            val q = when (i++ % 5) {
                0, 1 -> QuestionFactory.listenWord(v, pool, rnd)
                2, 3 -> QuestionFactory.listenSentence(v, pool, rnd)
                else -> grammar.randomOrNull(rnd)?.let { QuestionFactory.listenGrammar(it, lv.grammar, rnd) }
            }
            if (q != null) out += q
        }
        return out
    }

    fun speaking(content: Content, settings: Settings, progress: Progress, n: Int, rnd: Random): List<SpeakItem> {
        val lv = content[settings.level]
        val fromVocab = fill(startedVocab(content, progress), lv.vocab, n, rnd)
            .filter { it.ex.isNotBlank() }
            .map { SpeakItem(it.id, it.ex, it.exr, it.exko) }
        val fromGrammar = startedGrammar(content, progress).ifEmpty { lv.grammar.take(5) }
            .flatMap { g -> g.ex.map { SpeakItem(Keys.grammar(g.id), it.jp, it.kana, it.ko) } }
        val half = n / 2
        val out = (fromGrammar.shuffled(rnd).take(half) + fromVocab).distinctBy { it.jp }.take(n)
        return out.shuffled(rnd)
    }

    /** 문법 복습: 연습 문제 하나. */
    fun grammarReview(g: Grammar, rnd: Random): Question? =
        g.q.randomOrNull(rnd)?.let { QuestionFactory.grammar(g, it, rnd) }
}
