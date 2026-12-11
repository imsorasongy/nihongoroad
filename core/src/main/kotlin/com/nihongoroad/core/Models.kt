package com.nihongoroad.core

import kotlinx.serialization.Serializable

/** JLPT 레벨. 숫자가 작을수록 쉬운 레벨(N5=0). */
enum class Level(val label: String) {
    N5("N5"), N4("N4"), N3("N3"), N2("N2"), N1("N1");

    val next: Level? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun parse(s: String): Level = entries.firstOrNull { it.label == s } ?: N5
    }
}

@Serializable
data class Vocab(
    val id: String,
    val w: String,
    val r: String,
    val ko: String,
    val pos: String = "",
    val ex: String = "",
    val exr: String = "",
    val exko: String = "",
)

@Serializable
data class Kanji(
    val id: String,
    val k: String,
    val ko: String,
    val m: String = "",
    val on: List<String> = emptyList(),
    val kun: List<String> = emptyList(),
    val st: Int = 0,
    val w: List<List<String>> = emptyList(),
)

@Serializable
data class Example(val jp: String, val kana: String = "", val ko: String = "")

@Serializable
data class Drill(val s: String, val opts: List<String>, val a: Int, val ko: String = "")

@Serializable
data class Grammar(
    val id: String,
    val u: Int = 0,
    val p: String,
    val ko: String,
    val form: String = "",
    val exp: String = "",
    val ex: List<Example> = emptyList(),
    val q: List<Drill> = emptyList(),
)

@Serializable
data class ReadingQ(val q: String, val opts: List<String>, val a: Int)

@Serializable
data class Reading(
    val id: String,
    val t: String,
    val jp: String,
    val ko: String,
    val gl: List<List<String>> = emptyList(),
    val qs: List<ReadingQ> = emptyList(),
)

/** 한 레벨의 모든 학습 내용. */
data class LevelContent(
    val level: Level,
    val vocab: List<Vocab>,
    val kanji: List<Kanji>,
    val grammar: List<Grammar>,
    val reading: List<Reading>,
)

/** 앱 전체 내용. */
class Content(val levels: Map<Level, LevelContent>) {
    operator fun get(level: Level): LevelContent = levels.getValue(level)

    val allVocab: List<Vocab> by lazy { Level.entries.flatMap { levels[it]?.vocab.orEmpty() } }
    val allKanji: List<Kanji> by lazy { Level.entries.flatMap { levels[it]?.kanji.orEmpty() } }
    val allGrammar: List<Grammar> by lazy { Level.entries.flatMap { levels[it]?.grammar.orEmpty() } }
    val allReading: List<Reading> by lazy { Level.entries.flatMap { levels[it]?.reading.orEmpty() } }

    private val levelOfKey: Map<String, Level> by lazy {
        buildMap {
            for ((lv, c) in levels) {
                c.vocab.forEach { put(it.id, lv) }
                c.kanji.forEach { put(it.id, lv) }
                c.grammar.forEach { put(Keys.grammar(it.id), lv) }
                c.reading.forEach { put(Keys.reading(it.id), lv) }
            }
        }
    }
    private val vocabById by lazy { allVocab.associateBy { it.id } }
    private val kanjiById by lazy { allKanji.associateBy { it.id } }
    private val grammarById by lazy { allGrammar.associateBy { it.id } }
    private val readingById by lazy { allReading.associateBy { it.id } }

    fun levelOf(key: String): Level? = levelOfKey[key]
    fun vocab(id: String) = vocabById[id]
    fun kanji(id: String) = kanjiById[id]
    fun grammar(id: String) = grammarById[id]
    fun reading(id: String) = readingById[id]
}

/** 진도 저장에 쓰는 항목 키. 단어와 한자는 내용 id를 그대로 씀(v:…, k:…). */
object Keys {
    fun grammar(id: String) = "g:$id"
    fun reading(id: String) = "r:$id"
    fun kind(key: String): ItemKind = when (key.substringBefore(':')) {
        "v" -> ItemKind.VOCAB
        "k" -> ItemKind.KANJI
        "g" -> ItemKind.GRAMMAR
        else -> ItemKind.READING
    }
}

enum class ItemKind { VOCAB, KANJI, GRAMMAR, READING }
