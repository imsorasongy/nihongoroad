package com.nihongoroad.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TalkWeakTest {
    private fun load(): Content {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content").map { java.io.File(it) }.first { it.isDirectory }
        return ContentParser.load { java.io.File(dir, it).readText() }
    }

    @Test fun promptCarriesWeakPoints() {
        val w = listOf(TalkWeak(Slip.SYNONYM, "貸す / 借りる", "mixes up 貸す (빌려주다) and 借りる (빌리다)", "", listOf("v:a", "v:b")))
        val p = AiChat.systemPrompt(Level.N4, AiChat.topics[0], weak = w)
        assertTrue("W1. 貸す / 借りる" in p, p)
        assertTrue("\"coach\"" in p && "\"weakOk\"" in p)
        assertTrue("PARTICLE" in p && "\"sound\"" in p, "실수 종류와 발음 구분을 물음")
        // 약점이 없으면 약점 칸도 없음
        val plain = AiChat.systemPrompt(Level.N4, AiChat.topics[0])
        assertFalse("W1." in plain || "\"coach\"" in plain)
        assertTrue("misheard" in plain, "알아듣기 오류를 실수로 보지 않게")
    }

    @Test fun parsesSlipCoachAndWeakOk() {
        val t = AiChat.parseTurn("""{"heard":"","coach":"貸す랑 借りる 자주 헷갈리죠? 다시 말해 볼래요?","ja":"もう一度どうぞ！",
            "fix":{"wrong":"借りました","right":"貸しました","why":"빌려줄 때는 貸す","slip":"synonym","sound":false,"weak":1},"weakOk":["W2"],"end":false}""")
        assertEquals(Slip.SYNONYM, t.fix?.slip)
        assertEquals(1, t.fix?.weak)
        assertFalse(t.fix!!.sound)
        assertTrue(t.coach.startsWith("貸す랑"))
        assertEquals(listOf(2), t.weakOk)
        // 발음 문제는 실수가 아니라서 짚어 주지 않음
        val s = AiChat.parseTurn("""{"coach":"잘못","ja":"はい","fix":{"wrong":"書きました","right":"貸しました","why":"し를 또렷하게","slip":"SOUND","sound":true,"weak":1}}""")
        assertTrue(s.fix!!.sound)
        assertEquals(0, s.fix!!.weak)
        assertEquals("", s.coach)
        // 모르는 종류는 '모름'
        assertEquals(Slip.UNKNOWN, AiChat.parseTurn("""{"ja":"は","fix":{"wrong":"a","right":"b","slip":"XYZ"}}""").fix?.slip)
        assertEquals("貸す랑", AiChat.earlyField("""{"coach":"貸す랑","ja":"も""", "coach"))
    }

    @Test fun picksWeakPointsAndPracticesTalkSlips() {
        val c = load()
        val v1 = c.allVocab.first { it.w.length >= 2 }
        val v2 = c.allVocab.first { it.w.length >= 2 && it.id != v1.id }
        val rows = listOf(
            AttemptRow(1, v1.id, "MEANING", false, v2.ko, v1.ko, "SYNONYM", "SYNONYM", v2.id, ""),
            AttemptRow(1, v1.id, "MEANING", false, v2.ko, v1.ko, "SYNONYM", "SYNONYM", v2.id, ""),
            AttemptRow(1, "talk", "SPEAK", false, "公園に", "公園で", "PARTICLE", "", "公園に遊びました", TALK_SRC),
            AttemptRow(2, "talk", "SPEAK", false, "駅に", "駅で", "PARTICLE", "", "駅に待ちました", TALK_SRC),
            AttemptRow(1, v1.id, "READ", false, "", "", "YOON", "", "", ""),
            AttemptRow(1, v1.id, "READ", false, "", "", "YOON", "", "", ""),
        )
        val spots = Weakness.analyze(rows)
        val weak = TalkWeaks.pick(c, spots, ghosts = emptyList())
        assertEquals(2, weak.size, weak.toString())
        assertTrue(weak.none { it.slip == Slip.YOON }, "읽기 착각은 회화에서 안 다룸")
        assertTrue(weak.any { it.label == "${v1.w} / ${v2.w}" && it.keys == listOf(v1.id, v2.id) }, weak.toString())
        assertEquals(listOf(v2.id), TalkWeaks.creditKeys(c, weak.first { it.keys.size == 2 }, "きのう${v2.w}"))

        val particle = spots.first { it.slip == Slip.PARTICLE }
        assertEquals(2, particle.talk.size)
        val qs = Practice.forSpot(c, particle, Progress(cards = hashMapOf()), Level.N5, Random(1))
        val q = qs.first()
        assertEquals("公園（　　）遊びました", q.prompt)
        assertEquals("で", q.options[q.answer])
        // 회화 기록은 정답률 계산에서 뺌
        assertEquals(null, Weakness.accuracy(rows, 2))
    }
}
