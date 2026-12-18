package com.nihongoroad.core

/**
 * 회화에서 다룰 약점 하나.
 * label: 화면과 지시문에 보일 짧은 모양(예: 貸す / 借りる), about: 무엇을 헷갈리는지(AI에게 넘길 설명),
 * mistake: 실제로 틀린 예, keys: 맞게 쓰면 복습에 '알맞음'을 줄 항목.
 */
data class TalkWeak(val slip: Slip, val label: String, val about: String, val mistake: String, val keys: List<String>)

object TalkWeaks {
    /** 말하면서 드러나는 착각(읽기·한자 모양은 말로는 알 수 없어서 뺌). */
    private val speakable = setOf(Slip.PARTICLE, Slip.CONJ, Slip.GRAMMAR, Slip.SYNONYM, Slip.SAME_KANJI, Slip.SOUND)

    /**
     * 한 통화에 다룰 약점을 많이 틀린 것부터 max개까지.
     * 반복되는 착각을 먼저 쓰고, 모자라면 오늘 다시 볼(틀렸던) 단어·문형으로 채움.
     */
    fun pick(content: Content, spots: List<WeakSpot>, ghosts: List<String>, max: Int = 2): List<TalkWeak> {
        val out = ArrayList<TalkWeak>()
        for (s in spots) {
            if (out.size >= max) break
            if (s.slip !in speakable) continue
            of(content, s)?.takeIf { w -> out.none { it.label == w.label } }?.let { out += it }
        }
        for (k in ghosts) {
            if (out.size >= max) break
            val w = item(content, k) ?: continue
            if (out.none { it.label == w.label || k in it.keys }) out += w
        }
        return out
    }

    private fun name(content: Content, key: String): Pair<String, String>? = when {
        key.startsWith("g:") -> content.grammar(key.removePrefix("g:"))?.let { TalkReviews.shortLabel(it.p) to it.ko }
        key.startsWith("v:") || key.startsWith("u:") -> content.vocab(key)?.let { it.w to it.ko }
        else -> null
    }

    private fun of(content: Content, s: WeakSpot): TalkWeak? {
        val keys = s.pairs.map { it.first }.filter { name(content, it) != null }.distinct()
        val mistake = s.example.split(" → ").let { if (it.size == 2) "said ${it[1]} where ${it[0]} was right" else "" }
        return when (s.slip) {
            Slip.PARTICLE -> TalkWeak(s.slip, "조사", "Japanese particles (は・が・を・に・で・へ・と)", mistake, keys.filter { it.startsWith("g:") })
            Slip.CONJ -> TalkWeak(s.slip, "활용", "verb and adjective conjugation (past, negative, て-form)", mistake, keys.filter { it.startsWith("g:") })
            else -> {
                // 헷갈린 짝: 내가 틀린 항목과 대신 고른 항목
                val pair = s.pairs.firstOrNull { (a, b) -> name(content, a) != null && name(content, b) != null } ?: return keys.firstOrNull()?.let { item(content, it)?.copy(slip = s.slip) }
                val (a, b) = pair
                val (na, ka) = name(content, a)!!
                val (nb, kb) = name(content, b)!!
                TalkWeak(s.slip, "$na / $nb", "mixes up $na ($ka) and $nb ($kb)", "", listOf(a, b))
            }
        }
    }

    private fun item(content: Content, key: String): TalkWeak? {
        val (n, ko) = name(content, key) ?: return null
        val kind = if (key.startsWith("g:")) "the pattern" else "the word"
        return TalkWeak(Slip.UNKNOWN, n, "often gets $kind $n ($ko) wrong", "", listOf(key))
    }

    /** 맞게 쓴 약점에서 복습에 올릴 항목: 내 말에 든 것, 없으면 첫 항목. */
    fun creditKeys(content: Content, w: TalkWeak, said: String): List<String> {
        val hit = w.keys.filter { k ->
            val v = content.vocab(k)
            val g = if (k.startsWith("g:")) content.grammar(k.removePrefix("g:")) else null
            when {
                v != null -> TalkReviews.matches(TalkTarget(v.w, v.ko, "", vocab = v), said)
                g != null -> TalkReviews.matches(TalkTarget(g.p, g.ko, "", grammar = g), said)
                else -> false
            }
        }
        return hit.ifEmpty { w.keys.take(1) }
    }
}
