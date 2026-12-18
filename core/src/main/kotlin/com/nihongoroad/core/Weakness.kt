package com.nihongoroad.core

import kotlin.random.Random

/** 저장된 기록 한 줄(분석에 쓰는 것만). */
data class AttemptRow(
    val day: Long, val key: String, val skill: String, val ok: Boolean,
    val given: String, val answer: String, val slip: String, val tested: String, val other: String, val src: String,
)

/**
 * 약점 하나: 이 까닭으로 틀린 횟수(errors)와 그런 착각이 시험된 횟수(chances).
 * pairs: (헷갈린 항목, 헷갈린 상대 항목). 상대를 모르면 빈 문자열.
 */
data class WeakSpot(
    val slip: Slip, val errors: Int, val chances: Int,
    val example: String, val pairs: List<Pair<String, String>>,
    /** AI 회화에서 틀린 것: (내가 한 말 전체, 틀린 조각, 맞는 조각). */
    val talk: List<TalkSlip> = emptyList(),
) {
    val line: String get() = "최근 ${chances}번 중 ${errors}번"
}

data class TalkSlip(val said: String, val wrong: String, val right: String)

/** 회화 기록에 붙이는 표시(src). */
const val TALK_SRC = "talk"

/** 같은 까닭으로 반복해서 틀리는 것 찾기. */
object Weakness {
    /** 최근 기록에서 두 번 이상 틀린 까닭을 많이 틀린 차례로. */
    fun analyze(rows: List<AttemptRow>): List<WeakSpot> {
        val bySlip = rows.filter { !it.ok && it.slip.isNotBlank() && it.slip != Slip.UNKNOWN.name }.groupBy { it.slip }
        return bySlip.mapNotNull { (name, errs) ->
            val slip = Slip.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            if (errs.size < 2) return@mapNotNull null
            val chances = rows.count { r -> r.slip == name || name in r.tested.split(',') }.coerceAtLeast(errs.size)
            val last = errs.last()
            val talk = errs.filter { it.src == TALK_SRC }.map { TalkSlip(it.other, it.given, it.answer) }.distinctBy { it.wrong + "|" + it.right }
            WeakSpot(slip, errs.size, chances, "${last.answer} → ${last.given}", errs.filter { it.src != TALK_SRC }.map { it.key to it.other }.distinct(), talk)
        }.sortedWith(compareByDescending<WeakSpot> { it.errors }.thenByDescending { it.errors.toDouble() / it.chances })
    }

    /**
     * 알아보기는 되는데 떠올리기를 아직 못 한 단어(떠올리기 연습으로 올릴 것)와,
     * 떠올리기에서 최근 틀린 단어. 둘 다 '뜻을 보고 일본어 고르기' 쪽 문제를 더 냄.
     */
    fun recallKeys(rows: List<AttemptRow>): Set<String> {
        val out = HashSet<String>()
        rows.filter { it.key.startsWith("v:") || it.key.startsWith("u:") }.groupBy { it.key }.forEach { (k, rs) ->
            val recogOk = rs.count { it.ok && (it.skill == "MEANING" || it.skill == "LISTEN" || it.skill == "READ") }
            val recallOk = rs.count { it.ok && it.skill == "FORM" }
            val recallBad = rs.lastOrNull { it.skill == "FORM" }?.ok == false
            if ((recogOk >= 2 && recallOk < 2) || recallBad) out += k
        }
        return out
    }

    /** 최근 사흘 정답률(단어·한자·문법 문제만). 기록이 적으면 null. */
    fun accuracy(rows: List<AttemptRow>, today: Long): Double? {
        val rs = rows.filter { it.day > today - 3 && it.src != "practice" && it.src != "mock" && it.src != TALK_SRC && (it.key.startsWith("v:") || it.key.startsWith("k:") || it.key.startsWith("g:") || it.key.startsWith("u:")) }
        if (rs.size < 30) return null
        return rs.count { it.ok }.toDouble() / rs.size
    }

    /** 이만큼 틀리면 반복을 멈추고 외우는 방법을 바꿈. */
    const val LEECH_LAPSES = 6

    /** 외우는 방법을 바꿀 항목. handled: 최근에 이미 다시 익힌 것. 하루 limit개까지. */
    fun leeches(progress: Progress, handled: Set<String>, limit: Int = 3): List<Card> =
        progress.cards.values.filter {
            (it.key.startsWith("v:") || it.key.startsWith("k:") || it.key.startsWith("g:") || it.key.startsWith("u:")) &&
                it.lapses >= LEECH_LAPSES && it.key !in handled
        }.sortedByDescending { it.lapses }.take(limit)
}

/** 원인별 연습 문제와, 틀린 것을 다른 모양으로 다시 내는 문제. */
object Practice {
    /** 같은 항목을 앞의 문제와 다른 모양으로. 만들 수 없으면 null. */
    fun retry(content: Content, prev: Question, progress: Progress, rnd: Random, pics: Set<String> = emptySet()): Question? =
        variant(content, prev.key, progress, rnd, pics) { q -> !(q.type == prev.type && q.prompt == prev.prompt && q.audio == prev.audio) }

    /** 항목 하나로 아무 모양의 문제(다시 보기에 씀). recall이면 뜻→일본어 쪽을 먼저. */
    fun variant(
        content: Content, key: String, progress: Progress, rnd: Random, pics: Set<String> = emptySet(),
        recall: Boolean = false, ok: (Question) -> Boolean = { true },
    ): Question? {
        val lv = content.levelOf(key)?.let { content[it] } ?: return null
        val makers: List<() -> Question?> = when (Keys.kind(key)) {
            ItemKind.VOCAB -> {
                val v = content.vocab(key) ?: return null
                val recallM = listOf<() -> Question?>(
                    { QuestionFactory.reverse(v, lv.vocab, rnd, content) },
                    { QuestionFactory.cloze(v, lv.vocab, rnd, content) },
                    { QuestionFactory.picture(v, lv.vocab, pics, rnd, content) },
                ).shuffled(rnd)
                val recog = listOf<() -> Question?>(
                    { QuestionFactory.reading(v, lv.vocab, rnd, content) },
                    { QuestionFactory.meaning(v, lv.vocab, rnd, content) },
                    { QuestionFactory.listenWord(v, lv.vocab, rnd, content) },
                ).shuffled(rnd)
                if (recall) recallM + recog else (recallM + recog).shuffled(rnd)
            }
            ItemKind.KANJI -> {
                val k = content.kanji(key) ?: return null
                val words = content.vocabWith(k.k.first()).filter { it.w != k.k }
                val learned = words.filter { it.id in progress.cards }
                val word = (learned.shuffled(rnd) + words.take(20).shuffled(rnd)).firstOrNull()
                listOf<() -> Question?>(
                    { word?.let { QuestionFactory.kanjiInWord(k, it, lv.vocab + content[content.levelOf(it.id) ?: lv.level].vocab, rnd, content) } },
                    { QuestionFactory.kanji(k, lv.kanji, rnd, content) },
                ).shuffled(rnd)
            }
            ItemKind.GRAMMAR -> {
                val g = content.grammar(key.removePrefix("g:")) ?: return null
                g.q.shuffled(rnd).map { d -> { QuestionFactory.grammar(g, d, rnd, content.allGrammar) } }
            }
            else -> return null
        }
        return makers.asSequence().mapNotNull { it() }.firstOrNull(ok)
    }

    /** 회화에서 틀린 말 고치기: 내 문장에서 틀린 곳을 비우고 맞는 쪽 고르기. */
    fun talkFix(t: TalkSlip, slip: Slip, rnd: Random): Question? {
        if (t.wrong.isBlank() || t.right.isBlank() || t.wrong == t.right) return null
        // 같은 앞뒤는 남기고 다른 곳만 비움: 公園に / 公園で → 公園（　　）, に·で
        var pre = t.wrong.commonPrefixWith(t.right).length
        var suf = t.wrong.drop(pre).commonSuffixWith(t.right.drop(pre)).length
        if (pre + suf >= t.wrong.length || pre + suf >= t.right.length) { pre = 0; suf = 0 }
        val w = t.wrong.substring(pre, t.wrong.length - suf)
        val r = t.right.substring(pre, t.right.length - suf)
        val blank = t.wrong.take(pre) + "（　　）" + t.wrong.takeLast(suf)
        val prompt = if (t.said.contains(t.wrong)) t.said.replaceFirst(t.wrong, blank) else blank
        val opts = listOf(r, w).shuffled(rnd)
        return Question(
            QType.GRAMMAR, "talk", prompt, "회화에서 틀린 말 · 맞는 쪽은?", options = opts, answer = opts.indexOf(r),
            explain = "${t.wrong} → ${t.right}", why = opts.map { if (it == w) Why(slip) else null },
        )
    }

    /** 두 소리 중 들린 쪽 고르기(작은 ょ·촉음·장음·탁음). */
    private fun minimalPair(v: Vocab, slip: Slip, rnd: Random, content: Content): Question? {
        val alt = Diagnose.soundVariants(v.r, rnd).firstOrNull { it.second == slip }?.first ?: return null
        val right = Kana.toHiragana(v.r)
        val playRight = rnd.nextBoolean()
        val heard = if (playRight) right else alt
        val other = if (playRight) alt else right
        val opts = listOf(right, alt).shuffled(rnd)
        val altWord = content.vocabByReading(alt)?.let { " · $alt = ${it.ko}" } ?: ""
        return Question(
            QType.LISTEN, v.id, "", "들린 쪽은?", heard, opts, opts.indexOf(heard),
            "$right = ${v.w}（${v.ko}）$altWord",
            why = opts.map { if (it == other) Why(slip) else null },
        )
    }

    /**
     * 약점 하나를 겨냥한 연습 n문제.
     * 소리 착각은 두 소리 듣고 고르기, 헷갈린 짝(같은 한자 단어·비슷한 소리·문형)은 둘을 섞어서,
     * 읽기 착각은 그 한자들이 든 단어 읽기, 숫자는 숫자가 든 문장 듣기.
     */
    fun forSpot(content: Content, spot: WeakSpot, progress: Progress, level: Level, rnd: Random, n: Int = 10, pics: Set<String> = emptySet()): List<Question> {
        val keys = spot.pairs.map { it.first }.distinct()
        val learnedVocab = progress.cards.keys.filter { it.startsWith("v:") }.mapNotNull { content.vocab(it) }
        val out = ArrayList<Question>()
        // 회화에서 틀린 내 문장부터(네 개까지)
        spot.talk.takeLast(4).forEach { t -> talkFix(t, spot.slip, rnd)?.let { out += it } }
        when (spot.slip) {
            Slip.LONG, Slip.YOON, Slip.DAKU, Slip.SOKU -> {
                val first = keys.mapNotNull { content.vocab(it) }
                val pool = (first + learnedVocab.shuffled(rnd) + content[level].vocab.shuffled(rnd)).distinctBy { it.id }
                for (v in pool) { if (out.size >= n) break; minimalPair(v, spot.slip, rnd, content)?.let { out += it } }
            }
            Slip.ONKUN, Slip.OTHER_READING, Slip.SHAPE -> {
                // 틀린 단어와, 그 단어의 한자가 든 다른 배운 단어
                val chars = keys.mapNotNull { content.vocab(it)?.w ?: content.kanji(it)?.k }.flatMap { it.toList() }.filter { content.kanjiOf(it) != null }.toSet()
                val words = (keys.mapNotNull { content.vocab(it) } +
                    learnedVocab.filter { v -> v.w.any { it in chars } }.shuffled(rnd) +
                    chars.flatMap { c -> content.vocabWith(c).take(6) }).distinctBy { it.id }
                for (v in words) {
                    if (out.size >= n) break
                    val lv = content.levelOf(v.id)?.let { content[it] } ?: continue
                    val q = if (spot.slip == Slip.SHAPE && rnd.nextBoolean()) QuestionFactory.reverse(v, lv.vocab, rnd, content)
                        else QuestionFactory.reading(v, lv.vocab, rnd, content)
                    q?.let { out += it }
                }
                keys.filter { it.startsWith("k:") }.mapNotNull { content.kanji(it) }.forEach { k ->
                    if (out.size < n) QuestionFactory.kanji(k, content[content.levelOf(k.id) ?: level].kanji, rnd, content)?.let { out += it }
                }
            }
            Slip.NUMBER -> {
                val pool = (learnedVocab.shuffled(rnd) + content[level].vocab.shuffled(rnd)).filter { it.exko.any { c -> c.isDigit() } }.distinctBy { it.id }
                for (v in pool) {
                    if (out.size >= n) break
                    QuestionFactory.listenSentence(v, content[content.levelOf(v.id) ?: level].vocab, rnd)?.takeIf { q -> q.why.any { it != null } }?.let { out += it }
                }
            }
            else -> {
                // 헷갈린 짝을 번갈아 냄
                val pairs = spot.pairs.flatMap { (a, b) -> listOf(a, b) }.filter { it.isNotBlank() }.distinct()
                var round = 0
                while (out.size < n && round < 3) {
                    for (k in pairs) { if (out.size >= n) break; variant(content, k, progress, rnd, pics, recall = round % 2 == 1)?.let { out += it } }
                    round++
                }
            }
        }
        return out.distinctBy { it.key + it.prompt + it.audio + it.options.joinToString() }.take(n)
    }
}
