package com.nihongoroad.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** 기기에 있는 일본어 TTS로 읽어 줌. 일본어 음성이 없으면 ready = false. */
class Tts(context: Context) {
    @Volatile var ready: Boolean = false
        private set
    @Volatile var missingData: Boolean = false
        private set
    var rate: Float = 1.0f

    /** 지금 읽고 있는지. 화면의 입 모양 움직임에 씀. */
    var speaking by mutableStateOf(false)
        private set
    /** 대화를 읽는 중이면 지금 읽는 줄 번호, 아니면 -1. */
    var lineIndex by mutableStateOf(-1)
        private set
    /** 지금 읽는 조각의 글. 입 모양을 맞추는 데 씀. */
    var mouthText by mutableStateOf("")
        private set
    /** 지금 읽는 조각 안에서 읽고 있는 글자 위치(TTS가 알려 줄 때만 바뀜). */
    var mouthChar by mutableIntStateOf(0)
        private set
    /** 조각이 바뀔 때마다 올라감. */
    var utterance by mutableIntStateOf(0)
        private set
    private val texts = ConcurrentHashMap<String, String>()
    private var lastId = ""
    private var lineStamp = ""

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) onReady()
    }

    private fun onReady() {
        val r = tts.setLanguage(Locale.JAPAN)
        missingData = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
        ready = !missingData
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                speaking = true
                mouthText = id?.let { texts[it] }.orEmpty()
                mouthChar = 0
                utterance++
                // 대화 줄 id: L{묶음}-{줄 번호}-{조각}
                if (id != null && lineStamp.isNotEmpty() && id.startsWith(lineStamp)) {
                    lineIndex = id.removePrefix(lineStamp).substringBefore('-').toIntOrNull() ?: -1
                }
            }
            override fun onDone(id: String?) { if (id == lastId) { speaking = false; lineIndex = -1 } }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { speaking = false; lineIndex = -1 }
            override fun onStop(id: String?, interrupted: Boolean) { speaking = false; lineIndex = -1 }
            override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) {
                if (id != null && texts[id] == mouthText) mouthChar = start
            }
        })
    }

    /**
     * 대화 여러 줄을 이어서 읽음. 줄마다 목소리 높낮이를 바꿔 두 사람을 구분함.
     * lines: (일본어, 높낮이) 목록. 읽는 동안 lineIndex가 지금 줄 번호가 됨.
     * first: 이 번호의 줄부터 읽음.
     */
    fun speakLines(lines: List<Pair<String, Float>>, first: Int = 0) {
        if (!ready || lines.isEmpty()) return
        texts.clear()
        tts.setSpeechRate(rate)
        val stamp = "L${System.nanoTime()}-"
        lineStamp = stamp
        var flushed = false
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        for (i in first until lines.size) {
            val (text, pitch) = lines[i]
            if (text.isBlank()) continue
            tts.setPitch(pitch)
            val parts = if (text.length <= max) listOf(text) else text.split(Regex("(?<=[。！？\\n])")).filter { it.isNotBlank() }
            parts.forEachIndexed { j, p ->
                val id = "$stamp$i-$j"
                lastId = id
                texts[id] = p
                tts.speak(p, if (!flushed) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id)
                flushed = true
            }
            // 줄 사이에 잠깐 쉼
            if (i < lines.lastIndex) tts.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, "$stamp$i-gap")
        }
        tts.setPitch(1.0f)
    }

    fun speak(text: String, flush: Boolean = true, pitch: Float = 1.0f) {
        if (!ready || text.isBlank()) return
        lineStamp = ""
        lineIndex = -1
        if (flush) texts.clear()
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        val parts = if (text.length <= max) listOf(text) else text.split(Regex("(?<=[。！？\\n])")).filter { it.isNotBlank() }
        val stamp = System.nanoTime()
        parts.forEachIndexed { i, p ->
            val mode = if (flush && i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val id = "u$stamp-$i"
            if (i == parts.lastIndex) lastId = id
            texts[id] = p
            tts.speak(p, mode, null, id)
        }
        tts.setPitch(1.0f)
    }

    fun stop() { if (ready) tts.stop(); speaking = false; lineIndex = -1 }

    fun shutdown() { tts.shutdown() }
}
