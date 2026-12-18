package com.nihongoroad.core

import kotlin.random.Random

/** 통화에서 써 볼 표현 하나. label: 화면에 보일 짧은 모양, source: 오늘 글에서 그 표현이 나온 문장. */
data class TalkTarget(
    val label: String,
    val ko: String,
    val source: String,
    val grammar: Grammar? = null,
    val vocab: Vocab? = null,
) {
    /** 눌렀을 때 읽어 줄 글. */
    val say: String get() = vocab?.w ?: source.ifBlank { label }
}

/** 리나와 하는 복습 통화의 재료: 그날의 대화·독해와 배운 표현. today가 false면 지난번에 배운 날. */
data class TalkReview(
    val day: Int,
    val title: String,
    val today: Boolean,
    val dialogue: String,
    val reading: String,
    val targets: List<TalkTarget>,
) {
    /** 내가 한 말에 들어 있는 표현의 번호(0부터). 문법은 글자로 알아볼 수 있는 것만. */
    fun usedIn(text: String, grammar: Boolean = true): List<Int> =
        targets.indices.filter { i -> targets[i].let { (grammar || it.vocab != null) && TalkReviews.matches(it, text) } }
}

object TalkReviews {
    private const val GRAMMAR = 3
    private const val TOTAL = 6
    private val skipPos = setOf("pron", "pre", "num", "ctr", "suf", "int", "exp", "conj")

    /**
     * 통화에 쓸 날을 고름: 지금 날의 「문법」이나 「단어」를 마쳤으면 오늘, 아니면 바로 앞의 배운 날.
     * 카드가 있는(배운) 것만 쓰고, 배운 것이 없으면 null.
     * exact: 글자 비교로 ✓를 붙여야 할 때(폰 AI) true. 알아볼 수 없는 문법은 뺌.
     * extra: 떠올리기 연습 중이거나 자주 틀리는 단어. 두 개까지 통화에 섞음.
     */
    fun pick(content: Content, days: List<DayPack>, dayNo: Int, stepsDone: Set<DayStep>, cards: Map<String, Card>, exact: Boolean = false, extra: List<String> = emptyList()): TalkReview? {
        val start = if (DayStep.GRAMMAR in stepsDone || DayStep.WORDS in stepsDone) dayNo else dayNo - 1
        for (n in start downTo 1) {
            val pack = days.getOrNull(n - 1) ?: continue
            val base = targets(content, pack, cards, exact)
            if (base.isEmpty()) continue
            val more = extra.asSequence().mapNotNull { content.vocab(it) }
                .filter { v -> v.pos !in skipPos && v.w.length in 2..6 && base.none { it.label == v.w } && v.w.any { it.code in 0x4E00..0x9FFF || it.code in 0x30A1..0x30FA } }
                .take(2).map { TalkTarget(it.w, it.ko, it.ex, vocab = it) }.toList()
            val targets = if (more.isEmpty()) base else base.take(TOTAL - more.size) + more
            return TalkReview(
                day = n, title = pack.t, today = n == dayNo,
                dialogue = content.dialogue(pack.d)?.let { d -> d.ln.joinToString("\n") { "${d.sp.getOrNull(it.s)?.n.orEmpty()}: ${it.jp}" } }.orEmpty(),
                reading = content.reading(pack.r)?.jp.orEmpty(),
                targets = targets,
            )
        }
        return null
    }

    private fun targets(content: Content, pack: DayPack, cards: Map<String, Card>, exact: Boolean): List<TalkTarget> {
        val rnd = Random(pack.day)
        val grammar = pack.gr.distinctBy { it.id }.mapNotNull { g ->
            val item = content.grammar(g.id) ?: return@mapNotNull null
            val card = cards[Keys.grammar(g.id)] ?: return@mapNotNull null
            val t = TalkTarget(shortLabel(item.p), item.ko, Days.source(content, pack, g.f, g.`in`)?.text ?: g.f, grammar = item)
            if (exact && patterns(item.p).isEmpty()) null else t to card.reps
        }.shuffled(rnd).sortedBy { it.second }.map { it.first }.take(GRAMMAR)
        // 이야기하며 쓰기 좋은 단어: 한자나 가타카나가 있는 짧은 낱말, 덜 익힌 것 먼저
        val words = pack.voc.distinctBy { it.id }.mapNotNull { w ->
            val v = content.vocab(w.id) ?: return@mapNotNull null
            val card = cards[w.id] ?: return@mapNotNull null
            if (v.pos in skipPos || v.w.length !in 2..6 || v.w.none { it.code in 0x4E00..0x9FFF || it.code in 0x30A1..0x30FA }) return@mapNotNull null
            TalkTarget(v.w, v.ko, Days.source(content, pack, w.f, w.`in`)?.text ?: w.f, vocab = v) to card.reps
        }.shuffled(rnd).sortedBy { it.second }.map { it.first }.distinctBy { it.label }
        return grammar + words.take(TOTAL - grammar.size)
    }

    private val paren = Regex("[（(][^）)]*[）)]")

    /** 「〜ため（に）（원인・이유）」→「〜ため」처럼 화면에 보일 짧은 모양. */
    fun shortLabel(p: String): String = p.replace(paren, "").split('／', '/').first().trim().ifBlank { p }

    /**
     * 문법 이름에서 글자로 찾을 조각들을 만듦. 안쪽 목록의 조각이 차례로 다 나오면 쓴 것으로 봄.
     * 「形容詞の過去」처럼 글자로 알 수 없는 것이나 「〜に」처럼 너무 짧은 것은 빈 목록.
     */
    fun patterns(p: String): List<List<String>> {
        val body = p.replace(paren, "")
        if ("〜" !in body) return emptyList()
        return body.split('／', '/').flatMap { alt ->
            val parts = alt.trim().split('〜').map { it.trim(' ', '、', '。', '・') }.filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts.sumOf { it.length } < 2 || parts.any { Regex("形|詞|数量").containsMatchIn(it) }) emptyList()
            else expand(parts)
        }.distinct()
    }

    /** 활용과 탁음(て→で, た→だ)까지 넓힘. */
    private fun expand(parts: List<String>): List<List<String>> {
        val last = parts.last()
        val ends = linkedSetOf(last)
        when {
            last.endsWith("する") && last.length > 3 -> listOf("し", "すれ", "しよ").forEach { ends += last.dropLast(2) + it }
            last.endsWith("ます") && last.length > 3 -> listOf("まし", "ませ").forEach { ends += last.dropLast(2) + it }
            last.endsWith("です") && last.length > 3 -> ends += last.dropLast(2)
            last.endsWith("ない") && last.length > 3 -> listOf("なく", "なか", "ありません").forEach { ends += last.dropLast(2) + it }
            last.endsWith("る") && last.length > 2 -> ends += last.dropLast(1)
            last.endsWith("だ") && last.length > 2 -> ends += last.dropLast(1)
        }
        val all = ends.map { parts.dropLast(1) + it }
        fun voiced(s: String) = when (s.first()) { 'て' -> "で" + s.drop(1); 'た' -> "だ" + s.drop(1); else -> s }
        return (all + all.map { l -> l.map { voiced(it) } }).distinct()
    }

    fun matches(t: TalkTarget, text: String): Boolean {
        val s = text.replace(Regex("[\\s　、。！？!?]"), "")
        t.vocab?.let { v ->
            val stems = WordFinder.stemsOf(v).flatMap { st ->
                // 「見」처럼 한 글자만 남으면 「意見」에도 걸려서, 뒤에 오는 글자까지 봄
                if (st.length > 1) listOf(st) else if (v.pos == "v2") "たてまなられよず".map { st + it } else emptyList()
            }
            val suru = if (v.pos == "v3" && v.w.length > 2 && v.w.endsWith("する")) listOf(v.w.dropLast(2) + "し") else emptyList()
            return (stems + suru + v.w).any { it in s } || (v.r.length >= 3 && v.r in s)
        }
        val g = t.grammar ?: return false
        return patterns(g.p).any { parts ->
            var i = 0
            parts.all { p -> s.indexOf(p, i).let { at -> if (at < 0) false else { i = at + p.length; true } } }
        }
    }
}
