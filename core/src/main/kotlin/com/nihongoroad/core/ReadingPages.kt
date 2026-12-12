package com.nihongoroad.core

/**
 * 독해 본문을 한 쪽씩 나눔. 문장 가운데서는 자르지 않고, 문단은 그대로 둠.
 * 한 쪽은 대략 budget 글자 이내(문장 하나가 그보다 길면 그 문장만으로 한 쪽).
 * 결과: 쪽 목록, 쪽마다 문단 목록.
 */
object ReadingPages {
    const val BUDGET = 170

    /** 문장 나누기: 괄호(「」『』（）) 밖의 。！？ 에서 자름. 괄호 안의 。는 문장 끝으로 보지 않음. */
    fun sentences(paragraph: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        for (c in paragraph) {
            sb.append(c)
            when (c) {
                '「', '『', '（', '(' -> depth++
                '」', '』', '）', ')' -> depth = (depth - 1).coerceAtLeast(0)
                '。', '！', '？', '!', '?' -> if (depth == 0) { out += sb.toString(); sb.clear() }
            }
        }
        if (sb.isNotBlank()) out += sb.toString()
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun split(text: String, budget: Int = BUDGET): List<List<String>> {
        val pages = mutableListOf<MutableList<String>>()
        var page = mutableListOf<String>()
        var len = 0
        for (para in text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }) {
            var startPara = true
            for (s in sentences(para)) {
                if (len > 0 && len + s.length > budget) {
                    pages += page
                    page = mutableListOf()
                    len = 0
                    startPara = true
                }
                if (startPara) { page += s; startPara = false } else page[page.lastIndex] = page.last() + s
                len += s.length
            }
        }
        if (page.isNotEmpty()) pages += page
        return pages
    }
}
