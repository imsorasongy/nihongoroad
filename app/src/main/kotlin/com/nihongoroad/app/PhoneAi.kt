package com.nihongoroad.app

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Content
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.content
import com.nihongoroad.core.AiChat
import com.nihongoroad.core.AiError
import com.nihongoroad.core.ChatMsg
import kotlinx.coroutines.flow.Flow

/**
 * 폰 안의 구글 AI(Gemini Nano, ML Kit Prompt API)로 성리나 대화.
 * 키·인터넷이 필요 없고 대화가 폰 밖으로 나가지 않음. 지원하는 폰(갤럭시 S25, 픽셀 9 이상 등)에서만 됨.
 * 앱 화면이 앞에 있을 때만 동작함(구글 제한).
 */
object PhoneAi {
    enum class State { CHECKING, UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, READY }

    private val model: GenerativeModel by lazy { Generation.getClient() }

    /** 마지막 확인에서 받은 값이나 오류(안 될 때 원인을 찾으려고 화면에 보여 줌). */
    var lastCheck: String = ""
        private set

    /** 이 폰에서 쓸 수 있는지. */
    suspend fun state(): State = try {
        val s = model.checkStatus()
        lastCheck = "상태 값 $s"
        when (s) {
            FeatureStatus.AVAILABLE -> State.READY
            FeatureStatus.DOWNLOADABLE -> State.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> State.DOWNLOADING
            else -> State.UNAVAILABLE
        }
    } catch (e: Throwable) {
        lastCheck = (if (e is GenAiException) "오류 코드 ${e.errorCode}: " else "${e.javaClass.simpleName}: ") + (e.message ?: "")
        State.UNAVAILABLE
    }

    /** AICore 앱 버전(없으면 null). 폰 AI는 이 앱이 있어야 됨. */
    fun aicoreVersion(context: android.content.Context): String? = try {
        context.packageManager.getPackageInfo(AICORE, 0).versionName ?: "?"
    } catch (e: Exception) {
        null
    }

    const val AICORE = "com.google.android.aicore"

    /** 모델 받기(구글 AICore가 받음, 앱 크기는 안 늘어남). */
    fun download(): Flow<DownloadStatus> = model.download()

    suspend fun modelName(): String = runCatching { model.getBaseModelName() }.getOrDefault("")

    /**
     * 대화를 보내고 대답(글)을 받음. 작은 모델이라 최근 대화만 보냄(앞쪽은 사용자 말로 시작해야 함).
     */
    suspend fun send(system: String, history: List<ChatMsg>): String {
        var h = history.takeLast(9)
        while (h.isNotEmpty() && !h.first().fromUser) h = h.drop(1)
        if (h.isEmpty()) throw AiError("보낼 말이 없어요.")
        val useSystem = runCatching { model.isSystemPromptAvailable() }.getOrDefault(false)
        val contents = h.mapIndexed { i, m ->
            val text = if (m.fromUser) AiChat.phoneUserText(m.text) else m.text
            // 지시문을 따로 못 받는 폰이면 첫 말 앞에 붙임
            val full = if (!useSystem && i == 0) "$system\n\n$text" else text
            content(if (m.fromUser) Content.Role.USER else Content.Role.MODEL) { text(full) }
        }
        val req = GenerateContentRequest.Builder(contents).apply {
            if (useSystem) systemInstruction = SystemInstruction(system)
            temperature = 0.7f
            maxOutputTokens = 300
        }.build()
        return try {
            model.generateContent(req).candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw AiError("폰 AI가 대답하지 않았어요. 다시 보내 보세요.")
        } catch (e: GenAiException) {
            throw AiError("폰 AI 오류(${e.errorCode}): ${e.message ?: ""}".trim())
        }
    }
}
