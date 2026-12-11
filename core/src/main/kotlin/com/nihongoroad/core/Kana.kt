package com.nihongoroad.core

/** 가나 변환과 발음 표기(로마자, 한글 근사치). */
object Kana {
    private const val BASIC = """あ:a:아 い:i:이 う:u:우 え:e:에 お:o:오
か:ka:카 き:ki:키 く:ku:쿠 け:ke:케 こ:ko:코
さ:sa:사 し:shi:시 す:su:스 せ:se:세 そ:so:소
た:ta:타 ち:chi:치 つ:tsu:츠 て:te:테 と:to:토
な:na:나 に:ni:니 ぬ:nu:누 ね:ne:네 の:no:노
は:ha:하 ひ:hi:히 ふ:fu:후 へ:he:헤 ほ:ho:호
ま:ma:마 み:mi:미 む:mu:무 め:me:메 も:mo:모
や:ya:야 ゆ:yu:유 よ:yo:요
ら:ra:라 り:ri:리 る:ru:루 れ:re:레 ろ:ro:로
わ:wa:와 を:wo:오
が:ga:가 ぎ:gi:기 ぐ:gu:구 げ:ge:게 ご:go:고
ざ:za:자 じ:ji:지 ず:zu:즈 ぜ:ze:제 ぞ:zo:조
だ:da:다 ぢ:ji:지 づ:zu:즈 で:de:데 ど:do:도
ば:ba:바 び:bi:비 ぶ:bu:부 べ:be:베 ぼ:bo:보
ぱ:pa:파 ぴ:pi:피 ぷ:pu:푸 ぺ:pe:페 ぽ:po:포
きゃ:kya:캬 きゅ:kyu:큐 きょ:kyo:쿄
しゃ:sha:샤 しゅ:shu:슈 しょ:sho:쇼
ちゃ:cha:차 ちゅ:chu:추 ちょ:cho:초
にゃ:nya:냐 にゅ:nyu:뉴 にょ:nyo:뇨
ひゃ:hya:햐 ひゅ:hyu:휴 ひょ:hyo:효
みゃ:mya:먀 みゅ:myu:뮤 みょ:myo:묘
りゃ:rya:랴 りゅ:ryu:류 りょ:ryo:료
ぎゃ:gya:갸 ぎゅ:gyu:규 ぎょ:gyo:교
じゃ:ja:자 じゅ:ju:주 じょ:jo:조
びゃ:bya:뱌 びゅ:byu:뷰 びょ:byo:뵤
ぴゃ:pya:퍄 ぴゅ:pyu:퓨 ぴょ:pyo:표
ぁ:a:아 ぃ:i:이 ぅ:u:우 ぇ:e:에 ぉ:o:오 ゃ:ya:야 ゅ:yu:유 ょ:yo:요 ゎ:wa:와 ゔ:vu:부"""

    private data class P(val ro: String, val ko: String)

    private val map: Map<String, P> = BASIC.split(Regex("\\s+")).filter { it.isNotBlank() }.associate {
        val (k, ro, ko) = it.split(':')
        k to P(ro, ko)
    }

    fun isKatakana(c: Char) = c in 'ァ'..'ヶ'
    fun isHiragana(c: Char) = c in 'ぁ'..'ゖ'
    fun isKana(c: Char) = isKatakana(c) || isHiragana(c) || c == 'ー'

    fun toHiragana(s: String): String = buildString(s.length) {
        for (c in s) append(if (isKatakana(c)) c - 0x60 else c)
    }

    fun toKatakana(s: String): String = buildString(s.length) {
        for (c in s) append(if (isHiragana(c)) c + 0x60 else c)
    }

    private fun addFinal(s: StringBuilder, jong: Int, alt: Char) {
        if (s.isNotEmpty()) {
            val n = s.last().code - 0xAC00
            if (n in 0 until 11172 && n % 28 == 0) {
                s.setCharAt(s.length - 1, (0xAC00 + n + jong).toChar())
                return
            }
        }
        s.append(alt)
    }

    data class Pron(val romaji: String, val hangul: String)

    /** 가나 문자열의 로마자와 한글 근사 발음. 가나가 아닌 글자는 그대로 둠. */
    fun pron(input: String): Pron {
        val s = toHiragana(input)
        val ro = StringBuilder()
        val ko = StringBuilder()
        var dbl = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when (c) {
                'っ' -> { dbl = true; addFinal(ko, 19, 'ㅅ'); i++; continue }
                'ー' -> { ro.lastOrNull()?.takeIf { it in "aiueo" }?.let { ro.append(it) }; i++; continue }
                'ん' -> { ro.append('n'); addFinal(ko, 4, 'ㄴ'); i++; continue }
            }
            var len = 2
            var p = if (i + 1 < s.length) map[s.substring(i, i + 2)] else null
            if (p == null) { p = map[c.toString()]; len = 1 }
            if (p == null) { ro.append(c); ko.append(c); dbl = false; i++; continue }
            var r = p.ro
            if (dbl) { r = (if (r.startsWith("ch")) "t" else r.take(1)) + r; dbl = false }
            ro.append(r); ko.append(p.ko); i += len
        }
        return Pron(ro.toString(), ko.toString())
    }

    /** 말하기 채점용 정규화: 가나는 히라가나로, 문장부호와 공백은 지움. */
    fun normalize(s: String): String = buildString {
        for (c in toHiragana(s)) {
            if (c.isWhitespace()) continue
            if (c in "。、！？!?,.・「」『』（）()〜~…‥ 　") continue
            append(c)
        }
    }
}
