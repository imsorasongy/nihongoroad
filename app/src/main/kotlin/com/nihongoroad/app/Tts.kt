package com.nihongoroad.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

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
    private var lastId = ""

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) onReady()
    }

    private fun onReady() {
        val r = tts.setLanguage(Locale.JAPAN)
        missingData = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
        ready = !missingData
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking = true }
            override fun onDone(id: String?) { if (id == lastId) speaking = false }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { speaking = false }
            override fun onStop(id: String?, interrupted: Boolean) { speaking = false }
        })
    }

    fun speak(text: String, flush: Boolean = true) {
        if (!ready || text.isBlank()) return
        tts.setSpeechRate(rate)
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        val parts = if (text.length <= max) listOf(text) else text.split(Regex("(?<=[。！？\\n])")).filter { it.isNotBlank() }
        val stamp = System.nanoTime()
        parts.forEachIndexed { i, p ->
            val mode = if (flush && i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val id = "u$stamp-$i"
            if (i == parts.lastIndex) lastId = id
            tts.speak(p, mode, null, id)
        }
    }

    fun stop() { if (ready) tts.stop(); speaking = false }

    fun shutdown() { tts.shutdown() }
}
