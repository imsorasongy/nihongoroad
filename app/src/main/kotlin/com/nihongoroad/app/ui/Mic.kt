package com.nihongoroad.app.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * 앱 안에서 바로 듣는 음성 인식. 구글 음성 입력 창을 띄우지 않아서 문장이 가려지지 않음.
 * 이 폰에서 앱 안 인식을 못 쓰거나 마이크 권한을 거절하면 예전처럼 음성 입력 창을 띄움.
 */
class Mic internal constructor() {
    /** 지금 듣는 중인지. */
    var listening by mutableStateOf(false)
        internal set
    /** 말하는 동안 들린 말(중간 결과). */
    var partial by mutableStateOf("")
        internal set
    /** 마지막 문제(못 알아들었을 때 등). */
    var error by mutableStateOf<String?>(null)
        internal set
    /** 소리 크기(0~1). 마이크 버튼이 커졌다 작아짐. */
    var level by mutableFloatStateOf(0f)
        internal set
    /** 이 폰에서 음성 인식을 아예 못 쓰면 true. */
    var unavailable by mutableStateOf(false)
        internal set
    /** 길게 듣기: 잠깐 멈춰도 끊지 않고, ■를 눌러야 끝남. 지금까지 들린 말. */
    var heard by mutableStateOf("")
        internal set
    /** 길게 듣기 방식인지. */
    var continuous = false
        internal set
    internal var startFn: () -> Unit = {}
    internal var stopFn: () -> Unit = {}

    fun start() = startFn()
    fun stop() = stopFn()
}

@Composable
fun rememberMic(prompt: String, continuous: Boolean = false, onResult: (List<String>) -> Unit): Mic {
    val context = LocalContext.current
    val mic = remember { Mic().also { it.continuous = continuous } }
    // 길게 듣기 상태: holding은 사용자가 ■를 누르기 전까지 true, finishing은 ■를 누른 뒤 마지막 결과를 기다리는 중
    val hold = remember { object { var holding = false; var finishing = false; var empties = 0; val segs = mutableListOf<List<String>>() } }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val result by rememberUpdatedState(onResult)
    val inApp = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val recognizer = remember { if (inApp) runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() else null }

    // 예전 방식: 구글 음성 입력 창
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val list = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (res.resultCode == Activity.RESULT_OK && !list.isNullOrEmpty()) result(list)
    }
    fun baseIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ja-JP")
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
    }
    fun openDialog() {
        try {
            dialog.launch(baseIntent().putExtra(RecognizerIntent.EXTRA_PROMPT, prompt))
        } catch (_: ActivityNotFoundException) {
            mic.unavailable = true
        }
    }
    fun listenInApp(fresh: Boolean = true) {
        val r = recognizer ?: return openDialog()
        mic.error = null
        mic.partial = ""
        if (fresh) {
            mic.heard = ""
            hold.segs.clear()
            hold.holding = mic.continuous
            hold.finishing = false
            hold.empties = 0
        }
        r.startListening(
            baseIntent()
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                // 말 사이 쉬는 시간을 넉넉히(지키지 않는 폰도 있어서 길게 듣기에선 다시 듣기로 이어 감)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                .apply {
                    // 안드로이드 13+: 끊지 않고 한 번에 길게 들으며 구간마다 결과를 줌(다시 시작하는 틈에 말이 빠지지 않음).
                    // 이 기능을 모르는 인식기는 그냥 무시하고 예전처럼 끊어서, 아래의 다시 듣기로 이어 감.
                    if (mic.continuous && android.os.Build.VERSION.SDK_INT >= 33) {
                        putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 120_000L)
                    }
                },
        )
        mic.listening = true
    }
    /** 길게 듣기를 끝내고 들린 말을 넘김. */
    fun deliver() {
        com.nihongoroad.app.Lat.mark("인식 결과")
        if (!hold.holding && !hold.finishing) return
        hold.holding = false
        hold.finishing = false
        mic.listening = false
        mic.level = 0f
        mic.partial = ""
        val text = mic.heard.trim()
        if (text.isEmpty()) { mic.error = "잘 못 들었어요. 다시 눌러서 말해 주세요."; return }
        // 후보: 가장 그럴듯한 것 + 구간 하나씩 다른 후보로 바꾼 것(최대 5개)
        val best = hold.segs.map { it.first() }
        val out = linkedSetOf(text)
        for ((i, alts) in hold.segs.withIndex()) for (a in alts.drop(1)) {
            if (out.size >= 5) break
            out += best.toMutableList().also { it[i] = a }.joinToString(" ").trim()
        }
        result(out.toList())
    }
    /** 구간 하나를 더함. alts는 그 구간의 후보(첫째가 가장 그럴듯함). */
    fun addSeg(alts: List<String>) {
        val a = alts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (a.isEmpty()) return
        hold.segs += a
        mic.heard = hold.segs.joinToString(" ") { it.first() }
    }
    fun append(t: String) = addSeg(listOf(t))
    /** 한 구간이 끝났을 때: 최종 결과가 중간 결과보다 짧으면(말이 빠지면) 중간 결과를 씀. */
    fun takeSegment(b: Bundle?) {
        val all = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val fin = all.firstOrNull().orEmpty().trim()
        val part = mic.partial.trim()
        addSeg(if (part.length > fin.length) listOf(part) + all else all)
        mic.partial = ""
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listenInApp() else openDialog()
    }

    mic.startFn = {
        when {
            mic.listening && hold.holding -> {
                // ■: 지금 말하던 것까지 받고 끝냄. 결과가 안 오면 잠시 뒤 지금까지 들린 것으로 끝냄.
                hold.holding = false
                hold.finishing = true
                com.nihongoroad.app.Lat.start("■ 누름")
                // 말하던 마지막 부분까지 결과로 받으려고 cancel이 아니라 stopListening. 0.7초 안에 안 오면 중간 결과로 끝냄.
                recognizer?.stopListening()
                main.postDelayed({ if (hold.finishing) { append(mic.partial); deliver() } }, 700)
            }
            mic.listening -> recognizer?.stopListening()
            recognizer == null -> openDialog()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listenInApp()
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    mic.stopFn = { hold.holding = false; hold.finishing = false; if (mic.listening) recognizer?.cancel(); mic.listening = false; mic.level = 0f }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { mic.listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { mic.level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { mic.level = 0f }
            override fun onError(error: Int) {
                if (hold.finishing) { append(mic.partial); return deliver() }
                if (hold.holding) {
                    // 구간이 실패해도 그때까지 들린 중간 결과는 살림
                    val hadWords = mic.partial.isNotBlank()
                    append(mic.partial)
                    mic.partial = ""
                    val fatal = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                        error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                    if (hadWords) hold.empties = 0
                    // 잠깐 쉰 것·인식기가 바빴던 것: 계속 들음. 오래 아무 말이 없으면 끝냄.
                    if (!fatal && ++hold.empties < 5) { main.postDelayed({ if (hold.holding) listenInApp(fresh = false) }, if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 150L else 0L); return }
                    if (mic.heard.isNotBlank()) return deliver()
                }
                hold.holding = false
                mic.listening = false
                mic.level = 0f
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> openDialog()
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        mic.error = "잘 못 들었어요. 다시 눌러서 말해 주세요."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        mic.error = "인터넷 연결이 필요해요. 연결을 확인해 주세요."
                    SpeechRecognizer.ERROR_CLIENT -> {}
                    else -> mic.error = "음성 인식이 잘 안 됐어요. 다시 눌러 주세요."
                }
            }
            override fun onResults(results: Bundle?) {
                if (mic.continuous && !hold.holding && !hold.finishing) return // 이미 끝낸 뒤 늦게 온 결과
                if (hold.holding || hold.finishing) {
                    takeSegment(results)
                    hold.empties = 0
                    if (hold.finishing) return deliver()
                    main.post { if (hold.holding) listenInApp(fresh = false) }
                    return
                }
                mic.listening = false
                mic.level = 0f
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                if (list.isNotEmpty()) { mic.partial = ""; result(list) } else mic.error = "잘 못 들었어요. 다시 눌러서 말해 주세요."
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { mic.partial = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            // 안드로이드 13+ 길게 듣기: 구간 결과와 세션 끝
            override fun onSegmentResults(segmentResults: Bundle) {
                if (hold.holding || hold.finishing) { takeSegment(segmentResults); hold.empties = 0 }
            }
            override fun onEndOfSegmentedSession() {
                if (hold.finishing) { append(mic.partial); deliver() }
                else if (hold.holding) main.post { if (hold.holding) listenInApp(fresh = false) }
            }
        })
        onDispose { recognizer?.destroy() }
    }
    if (!inApp) {
        // 앱 안 인식도, 음성 입력 창도 없으면 못 씀
        val has = remember { context.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty() }
        if (!has) mic.unavailable = true
    }
    return mic
}

/** 마이크 버튼. 듣는 동안 소리에 맞춰 커졌다 작아지고, 들린 말을 아래에 보여 줌. */
@Composable
fun MicButton(mic: Mic, color: Color, size: Dp = 84.dp, idleLabel: String = "눌러서 말하기", showHeard: Boolean = true, lantern: Boolean = false) {
    val pal = palette()
    val scale by animateFloatAsState(if (mic.listening) 1f + mic.level * 0.18f else 1f, label = "mic")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.padding(top = 6.dp).size(size * 1.25f), contentAlignment = Alignment.Center) {
            if (mic.listening) Box(Modifier.size(size).scale(1.12f + mic.level * 0.25f).clip(CircleShape).background(color.copy(alpha = 0.18f)))
            // lantern: 등불색(주황→분홍)으로 은은하게 빛나는 버튼
            if (lantern && !mic.listening) Box(Modifier.size(size).scale(1.22f).clip(CircleShape).background(Brand.Sakura.copy(alpha = 0.2f)))
            val bg = when {
                mic.listening -> Modifier.background(Brand.Wrong)
                lantern -> Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Brand.Lantern, Brand.Sakura)))
                else -> Modifier.background(color)
            }
            Box(
                Modifier.size(size).scale(scale).clip(CircleShape).then(bg).clickable { mic.start() },
                contentAlignment = Alignment.Center,
            ) { Text(if (mic.listening) "■" else "🎤", fontSize = (size.value * 0.4f).sp, color = Color.White) }
        }
        Text(
            when {
                !mic.listening -> idleLabel
                mic.continuous -> "듣고 있어요… 다 말하면 ■를 눌러요"
                else -> "듣고 있어요… 다 말하면 기다리거나 눌러요"
            },
            fontSize = 13.sp, color = if (mic.listening) Brand.Wrong else pal.sub,
        )
        val shown = (mic.heard + " " + mic.partial).trim()
        if (showHeard && mic.listening && shown.isNotBlank()) {
            Text(shown, fontSize = 17.sp, color = pal.ink, textAlign = TextAlign.Center)
        }
        mic.error?.let { Text(it, fontSize = 13.sp, color = Brand.Wrong, textAlign = TextAlign.Center) }
    }
}
