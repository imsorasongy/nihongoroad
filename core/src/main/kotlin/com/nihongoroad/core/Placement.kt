package com.nihongoroad.core

import kotlin.random.Random

/**
 * 레벨 테스트. N5부터 레벨마다 8문제(뜻 3, 읽기 2, 문법 3)를 내고,
 * 6개 이상 맞히면 다음 레벨로, 아니면 그 레벨에서 시작.
 * 통과가 확실하거나 탈락이 확실해지면 그 레벨은 바로 끝냄.
 */
class Placement(private val content: Content, seed: Long = System.nanoTime()) {
    private val rnd = Random(seed)

    var level: Level = Level.N5
        private set
    private var block: List<Question> = makeBlock(Level.N5)
    private var index = 0
    private var right = 0
    private var wrong = 0
    var result: Level? = null
        private set
    val answered = mutableListOf<Pair<Level, Boolean>>()

    val current: Question? get() = if (result == null) block.getOrNull(index) else null
    val blockSize: Int get() = block.size
    val indexInBlock: Int get() = index

    fun answer(choice: Int) {
        val q = current ?: return
        val ok = choice == q.answer
        answered += level to ok
        if (ok) right++ else wrong++
        index++
        val need = passMark(block.size)
        when {
            right >= need -> nextLevel()
            wrong > block.size - need -> result = level
            index >= block.size -> result = level
        }
    }

    private fun nextLevel() {
        val nx = level.next
        if (nx == null) { result = Level.N1; return }
        level = nx
        block = makeBlock(nx)
        index = 0; right = 0; wrong = 0
    }

    private fun makeBlock(lv: Level): List<Question> {
        val c = content[lv]
        val vocab = c.vocab.shuffled(rnd)
        val qs = mutableListOf<Question>()
        vocab.asSequence().mapNotNull { QuestionFactory.meaning(it, c.vocab, rnd) }.take(3).forEach { qs += it }
        vocab.asSequence().drop(3).mapNotNull { QuestionFactory.reading(it, c.vocab, rnd) }.take(2).forEach { qs += it }
        c.grammar.shuffled(rnd).asSequence().filter { it.q.isNotEmpty() }.take(3)
            .forEach { g -> qs += QuestionFactory.grammar(g, g.q.random(rnd), rnd) }
        return qs.shuffled(rnd)
    }

    companion object {
        fun passMark(n: Int) = (n * 3 + 3) / 4 // 8문제면 6개
    }
}
