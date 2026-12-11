package com.nihongoroad.app

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** 기기에 있는 일본어 TTS로 읽어 줌. 일본어 음성이 없으면 ready = false. */
class Tts(context: Context) {
    @Volatile var ready: Boolean = false
        private set
    @Volatile var missingData: Boolean = false
        private set
    var rate: Float = 1.0f

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) onReady()
    }

    private fun onReady() {
        val r = tts.setLanguage(Locale.JAPAN)
        missingData = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
        ready = !missingData
    }

    fun speak(text: String, flush: Boolean = true) {
        if (!ready || text.isBlank()) return
        tts.setSpeechRate(rate)
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        val parts = if (text.length <= max) listOf(text) else text.split(Regex("(?<=[。！？\\n])")).filter { it.isNotBlank() }
        parts.forEachIndexed { i, p ->
            val mode = if (flush && i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(p, mode, null, "u$i")
        }
    }

    fun stop() { if (ready) tts.stop() }

    fun shutdown() { tts.shutdown() }
}
