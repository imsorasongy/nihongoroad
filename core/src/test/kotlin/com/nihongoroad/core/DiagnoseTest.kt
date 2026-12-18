package com.nihongoroad.core

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiagnoseTest {
    @Test fun kanaSlips() {
        assertEquals(Slip.YOON, Diagnose.kana("びょういん", "びよういん"))
        assertEquals(Slip.LONG, Diagnose.kana("おばあさん", "おばさん"))
        assertEquals(Slip.LONG, Diagnose.kana("こうこう", "ここ"))
        assertEquals(Slip.LONG, Diagnose.kana("せんせい", "せんせ"))
        assertEquals(Slip.SOKU, Diagnose.kana("きって", "きて"))
        assertEquals(Slip.DAKU, Diagnose.kana("かんじ", "かんし"))
        assertEquals(Slip.YOON, Diagnose.kana("キョウ", "きよう"))
        assertNull(Diagnose.kana("やま", "かわ"))
        assertNull(Diagnose.kana("やま", "やま"))
    }

    @Test fun soundVariantsAreSingleSlips() {
        val rnd = Random(1)
        for (r in listOf("びょういん", "がっこう", "せんせい", "でんしゃ", "きって", "おかあさん", "ともだち")) {
            val vs = Diagnose.soundVariants(r, rnd)
            assertTrue(vs.isNotEmpty(), r)
            vs.forEach { (alt, slip) -> assertEquals(slip, Diagnose.kana(r, alt), "$r → $alt") }
        }
    }

    @Test fun grammarForms() {
        assertEquals(listOf("たとたん", "たとたんに"), Diagnose.grammarForms("〜たとたん（に）"))
    }

    private fun load(): Content {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content").map { File(it) }.first { it.isDirectory }
        return ContentParser.load { File(dir, it).readText() }
    }

    @Test fun splitAndSwap() {
        val c = load()
        val parts = Diagnose.split("学生", "がくせい", c::kanjiOf)
        assertEquals(listOf("がく", "せい"), parts?.map { it.second })
        val swaps = Diagnose.readingSwaps("生活", "せいかつ", c::kanjiOf, Random(2))
        assertTrue(swaps.any { it.second.slip == Slip.ONKUN }, swaps.toString())
        assertTrue(swaps.none { it.first == "せいかつ" })
    }

    /** 실제 내용으로 문제를 만들어 진단용 보기가 얼마나 들어가는지 보고, 보기 몇 개를 찍어 봄. */
    @Test fun diagnosticCoverage() {
        val c = load()
        val rnd = Random(7)
        val count = HashMap<String, IntArray>()
        val samples = ArrayList<String>()
        for (lv in Level.entries) {
            val v = c[lv].vocab
            for ((i, w) in v.withIndex()) {
                val qs = listOfNotNull(
                    "reading" to QuestionFactory.reading(w, v, rnd, c),
                    "meaning" to QuestionFactory.meaning(w, v, rnd, c),
                    "reverse" to QuestionFactory.reverse(w, v, rnd, c),
                    "listen" to QuestionFactory.listenSentence(w, v, rnd),
                ).filter { it.second != null }
                for ((name, q) in qs) {
                    q!!
                    assertEquals(q.options.size, q.why.size)
                    assertNull(q.why[q.answer])
                    assertEquals(q.options.size, q.options.distinct().size, q.toString())
                    val cnt = count.getOrPut(name) { IntArray(2) }
                    cnt[0]++
                    if (q.why.any { it != null }) cnt[1]++
                    if (i % 300 == 0) samples += "$name ${q.prompt}${q.audio ?: ""} → ${q.options[q.answer]} | " +
                        q.options.indices.filter { it != q.answer }.joinToString(" / ") { j -> q.options[j] + (q.why[j]?.let { "[${it.slip.label} ${it.note}]" } ?: "") }
                }
            }
            for (k in c[lv].kanji) {
                val q = QuestionFactory.kanji(k, c[lv].kanji, rnd, c) ?: continue
                val cnt = count.getOrPut("kanji") { IntArray(2) }
                cnt[0]++
                if (q.why.any { it != null }) cnt[1]++
                assertEquals(q.options.size, q.options.distinct().size)
                if (cnt[0] % 150 == 0) samples += "kanji ${q.prompt} ${q.sub} → ${q.options[q.answer]} | " +
                    q.options.indices.filter { it != q.answer }.joinToString(" / ") { j -> q.options[j] + (q.why[j]?.let { "[${it.slip.label} ${it.note}]" } ?: "") }
            }
            for (g in c[lv].grammar) for (d in g.q) {
                val q = QuestionFactory.grammar(g, d, rnd, c.allGrammar)
                val cnt = count.getOrPut("grammar") { IntArray(2) }
                cnt[0]++
                if (q.why.any { it != null }) cnt[1]++
                if (cnt[0] % 120 == 0) samples += "grammar ${q.prompt} → ${q.options[q.answer]} | " +
                    q.options.indices.filter { it != q.answer }.joinToString(" / ") { j -> q.options[j] + (q.why[j]?.let { "[${it.slip.label} ${it.note}]" } ?: "") }
            }
        }
        val report = count.entries.joinToString("\n") { (k, v) -> "$k: ${v[1]}/${v[0]}" } + "\n\n" + samples.joinToString("\n")
        File("build/diagnose_report.txt").apply { parentFile.mkdirs() }.writeText(report)
        assertTrue((count["reading"]?.get(1) ?: 0) > (count["reading"]?.get(0) ?: 1) / 2)
    }
}

class FsrsWeakTest {
    @Test fun fsrsIntervalsGrow() {
        var c = Card("v:x")
        c = Srs.review(c, Grade.GOOD, 0)
        val first = c.interval
        c = Srs.review(c, Grade.GOOD, c.due)
        assertTrue(c.interval > first, "$first → ${c.interval}")
        val fail = Srs.review(c, Grade.AGAIN, c.due)
        assertEquals(1, fail.interval)
        assertEquals(c.lapses + 1, fail.lapses)
        assertTrue(fail.stab < c.stab)
        // 옛 카드(SM-2)도 이어서 계산
        val old = Card("v:y", reps = 4, ease = 2.5, interval = 20, due = 100, last = 80)
        val next = Srs.review(old, Grade.GOOD, 100)
        assertTrue(next.interval > 20, next.toString())
    }

    @Test fun weakSpotsAndPractice() {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content").map { java.io.File(it) }.first { it.isDirectory }
        val c = ContentParser.load { java.io.File(dir, it).readText() }
        val rows = listOf(
            AttemptRow(1, "v:病院:びょういん", "READ", false, "びよういん", "びょういん", "YOON", "YOON,ONKUN", "", ""),
            AttemptRow(1, "v:病院:びょういん", "READ", false, "びよういん", "びょういん", "YOON", "YOON", "", ""),
            AttemptRow(1, "v:x", "READ", true, "", "", "", "YOON", "", ""),
        )
        val spots = Weakness.analyze(rows)
        assertEquals(Slip.YOON, spots.first().slip)
        assertEquals(3, spots.first().chances)
        val progress = Progress(cards = hashMapOf())
        val qs = Practice.forSpot(c, spots.first(), progress, Level.N5, Random(1))
        assertTrue(qs.size >= 5, qs.size.toString())
        qs.forEach { q -> assertEquals(2, q.options.size); assertTrue(q.audio in q.options) }
    }
}
