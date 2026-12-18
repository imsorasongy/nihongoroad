package com.nihongoroad.core

import kotlin.random.Random

/** 틀린 까닭. label: 통계에 쓸 짧은 이름, say: 틀린 직후 보여 줄 말. */
enum class Slip(val label: String, val say: String) {
    LONG("장음", "장음(길게 읽는 소리)을 놓쳤어요"),
    YOON("작은 ゃゅょ", "작은 ゃ·ゅ·ょ를 놓쳤어요"),
    DAKU("탁음", "탁음(゛)·반탁음(゜)을 헷갈렸어요"),
    SOKU("작은 っ", "작은 っ(촉음)를 놓쳤어요"),
    ONKUN("음독·훈독", "음독과 훈독을 바꿔 읽었어요"),
    OTHER_READING("다른 읽기", "같은 한자의 다른 읽기를 골랐어요"),
    SHAPE("비슷한 한자", "모양이 비슷한 한자와 헷갈렸어요"),
    SOUND("소리 비슷한 말", "소리가 비슷한 다른 말과 헷갈렸어요"),
    SAME_KANJI("같은 한자 단어", "같은 한자가 든 다른 단어와 헷갈렸어요"),
    SYNONYM("뜻 비슷한 말", "뜻이 비슷한 다른 말과 헷갈렸어요"),
    GRAMMAR("비슷한 문형", "비슷한 다른 문형과 헷갈렸어요"),
    CONJ("활용", "활용 형태(어미)를 틀렸어요"),
    PARTICLE("조사", "조사를 헷갈렸어요"),
    NUMBER("숫자", "숫자·시각을 잘못 들었어요"),
    UNKNOWN("모름", "");

    /** 소리를 들어 보면 구별되는 실수. */
    val bySound: Boolean get() = this in setOf(LONG, YOON, DAKU, SOKU, ONKUN, OTHER_READING, SOUND)
}

/** 오답 보기 하나가 어떤 착각인지. note: 그 보기가 실제로 뜻하는 것(예: 'びよういん = 미용실'). */
data class Why(val slip: Slip, val note: String = "", val with: String = "")

/** 모양이 비슷해서 자주 헷갈리는 한자 묶음. */
object Similar {
    private val groups = listOf(
        "待持特侍時詩寺", "未末", "士土", "人入八", "己已巳", "問間聞門閉開関", "微徴徹", "績積責債",
        "険検験剣", "復複腹履", "低底抵", "官管館", "義議儀犠", "適摘敵滴", "違偉緯", "講構購溝",
        "識織職", "輸輪論倫", "増贈憎層", "鳥島烏", "犬大太丈", "千干", "午牛", "玉王主", "住注柱往",
        "名各", "右石左", "今令", "夫天失矢", "目日白自百", "貝見具", "本木休体", "刀力", "万方",
        "宇字", "拾捨", "祖租組粗", "坂板阪販版", "飯飲", "試式武", "視現", "側測則", "径経軽",
        "練錬", "録緑", "季委", "栄営労", "暖援緩", "逆送", "植直値置", "師帥", "貨貸資", "際祭察",
        "環還", "術街衝", "群郡", "署暑著諸緒", "博簿薄", "券巻", "借措惜", "晴清精情請静", "完院",
        "宮官", "客容", "雪雲", "冬終", "姉妹", "弟第", "読続", "話語", "記紀起", "計針", "近折",
        "遠園", "校交", "鳴鳩", "田由甲申", "少小", "内肉", "味妹", "鈴齢", "苦若", "石岩", "炎淡談",
        "暮墓幕募慕", "徒従", "遺遣", "勧観権歓", "徳聴", "採菜彩", "療寮僚", "提堤", "推進", "刊刑",
        "処拠", "陽場湯傷", "悔海梅毎", "税脱説鋭", "密蜜", "歴暦", "壊懐", "燥操繰", "概慨",
        "挟狭峡", "皆階", "貴遺", "治始台", "線緑綿", "旅族", "思恩", "因困回", "母毋", "式代",
        "鳥烏", "未味", "辛幸", "免兔", "侯候", "崎埼", "帳張", "郵垂", "絡格", "険陰", "清請",
        "使便", "活話", "持特", "員買", "貧貪", "減滅", "既即", "延廷", "撤徹", "派脈",
        "壇檀", "倍培陪賠", "棒俸奉", "眠眼", "棒棟", "形刑", "練綿",
    )
    private val map: Map<Char, Set<Char>> by lazy {
        val m = HashMap<Char, MutableSet<Char>>()
        for (g in groups) for (c in g) for (o in g) if (o != c) m.getOrPut(c) { LinkedHashSet() } += o
        m
    }

    fun of(c: Char): Set<Char> = map[c].orEmpty()
}

/** 틀린 까닭 알아내기. */
object Diagnose {
    private const val SMALL = "ぁぃぅぇぉゃゅょゎ"
    private const val LARGE = "あいうえおやゆよわ"
    private const val DAKU_FROM = "がぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽゔ"
    private const val DAKU_TO = "かきくけこさしすせそたちつてとはひふへほはひふへほう"

    private fun h(s: String) = Kana.toHiragana(s.trim()).filter { it != ' ' && it != '　' && it != '・' && it != '～' && it != '〜' }

    /** 글자의 모음(あいうえお 중 하나). 모르면 null. */
    private fun vowel(c: Char): Char? {
        val rows = listOf("あかさたなはまやらわがざだばぱぁゃゎ", "いきしちにひみりぎじぢびぴぃ", "うくすつぬふむゆるぐずづぶぷぅゅゔ", "えけせてねへめれげぜでべぺぇ", "おこそとのほもよろをごぞどぼぽぉょ")
        rows.forEachIndexed { i, r -> if (c in r) return "あいうえお"[i] }
        return null
    }

    private fun yoonFold(s: String) = s.map { c -> SMALL.indexOf(c).let { if (it >= 0) LARGE[it] else c } }.joinToString("")
    private fun sokuFold(s: String) = s.filter { it != 'っ' }
    private fun dakuFold(s: String) = s.map { c -> DAKU_FROM.indexOf(c).let { if (it >= 0) DAKU_TO[it] else c } }.joinToString("")

    private fun isLongAt(s: String, j: Int): Boolean {
        val c = s[j]
        val v = if (j > 0) vowel(s[j - 1]) else null
        return c == 'ー' || (v != null && (c == v || (c == 'う' && (v == 'お' || v == 'う')) || (c == 'い' && v == 'え')))
    }

    /** 장음을 없앤 모양: こうこう→ここ, おかあさん→おかさん, せんせい→せんせ, コーヒー→こひ. */
    fun longFold(s: String): String = buildString {
        for (j in s.indices) if (j == 0 || !isLongAt(s, j)) append(s[j])
    }

    /** 두 가나 읽기의 차이가 소리 하나의 착각인지. 같거나 상관없으면 null. */
    fun kana(right: String, given: String): Slip? {
        val a = h(right)
        val b = h(given)
        if (a.isEmpty() || b.isEmpty() || a == b) return null
        if (!a.all { Kana.isKana(it) } || !b.all { Kana.isKana(it) }) return null
        if (yoonFold(a) == yoonFold(b)) return Slip.YOON
        if (sokuFold(a) == sokuFold(b)) return Slip.SOKU
        if (longFold(a) == longFold(b)) return Slip.LONG
        if (dakuFold(a) == dakuFold(b)) return Slip.DAKU
        val all = { s: String -> dakuFold(longFold(sokuFold(yoonFold(s)))) }
        if (all(a) == all(b)) return Slip.LONG
        return null
    }

    /** 읽기에서 소리 하나만 바꾼 오답들(작은 ょ, 촉음, 장음, 탁음). */
    fun soundVariants(r: String, rnd: Random): List<Pair<String, Slip>> {
        val s = h(r)
        if (s.length < 2) return emptyList()
        val out = ArrayList<Pair<String, Slip>>()
        // 작은 ゃゅょ → 큰 글자
        s.indexOfFirst { it in "ゃゅょ" }.takeIf { it > 0 }?.let { i -> out += (s.substring(0, i) + LARGE[SMALL.indexOf(s[i])] + s.substring(i + 1)) to Slip.YOON }
        // 촉음 빼기 / 넣기
        val si = s.indexOf('っ')
        if (si >= 0) out += s.removeRange(si, si + 1) to Slip.SOKU
        else (1 until s.length).firstOrNull { s[it] in "かきくけこさしすせそたちつてとぱぴぷぺぽ" && s[it - 1] !in "んっーゃゅょ" && vowel(s[it - 1]) != null }
            ?.let { i -> out += (s.substring(0, i) + "っ" + s.substring(i)) to Slip.SOKU }
        // 장음 빼기 / 넣기
        val folded = longFold(s)
        if (folded != s) {
            (1 until s.length).firstOrNull { isLongAt(s, it) }?.let { i -> out += s.removeRange(i, i + 1) to Slip.LONG }
        } else {
            (0 until s.length).firstOrNull { vowel(s[it]) == 'お' && s[it] !in "ょぉ" && (it + 1 >= s.length || s[it + 1] !in "うんっー") }
                ?.let { i -> out += (s.substring(0, i + 1) + "う" + s.substring(i + 1)) to Slip.LONG }
        }
        // 탁음 바꾸기(첫 글자 말고 안쪽에서 먼저)
        val di = (1 until s.length).firstOrNull { DAKU_FROM.indexOf(s[it]) >= 0 } ?: s.indices.firstOrNull { DAKU_FROM.indexOf(s[it]) >= 0 }
        if (di != null) out += (s.substring(0, di) + DAKU_TO[DAKU_FROM.indexOf(s[di])] + s.substring(di + 1)) to Slip.DAKU
        else (0 until s.length).firstOrNull { DAKU_TO.indexOf(s[it]) in 0..19 }?.let { i ->
            out += (s.substring(0, i) + DAKU_FROM[DAKU_TO.indexOf(s[i])] + s.substring(i + 1)) to Slip.DAKU
        }
        return out.filter { it.first != s && it.first.isNotEmpty() && kana(s, it.first) != null }.distinctBy { it.first }.shuffled(rnd)
    }

    /** 한자 읽기 후보: 음독은 히라가나로, 훈독은 오쿠리가나 앞까지. (읽기, 음독인지) */
    fun readingsOf(k: Kanji): List<Pair<String, Boolean>> =
        (k.on.map { Kana.toHiragana(it.trim('-')) to true } + k.kun.map { it.trim('-').substringBefore('.') to false })
            .filter { it.first.isNotEmpty() }.distinctBy { it.first }

    private fun voiced(s: String): String = s.firstOrNull()?.let { c -> DAKU_TO.indexOf(c).takeIf { it in 0..19 }?.let { DAKU_FROM[it] + s.drop(1) } } ?: s

    /** 단어 읽기를 한자마다 나눔. 한 조각: (한자, 쓰인 읽기, 음독인지). 나눌 수 없으면 null. */
    fun split(w: String, r: String, kanjiOf: (Char) -> Kanji?): List<Triple<Char, String, Boolean?>>? {
        val reading = h(r)
        fun go(i: Int, j: Int): List<Triple<Char, String, Boolean?>>? {
            if (i == w.length) return if (j == reading.length) emptyList() else null
            val c = w[i]
            val k = kanjiOf(c)
            if (k == null) {
                val kc = Kana.toHiragana(c.toString())
                if (!reading.startsWith(kc, j)) return null
                return go(i + 1, j + kc.length)?.let { listOf(Triple(c, kc, null)) + it }
            }
            for ((rd, on) in readingsOf(k)) {
                val forms = linkedSetOf(rd, voiced(rd)) + (if (rd.length >= 2 && rd.last() in "つくちき") setOf(rd.dropLast(1) + "っ") else emptySet())
                for (f in forms) if (reading.startsWith(f, j)) go(i + 1, j + f.length)?.let { return listOf(Triple(c, f, on)) + it }
            }
            return null
        }
        return go(0, 0)?.takeIf { parts -> parts.count { it.third != null } >= 1 }
    }

    /** 음독·훈독을 바꾸거나 같은 한자의 다른 읽기를 넣은 오답. */
    fun readingSwaps(w: String, r: String, kanjiOf: (Char) -> Kanji?, rnd: Random): List<Pair<String, Why>> {
        val parts = split(w, r, kanjiOf) ?: return emptyList()
        val right = h(r)
        val out = ArrayList<Pair<String, Why>>()
        for ((idx, p) in parts.withIndex().shuffled(rnd)) {
            val on = p.third ?: continue
            val k = kanjiOf(p.first) ?: continue
            for ((rd, isOn) in readingsOf(k).shuffled(rnd)) {
                if (rd == p.second || rd == h(p.second)) continue
                val alt = parts.mapIndexed { j, q -> if (j == idx) rd else q.second }.joinToString("")
                if (alt == right) continue
                val slip = if (isOn != on) Slip.ONKUN else Slip.OTHER_READING
                out += alt to Why(slip, "${p.first}: ${if (isOn) "음독" else "훈독"} $rd")
            }
        }
        return out.distinctBy { it.first }.sortedBy { if (it.second.slip == Slip.ONKUN) 0 else 1 }
    }

    /** 문형에서 비교에 쓸 모양들: '〜たとたん（に）' → たとたん, たとたんに. */
    fun grammarForms(p: String): List<String> =
        p.split('／', '/', '・', '、').flatMap { part ->
            val base = part.replace("〜", "").replace("~", "").replace("～", "").trim()
            val plain = base.replace(Regex("[（(][^）)]*[）)]"), "")
            val full = base.replace("（", "").replace("）", "").replace("(", "").replace(")", "")
            listOf(plain, full)
        }.map { it.trim() }.filter { it.length >= 2 }.distinct()

    private val particles = setOf("は", "が", "を", "に", "で", "へ", "と", "も", "の", "から", "まで", "より", "や", "か", "ね", "よ", "な", "だけ", "しか", "ばかり", "でも", "って", "とか", "など", "には", "では", "とは", "にも", "でも")

    /** 문법 보기 하나가 어떤 착각인지. 정답이면 null. */
    fun grammarWhy(option: String, right: String, g: Grammar?, all: List<Grammar>): Why? {
        if (option == right) return null
        if (option in particles && right in particles) return Why(Slip.PARTICLE)
        val rightIsPattern = right.length >= 2 && (g?.let { grammarForms(it.p) }.orEmpty().any { it == right || it.startsWith(right) || it.endsWith(right) || right.endsWith(it) } ||
            grammarOf(right, all, "") != null)
        if (rightIsPattern) grammarOf(option, all, g?.let { Keys.grammar(it.id) } ?: "")?.let { return Why(Slip.GRAMMAR, "${it.p}: ${it.ko}", Keys.grammar(it.id)) }
        if (option.length >= 2 && right.length >= 2 && option[0] == right[0]) return Why(Slip.CONJ)
        return null
    }

    /** 문법 보기가 다른 문형인지 찾음. */
    fun grammarOf(option: String, all: List<Grammar>, except: String): Grammar? {
        val o = option.trim()
        if (o.length < 2) return null
        return all.asSequence().filter { Keys.grammar(it.id) != except }
            .mapNotNull { g -> grammarForms(g.p).filter { f -> f == o || (o.length >= 3 && f.endsWith(o)) || (f.length >= 3 && o.endsWith(f)) }.maxOfOrNull { it.length }?.let { g to it } }
            .maxByOrNull { it.second }?.first
    }

    private fun tokens(ko: String) = ko.split(',', ';', '/', '·', ' ', '(', ')').map { it.trim() }.filter { it.length >= 2 }.toSet()

    /**
     * 고른 답(또는 쓴 답)이 왜 틀렸는지. 문제를 만들 때 붙인 까닭이 있으면 그것을, 없으면 정답과 비교해서 찾음.
     */
    fun why(q: Question, given: String, chosen: Int?, content: Content?): Why {
        chosen?.let { q.why.getOrNull(it) }?.let { return it }
        val right = q.options.getOrNull(q.answer) ?: return Why(Slip.UNKNOWN)
        kana(right, given)?.let { return Why(it) }
        if (q.type == QType.GRAMMAR) content?.let { c -> grammarWhy(given, right, c.grammar(q.key.removePrefix("g:")), c.allGrammar) }?.let { return it }
        val dr = right.filter { it.isDigit() }
        val dg = given.filter { it.isDigit() }
        if (dr.isNotEmpty() && dg.isNotEmpty() && dr != dg && right.filterNot { it.isDigit() } == given.filterNot { it.isDigit() }) return Why(Slip.NUMBER)
        if (q.type == QType.MEANING || q.type == QType.LISTEN) {
            val a = tokens(right)
            if (a.isNotEmpty() && a.intersect(tokens(given)).isNotEmpty()) return Why(Slip.SYNONYM)
        }
        return Why(Slip.UNKNOWN)
    }

    /** 문제가 시험한 착각들(보기에 들어 있던 것). */
    fun tested(q: Question): Set<Slip> = q.why.mapNotNull { it?.slip }.filter { it != Slip.UNKNOWN }.toSet()

    /** 문제가 무엇을 묻는지: 읽기, 뜻, 일본어 고르기, 듣기, 문법, 내용 이해. */
    fun skillOf(q: Question): String = when {
        q.key.startsWith("r:") || q.key.startsWith("d:") -> "COMP"
        q.type == QType.READING || q.type == QType.KANJI -> "READ"
        q.type == QType.LISTEN -> "LISTEN"
        q.type == QType.GRAMMAR -> "GRAMMAR"
        q.type == QType.PICTURE -> "FORM"
        q.options.getOrNull(q.answer)?.any { Kana.isKana(it) || it.code in 0x4E00..0x9FFF } == true -> "FORM"
        else -> "MEANING"
    }
}
