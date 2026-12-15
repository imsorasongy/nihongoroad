package com.nihongoroad.core

import kotlinx.serialization.json.Json

object ContentParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun vocab(text: String): List<Vocab> = json.decodeFromString(text)
    fun kanji(text: String): List<Kanji> = json.decodeFromString(text)
    fun grammar(text: String): List<Grammar> = json.decodeFromString(text)
    fun reading(text: String): List<Reading> = json.decodeFromString(text)
    fun dialogue(text: String): List<Dialogue> = json.decodeFromString(text)
    fun days(text: String): List<DayPack> = json.decodeFromString<DayFile>(text).days

    /** 파일 이름 규칙: content/{N5}_{vocab|kanji|grammar|reading|dialogue}.json */
    fun load(read: (String) -> String): Content = Content(
        Level.entries.associateWith { lv ->
            LevelContent(
                level = lv,
                vocab = vocab(read("${lv.label}_vocab.json")),
                kanji = kanji(read("${lv.label}_kanji.json")),
                grammar = grammar(read("${lv.label}_grammar.json")).sortedWith(compareBy({ it.u }, { it.id })),
                reading = reading(read("${lv.label}_reading.json")),
                dialogue = dialogue(read("${lv.label}_dialogue.json")),
                days = runCatching { days(read("${lv.label}_days.json")) }.getOrDefault(emptyList()),
            )
        }
    )
}
