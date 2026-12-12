package com.nihongoroad.core

/** 입 모양. N은 다문 입(ん·っ·쉼표 등). */
enum class Viseme { N, A, I, U, E, O }

/**
 * 말하는 얼굴의 입 모양 순서를 만듦.
 * 가나는 모음대로, 한자처럼 읽기를 모르는 글자는 글자마다 정해진 모음 두 개로 대신함.
 * 결과의 한 칸이 약 한 박(모라)이고, 칸마다 원문의 글자 위치를 같이 적어서
 * TTS가 "지금 이 글자를 읽는 중"이라고 알려 주면 그 칸으로 건너뛸 수 있게 함.
 */
object Lip {
    data class Beat(val char: Int, val v: Viseme)

    private val vowelOf: Map<Char, Viseme> = buildMap {
        val rows = listOf(
            "あかさたなはまやらわがざだばぱぁゃゎ" to Viseme.A,
            "いきしちにひみりぎじぢびぴぃ" to Viseme.I,
            "うくすつぬふむゆるぐずづぶぷぅゅゔ" to Viseme.U,
            "えけせてねへめれげぜでべぺぇ" to Viseme.E,
            "おこそとのほもよろをごぞどぼぽぉょ" to Viseme.O,
        )
        for ((chars, v) in rows) for (c in chars) { put(c, v); put(Kana.toKatakana(c.toString())[0], v) }
    }
    private val small = "ゃゅょぁぃぅぇぉゎャュョァィゥェォヮ"
    private val guess = listOf(Viseme.A, Viseme.O, Viseme.I, Viseme.U, Viseme.E, Viseme.A, Viseme.O)

    fun beats(text: String): List<Beat> {
        val out = ArrayList<Beat>(text.length * 2)
        for ((i, c) in text.withIndex()) {
            when {
                c in small && out.isNotEmpty() && out.last().v != Viseme.N -> {
                    // きゃ → 앞 칸의 모음을 바꿈(한 박)
                    out[out.lastIndex] = Beat(out.last().char, vowelOf.getValue(c))
                }
                c == 'ー' -> out += Beat(i, out.lastOrNull()?.v ?: Viseme.A)
                c == 'ん' || c == 'ン' || c == 'っ' || c == 'ッ' -> out += Beat(i, Viseme.N)
                vowelOf.containsKey(c) -> out += Beat(i, vowelOf.getValue(c))
                c.code in 0x4E00..0x9FFF || c == '々' -> {
                    // 한자: 보통 두 박. 글자마다 같은 모양이 나오게 글자 코드로 고름.
                    out += Beat(i, guess[c.code % guess.size])
                    out += Beat(i, guess[(c.code / 7) % guess.size])
                }
                c.isLetterOrDigit() -> out += Beat(i, guess[c.code % guess.size])
                // 문장부호·띄어쓰기는 잠깐 입을 다묾
                c in "。、！？!?,.…" -> out += Beat(i, Viseme.N)
            }
        }
        return out
    }

    /**
     * 읽기(가나)를 알면 그 읽기대로 입 모양을 만듦. 한자를 추측하지 않아도 됨.
     * TTS는 원문 글자 위치를 알려 주므로, 칸마다 원문 위치를 비율로 맞춰 적음.
     */
    fun beats(text: String, kana: String?): List<Beat> {
        if (kana.isNullOrBlank() || text.isEmpty()) return beats(text)
        return beats(kana).map { Beat(it.char * text.length / kana.length, it.v) }
    }

    /** 글자 위치 charIndex를 읽기 시작할 때의 칸 번호. */
    fun beatAt(beats: List<Beat>, charIndex: Int): Int {
        val i = beats.indexOfFirst { it.char >= charIndex }
        return if (i < 0) beats.size else i
    }
}
