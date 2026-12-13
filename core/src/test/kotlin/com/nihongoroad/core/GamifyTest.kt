package com.nihongoroad.core

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RomajiTest {
    @Test fun basics() {
        assertEquals("たべる", Romaji.toKana("taberu"))
        assertEquals("こんにちは", Romaji.toKana("konnichiha"))
        assertEquals("きっさてん", Romaji.finish("kissaten"))
        assertEquals("しゅくだい", Romaji.toKana("shukudai"))
        assertEquals("おし", Romaji.toKana("osi"))
        assertEquals("ほん", Romaji.toKana("honn"))
        assertEquals("たべr", Romaji.toKana("taber"))
        assertEquals("せんせい", Romaji.toKana("sensei"))
        assertEquals("きゃ", Romaji.toKana("kya"))
        assertEquals("らーめん", Romaji.finish("ra-men"))
        assertEquals("たべる", Romaji.toKana("たべる"))
    }
}

class XpTest {
    @Test fun levelsAndStreak() {
        assertEquals(1, Xp.level(0).level)
        assertEquals(2, Xp.level(300).level)
        assertEquals(0, Xp.level(300).into)
        assertEquals(3, Xp.bestStreak(listOf(1L, 2L, 3L, 5L, 7L, 8L)))
        val t = Totals(activeDays = 1, bestStreak = 3, vocabCards = 120)
        val got = Badges.all.filter { it.earned(t) }.map { it.id }
        assertEquals(listOf("first", "streak3", "vocab100"), got)
    }
}

class WordAndMockTest {
    private val content: Content by lazy {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content").map { File(it) }.first { it.isDirectory }
        ContentParser.load { File(dir, it).readText() }
    }

    @Test fun findsConjugatedWords() {
        val f = WordFinder(content)
        val hits = f.find("駅の前の喫茶店に行きました。")
        val words = hits.map { it.vocab?.w ?: it.kanji?.k }
        assertTrue("駅" in words, "$words")
        assertTrue("行く" in words, "$words")
    }

    @Test fun mockHasAllSections() {
        for (lv in Level.entries) {
            val qs = Mock.build(content, lv, Random(1))
            val n = Mock.sections.indices.map { s -> qs.count { it.section == s } }
            assertTrue(n.all { it > 0 }, "$lv $n")
            val r = Mock.grade(qs, qs.map { it.q.answer })
            assertEquals(100, r.score)
            assertTrue(r.passed)
        }
    }
}

class PhoneAiTest {
    @Test
    fun readsTwoLineReply() {
        val t = AiChat.parsePhone("JA: こんにちは！リナです。\nKO: 안녕하세요! 리나예요.")
        assertEquals("こんにちは！リナです。", t.ja)
        assertEquals("안녕하세요! 리나예요.", t.ko)
        assertEquals("週末は何をしましたか？", AiChat.parsePhone("週末は何をしましたか？").ja)
        assertEquals("駅に行きました", AiChat.phoneUserText(AiChat.CANDIDATES + "\n1. 駅に行きました\n2. 駅に生きました"))
    }
}
