package com.nihongoroad.core

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNotNull

class KanaTest {
    @Test fun romajiAndHangul() {
        assertEquals(Kana.Pron("kitte", "킷테"), Kana.pron("きって"))
        assertEquals(Kana.Pron("shinbun", "신분"), Kana.pron("しんぶん"))
        assertEquals(Kana.Pron("koohii", "코히"), Kana.pron("コーヒー"))
        assertEquals(Kana.Pron("matcha", "맛차"), Kana.pron("まっちゃ"))
        assertEquals("ありがとう", Kana.toHiragana("アリガトウ"))
        assertEquals("カタカナ", Kana.toKatakana("かたかな"))
    }

    @Test fun normalizeDropsPunctuation() {
        assertEquals("わたしはがくせいです", Kana.normalize("わたしは 学生です。".replace("学生", "がくせい")))
    }
}

class LipTest {
    @Test fun vowelsFollowKana() {
        val v = Lip.beats("きょうは、ほんとう！").map { it.v }
        assertEquals(listOf(Viseme.O, Viseme.U, Viseme.A, Viseme.N, Viseme.O, Viseme.N, Viseme.O, Viseme.U, Viseme.N), v)
        assertEquals(listOf(Viseme.E, Viseme.E, Viseme.I), Lip.beats("ケーキ").map { it.v })
        // 한자는 두 박, 같은 글자면 늘 같은 모양
        assertEquals(2, Lip.beats("学").size)
        assertEquals(Lip.beats("学"), Lip.beats("学"))
        // 글자 위치로 칸 찾기: 「は」(3번째 글자)는 2번 칸
        val b = Lip.beats("きょうは")
        assertEquals(2, Lip.beatAt(b, 3))
    }
}

class SrsTest {
    @Test fun goodGrowsInterval() {
        var c = Card("v:x:y")
        // 처음 본 날은 연습 단계가 없으니 이틀 뒤로 짧게
        c = Srs.review(c, Grade.GOOD, 100); assertEquals(2, c.interval); assertEquals(102, c.due)
        val i1 = c.interval
        c = Srs.review(c, Grade.GOOD, c.due); assertTrue(c.interval > i1, c.toString())
        c = Srs.review(c, Grade.GOOD, c.due); c = Srs.review(c, Grade.GOOD, c.due)
        assertTrue(c.learned, c.toString())
    }

    @Test fun againResets() {
        var c = Card("k", reps = 5, interval = 20, ease = 2.5, last = 30)
        c = Srs.review(c, Grade.AGAIN, 50)
        assertEquals(1, c.interval); assertEquals(51, c.due); assertEquals(1, c.lapses)
        assertTrue(c.stab < 20 && c.diff > 5.0, c.toString())
    }

    @Test fun capAndHardEasy() {
        val c = Card("k", reps = 9, interval = 300, ease = 2.5, last = 0, due = 300)
        assertEquals(Srs.MAX_INTERVAL, Srs.review(c, Grade.EASY, 300).interval)
        val base = Card("k", reps = 3, interval = 10, last = 0, due = 10)
        val hard = Srs.review(base, Grade.HARD, 10).interval
        val good = Srs.review(base, Grade.GOOD, 10).interval
        val easy = Srs.review(base, Grade.EASY, 10).interval
        assertTrue(hard < good && good < easy, "$hard $good $easy")
    }

    @Test fun dueOrder() {
        // 기억날 확률이 낮은 것(간격에 비해 오래 지난 것)부터
        val cards = listOf(Card("a", reps = 2, due = 5, interval = 3), Card("b", reps = 2, due = 3, interval = 9), Card("c", due = 9))
        assertEquals(listOf("a", "b"), Srs.dueCards(cards, 6, 10).map { it.key })
    }
}

class SpeechTest {
    @Test fun scoreUsesKana() {
        val item = SpeakItem("x", "私は学生です。", "わたしはがくせいです。", "")
        assertEquals(1.0, Speech.score(item, listOf("私は学生です")), 1e-9)
        assertEquals(1.0, Speech.score(item, listOf("わたしは がくせいです")), 1e-9)
        assertTrue(Speech.score(item, listOf("わたしはせんせいです")) < Speech.PASS)
        assertEquals(0.0, Speech.score(item, emptyList()), 1e-9)
    }
}

/** 실제 내용 파일로 하는 테스트. */
class ContentTest {
    private val content: Content by lazy {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content")
            .map { File(it) }.first { it.isDirectory }
        ContentParser.load { File(dir, it).readText() }
    }

    @Test fun loadsAllLevels() {
        for (lv in Level.entries) {
            val c = content[lv]
            assertTrue(c.vocab.size > 300, "$lv vocab ${c.vocab.size}")
            assertTrue(c.kanji.size > 50, "$lv kanji")
            assertTrue(c.grammar.size > 50, "$lv grammar")
            // N5·N4 40편, N3·N2 50편, N1 60편 (하루 = 대화 1 + 독해 1)
            val want = when (lv) { Level.N3, Level.N2 -> 50; Level.N1 -> 60; else -> 40 }
            assertEquals(want, c.reading.size, "$lv reading")
            assertEquals(want, c.dialogue.size, "$lv dialogue")
            assertEquals(want, c.days.size, "$lv days")
        }
        assertEquals(240, content.allDialogue.size)
        assertEquals(7640, content.allVocab.size)
        assertEquals(2041, content.allKanji.size)
        assertEquals(651, content.allGrammar.size)
        assertEquals(240, content.allReading.size)
    }

    @Test fun contentIsWellFormed() {
        assertEquals(content.allVocab.size, content.allVocab.map { it.id }.toSet().size)
        assertEquals(content.allGrammar.size, content.allGrammar.map { it.id }.toSet().size)
        for (g in content.allGrammar) {
            assertTrue(g.q.isNotEmpty(), g.id)
            for (d in g.q) {
                assertEquals(4, d.opts.size, g.id)
                assertTrue(d.a in 0..3, g.id)
                assertTrue("＿＿" in d.s, "${g.id} blank: ${d.s}")
            }
        }
        for (r in content.allReading) for (q in r.qs) assertTrue(q.a in q.opts.indices, r.id)
        for (v in content.allVocab) assertTrue(v.r.all { Kana.isKana(it) || it == '〜' }, "${v.id}")
    }

    @Test fun dialoguesAreWellFormed() {
        assertEquals(content.allDialogue.size, content.allDialogue.map { it.id }.toSet().size)
        val kanjiOrDigit = Regex("[\\u4E00-\\u9FFF々0-9０-９]")
        for (lv in Level.entries) for (d in content[lv].dialogue) {
            assertTrue(d.id.startsWith("${lv.label}-D"), d.id)
            assertEquals(2, d.sp.size, d.id)
            assertTrue(d.sp.all { it.g == "m" || it.g == "f" }, "${d.id} voice")
            assertTrue(d.me in 0..1, d.id)
            assertTrue(d.ln.size >= 6, "${d.id} lines ${d.ln.size}")
            assertTrue(d.ln.count { it.s == d.me } >= 3, "${d.id} my lines")
            for (l in d.ln) {
                assertTrue(l.s in 0..1, d.id)
                assertTrue(l.jp.isNotBlank() && l.kana.isNotBlank() && l.ko.isNotBlank(), "${d.id} empty: $l")
                assertTrue(!kanjiOrDigit.containsMatchIn(l.kana), "${d.id} kana: ${l.kana}")
            }
            assertTrue(d.qs.size in 2..3, "${d.id} qs")
            for (q in d.qs) {
                assertEquals(4, q.opts.size, d.id)
                assertTrue(q.a in 0..3, d.id)
            }
        }
    }

    @Test fun readingPagesKeepTextAndFitBudget() {
        for (r in content.allReading) {
            val pages = ReadingPages.split(r.jp)
            assertTrue(pages.isNotEmpty(), r.id)
            // 나눠도 글자는 하나도 빠지거나 늘지 않음
            assertEquals(r.jp.filterNot { it.isWhitespace() }, pages.flatten().joinToString("").filterNot { it.isWhitespace() }, r.id)
            for (p in pages) {
                val n = p.sumOf { it.length }
                assertTrue(n <= ReadingPages.BUDGET || ReadingPages.sentences(p.joinToString("")).size == 1, "${r.id} page $n")
            }
        }
        assertEquals(listOf("「はい。」と言った。", "いいえ。"), ReadingPages.sentences("「はい。」と言った。いいえ。"))
    }

    @Test fun dialogueFacesDifferAndMatchGender() {
        for (d in content.allDialogue) {
            val lv = content.levelOf(Keys.dialogue(d.id))
            val f0 = Cast.face(d, 0, lv)
            val f1 = Cast.face(d, 1, lv)
            assertTrue(f0 != f1, "${d.id} same face $f0")
            for ((s, f) in listOf(0 to f0, 1 to f1)) {
                val g = if (d.sp[s].g == "m") "m" else "f"
                // 학습자는 한서준·윤서연
                if (s == d.me && Cast.age(d, s, lv) != 's') { assertEquals("face_hero_$g", f, d.id); continue }
                assertTrue(f.startsWith("face_${g}_"), "${d.id} $s $f")
                val (bucket, n) = f.removePrefix("face_").let { it.substringBeforeLast('_') to it.substringAfterLast('_').toInt() }
                assertTrue(n in 1..Cast.counts.getValue(bucket), f)
            }
        }
        // 부장·교수는 나이 든 얼굴
        val boss = Dialogue("x", "t", sp = listOf(Speaker("部長", "부장", "m"), Speaker("キム", "김", "f")), ln = emptyList())
        assertTrue(Cast.face(boss, 0, Level.N2).startsWith("face_m_s_"))
    }

    @Test fun miniTestUsesTodaysItems() {
        val today = 500L
        val n5 = content[Level.N5]
        val keys = n5.vocab.take(8).map { it.id } + n5.kanji.take(3).map { it.id } + n5.grammar.take(2).map { Keys.grammar(it.id) }
        val old = n5.vocab.drop(100).take(5).map { it.id }
        val cards = (keys.map { Card(it, reps = 1, interval = 1, due = today + 1, last = today) } +
            old.map { Card(it, reps = 3, interval = 9, due = today + 9, last = today - 10) }).associateBy { it.key }
        val qs = Sessions.miniTest(content, Progress(cards = cards), today, 10, Random(3))
        assertEquals(10, qs.size)
        assertTrue(qs.all { it.key in keys }, "오늘 본 것만")
        assertTrue(qs.all { it.answer in it.options.indices && it.options.toSet().size == it.options.size })
        assertTrue(qs.any { it.sub == "알맞은 일본어는?" }, "뜻→단어 문제 포함")
        // 오늘 한 것이 없으면 빈 목록
        assertTrue(Sessions.miniTest(content, Progress(), today, 10, Random(3)).isEmpty())
    }

    @Test fun drillMixesTypesAndKanjiInWords() {
        val n5 = content[Level.N5]
        val vocab = n5.vocab.filter { it.ex.contains(it.w) }.take(9).map { it.id }
        val kanji = n5.kanji.take(3).map { it.id }
        val weakKey = vocab.first()
        val cards = mapOf(weakKey to Card(weakKey, reps = 6, lapses = 5, interval = 1))
        val qs = Sessions.drill(content, vocab + kanji, Progress(cards = cards), Random(5))
        assertTrue(qs.all { it.key in vocab + kanji && it.answer in it.options.indices })
        assertTrue(qs.any { it.sub == "빈칸에 알맞은 단어는?" && it.prompt.contains("＿＿") }, "예문 빈칸")
        assertTrue(qs.any { it.audio != null }, "듣기")
        assertTrue(qs.any { it.sub == "알맞은 일본어는?" }, "뜻→일본어")
        assertEquals(2, qs.count { it.key == weakKey }, "약한 단어는 두 문제")
        assertTrue(qs.filter { it.key in kanji }.any { it.sub.startsWith("읽는 법은?") }, "한자는 단어 안에서")
        // 빈칸 문제의 오답은 예문에 들어 있지 않음
        for (q in qs.filter { it.sub == "빈칸에 알맞은 단어는?" }) {
            assertEquals(1, q.options.count { q.prompt.replace("＿＿", it) == content.vocab(q.key)!!.ex })
        }
        // 한자 읽기 문제는 한국식 훈음이 아니라 일본어 음독·훈독을 물음
        for (k in content.allKanji.take(300)) {
            val q = QuestionFactory.kanji(k, content[Level.N5].kanji + content[Level.N4].kanji, Random(k.id.hashCode())) ?: continue
            val right = q.options[q.answer]
            assertTrue(right in k.on || right in k.kun.map { QuestionFactory.kun(it) }, "${k.k} $right")
            assertTrue(q.options.none { it == k.ko })
        }
        assertEquals("ひと(つ)", QuestionFactory.kun("ひと.つ"))
        assertEquals(listOf(weakKey), Sessions.weak(Progress(cards = cards)).map { it.key })
        assertTrue(content.kanjiIn("学生").map { it.k } == listOf("学", "生"))
    }

    @Test fun thirtyMinutesAlternatesReadingAndDialogue() {
        val s = Settings(minutes = 30, level = Level.N3)
        val even = Planner.plan(content, s, Progress(), 1000)
        val odd = Planner.plan(content, s, Progress(), 1001)
        assertEquals(1, even.reading.size); assertEquals(0, even.dialogue.size)
        assertEquals(0, odd.reading.size); assertEquals(1, odd.dialogue.size)
        assertTrue(odd.dialogue.all { content.levelOf(Keys.dialogue(it.id)) == Level.N3 })
        assertTrue(odd.estimateMinutes <= 30, "est ${odd.estimateMinutes}")
        // 한 시간이면 둘 다
        val hour = Planner.plan(content, s.copy(minutes = 60), Progress(), 1001)
        assertEquals(1, hour.reading.size); assertEquals(1, hour.dialogue.size)
        // 끝낸 대화는 다시 계획에 넣지 않음
        val done = Progress(doneDialogues = setOf(Keys.dialogue(odd.dialogue.first().id)))
        assertTrue(Planner.plan(content, s, done, 1001).dialogue.none { it.id == odd.dialogue.first().id })
        // 다 끝냈어도 더 연습할 대화는 나옴
        val all = Progress(doneDialogues = content.allDialogue.map { Keys.dialogue(it.id) }.toSet())
        assertNotNull(Sessions.nextDialogue(content, s, all, Random(1)))
    }

    @Test fun planRespectsQuotaAndLevel() {
        val s = Settings(minutes = 30, level = Level.N3)
        val p = Planner.plan(content, s, Progress(), 1000)
        assertEquals(20, p.newVocab.size)
        assertEquals(6, p.newKanji.size)
        assertEquals(2, p.newGrammar.size)
        assertEquals(10, p.listening)
        assertEquals(6, p.speaking)
        assertEquals(1, p.reading.size)
        assertTrue(p.newVocab.all { content.levelOf(it.id) == Level.N3 })
        assertTrue(p.estimateMinutes in 25..30, "est ${p.estimateMinutes}")
        // 이미 시작한 것은 다시 고르지 않음
        val started = p.newVocab.associate { it.id to Card(it.id, due = 2000) }
        val p2 = Planner.plan(content, s, Progress(cards = started), 1000)
        assertTrue(p2.newVocab.none { it.id in started })
        assertTrue(p2.reviews.isEmpty())
        // 오늘 이미 새 단어 20개를 했으면 더 주지 않음
        val p3 = Planner.plan(content, s, Progress(cards = started, newToday = mapOf(ItemKind.VOCAB to 20)), 1000)
        assertEquals(0, p3.newVocab.size)
    }

    @Test fun planFillsChosenTime() {
        for (m in listOf(30, 45, 60, 90, 120)) for (lv in Level.entries) {
            val p = Planner.plan(content, Settings(minutes = m, level = lv), Progress(), 1000)
            assertTrue(p.estimateMinutes <= m, "${m}분 $lv: ${p.estimateMinutes}")
            if (m == 30) assertTrue(p.estimateMinutes >= 25, "${m}분 $lv 너무 적음: ${p.estimateMinutes}")
            println("첫날 ${m}분 $lv: ${p.estimateMinutes}분")
        }
    }

    @Test fun manyReviewsShrinkNewItems() {
        val s = Settings(minutes = 30, level = Level.N4)
        val due = content[Level.N5].vocab.take(70).associate { it.id to Card(it.id, reps = 3, interval = 5, due = 900) }
        val p = Planner.plan(content, s, Progress(cards = due), 1000)
        assertEquals(70, p.reviews.size)
        assertTrue(p.newVocab.size < 20, "new ${p.newVocab.size}")
        assertTrue(p.estimateMinutes <= 30, "est ${p.estimateMinutes}")
        // 복습을 다 한 뒤 다시 계산해도 새 항목이 늘지 않음
        val after = due.mapValues { it.value.copy(due = 2000) }
        val p2 = Planner.plan(content, s, Progress(cards = after, reviewsToday = 70), 1000)
        assertEquals(p.newVocab.size, p2.newVocab.size)
    }

    @Test fun paceLearnsFromRecords() {
        assertEquals(Pace.DEFAULT, Pace.learn(mapOf("vocab" to (5000L to 100)), activeDays = 3))
        val slow = Pace.learn(mapOf("vocab" to (5000L to 100), "kanji" to (10L to 2)), activeDays = 7)
        assertEquals(50.0, slow.vocab)
        assertEquals(Pace.DEFAULT.kanji, slow.kanji)
        val s = Settings(minutes = 30, level = Level.N3)
        val fast = Planner.plan(content, s, Progress(), 1000)
        val slowPlan = Planner.plan(content, s, Progress(), 1000, slow)
        assertTrue(slowPlan.newVocab.size < fast.newVocab.size)
        assertTrue(slowPlan.estimateMinutes <= 30)
    }

    @Test fun planMovesOnWhenLevelFinished() {
        val s = Settings(minutes = 120, level = Level.N5)
        val allN5 = content[Level.N5].vocab.associate { it.id to Card(it.id, due = 99999) }
        val p = Planner.plan(content, s, Progress(cards = allN5), 1)
        assertTrue(p.newVocab.all { content.levelOf(it.id) == Level.N4 })
    }

    @Test fun questionsAreValid() {
        val rnd = Random(1)
        for (lv in Level.entries) {
            val c = content[lv]
            for (v in c.vocab.take(200)) {
                val q = QuestionFactory.meaning(v, c.vocab, rnd)
                assertNotNull(q)
                assertEquals(4, q.options.size); assertEquals(4, q.options.toSet().size)
                assertEquals(v.ko, q.options[q.answer])
                QuestionFactory.reading(v, c.vocab, rnd)?.let {
                    assertEquals(4, it.options.toSet().size); assertEquals(v.r, it.options[it.answer])
                }
            }
            val sp = Sessions.speaking(content, Settings(level = lv), Progress(), 8, rnd)
            assertTrue(sp.size >= 5, "$lv speaking ${sp.size}")
            val ls = Sessions.listening(content, Settings(level = lv), Progress(), 10, rnd)
            assertTrue(ls.size >= 8, "$lv listening ${ls.size}")
            assertTrue(ls.all { it.audio != null && it.options.size == 4 })
        }
    }

    @Test fun listeningAndSpeakingFollowLevelAndVary() {
        // N5 단어·문법을 다 배운 사람이 학습 레벨을 N3로 바꾼 경우
        val n5 = content[Level.N5]
        val cards = (n5.vocab.map { it.id } + n5.grammar.map { Keys.grammar(it.id) }).associateWith { Card(it, due = 99999) }
        val progress = Progress(cards = cards)
        val n3 = Settings(level = Level.N3)

        val ls = Sessions.listening(content, n3, progress, 10, Random(1))
        assertEquals(10, ls.size)
        assertTrue(ls.all { content.levelOf(it.key) == Level.N3 }, "listening level")
        val sp = Sessions.speaking(content, n3, progress, 8, Random(1))
        assertEquals(8, sp.size)
        assertTrue(sp.all { content.levelOf(it.key) == Level.N3 }, "speaking level")

        // 배운 게 없어도 매번 같은 앞부분만 나오지 않음
        val a = Sessions.listening(content, n3, Progress(), 10, Random(1)).map { it.key }
        val b = Sessions.listening(content, n3, Progress(), 10, Random(2)).map { it.key }
        assertTrue(a != b, "listening varies")
        val c = Sessions.speaking(content, n3, Progress(), 8, Random(1)).map { it.jp }.toSet()
        val d = Sessions.speaking(content, n3, Progress(), 8, Random(2)).map { it.jp }.toSet()
        assertTrue(c != d, "speaking varies")

        // 아래 레벨 포함이면 아래에서 배운 것을 먼저 씀
        val lower = Sessions.listening(content, n3.copy(includeLower = true), progress, 10, Random(1))
        assertTrue(lower.all { content.levelOf(it.key) == Level.N5 }, "include lower")
    }

    @Test fun placementPerfectReachesN1AndZeroStaysN5() {
        val perfect = Placement(content, 7)
        var guard = 0
        while (perfect.result == null && guard++ < 100) perfect.answer(perfect.current!!.answer)
        assertEquals(Level.N1, perfect.result)

        val none = Placement(content, 7)
        while (none.result == null) none.answer((none.current!!.answer + 1) % 4)
        assertEquals(Level.N5, none.result)
        assertTrue(none.answered.size <= 3, "early stop ${none.answered.size}")
    }

    @Test fun placementStopsAtFirstFailedLevel() {
        val p = Placement(content, 3)
        while (p.result == null) {
            val q = p.current!!
            p.answer(if (p.level <= Level.N4) q.answer else (q.answer + 1) % 4)
        }
        assertEquals(Level.N3, p.result)
    }
}

/** 60일 동안 매일 계획대로 공부한다고 가정한 모의 실행. */
class SimulationTest {
    private val content: Content by lazy {
        val dir = listOf("../app/src/main/assets/content", "app/src/main/assets/content")
            .map { File(it) }.first { it.isDirectory }
        ContentParser.load { File(dir, it).readText() }
    }

    @Test fun sixtyDaysAtOneHour() {
        val s = Settings(minutes = 60, level = Level.N4)
        val cards = HashMap<String, Card>()
        val rnd = Random(5)
        var maxReviews = 0
        var backlogDays = 0
        var maxMinutes = 0
        for (day in 0L until 60L) {
            val plan = Planner.plan(content, s, Progress(cards = cards), day)
            maxReviews = maxOf(maxReviews, plan.reviews.size)
            if (cards.values.count { it.due <= day } > plan.reviews.size) backlogDays++
            maxMinutes = maxOf(maxMinutes, plan.estimateMinutes)
            for (c in plan.reviews) cards[c.key] = Srs.review(c, if (rnd.nextInt(10) == 0) Grade.AGAIN else Grade.GOOD, day)
            for (v in plan.newVocab) cards[v.id] = Srs.review(Card(v.id), Grade.GOOD, day)
            for (k in plan.newKanji) cards[k.id] = Srs.review(Card(k.id), Grade.GOOD, day)
            for (g in plan.newGrammar) cards[Keys.grammar(g.id)] = Srs.review(Card(Keys.grammar(g.id)), Grade.GOOD, day)
        }
        val learnedVocab = cards.values.count { it.key.startsWith("v:") && it.learned }
        println("60일: 시작한 항목 ${cards.size}, 익힌 단어 $learnedVocab, 하루 최대 복습 $maxReviews, 최대 예상 ${maxMinutes}분, 복습이 밀린 날 $backlogDays")
        assertTrue(cards.size >= 1500, "started ${cards.size}")
        assertTrue(maxReviews <= 270)
        assertTrue(maxMinutes <= 60, "예상 시간 $maxMinutes")
    }

    @Test
    fun speakCheckFindsMissingAndWrongParts() {
        val item = SpeakItem("k", "がっこうに行きます", "がっこうにいきます", "학교에 갑니다")
        val r = Speech.check(item, listOf("かこうにいきます"))
        assertTrue(r.marks.any { it.status != 0 })
        assertTrue(r.tips.isNotEmpty())
        val ok = Speech.check(item, listOf("学校に行きます", "がっこうにいきます"))
        assertTrue(ok.marks.all { it.status == 0 })
    }

    @Test fun dayPacksPointAtRealTextsAndSources() {
        for (lv in Level.entries) for (p in content[lv].days) {
            assertNotNull(content.dialogue(p.d), p.d)
            assertNotNull(content.reading(p.r), p.r)
            assertTrue(p.gr.isNotEmpty(), "${lv} ${p.day} 문법")
            for (g in p.gr) {
                assertNotNull(content.grammar(g.id), g.id)
                assertNotNull(Days.source(content, p, g.f, g.`in`), "${lv} ${p.day} ${g.id} ${g.f}")
            }
            for (w in p.voc) {
                assertNotNull(content.vocab(w.id), w.id)
                assertNotNull(Days.source(content, p, w.f, w.`in`), "${lv} ${p.day} ${w.id} ${w.f}")
            }
        }
    }

    @Test fun pictureQuestionUsesWordWithPicture() {
        val pool = content[Level.N5].vocab
        val v = pool.first { it.w == "本" }
        val q = QuestionFactory.picture(v, pool, setOf(v.id), Random(1))
        assertNotNull(q)
        assertEquals(QType.PICTURE, q.type)
        assertEquals(v.id, q.pic)
        assertEquals("本", q.options[q.answer])
        assertEquals(null, QuestionFactory.picture(v, pool, emptySet(), Random(1)))
    }
}
