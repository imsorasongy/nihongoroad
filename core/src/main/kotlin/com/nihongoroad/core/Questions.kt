package com.nihongoroad.core

import kotlin.random.Random

enum class QType { MEANING, READING, KANJI, GRAMMAR, LISTEN, PICTURE }

/**
 * 객관식 문제 하나.
 * @param audio 읽어 줄 일본어(듣기 문제). 화면에는 prompt 대신 재생 버튼을 보여 줌.
 */
data class Question(
    val type: QType,
    val key: String,
    val prompt: String,
    val sub: String = "",
    val audio: String? = null,
    val options: List<String>,
    val answer: Int,
    val explain: String = "",
    /** 그림 문제: 그림을 보여 줄 단어 id. */
    val pic: String? = null,
    /** 보기마다 어떤 착각을 시험하는지(정답과 아무렇게나 고른 보기는 null). */
    val why: List<Why?> = emptyList(),
)

object QuestionFactory {
    private fun hasKanji(s: String) = s.any { it.code in 0x4E00..0x9FFF || it == '々' }

    /**
     * 정답 하나와 오답 셋을 섞어 문제를 만듦. 오답 후보가 모자라면 null.
     * diag: 착각을 알아보는 오답(까닭과 함께). 두 개까지만 쓰고, 나머지 하나는 늘 아무렇게나 고른 보기.
     */
    private fun build(
        type: QType, key: String, prompt: String, sub: String, audio: String?,
        right: String, pool: Sequence<String>, explain: String, rnd: Random,
        diag: List<Pair<String, Why>> = emptyList(),
    ): Question? {
        val d = diag.filter { it.first != right && it.first.isNotBlank() }.distinctBy { it.first }.take(2)
        val dSet = d.map { it.first }.toSet()
        val wrong = (d.map { it.first }.asSequence() + pool.filter { it != right && it.isNotBlank() && it !in dSet })
            .distinct().take(3).toList()
        if (wrong.size < 3) return null
        val opts = (wrong + right).shuffled(rnd)
        val whyOf = d.toMap()
        return Question(type, key, prompt, sub, audio, opts, opts.indexOf(right), explain, why = opts.map { whyOf[it] })
    }

    private fun koMain(ko: String) = ko.substringBefore(';').substringBefore('/').trim()
    private fun label(v: Vocab) = if (v.w != v.r) "${v.w}（${v.r}）= ${v.ko}" else "${v.w} = ${v.ko}"

    /**
     * 이 단어와 헷갈리기 쉬운 다른 단어: 모양이 비슷한 한자로 바뀐 단어, 같은 한자가 든 단어, 읽기가 한 글자 다른 단어.
     * 모양 비슷한 것을 먼저, 나머지는 섞어서.
     */
    fun lookalikes(v: Vocab, pool: List<Vocab>, c: Content?, rnd: Random): List<Pair<Vocab, Slip>> {
        val out = ArrayList<Pair<Vocab, Slip>>()
        if (c != null) {
            for ((i, ch) in v.w.withIndex()) for (s in Similar.of(ch)) {
                c.vocabByWord(v.w.substring(0, i) + s + v.w.substring(i + 1))?.let { out += it to Slip.SHAPE }
            }
            v.w.filter { hasKanji(it.toString()) }.toSet().forEach { ch ->
                c.vocabWith(ch).filter { it.w != v.w }.take(12).shuffled(rnd).take(2).forEach { out += it to Slip.SAME_KANJI }
            }
        }
        if (v.r.length >= 2) pool.asSequence()
            .filter { it.w != v.w && it.r != v.r && it.r.length == v.r.length && Speech.levenshtein(it.r, v.r) == 1 }
            .shuffled(rnd).take(2).forEach { out += it to Slip.SOUND }
        val ok = out.filter { koMain(it.first.ko) != koMain(v.ko) && it.first.w != v.w }.distinctBy { it.first.w }
        return ok.filter { it.second == Slip.SHAPE } + ok.filter { it.second != Slip.SHAPE }.shuffled(rnd)
    }

    fun meaning(v: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? {
        val same = pool.asSequence().filter { it.pos == v.pos }.shuffled(rnd)
        val any = pool.asSequence().shuffled(rnd)
        return build(
            QType.MEANING, v.id, v.w, if (v.w != v.r) v.r else "", null,
            v.ko, (same + any).map { it.ko }.filter { koMain(it) != koMain(v.ko) },
            "${v.w}（${v.r}）= ${v.ko}", rnd,
            lookalikes(v, pool, c, rnd).map { (o, s) -> o.ko to Why(s, label(o), o.id) },
        )
    }

    /** 거꾸로: 한국어 뜻을 보고 일본어 단어를 고름(떠올리기 연습). */
    fun reverse(v: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? {
        val same = pool.asSequence().filter { it.pos == v.pos && koMain(it.ko) != koMain(v.ko) }.shuffled(rnd)
        val any = pool.asSequence().filter { koMain(it.ko) != koMain(v.ko) }.shuffled(rnd)
        return build(
            QType.MEANING, v.id, koMain(v.ko), "알맞은 일본어는?", null,
            v.w, (same + any).map { it.w }, "${v.w}（${v.r}）= ${v.ko}", rnd,
            lookalikes(v, pool, c, rnd).map { (o, s) -> o.w to Why(s, label(o), o.id) },
        )
    }

    /** 그림 보고 고르기: 단어 그림을 보여 주고 알맞은 일본어를 고름. 다른 보기도 그림이 있는 단어에서 먼저 고름. */
    fun picture(v: Vocab, pool: List<Vocab>, pics: Set<String>, rnd: Random, c: Content? = null): Question? {
        if (v.id !in pics) return null
        val withPic = pool.asSequence().filter { it.id in pics && it.w != v.w && koMain(it.ko) != koMain(v.ko) }.shuffled(rnd)
        val any = pool.asSequence().filter { it.w != v.w && koMain(it.ko) != koMain(v.ko) }.shuffled(rnd)
        return build(
            QType.PICTURE, v.id, "", "그림에 맞는 말은?", null,
            v.w, (withPic + any).map { it.w }, "${v.w}（${v.r}）= ${v.ko}", rnd,
            lookalikes(v, pool, c, rnd).take(1).map { (o, s) -> o.w to Why(s, label(o), o.id) },
        )?.copy(pic = v.id)
    }

    /** 예문 빈칸: 예문에서 그 단어를 빈칸으로 만들고 알맞은 단어를 고름. 예문에 단어가 그대로 없으면 null. */
    fun cloze(v: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? {
        if (v.ex.isBlank() || v.w.isBlank() || !v.ex.contains(v.w)) return null
        val blank = v.ex.replaceFirst(v.w, "＿＿")
        val same = pool.asSequence().filter { it.pos == v.pos && it.w != v.w && !v.ex.contains(it.w) }.shuffled(rnd)
        return build(
            QType.MEANING, v.id, blank, "빈칸에 알맞은 단어는?", null,
            v.w, same.map { it.w }, "${v.ex}\n${v.exr}\n${v.exko}", rnd,
            lookalikes(v, pool, c, rnd).filter { it.first.pos == v.pos && !v.ex.contains(it.first.w) }
                .map { (o, s) -> o.w to Why(s, label(o), o.id) },
        )?.copy(explain = "${v.w}（${v.r}）= ${v.ko}\n${v.ex}\n${v.exko}")
    }

    /** 한자를 단어 안에서: 이 한자가 들어간 단어의 읽기를 고름. key는 한자 카드. */
    fun kanjiInWord(k: Kanji, word: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? =
        reading(word, pool, rnd, c)?.copy(
            key = k.id, sub = "읽는 법은?",
            explain = "${word.w}（${word.r}）= ${word.ko}\n${kanjiLine(k)}",
        )

    /**
     * 읽기 문제. 오답에는 착각을 알아보는 것을 넣음:
     * 음독·훈독을 바꾼 읽기나 모양 비슷한 한자의 단어 읽기 하나, 작은 ょ·촉음·장음·탁음 하나를 바꾼 읽기 하나.
     */
    fun reading(v: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? {
        if (!hasKanji(v.w)) return null
        val n = v.r.length
        val near = pool.asSequence().filter { kotlin.math.abs(it.r.length - n) <= 1 }.shuffled(rnd)
        fun noteOf(r: String) = c?.vocabByReading(r)?.takeIf { it.w != v.w }?.let { label(it) } ?: ""
        val byKanji = if (c == null) emptyList() else
            (Diagnose.readingSwaps(v.w, v.r, c::kanjiOf, rnd).take(2) +
                lookalikes(v, pool, c, rnd).filter { it.second == Slip.SHAPE && it.first.r != v.r }.map { (o, s) -> o.r to Why(s, label(o), o.id) })
                .shuffled(rnd).take(1)
        val bySound = Diagnose.soundVariants(v.r, rnd).take(1).map { (r, s) -> r to Why(s, noteOf(r)) }
        return build(
            QType.READING, v.id, v.w, "읽는 법은?", null,
            v.r, near.map { it.r }, "${v.w} → ${v.r}（${v.ko}）", rnd,
            (byKanji + bySound).shuffled(rnd),
        )
    }

    /** 훈독 표기 정리: 'ひと.つ' → 'ひと(つ)', 앞뒤 '-' 제거. */
    fun kun(s: String): String = s.trim('-').let { if ('.' in it) it.substringBefore('.') + "(" + it.substringAfter('.') + ")" else it }

    /** 한자 설명 한 줄: 음독·훈독과 뜻. */
    fun kanjiLine(k: Kanji): String =
        "${k.k}: 음 ${k.on.joinToString("、").ifBlank { "-" }} · 훈 ${k.kun.joinToString("、") { kun(it) }.ifBlank { "-" }}" +
            (k.m.ifBlank { k.ko }.let { " — $it" })

    /**
     * 한자 읽기: 음독이나 훈독 하나를 고름(한국식 훈음이 아니라 일본어 읽기).
     * 오답은 다른 한자의 같은 종류 읽기 중 이 한자에 없는 것. 착각을 알아보는 오답으로
     * 모양 비슷한 한자의 읽기, 이 한자의 다른 종류 읽기(음독을 물었는데 훈독), 소리 하나를 바꾼 읽기를 넣음.
     */
    fun kanji(k: Kanji, pool: List<Kanji>, rnd: Random, c: Content? = null): Question? {
        val useOn = k.on.isNotEmpty() && (k.kun.isEmpty() || rnd.nextBoolean())
        val mine = (k.on + k.kun.map { kun(it) }).toSet()
        val right = if (useOn) k.on.first() else kun(k.kun.firstOrNull() ?: return null)
        val others = pool.asSequence().filter { it.id != k.id }.shuffled(rnd)
            .mapNotNull { o -> if (useOn) o.on.firstOrNull() else o.kun.firstOrNull()?.let { kun(it) } }
            .filter { it !in mine }
        val shape = Similar.of(k.k.first()).mapNotNull { s -> (c?.kanjiOf(s) ?: pool.firstOrNull { it.k == s.toString() }) }
            .mapNotNull { o -> (if (useOn) o.on.firstOrNull() else o.kun.firstOrNull()?.let { kun(it) })?.let { it to o } }
            .filter { it.first !in mine }.map { (r, o) -> r to Why(Slip.SHAPE, "${o.k}: $r", o.id) }
        val other = (if (useOn) k.kun.map { kun(it) } else k.on).map { it to Why(Slip.ONKUN, "${k.k}의 ${if (useOn) "훈독" else "음독"}") }
        val sound = if (right.contains('(')) emptyList() else Diagnose.soundVariants(right, rnd)
            .map { (r, s) -> (if (useOn) Kana.toKatakana(r) else r) to Why(s) }.filter { it.first !in mine }
        val diag = (shape.shuffled(rnd).take(1) + other.shuffled(rnd).take(1) + sound.take(1)).shuffled(rnd)
        return build(
            QType.KANJI, k.id, k.k, if (useOn) "음독(소리 읽기)은?" else "훈독(뜻 읽기)은?", null,
            right, others, kanjiLine(k), rnd, diag,
        )
    }

    /** 문법 빈칸. all이 있으면 오답이 어떤 다른 문형인지, 활용만 다른지 붙여 둠. */
    fun grammar(g: Grammar, drill: Drill, rnd: Random, all: List<Grammar> = emptyList()): Question {
        val idx = drill.opts.indices.shuffled(rnd)
        val opts = idx.map { drill.opts[it] }
        val right = drill.opts[drill.a]
        val why = opts.map { o -> Diagnose.grammarWhy(o, right, g, all) }
        return Question(
            QType.GRAMMAR, Keys.grammar(g.id), drill.s, "빈칸에 알맞은 것은?", null,
            opts, idx.indexOf(drill.a), "${g.p}: ${g.ko}\n${drill.s.replace("＿＿", "【${drill.opts[drill.a]}】")}\n${drill.ko}",
            why = why,
        )
    }

    /** 듣기: 단어나 예문을 들려주고 뜻을 고름. */
    fun listenWord(v: Vocab, pool: List<Vocab>, rnd: Random, c: Content? = null): Question? =
        meaning(v, pool, rnd, c)?.let {
            it.copy(type = QType.LISTEN, prompt = "", sub = "잘 듣고 뜻을 고르세요", audio = v.r, explain = it.explain)
        }

    /** 숫자 하나만 바꾼 번역(예: 3시 → 4시). 숫자가 없으면 null. */
    fun numberSwap(ko: String, rnd: Random): String? {
        val m = Regex("\\d+").findAll(ko).toList().randomOrNull(rnd) ?: return null
        val n = m.value.toLongOrNull() ?: return null
        val alt = if (n <= 1 || rnd.nextBoolean()) n + 1 else n - 1
        return ko.replaceRange(m.range, alt.toString())
    }

    fun listenSentence(v: Vocab, pool: List<Vocab>, rnd: Random): Question? {
        if (v.ex.isBlank() || v.exko.isBlank()) return null
        val num = numberSwap(v.exko, rnd)?.let { listOf(it to Why(Slip.NUMBER)) }.orEmpty()
        return build(
            QType.LISTEN, v.id, "", "잘 듣고 뜻을 고르세요", v.ex,
            v.exko, pool.asSequence().shuffled(rnd).map { it.exko }, "${v.ex}\n${v.exr}\n${v.exko}", rnd, num,
        )
    }

    fun listenGrammar(g: Grammar, others: List<Grammar>, rnd: Random): Question? {
        val e = g.ex.randomOrNull(rnd) ?: return null
        val num = numberSwap(e.ko, rnd)?.let { listOf(it to Why(Slip.NUMBER)) }.orEmpty()
        return build(
            QType.LISTEN, Keys.grammar(g.id), "", "잘 듣고 뜻을 고르세요", e.jp,
            e.ko, others.asSequence().shuffled(rnd).flatMap { it.ex.asSequence() }.map { it.ko },
            "${e.jp}\n${e.kana}\n${e.ko}", rnd, num,
        )
    }
}

/** 말하기 연습 문장. */
data class SpeakItem(val key: String, val jp: String, val kana: String, val ko: String)

object Speech {
    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Double {
        val m = maxOf(a.length, b.length)
        return if (m == 0) 1.0 else 1.0 - levenshtein(a, b).toDouble() / m
    }

    /**
     * 인식된 말과 목표 문장을 비교한 점수(0~1).
     * 인식기는 한자로 돌려주기도 하므로 표기 그대로와 가나 읽기 둘 다 비교해서 높은 쪽을 씀.
     * candidates: 음성 인식기가 준 후보들.
     */
    fun score(target: SpeakItem, candidates: List<String>): Double {
        val t1 = Kana.normalize(target.jp)
        val t2 = Kana.normalize(target.kana)
        return candidates.maxOfOrNull { c ->
            val n = Kana.normalize(c)
            maxOf(similarity(n, t1), similarity(n, t2))
        } ?: 0.0
    }

    const val PASS = 0.85

    /**
     * 틀린 부분 찾기: 목표 문장(표기나 가나 중 더 비슷한 쪽)을 글자 단위로 들린 말과 맞춰 보고,
     * 글자 묶음마다 잘됨(0) / 다르게 들림(1) / 빠짐(2)을 매기고 한국어 설명을 만듦.
     */
    fun check(target: SpeakItem, candidates: List<String>): SpeakCheck {
        val t1 = Kana.normalize(target.jp)
        val t2 = Kana.normalize(target.kana)
        var best: Triple<Double, String, String>? = null // 점수, 목표, 들린 말
        for (c in candidates) {
            val n = Kana.normalize(c)
            for (t in listOf(t1, t2)) {
                val sc = similarity(n, t)
                if (best == null || sc > best.first) best = Triple(sc, t, n)
            }
        }
        val (score, t, n) = best ?: return SpeakCheck(0.0, listOf(SpeakMark(t2, 2, "")), listOf("목소리가 잘 들리지 않았어요. 조금 더 크게 또박또박 말해 보세요."))
        // 글자 단위 정렬
        val dp = Array(t.length + 1) { IntArray(n.length + 1) }
        for (i in 0..t.length) dp[i][0] = i
        for (j in 0..n.length) dp[0][j] = j
        for (i in 1..t.length) for (j in 1..n.length) {
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + if (t[i - 1] == n[j - 1]) 0 else 1)
        }
        val st = IntArray(t.length) { 2 }
        val heardAt = Array(t.length) { "" }
        var i = t.length
        var j = n.length
        while (i > 0 && j > 0) {
            val same = t[i - 1] == n[j - 1]
            if (dp[i][j] == dp[i - 1][j - 1] + (if (same) 0 else 1)) {
                st[i - 1] = if (same) 0 else 1
                if (!same) heardAt[i - 1] = n[j - 1].toString()
                i--; j--
            } else if (dp[i][j] == dp[i - 1][j] + 1) {
                i--
            } else {
                j--
            }
        }
        // 같은 결과끼리 묶기
        val marks = mutableListOf<SpeakMark>()
        var k = 0
        while (k < t.length) {
            var e = k
            while (e + 1 < t.length && st[e + 1] == st[k]) e++
            marks += SpeakMark(t.substring(k, e + 1), st[k], (k..e).joinToString("") { heardAt[it] })
            k = e + 1
        }
        val tips = marks.filter { it.status != 0 }.take(3).map { m ->
            if (m.status == 2) "'${m.text}' 부분이 안 들렸어요. 빠뜨리지 말고 말해 보세요."
            else "'${m.text}'이(가) '${m.heard}'처럼 들렸어요. " + kanaTip(m.text, m.heard)
        }
        return SpeakCheck(score, marks, tips)
    }

    private val voicedPairs = listOf("かが", "きぎ", "くぐ", "けげ", "こご", "さざ", "しじ", "すず", "せぜ", "そぞ", "ただ", "ちぢ", "つづ", "てで", "とど", "はば", "ひび", "ふぶ", "へべ", "ほぼ", "はぱ", "ひぴ", "ふぷ", "へぺ", "ほぽ")

    /** 한국 사람이 자주 틀리는 일본어 소리 짚어 주기 */
    fun kanaTip(want: String, heard: String): String {
        fun has(s: String, c: Char) = c in s
        return when {
            has(want, 'っ') != has(heard, 'っ') -> "작은 っ(촉음)는 한 박자 멈추듯 끊어 주세요."
            has(want, 'ー') != has(heard, 'ー') || (want.length != heard.length && (want.endsWith("う") || want.endsWith("い") || heard.endsWith("う"))) ->
                "장음(길게 끄는 소리)은 한 박자 더 끌어 주세요."
            want.zip(heard).any { (a, b) -> voicedPairs.any { p -> (a == p[0] && b == p[1]) || (a == p[1] && b == p[0]) } } ->
                "탁음(が·だ·ば)과 맑은 소리(か·た·は)를 구분해 주세요. 성대를 울리는지 확인해 보세요."
            "ゃゅょ".any { has(want, it) || has(heard, it) } -> "작은 ゃ·ゅ·ょ는 앞 글자와 붙여 한 박자로 말해요."
            has(want, 'ん') != has(heard, 'ん') -> "ん은 한 박자를 차지해요. 짧게 삼키지 마세요."
            else -> "천천히 또박또박 다시 말해 보세요."
        }
    }
}

/** 말하기 결과 한 묶음: 글자, 결과(0 잘됨 · 1 다르게 들림 · 2 빠짐), 들린 글자 */
data class SpeakMark(val text: String, val status: Int, val heard: String)

data class SpeakCheck(val score: Double, val marks: List<SpeakMark>, val tips: List<String>)
