package com.nihongoroad.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nihongoroad.core.Kana
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** 대화에서 한 사람의 목소리. male: 남자, alt: 같은 성별 두 사람 중 두 번째. */
data class VoiceSpec(val male: Boolean, val alt: Boolean = false)

/** 단어를 읽게 할 때: 한자와 읽기를 같이 넘겨 VOICEVOX가 악센트를 맞추게 함("漢字|よみ"). 폰 TTS는 읽기만 읽음. */
fun wordSay(w: String, r: String): String = when {
    r.isBlank() -> w
    w.isBlank() || w == r -> r
    else -> "$w|$r"
}

/** 기기에 있는 일본어 TTS로 읽어 줌. 일본어 음성이 없으면 ready = false. */
class Tts(context: Context, private val savedVoice: String? = null) {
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
    /** 원문 → 히라가나 읽기. 입 모양을 읽기대로 맞추려고 씀(학습 내용과 AI 대답에서 채움). */
    val readings = java.util.concurrent.ConcurrentHashMap<String, String>()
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

    /** 이 폰에 설치된 일본어 목소리(인터넷이 필요 없는 것만). */
    var voices by mutableStateOf<List<Voice>>(emptyList())
        private set
    /** 기본으로 쓸 목소리 이름. null이면 엔진 기본값. */
    var voiceName by mutableStateOf<String?>(null)
    private var engineDefault: Voice? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) onReady()
    }

    private fun onReady() {
        val r = tts.setLanguage(Locale.JAPAN)
        missingData = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
        ready = !missingData
        if (ready) loadVoices()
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

    private fun loadVoices() {
        engineDefault = runCatching { tts.voice }.getOrNull()
        voices = runCatching { tts.voices.orEmpty() }.getOrDefault(emptySet())
            .filter { it.locale.language == "ja" && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
        voiceName = savedVoice?.takeIf { n -> voices.any { it.name == n } }
    }

    private fun defaultVoice(): Voice? = voices.firstOrNull { it.name == voiceName } ?: engineDefault

    /**
     * 목소리 이름으로 성별을 짐작함(엔진이 성별을 알려 주지 않아서).
     * 구글: jab·htm 여자, jac·jad 남자. 삼성 등: male/female, -m-/-f- 같은 표시.
     */
    fun genderOf(v: Voice): Char? {
        val n = v.name.lowercase()
        return when {
            "female" in n || Regex("(jab|htm)").containsMatchIn(n) || Regex("smtf|[-_]f\\d|#female").containsMatchIn(n) -> 'f'
            "male" in n || Regex("(jac|jad)").containsMatchIn(n) || Regex("smtm|[-_]m\\d|#male").containsMatchIn(n) -> 'm'
            else -> null
        }
    }

    /**
     * 대화 인물에 맞는 목소리를 고름. 남녀 목소리가 따로 있으면 그것을 쓰고(높낮이는 그대로),
     * 없으면 높낮이를 조금만 바꿔서 구분함. 돌려주는 값은 쓸 높낮이.
     */
    private fun useVoice(spec: VoiceSpec?): Float {
        val base = defaultVoice()
        if (spec == null) {
            base?.let { runCatching { tts.voice = it } }
            return 1.0f
        }
        val want = if (spec.male) 'm' else 'f'
        val same = voices.filter { genderOf(it) == want }
        val v = when {
            same.isEmpty() -> null
            spec.alt && same.size > 1 -> same[1]
            else -> same.firstOrNull { it.name == voiceName } ?: same[0]
        }
        if (v != null) {
            runCatching { tts.voice = v }
            // 같은 성별 두 사람인데 목소리가 하나뿐이면 높낮이로 살짝 구분
            return if (spec.alt && same.size == 1) 1.08f else 1.0f
        }
        base?.let { runCatching { tts.voice = it } }
        val p = if (spec.male) 0.9f else 1.05f
        return if (spec.alt) p + 0.1f else p
    }

    /** 고른 목소리로 한 문장 들려줌(설정 화면 미리 듣기). */
    fun preview(name: String?, text: String) {
        voiceName = name
        // 폰 목소리를 고르는 미리 듣기라서 VOICEVOX를 켜 놨어도 폰 TTS로 읽음
        val keep = useExternal
        useExternal = false
        speak(text)
        useExternal = keep
    }

    /**
     * 대화 여러 줄을 이어서 읽음. 사람마다 목소리를 바꿔 두 사람을 구분함.
     * lines: (일본어, 목소리) 목록. 읽는 동안 lineIndex가 지금 줄 번호가 됨.
     * first: 이 번호의 줄부터 읽음.
     */
    fun speakLines(lines: List<Pair<String, VoiceSpec?>>, first: Int = 0) {
        if (useExternal && external?.speakLines(lines, first, rate) == true) return
        if (!ready || lines.isEmpty()) return
        texts.clear()
        tts.setSpeechRate(rate)
        val stamp = "L${System.nanoTime()}-"
        lineStamp = stamp
        var flushed = false
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        for (i in first until lines.size) {
            val (text, spec) = lines[i]
            if (text.isBlank()) continue
            tts.setPitch(useVoice(spec))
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
        useVoice(null)
    }

    fun speak(say: String, flush: Boolean = true, voice: VoiceSpec? = null) {
        if (say.isBlank()) return
        if (useExternal && external?.speak(say, rate, voice) == true) return
        if (!ready) return
        val text = Voicevox.shown(say)
        lineStamp = ""
        lineIndex = -1
        if (flush) texts.clear()
        tts.setSpeechRate(rate)
        tts.setPitch(useVoice(voice))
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
        if (voice != null) useVoice(null)
    }

    /**
     * 한국어로 말함(AI 튜터가 짚어 주는 말). 같은 폰 TTS 엔진의 한국어 목소리를 쓰고, 다 넣은 뒤 일본어 목소리로 되돌림.
     * 입 모양은 한글 모음을 가나 모음으로 바꿔 맞춤. 한국어 목소리가 없으면 false.
     */
    fun speakKo(text: String): Boolean {
        if (text.isBlank() || !ready) return false
        external?.stop()
        val ko = runCatching { tts.voices.orEmpty() }.getOrDefault(emptySet())
            .filter { it.locale.language == "ko" && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .maxByOrNull { it.quality }
        val ok = if (ko != null) runCatching { tts.voice = ko }.isSuccess
            else tts.setLanguage(Locale.KOREAN).let { it != TextToSpeech.LANG_MISSING_DATA && it != TextToSpeech.LANG_NOT_SUPPORTED }
        if (!ok) { tts.setLanguage(Locale.JAPAN); useVoice(null); return false }
        readings[text.trim()] = koMouth(text)
        lineStamp = ""
        lineIndex = -1
        texts.clear()
        tts.setSpeechRate(rate)
        tts.setPitch(1.0f)
        val id = "k${System.nanoTime()}"
        lastId = id
        texts[id] = text
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (ko == null) tts.setLanguage(Locale.JAPAN)
        useVoice(null)
        return true
    }

    /** 한글 글자마다 모음만 가나로(입 모양용): 가→あ, 기→い, 구→う, 게→え, 고→お. */
    private fun koMouth(text: String): String = buildString {
        for (c in text) {
            val code = c.code - 0xAC00
            if (code !in 0 until 11172) { if (Kana.isKana(c) || c in "?!.,。、？！ ") append(c); continue }
            append(when ((code % 588) / 28) {
                0, 2, 9 -> "あ"
                4, 6, 8, 11, 12, 14 -> "お"
                13, 16, 17, 18 -> "う"
                19, 20 -> "い"
                else -> "え"
            })
        }
    }

    /** VOICEVOX로 읽을 때 멈추기 위해 연결해 둠. */
    var external: Voicevox? = null
    /** VOICEVOX를 쓸지(설정). 준비가 다 됐을 때만 실제로 씀. */
    @Volatile var useExternal: Boolean = false
    /** 소리를 낼 수 있는지(폰 TTS 또는 VOICEVOX). */
    val canSpeak: Boolean get() = ready || (useExternal && external?.state == Voicevox.State.READY)

    /** 곧 읽을 글들을 VOICEVOX로 미리 만들어 둠(누르면 바로 나오게). VOICEVOX를 안 쓰면 아무것도 안 함. */
    fun prefetch(items: List<Pair<String, VoiceSpec?>>) { if (useExternal) external?.prefetch(items) }
    fun prefetchTexts(texts: List<String>) = prefetch(texts.filter { it.isNotBlank() }.map { it to null })

    fun stop() { external?.stop(); if (ready) tts.stop(); speaking = false; lineIndex = -1 }

    /** 폰 TTS가 아닌 소리(VOICEVOX)로 읽기 시작할 때. 입 모양에 씀. */
    fun externalStart(text: String, line: Int = -1) {
        lineIndex = line
        mouthText = text
        mouthChar = 0
        utterance++
        speaking = true
    }

    /** 소리를 만들기 시작할 때: 아직 입은 다문 채로 '읽는 중'. */
    fun externalBegin() {
        mouthText = ""
        mouthChar = 0
        speaking = true
    }

    fun externalChar(c: Int) { mouthChar = c }

    fun externalEnd() { speaking = false; lineIndex = -1 }

    fun shutdown() { tts.shutdown() }
}
