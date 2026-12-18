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
                0, 1 -> QuestionFactory.listenWord(v, pool, rnd, content)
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

    /**
     * 오늘의 미니테스트: 오늘 공부한 단어·한자·문법에서 n문제.
     * 오늘 처음 배운 것과 틀린 적 있는 것을 먼저 냄. 단어는 뜻·거꾸로(뜻→단어)·읽기 문제를 섞음.
     * 오늘 한 것이 모자라면 최근 사흘 안에 본 것으로 채움.
     */
    fun miniTest(content: Content, progress: Progress, today: Long, n: Int, rnd: Random, recall: Set<String> = emptySet()): List<Question> {
        fun kindOk(k: String) = k.startsWith("v:") || k.startsWith("k:") || k.startsWith("g:")
        val todays = progress.cards.values.filter { kindOk(it.key) && it.last == today }
        val recent = progress.cards.values.filter { kindOk(it.key) && it.last in (today - 3) until today }
        val ordered = todays.shuffled(rnd).sortedByDescending { (if (it.reps <= 1) 2 else 0) + (if (it.lapses > 0) 1 else 0) } +
            recent.shuffled(rnd)
        val out = mutableListOf<Question>()
        var vi = 0
        for (c in ordered) {
            if (out.size >= n) break
            val lv = content.levelOf(c.key)?.let { content[it] } ?: continue
            val q = when (Keys.kind(c.key)) {
                ItemKind.VOCAB -> content.vocab(c.key)?.let { v ->
                    // 떠올리기 단계의 단어는 뜻을 보고 일본어 고르기
                    when (if (c.key in recall) 0 else vi++ % 3) {
                        0 -> QuestionFactory.reverse(v, lv.vocab, rnd, content)
                        1 -> QuestionFactory.reading(v, lv.vocab, rnd, content) ?: QuestionFactory.reverse(v, lv.vocab, rnd, content)
                        else -> QuestionFactory.meaning(v, lv.vocab, rnd, content)
                    }
                }
                ItemKind.KANJI -> content.kanji(c.key)?.let { k ->
                    (if (vi++ % 2 == 0) kanjiInWord(content, k, progress, rnd) else null) ?: QuestionFactory.kanji(k, lv.kanji, rnd, content)
                }
                ItemKind.GRAMMAR -> content.grammar(c.key.removePrefix("g:"))?.let { grammarReview(it, rnd, content.allGrammar) }
                else -> null
            }
            if (q != null) out += q
        }
        return out.shuffled(rnd)
    }

    /** 이만큼 틀리면 '약한 항목'. */
    const val WEAK_LAPSES = 4

    /** 자주 틀리는 단어·한자(많이 틀린 것부터). */
    fun weak(progress: Progress, limit: Int = 50): List<Card> =
        progress.cards.values.filter { (it.key.startsWith("v:") || it.key.startsWith("k:")) && it.lapses >= WEAK_LAPSES }
            .sortedByDescending { it.lapses }.take(limit)

    /**
     * 다지기: 단어·한자 카드를 마친 뒤 그 항목으로 푸는 문제.
     * 단어는 뜻→일본어 떠올리기, 듣고 뜻 고르기, 예문 빈칸을 돌아가며 내고,
     * 한자는 그 한자가 들어간 단어의 읽기(배운 단어 먼저)를 냄. 약한 항목은 한 문제 더.
     */
    fun drill(content: Content, keys: List<String>, progress: Progress, rnd: Random, max: Int = 20, pics: Set<String> = emptySet(), recall: Set<String> = emptySet()): List<Question> {
        val out = mutableListOf<Question>()
        var t = 0
        for (key in keys.distinct()) {
            val lv = content.levelOf(key)?.let { content[it] } ?: continue
            val weak = (progress.cards[key]?.lapses ?: 0) >= WEAK_LAPSES
            when (Keys.kind(key)) {
                ItemKind.VOCAB -> {
                    val v = content.vocab(key) ?: continue
                    val makers = listOf<() -> Question?>(
                        { QuestionFactory.picture(v, lv.vocab, pics, rnd, content) ?: QuestionFactory.reverse(v, lv.vocab, rnd, content) },
                        { QuestionFactory.listenWord(v, lv.vocab, rnd, content) },
                        { QuestionFactory.cloze(v, lv.vocab, rnd, content) },
                    )
                    val first = if (key in recall) (if (rnd.nextBoolean()) 0 else 2) else t++ % 3
                    val order = (0 until 3).map { makers[(first + it) % 3] }
                    val qs = order.asSequence().mapNotNull { it() }.take(if (weak) 2 else 1).toList()
                    out += qs
                }
                ItemKind.KANJI -> {
                    val k = content.kanji(key) ?: continue
                    val inWord = kanjiInWord(content, k, progress, rnd)
                    val reading = QuestionFactory.kanji(k, lv.kanji, rnd, content)
                    out += listOfNotNull(inWord ?: reading, if (weak && inWord != null) reading else null)
                }
                else -> {}
            }
        }
        return out.shuffled(rnd).take(max)
    }

    /** 한자가 들어간 단어(배운 단어 먼저, 없으면 한자 카드의 예시 단어)의 읽기 문제. */
    private fun kanjiInWord(content: Content, k: Kanji, progress: Progress, rnd: Random): Question? {
        val lv = content.levelOf(k.id)?.let { content[it] } ?: return null
        val words = content.vocabWith(k.k.first()).filter { it.w != k.k }
        val learned = words.filter { it.id in progress.cards }
        val fromCard = k.w.filter { it.size >= 3 && it[0] != k.k }.map { Vocab(k.id, it[0], it[1], it[2]) }
        val word = (learned.shuffled(rnd) + words.take(30).shuffled(rnd) + fromCard.shuffled(rnd)).firstOrNull() ?: return null
        return QuestionFactory.kanjiInWord(k, word, lv.vocab + content[content.levelOf(word.id) ?: lv.level].vocab, rnd, content)
    }

    /** 문법 복습: 연습 문제 하나. */
    fun grammarReview(g: Grammar, rnd: Random, all: List<Grammar> = emptyList()): Question? =
        g.q.randomOrNull(rnd)?.let { QuestionFactory.grammar(g, it, rnd, all) }
}
