package com.nihongoroad.core

/**
 * 로마자를 히라가나로 바꿈(일본어 키보드가 없어도 읽기를 쓸 수 있게).
 * 다 치지 않은 끝 글자(k, ky, n 등)는 그대로 둬서 이어 칠 수 있음.
 * 이미 가나인 글자와 다른 글자는 그대로 둠.
 */
object Romaji {
    private val table: Map<String, String> = buildMap {
        val rows = """a:あ i:い u:う e:え o:お
ka:か ki:き ku:く ke:け ko:こ ga:が gi:ぎ gu:ぐ ge:げ go:ご
sa:さ si:し shi:し su:す se:せ so:そ za:ざ zi:じ ji:じ zu:ず ze:ぜ zo:ぞ
ta:た ti:ち chi:ち tu:つ tsu:つ te:て to:と da:だ di:ぢ du:づ de:で do:ど
na:な ni:に nu:ぬ ne:ね no:の
ha:は hi:ひ hu:ふ fu:ふ he:へ ho:ほ ba:ば bi:び bu:ぶ be:べ bo:ぼ pa:ぱ pi:ぴ pu:ぷ pe:ぺ po:ぽ
ma:ま mi:み mu:む me:め mo:も ya:や yu:ゆ yo:よ
ra:ら ri:り ru:る re:れ ro:ろ la:ら li:り lu:る le:れ lo:ろ wa:わ wo:を nn:ん n':ん
kya:きゃ kyu:きゅ kyo:きょ gya:ぎゃ gyu:ぎゅ gyo:ぎょ
sha:しゃ shu:しゅ sho:しょ she:しぇ sya:しゃ syu:しゅ syo:しょ
ja:じゃ ju:じゅ jo:じょ je:じぇ jya:じゃ jyu:じゅ jyo:じょ zya:じゃ zyu:じゅ zyo:じょ
cha:ちゃ chu:ちゅ cho:ちょ che:ちぇ tya:ちゃ tyu:ちゅ tyo:ちょ cya:ちゃ cyu:ちゅ cyo:ちょ
nya:にゃ nyu:にゅ nyo:にょ hya:ひゃ hyu:ひゅ hyo:ひょ bya:びゃ byu:びゅ byo:びょ pya:ぴゃ pyu:ぴゅ pyo:ぴょ
mya:みゃ myu:みゅ myo:みょ rya:りゃ ryu:りゅ ryo:りょ dya:ぢゃ dyu:ぢゅ dyo:ぢょ
fa:ふぁ fi:ふぃ fe:ふぇ fo:ふぉ thi:てぃ dhi:でぃ ti':てぃ
xa:ぁ xi:ぃ xu:ぅ xe:ぇ xo:ぉ xya:ゃ xyu:ゅ xyo:ょ xtu:っ ltu:っ xtsu:っ ltsu:っ
-:ー"""
        rows.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach {
            val i = it.lastIndexOf(':')
            put(it.substring(0, i), it.substring(i + 1))
        }
    }
    private const val MAX = 4
    private fun isVowel(c: Char) = c in "aiueo"

    fun toKana(input: String): String {
        val s = input.lowercase()
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c !in 'a'..'z' && c != '-' && c != '\'') { out.append(c); i++; continue }
            // 같은 자음 두 번(n 빼고): 작은 っ
            if (i + 1 < s.length && c == s[i + 1] && c in 'b'..'z' && !isVowel(c) && c != 'n') {
                out.append('っ'); i++; continue
            }
            // nn: 뒤에 모음·y가 오면 ん + n…(konnichiha → こんにちは), 아니면 ん 하나
            if (c == 'n' && s.getOrNull(i + 1) == 'n') {
                val after = s.getOrNull(i + 2)
                out.append('ん')
                i += if (after != null && (isVowel(after) || after == 'y')) 1 else 2
                continue
            }
            var matched = false
            for (len in MAX downTo 1) {
                if (i + len > s.length) continue
                val k = s.substring(i, i + len)
                val v = table[k] ?: continue
                // 'n' 하나는 다음 글자가 모음·y가 아닐 때만 ん(끝이면 더 칠 수 있게 남김)
                out.append(v); i += len; matched = true; break
            }
            if (matched) continue
            if (c == 'n') {
                val next = s.getOrNull(i + 1)
                if (next != null && !isVowel(next) && next != 'y' && next != 'n') { out.append('ん'); i++; continue }
            }
            // 아직 다 치지 않은 글자
            out.append(c); i++
        }
        return out.toString()
    }

    /** 다 친 뒤 확정: 끝에 남은 n은 ん으로. */
    fun finish(input: String): String {
        val k = toKana(input)
        return if (k.endsWith("n")) k.dropLast(1) + "ん" else k
    }
}
