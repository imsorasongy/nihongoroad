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
    internal var startFn: () -> Unit = {}
    internal var stopFn: () -> Unit = {}

    fun start() = startFn()
    fun stop() = stopFn()
}

@Composable
fun rememberMic(prompt: String, onResult: (List<String>) -> Unit): Mic {
    val context = LocalContext.current
    val mic = remember { Mic() }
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
    fun listenInApp() {
        val r = recognizer ?: return openDialog()
        mic.error = null
        mic.partial = ""
        r.startListening(
            baseIntent()
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName),
        )
        mic.listening = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listenInApp() else openDialog()
    }

    mic.startFn = {
        when {
            mic.listening -> recognizer?.stopListening()
            recognizer == null -> openDialog()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listenInApp()
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    mic.stopFn = { if (mic.listening) recognizer?.cancel(); mic.listening = false; mic.level = 0f }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { mic.listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { mic.level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { mic.level = 0f }
            override fun onError(error: Int) {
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
                mic.listening = false
                mic.level = 0f
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                if (list.isNotEmpty()) { mic.partial = ""; result(list) } else mic.error = "잘 못 들었어요. 다시 눌러서 말해 주세요."
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { mic.partial = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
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
fun MicButton(mic: Mic, color: Color, size: Dp = 84.dp, idleLabel: String = "눌러서 말하기") {
    val pal = palette()
    val scale by animateFloatAsState(if (mic.listening) 1f + mic.level * 0.18f else 1f, label = "mic")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.padding(top = 6.dp).size(size * 1.25f), contentAlignment = Alignment.Center) {
            if (mic.listening) Box(Modifier.size(size).scale(1.12f + mic.level * 0.25f).clip(CircleShape).background(color.copy(alpha = 0.18f)))
            Box(
                Modifier.size(size).scale(scale).clip(CircleShape).background(if (mic.listening) Brand.Wrong else color).clickable { mic.start() },
                contentAlignment = Alignment.Center,
            ) { Text(if (mic.listening) "■" else "🎤", fontSize = (size.value * 0.4f).sp, color = Color.White) }
        }
        Text(
            if (mic.listening) "듣고 있어요… 다 말하면 기다리거나 눌러요" else idleLabel,
            fontSize = 13.sp, color = if (mic.listening) Brand.Wrong else pal.sub,
        )
        if (mic.listening && mic.partial.isNotBlank()) {
            Text(mic.partial, fontSize = 17.sp, color = pal.ink, textAlign = TextAlign.Center)
        }
        mic.error?.let { Text(it, fontSize = 13.sp, color = Brand.Wrong, textAlign = TextAlign.Center) }
    }
}
