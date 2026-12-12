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

class AiSpeedTest {
    private fun body(model: String) = kotlinx.serialization.json.Json.parseToJsonElement(AiChat.claudeBody(model, "s", listOf(ChatMsg(true, "x")))).toString()

    @Test
    fun haikuAnswersWithoutThinking() {
        val b = body("claude-haiku-5-5")
        assertTrue(b.contains("\"thinking\":{\"type\":\"disabled\"}"))
        assertTrue(b.contains("\"effort\":\"low\""))
    }

    @Test
    fun oldHaikuGetsNoEffort() {
        val b = body("claude-haiku-4-5")
        assertTrue(!b.contains("effort") && !b.contains("thinking"))
    }

    @Test
    fun geminiBodyCarriesReasoning() {
        assertTrue(AiChat.openAiBody("gemini-flash-latest", "s", emptyList(), "none").contains("\"reasoning_effort\":\"none\""))
        assertTrue(!AiChat.openAiBody("m", "s", emptyList()).contains("reasoning_effort"))
    }
}

class AiCandidatesTest {
    @Test
    fun oneCandidateIsPlain() {
        assertEquals("はい", AiChat.userMessage(listOf("はい", " はい ")))
    }

    @Test
    fun manyCandidatesAreNumbered() {
        val m = AiChat.userMessage(listOf("映画を見ました", "絵が見ました"))
        assertEquals("${AiChat.CANDIDATES}\n1. 映画を見ました\n2. 絵が見ました", m)
        assertTrue(AiChat.systemPrompt(Level.N5, AiChat.topics.first()).contains(AiChat.CANDIDATES))
    }

    @Test
    fun turnReadsHeard() {
        assertEquals("映画を見ました", AiChat.parseTurn("""{"heard":"映画を見ました","ja":"いいですね。"}""").heard)
    }
}

class AiPersonaTest {
    @Test
    fun promptKnowsWhoIsWho() {
        val p = AiChat.systemPrompt(Level.N4, AiChat.topics.first(), learnerName = "민수")
        assertTrue(p.contains("NOT Rina") && p.contains("\"민수\"") && p.contains("Never repeat"))
        assertTrue(AiChat.systemPrompt(Level.N4, AiChat.topics.first()).contains("ask their name"))
    }
}
