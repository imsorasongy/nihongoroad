package com.nihongoroad.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TalkReviewTest {
    private val content by lazy {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content").map { File(it) }.first { it.isDirectory }
        ContentParser.load { File(dir, it).readText() }
    }
    private fun cardsOf(p: DayPack) = (p.voc.map { it.id } + p.gr.map { Keys.grammar(it.id) }).associateWith { Card(it, reps = 1) }

    @Test fun picksTodayOnlyAfterStudying() {
        val days = content[Level.N3].days
        val cards = cardsOf(days[0]) + cardsOf(days[1])
        assertNull(TalkReviews.pick(content, days, 1, emptySet(), emptyMap()))
        // 둘째 날을 아직 안 했으면 첫날 것
        val before = TalkReviews.pick(content, days, 2, setOf(DayStep.DIALOGUE), cards)!!
        assertEquals(1, before.day); assertFalse(before.today)
        val after = TalkReviews.pick(content, days, 2, setOf(DayStep.GRAMMAR), cards)!!
        assertEquals(2, after.day); assertTrue(after.today)
        assertTrue(after.dialogue.isNotBlank() && after.reading.isNotBlank())
    }

    @Test fun everyDayHasTargetsAndPromptMentionsThem() {
        for (lv in Level.entries) content[lv].days.forEachIndexed { i, p ->
            for (exact in listOf(false, true)) {
                val r = TalkReviews.pick(content, content[lv].days, i + 1, DayStep.core.toSet(), cardsOf(p), exact)!!
                assertEquals(i + 1, r.day)
                assertTrue(r.targets.size in 4..6, "$lv ${p.day} exact=$exact: ${r.targets.map { it.label }}")
                val sys = AiChat.systemPrompt(lv, AiChat.reviewTopic, review = r)
                assertTrue(r.targets.all { it.ko in sys } && "\"used\":[]" in sys)
            }
            if (i == 9) println("$lv " + TalkReviews.pick(content, content[lv].days, 10, DayStep.core.toSet(), cardsOf(p))!!.targets.map { it.label })
        }
        assertFalse("\"used\"" in AiChat.systemPrompt(Level.N3, AiChat.topics[0]))
    }

    private fun v(w: String, r: String, pos: String) = TalkTarget(w, "", "", vocab = Vocab("x", w, r, "", pos))
    private fun g(p: String) = TalkTarget(p, "", "", grammar = Grammar(id = "x", p = p, ko = ""))

    @Test fun findsUsedExpressions() {
        assertTrue(TalkReviews.matches(v("書く", "かく", "v1"), "手紙を書きました。"))
        assertTrue(TalkReviews.matches(v("見る", "みる", "v2"), "映画を見ました"))
        assertFalse(TalkReviews.matches(v("見る", "みる", "v2"), "意見があります"))
        assertTrue(TalkReviews.matches(v("資料", "しりょう", "n"), "しりょうを作ります"))
        assertTrue(TalkReviews.matches(g("〜ようにする"), "毎日 見せるようにします。"))
        assertTrue(TalkReviews.matches(g("〜てください"), "読んでください"))
        assertTrue(TalkReviews.matches(g("〜から〜にかけて"), "夏から秋にかけて忙しいです"))
        assertFalse(TalkReviews.matches(g("〜から〜にかけて"), "秋にかけて忙しいから"))
        assertFalse(TalkReviews.matches(g("〜に（時間）"), "家に帰ります"))
        // 문법 예문에서 얼마나 알아보는지
        val gs = content.allGrammar.filter { TalkReviews.patterns(it.p).isNotEmpty() && it.ex.isNotEmpty() }
        val miss = gs.filter { x -> x.ex.none { TalkReviews.matches(TalkTarget(x.p, "", "", grammar = x), it.jp) } }
        println("문법 ${content.allGrammar.size} 중 글자로 확인 ${gs.size}, 예문에서 못 알아봄 ${miss.size}: ${miss.take(40).map { it.p }}")
        assertTrue(miss.size * 10 < gs.size)
    }

    @Test fun parsesUsed() {
        assertEquals(listOf(1, 3), AiChat.parseTurn("""{"ja":"はい","used":[1,"3"],"end":false}""").used)
        assertEquals(emptyList(), AiChat.parseTurn("""{"ja":"はい"}""").used)
    }
}
