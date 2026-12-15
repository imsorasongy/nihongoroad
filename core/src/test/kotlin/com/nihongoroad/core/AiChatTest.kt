package com.nihongoroad.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiChatTest {
    @Test fun parsesFullTurn() {
        val raw = """여기요 ```json
{"ja":"いいですね！どんな映画を見たんですか。","ko":"좋네요! 어떤 영화 봤어요?",
 "fix":{"wrong":"面白いでした","right":"面白かったです","why":"い형용사 과거는 ～かったです"},
 "good":"좋아요","hints":["アクション映画です","まだ見ていません"],
 "words":[{"w":"映画","r":"えいが","ko":"영화"}],"end":false}
```"""
        val t = AiChat.parseTurn(raw)
        assertEquals("いいですね！どんな映画を見たんですか。", t.ja)
        assertEquals("面白かったです", t.fix?.right)
        assertNull(t.good, "고칠 게 있으면 칭찬은 안 보임")
        assertEquals(2, t.hints.size)
        assertEquals("えいが", t.words.single().r)
        assertEquals(false, t.end)
    }

    @Test fun nullFixAndPlainText() {
        val t = AiChat.parseTurn("""{"ja":"またね！","ko":"또 봐요!","fix":null,"good":"자연스러워요","hints":[],"words":[],"end":true}""")
        assertNull(t.fix)
        assertEquals("자연스러워요", t.good)
        assertTrue(t.end)
        // 같은 말을 '고친' 것은 고친 것으로 안 봄
        assertNull(AiChat.parseTurn("""{"ja":"はい","fix":{"wrong":"はい","right":"はい","why":""}}""").fix)
        // JSON이 아니면 글 전체를 대사로
        assertEquals("こんにちは", AiChat.parseTurn("こんにちは").ja)
    }

    @Test fun buildsRequests() {
        val hist = listOf(ChatMsg(true, AiChat.START), ChatMsg(false, "{\"ja\":\"こんにちは\"}"), ChatMsg(true, "こんにちは"))
        val c = Json.parseToJsonElement(AiChat.claudeBody("claude-haiku-5-5", "sys", hist)).jsonObject
        assertEquals("sys", c["system"]!!.jsonPrimitive.content)
        assertEquals(3, c["messages"]!!.jsonArray.size)
        assertEquals("assistant", c["messages"]!!.jsonArray[1].jsonObject["role"]!!.jsonPrimitive.content)
        assertNull(c["fallbacks"], "Haiku에는 대체 모델 없음")
        assertEquals("default", Json.parseToJsonElement(AiChat.claudeBody("claude-opus-5-5", "s", hist)).jsonObject["fallbacks"]!!.jsonPrimitive.content)

        val o = Json.parseToJsonElement(AiChat.openAiBody("gemini-flash-latest", "sys", hist)).jsonObject
        val msgs = o["messages"]!!.jsonArray
        assertEquals(4, msgs.size)
        assertEquals("system", msgs[0].jsonObject["role"]!!.jsonPrimitive.content)
    }

    @Test fun readsResponses() {
        val claude = """{"content":[{"type":"thinking","thinking":""},{"type":"text","text":"{\"ja\":\"はい\"}"}],"stop_reason":"end_turn"}"""
        assertEquals("{\"ja\":\"はい\"}", AiChat.parseClaude(claude))
        assertFailsWith<AiError> { AiChat.parseClaude("""{"content":[],"stop_reason":"refusal"}""") }
        val oa = """{"choices":[{"message":{"role":"assistant","content":"{\"ja\":\"うん\"}"},"finish_reason":"stop"}]}"""
        assertEquals("{\"ja\":\"うん\"}", AiChat.parseOpenAi(oa))
        val models = """{"object":"list","data":[{"id":"models/gemini-flash-latest"},{"id":"models/gemini-embedding-001"},{"id":"models/imagen-4"}]}"""
        assertEquals(listOf("gemini-flash-latest"), AiChat.parseModels(models, AiProvider.GEMINI))
    }

    @Test fun friendlyErrors() {
        val gem = AiChat.errorMessage(AiProvider.GEMINI, 429, """[{"error":{"code":429,"message":"Quota exceeded"}}]""")
        assertTrue(gem.startsWith("무료 사용량"), gem)
        assertTrue(gem.contains("Quota exceeded"))
        assertTrue(AiChat.errorMessage(AiProvider.CLAUDE, 401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""").startsWith("API 키"))
    }

    @Test fun promptFitsLevel() {
        val p = AiChat.systemPrompt(Level.N4, AiChat.topics[1])
        assertTrue(p.contains("N4") && p.contains("週末のこと") && p.contains(AiChat.START))
    }

    @Test
    fun streamingPiecesAndEarlyJa() {
        // Claude 조각
        assertEquals("{\"heard\":\"\",\"ja", AiChat.streamDelta("""{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"{\"heard\":\"\",\"ja"}}"""))
        // OpenAI(Gemini) 조각
        assertEquals("こん", AiChat.streamDelta("""{"choices":[{"index":0,"delta":{"content":"こん"}}]}"""))
        assertNull(AiChat.streamDelta("""{"type":"ping"}"""))
        // ja가 끝까지 와야 꺼냄
        assertNull(AiChat.earlyJa("""{"heard":"はい","ja":"いいですね。週末は"""))
        assertEquals("いいですね。\"雨\"でした。", AiChat.earlyJa("""{"heard":"はい","ja":"いいですね。\"雨\"でした。","kana":"い"""))
    }
}
