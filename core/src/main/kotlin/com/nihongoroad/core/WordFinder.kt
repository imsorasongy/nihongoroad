package com.nihongoroad.core

/**
 * 글에서 누를 수 있는 낱말을 찾음(독해·대화 글의 낱말을 눌러 뜻 보기).
 * 독해의 어휘 목록을 먼저 쓰고, 그다음 단어장(활용형 줄기 포함), 그래도 없으면 한자 하나.
 */
class WordFinder(private val content: Content) {
    /** 찾은 낱말. vocab·gloss·kanji 중 하나가 있음. gloss: [단어, 읽기, 뜻]. */
    data class Hit(val start: Int, val end: Int, val vocab: Vocab? = null, val gloss: List<String>? = null, val kanji: Kanji? = null)

    private val index: Map<String, Vocab> by lazy {
        val m = HashMap<String, Vocab>()
        // 쉬운 레벨부터 넣어서 같은 표기면 쉬운 단어가 이김. 원래 모양을 먼저, 활용 줄기는 나중에.
        for (v in content.allVocab) if (ok(v.w)) m.putIfAbsent(v.w, v)
        for (v in content.allVocab) for (s in stemsOf(v)) if (ok(s)) m.putIfAbsent(s, v)
        m
    }

    private val byWord: Map<String, Vocab> by lazy { content.allVocab.reversed().associateBy { it.w } }

    private fun ok(s: String) = s.isNotBlank() && (hasKanji(s) || s.length >= 2) && s.length <= MAX

    fun find(text: String, glosses: List<List<String>> = emptyList()): List<Hit> {
        val gl = glosses.filter { it.isNotEmpty() && it[0].isNotBlank() }.associateBy { it[0] }
        val out = ArrayList<Hit>()
        var i = 0
        while (i < text.length) {
            var hit: Hit? = null
            for (len in minOf(MAX, text.length - i) downTo 1) {
                val s = text.substring(i, i + len)
                gl[s]?.let { g ->
                    val v = byWord[s]
                    hit = Hit(i, i + len, vocab = v, gloss = g)
                }
                if (hit == null) index[s]?.let { hit = Hit(i, i + len, vocab = it) }
                if (hit != null) break
            }
            if (hit == null) content.kanjiOf(text[i])?.let { hit = Hit(i, i + 1, kanji = it) }
            val h = hit
            if (h != null) { out += h; i = h.end } else i++
        }
        return out
    }

    companion object {
        const val MAX = 8
        private fun hasKanji(s: String) = s.any { it.code in 0x4E00..0x9FFF || it == '々' }

        /** 활용했을 때의 앞부분들(「書く」→「書き」「書い」…). */
        fun stemsOf(v: Vocab): List<String> {
            val w = v.w
            if (!hasKanji(w) || w.length < 2) return emptyList()
            val base = w.dropLast(1)
            return when (v.pos) {
                "v2" -> if (w.endsWith("る")) listOf(base) else emptyList()
                "adj-i" -> if (w.endsWith("い")) listOf(base + "く", base + "か", base + "け", base) else emptyList()
                "v1" -> {
                    val last = w.last()
                    val rows = godan[last] ?: return emptyList()
                    rows.map { base + it } + listOfNotNull(te[last]?.let { base + it })
                }
                else -> emptyList()
            }
        }

        private val godan = mapOf(
            'う' to listOf("い", "わ", "え", "お"), 'く' to listOf("き", "か", "け", "こ"), 'ぐ' to listOf("ぎ", "が", "げ", "ご"),
            'す' to listOf("し", "さ", "せ", "そ"), 'つ' to listOf("ち", "た", "て", "と"), 'ぬ' to listOf("に", "な", "ね", "の"),
            'ぶ' to listOf("び", "ば", "べ", "ぼ"), 'む' to listOf("み", "ま", "め", "も"), 'る' to listOf("り", "ら", "れ", "ろ"),
        )
        private val te = mapOf('う' to "っ", 'つ' to "っ", 'る' to "っ", 'く' to "い", 'ぐ' to "い", 'す' to "し", 'ぬ' to "ん", 'ぶ' to "ん", 'む' to "ん")
    }
}
