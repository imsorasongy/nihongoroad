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

/** 대화에 나오는 사람. n: 일본어 이름표, ko: 한국어 이름표, g: 목소리("m" 남, "f" 여). */
@Serializable
data class Speaker(val n: String, val ko: String, val g: String = "f")

/** 대화 한 줄. s: 말하는 사람(sp의 번호). */
@Serializable
data class Line(val s: Int, val jp: String, val kana: String, val ko: String)

/**
 * 두 사람의 대화. 듣고 문제를 푼 뒤, 한 사람 역할을 맡아 말해 봄.
 * me: 학습자가 기본으로 맡는 사람 번호.
 */
@Serializable
data class Dialogue(
    val id: String,
    val t: String,
    val sit: String = "",
    val sp: List<Speaker>,
    val me: Int = 1,
    val ln: List<Line>,
    val qs: List<ReadingQ> = emptyList(),
)

/** 한 레벨의 모든 학습 내용. */
data class LevelContent(
    val level: Level,
    val vocab: List<Vocab>,
    val kanji: List<Kanji>,
    val grammar: List<Grammar>,
    val reading: List<Reading>,
    val dialogue: List<Dialogue> = emptyList(),
    /** 하루 묶음(대화+독해). */
    val days: List<DayPack> = emptyList(),
)

/** 앱 전체 내용. */
class Content(val levels: Map<Level, LevelContent>) {
    operator fun get(level: Level): LevelContent = levels.getValue(level)

    val allVocab: List<Vocab> by lazy { Level.entries.flatMap { levels[it]?.vocab.orEmpty() } }
    val allKanji: List<Kanji> by lazy { Level.entries.flatMap { levels[it]?.kanji.orEmpty() } }
    val allGrammar: List<Grammar> by lazy { Level.entries.flatMap { levels[it]?.grammar.orEmpty() } }
    val allReading: List<Reading> by lazy { Level.entries.flatMap { levels[it]?.reading.orEmpty() } }
    val allDialogue: List<Dialogue> by lazy { Level.entries.flatMap { levels[it]?.dialogue.orEmpty() } }

    private val levelOfKey: Map<String, Level> by lazy {
        buildMap {
            for ((lv, c) in levels) {
                c.vocab.forEach { put(it.id, lv) }
                c.kanji.forEach { put(it.id, lv) }
                c.grammar.forEach { put(Keys.grammar(it.id), lv) }
                c.reading.forEach { put(Keys.reading(it.id), lv) }
                c.dialogue.forEach { put(Keys.dialogue(it.id), lv) }
            }
        }
    }
    private val vocabById by lazy { allVocab.associateBy { it.id } }
    private val kanjiById by lazy { allKanji.associateBy { it.id } }
    private val grammarById by lazy { allGrammar.associateBy { it.id } }
    private val readingById by lazy { allReading.associateBy { it.id } }
    private val dialogueById by lazy { allDialogue.associateBy { it.id } }

    private val kanjiByChar by lazy { allKanji.filter { it.k.length == 1 }.associateBy { it.k[0] } }
    private val vocabByChar by lazy {
        val m = HashMap<Char, MutableList<Vocab>>()
        for (v in allVocab) for (c in v.w.toSet()) if (c in kanjiByChar) m.getOrPut(c) { mutableListOf() } += v
        m
    }

    private val vocabByW by lazy { HashMap<String, Vocab>().also { m -> allVocab.forEach { m.putIfAbsent(it.w, it) } } }
    private val vocabByR by lazy { HashMap<String, Vocab>().also { m -> allVocab.forEach { m.putIfAbsent(it.r, it) } } }

    /** 표기가 같은 단어(쉬운 레벨 것). */
    fun vocabByWord(w: String): Vocab? = vocabByW[w]
    /** 읽기가 같은 단어(쉬운 레벨 것). 오답 읽기가 실제로 있는 다른 말인지 알려 줄 때 씀. */
    fun vocabByReading(r: String): Vocab? = vocabByR[r]

    /** 글자 하나에 해당하는 한자 카드. */
    fun kanjiOf(c: Char): Kanji? = kanjiByChar[c]
    /** 단어에 들어 있는 한자 카드들(나온 순서대로). */
    fun kanjiIn(word: String): List<Kanji> = word.toList().distinct().mapNotNull { kanjiByChar[it] }
    /** 이 한자가 들어간 단어(쉬운 레벨부터). */
    fun vocabWith(c: Char): List<Vocab> = vocabByChar[c].orEmpty()

    // 내가 추가한 단어(u:…). 학습 레벨에 속한 것으로 침.
    private var userVocab: Map<String, Vocab> = emptyMap()
    private var userLevel: Level = Level.N5
    fun setUserVocab(list: List<Vocab>, level: Level) { userVocab = list.associateBy { it.id }; userLevel = level }
    val myVocab: Collection<Vocab> get() = userVocab.values

    fun levelOf(key: String): Level? = levelOfKey[key] ?: if (key in userVocab) userLevel else null
    fun vocab(id: String) = vocabById[id] ?: userVocab[id]
    fun kanji(id: String) = kanjiById[id]
    fun grammar(id: String) = grammarById[id]
    fun reading(id: String) = readingById[id]
    fun dialogue(id: String) = dialogueById[id]
}

/** 진도 저장에 쓰는 항목 키. 단어와 한자는 내용 id를 그대로 씀(v:…, k:…). */
object Keys {
    fun grammar(id: String) = "g:$id"
    fun reading(id: String) = "r:$id"
    fun dialogue(id: String) = "d:$id"
    fun kind(key: String): ItemKind = when (key.substringBefore(':')) {
        "v", "u" -> ItemKind.VOCAB
        "k" -> ItemKind.KANJI
        "g" -> ItemKind.GRAMMAR
        "d" -> ItemKind.DIALOGUE
        else -> ItemKind.READING
    }
}

enum class ItemKind { VOCAB, KANJI, GRAMMAR, READING, DIALOGUE }
