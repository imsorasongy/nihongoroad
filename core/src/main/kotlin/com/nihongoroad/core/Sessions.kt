package com.nihongoroad.core

import kotlin.random.Random

/**
 * 듣기와 말하기 연습 거리를 고름. 학습 레벨에서 이미 배운 것을 먼저 쓰고,
 * 모자라면 같은 레벨의 아직 안 배운 것으로 채움. 고를 때마다 섞어서 매번 다르게 나옴.
 * '아래 레벨도 포함'이면 아래 레벨에서 배운 것도 씀.
 */
object Sessions {
    private fun <T> pick(
        learned: List<T>, levelItems: List<T>, levelOf: (T) -> Level?,
        settings: Settings, n: Int, rnd: Random,
    ): List<T> {
        val atLevel = learned.filter { levelOf(it) == settings.level }.shuffled(rnd)
        val lower = if (!settings.includeLower) emptyList() else
            learned.filter { item -> levelOf(item)?.let { it < settings.level } == true }.shuffled(rnd)
        return (atLevel + lower + levelItems.shuffled(rnd)).distinct().take(n)
    }

    private fun pickVocab(content: Content, settings: Settings, progress: Progress, n: Int, rnd: Random, ok: (Vocab) -> Boolean = { true }) =
        pick(startedVocab(content, progress).filter(ok), content[settings.level].vocab.filter(ok), { content.levelOf(it.id) }, settings, n, rnd)

    private fun pickGrammar(content: Content, settings: Settings, progress: Progress, n: Int, rnd: Random) =
        pick(startedGrammar(content, progress), content[settings.level].grammar, { content.levelOf(Keys.grammar(it.id)) }, settings, n, rnd)

    private fun startedVocab(content: Content, progress: Progress): List<Vocab> =
        progress.cards.keys.asSequence().filter { it.startsWith("v:") }.mapNotNull { content.vocab(it) }.toList()

    private fun startedGrammar(content: Content, progress: Progress): List<Grammar> =
        progress.cards.keys.asSequence().filter { it.startsWith("g:") }
            .mapNotNull { content.grammar(it.removePrefix("g:")) }.toList()

    fun listening(content: Content, settings: Settings, progress: Progress, n: Int, rnd: Random): List<Question> {
        val lv = content[settings.level]
        val vocab = pickVocab(content, settings, progress, n * 2, rnd)
        val pool = lv.vocab
        val grammar = pickGrammar(content, settings, progress, 10, rnd)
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
        val fromVocab = pickVocab(content, settings, progress, n, rnd) { it.ex.isNotBlank() }
            .map { SpeakItem(it.id, it.ex, it.exr, it.exko) }
        val fromGrammar = pickGrammar(content, settings, progress, n, rnd)
            .flatMap { g -> g.ex.map { SpeakItem(Keys.grammar(g.id), it.jp, it.kana, it.ko) } }
        val half = n / 2
        val out = (fromGrammar.shuffled(rnd).take(half) + fromVocab).distinctBy { it.jp }.take(n)
        return out.shuffled(rnd)
    }

    /**
     * 더 연습할 대화 하나: 아직 안 한 것을 레벨 순서대로 먼저,
     * 다 했으면 학습 레벨에서 아무거나(같은 대화를 다시 연습).
     */
    fun nextDialogue(content: Content, settings: Settings, progress: Progress, rnd: Random): Dialogue? =
        Planner.levelOrder(settings).asSequence().flatMap { content[it].dialogue.asSequence() }
            .firstOrNull { Keys.dialogue(it.id) !in progress.doneDialogues }
            ?: content[settings.level].dialogue.randomOrNull(rnd)

    /** 역할 말하기: 맡은 사람의 대사를 말하기 문장으로. */
    fun roleLine(d: Dialogue, line: Line): SpeakItem = SpeakItem(Keys.dialogue(d.id), line.jp, line.kana, line.ko)

    /** 문법 복습: 연습 문제 하나. */
    fun grammarReview(g: Grammar, rnd: Random): Question? =
        g.q.randomOrNull(rnd)?.let { QuestionFactory.grammar(g, it, rnd) }
}
