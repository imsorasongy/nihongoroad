package com.nihongoroad.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LipReadingTest {
    @Test
    fun readingDrivesKanjiMouth() {
        // 週末 = しゅうまつ → う·う·あ·う (추측이 아니라 읽기대로)
        val b = Lip.beats("週末", "しゅうまつ")
        assertEquals(listOf(Viseme.U, Viseme.U, Viseme.A, Viseme.U), b.map { it.v })
        // 칸의 글자 위치는 원문 길이 안에 있고 줄어들지 않음
        assertTrue(b.all { it.char in 0 until 2 })
        assertEquals(b.map { it.char }, b.map { it.char }.sorted())
    }

    @Test
    fun noReadingFallsBackToText() {
        assertEquals(Lip.beats("こんにちは"), Lip.beats("こんにちは", null))
        assertEquals(Lip.beats("今日"), Lip.beats("今日", ""))
    }

    @Test
    fun aiTurnReadsKana() {
        val t = AiChat.parseTurn("""{"ja":"週末は何をしましたか。","kana":"しゅうまつは なにを しましたか。","ko":"주말에 뭐 했어요?"}""")
        assertEquals("しゅうまつは なにを しましたか。", t.kana)
    }
}
