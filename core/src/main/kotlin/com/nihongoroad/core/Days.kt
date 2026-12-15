package com.nihongoroad.core

import kotlinx.serialization.Serializable

/** 하루 묶음에 나온 단어. f: 본문에 나온 모양, in: "d" 대화 / "r" 독해, lv: 단어장 급수. */
@Serializable
data class DayWord(val id: String, val f: String, val `in`: String = "r", val lv: String = "")

/** 하루 묶음에 나온 문법. f: 그 문법이 쓰인 본문 구절. */
@Serializable
data class DayGrammar(val id: String, val f: String, val `in`: String = "d")

/** 하루 = 오늘의 대화 하나 + 오늘의 독해 하나. 두 글에 나온 문법은 「문법」에서, 단어(한자 포함)는 「단어」에서 배움. */
@Serializable
data class DayPack(
    val day: Int,
    val d: String,
    val r: String,
    val t: String,
    val voc: List<DayWord> = emptyList(),
    val gr: List<DayGrammar> = emptyList(),
)

@Serializable
data class DayFile(val level: String, val days: List<DayPack>)

/** 하루 학습 순서. EXTRA(추가 단어)는 골라서 하는 것이라 하루 마치기에 안 셈. */
enum class DayStep(val label: String) {
    REVIEW("복습"), DIALOGUE("대화"), READING("독해"), GRAMMAR("문법"),
    WORDS("단어"), SPEAK("말하기"), REREAD("다시 읽기"), EXTRA("추가 단어");

    companion object {
        val core = entries.filter { it != EXTRA }
    }
}

/** 본문에서 그 말이 들어 있는 문장(대화 한 줄 또는 독해 한 문장). */
data class SourceLine(val text: String, val ko: String, val fromDialogue: Boolean, val speaker: Int? = null)

object Days {
    /** f가 들어 있는 대화 줄이나 독해 문장을 찾음. */
    fun source(content: Content, pack: DayPack, f: String, where: String): SourceLine? {
        if (where == "d") {
            val d = content.dialogue(pack.d) ?: return null
            val line = d.ln.firstOrNull { f in it.jp } ?: return null
            return SourceLine(line.jp, line.ko, true, line.s)
        }
        val r = content.reading(pack.r) ?: return null
        val sentences = ReadingPages.sentences(r.jp)
        val idx = sentences.indexOfFirst { f in it }
        if (idx < 0) return null
        // 번역도 같은 번째 문장을 고름(문장 수가 같을 때만)
        val koSent = Regex("(?<=[.!?。])\\s*").split(r.ko).filter { it.isNotBlank() }
        val ko = if (koSent.size == sentences.size) koSent[idx].trim() else ""
        return SourceLine(sentences[idx].trim(), ko, false)
    }

    /** 오늘 새로 배울 단어: 아직 카드가 없는 것만, 많으면 앞에서 limit개. */
    fun newWords(content: Content, pack: DayPack, progress: Progress, limit: Int): List<DayWord> =
        pack.voc.filter { content.vocab(it.id) != null && it.id !in progress.cards }.distinctBy { it.id }.take(limit)

    /** 오늘 배울 문법: 처음 보는 것 먼저, 이미 아는 것은 뒤에. */
    fun grammar(content: Content, pack: DayPack, progress: Progress): List<DayGrammar> =
        pack.gr.filter { content.grammar(it.id) != null }.distinctBy { it.id }
            .sortedBy { if (Keys.grammar(it.id) in progress.cards) 1 else 0 }

    /** 어느 날의 글에도 없는 그 급수 단어 중 아직 안 배운 것(추가 단어). */
    fun extraWords(content: Content, level: Level, progress: Progress, n: Int): List<Vocab> {
        val lv = content[level]
        val inTexts = lv.days.flatMap { p -> p.voc.map { it.id } }.toHashSet()
        return lv.vocab.filter { it.id !in inTexts && it.id !in progress.cards }.take(n)
    }
}
