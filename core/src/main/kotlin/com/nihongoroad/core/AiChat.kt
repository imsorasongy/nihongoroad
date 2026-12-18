package com.nihongoroad.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** AI 대화에 쓸 연결. 무료로 바로 쓸 수 있는 Gemini가 기본. */
enum class AiProvider(val label: String, val defaultModel: String, val defaultBase: String) {
    /** 폰 안의 구글 AI(Gemini Nano). 키·인터넷 없이 됨. 앱(PhoneAi)에서 보냄. */
    PHONE("폰 AI", "gemini-nano", "-"),
    GEMINI("Gemini (무료)", "gemini-flash-latest", "https://generativelanguage.googleapis.com/v1beta/openai"),
    CLAUDE("Claude", "claude-haiku-5-5", "https://api.anthropic.com"),
    CUSTOM("직접 입력", "", "https://openrouter.ai/api/v1"),
    ;

    companion object {
        fun parse(s: String?): AiProvider = entries.firstOrNull { it.name == s } ?: GEMINI
    }
}

/** key는 폰 안에만 저장. base는 직접 입력일 때만 씀. */
data class AiConfig(val provider: AiProvider, val key: String, val model: String, val base: String = provider.defaultBase) {
    val ready: Boolean get() = provider == AiProvider.PHONE || (key.isNotBlank() && model.isNotBlank() && base.isNotBlank())
}

/**
 * 내 말에서 고칠 곳 하나. slip: 앱의 틀린 까닭 중 하나.
 * sound: 말을 틀린 게 아니라 발음이 다르게 알아들린 것. weak: 약점 번호(1부터, 아니면 0).
 */
data class AiFix(val wrong: String, val right: String, val why: String, val slip: Slip = Slip.UNKNOWN, val sound: Boolean = false, val weak: Int = 0)

data class AiWord(val w: String, val r: String, val ko: String)

/** 성리나가 한 번 말한 것. */
data class AiTurn(
    val ja: String,
    val ko: String,
    /** 음성 인식 후보 중 AI가 학습자가 말했다고 본 문장(후보가 없으면 빈칸). */
    val heard: String = "",
    /** ja의 히라가나 읽기. 입 모양을 맞출 때 씀. */
    val kana: String = "",
    val fix: AiFix? = null,
    val good: String? = null,
    val hints: List<String> = emptyList(),
    val words: List<AiWord> = emptyList(),
    val end: Boolean = false,
    /** 복습 통화에서 이번에 학습자가 쓴 표현 번호(1부터). */
    val used: List<Int> = emptyList(),
    /** 약점을 또 틀렸을 때 리나가 한국어로 짚어 주는 말(소리로 들려줌). */
    val coach: String = "",
    /** 이번 말에서 맞게 쓴 약점 번호(1부터). */
    val weakOk: List<Int> = emptyList(),
)

/** 주고받은 말 하나. 성리나 쪽은 AI가 보낸 글을 그대로 둠(다음 요청에 다시 보냄). */
data class ChatMsg(val fromUser: Boolean, val text: String)

data class AiTopic(val ko: String, val ja: String)

/** status·raw: 서버가 거절했을 때 HTTP 코드와 원래 응답(다시 시도할지 정할 때 씀). */
class AiError(message: String, val status: Int = 0, val raw: String = "") : Exception(message)

/** 성리나와 하는 AI 대화: 지시문, 요청 만들기, 응답 읽기. 네트워크 말고는 순수 Kotlin이라 시험할 수 있음. */
object AiChat {
    const val START = "[START]"
    const val TURNS = 10

    val topics = listOf(
        AiTopic("자기소개", "自己紹介"),
        AiTopic("주말 이야기", "週末のこと"),
        AiTopic("음식", "好きな食べ物"),
        AiTopic("취미", "趣味"),
        AiTopic("여행", "旅行"),
        AiTopic("쇼핑", "買い物"),
        AiTopic("일·학교", "仕事や学校"),
        AiTopic("날씨·계절", "天気と季節"),
        AiTopic("자유롭게", "自由な話題"),
    )

    /** 오늘 배운 표현으로 이야기하는 통화. */
    val reviewTopic = AiTopic("오늘 복습", "今日勉強したこと")

    private fun reviewBlock(r: TalkReview): String = """

This is a REVIEW call. The learner just studied the dialogue and the reading below, and these target expressions:
${r.targets.mapIndexed { i, t -> "${i + 1}. ${t.grammar?.p ?: t.label} (${t.ko})" + if (t.source.isNotBlank()) " - from: ${t.source.replace('\n', ' ')}" else "" }.joinToString("\n")}
- Talk about the situations and ideas in the dialogue and the reading: ask what the learner thinks, what they would do, or about a similar experience of their own. Do not quiz them, do not act out the dialogue line by line, and do not explain grammar.
- In every turn pick ONE target the learner has not used yet. Use it naturally in your own line, or ask a question that is easy to answer with it. Move to another target once they have used it, or after two tries.
- At least one of the two "hints" must use a target the learner has not used yet.
- "used": the numbers of the targets the learner actually used in THIS message (any conjugation counts, but it must be the learner's own words, used with the meaning given). Otherwise [].
- In your last turn, praise the learner for using today's expressions.
Dialogue:
${r.dialogue}
Reading:
${r.reading}"""

    private val levelStyle = mapOf(
        Level.N5 to "Use only very basic N5 words and です/ます form. One short sentence, at most two.",
        Level.N4 to "Use N5–N4 words and grammar, です/ます form. One or two short sentences.",
        Level.N3 to "Use up to N3 words and grammar, polite but natural. Up to two sentences.",
        Level.N2 to "Use up to N2 vocabulary, natural spoken Japanese. Up to three sentences.",
        Level.N1 to "Speak naturally like a native speaker, any vocabulary. Up to three sentences.",
    )

    const val CANDIDATES = "[CANDIDATES]"

    /** 학습자 말을 AI에게 보낼 글로. 인식 후보가 여럿이면 번호를 붙여 모두 보냄. */
    fun userMessage(candidates: List<String>): String {
        val c = candidates.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (c.size <= 1) c.firstOrNull().orEmpty()
        else CANDIDATES + "\n" + c.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
    }

    private fun nameLine(name: String) = name.trim().let {
        if (it.isEmpty()) "You do not know the learner's name. In your first message, ask their name; after they tell you, call them by it with さん."
        else "The learner's name is \"$it\". Call them by this name in katakana with さん (for example 민수 → ミンスさん)."
    }

    /** 말할 때 드러나는 실수 종류(AI가 고를 것). */
    private val talkSlips = listOf(Slip.PARTICLE, Slip.CONJ, Slip.GRAMMAR, Slip.SYNONYM, Slip.SOUND)
    /** 발음이 다르게 들린 종류. */
    private val soundSlips = listOf(Slip.LONG, Slip.SOKU, Slip.DAKU, Slip.YOON, Slip.SOUND)

    private fun weakBlock(weak: List<TalkWeak>): String = if (weak.isEmpty()) "" else """

The learner's weak points (W). They keep getting these wrong in quizzes:
${weak.mapIndexed { i, w -> "W${i + 1}. ${w.label}: ${w.about}" + if (w.mistake.isNotBlank()) " (${w.mistake})" else "" }.joinToString("\n")}
- About every other turn, ask something whose natural answer needs one of these (for example, for lend/borrow: "did you ever lend an umbrella to a friend?"). Never say it is practice and never name the grammar.
- If the learner gets a weak point wrong (a real mistake, not a recognition error), set "fix" as usual with "weak" = its number, and set "coach": 1 or 2 short sentences in casual spoken Korean, as Rina talking to them: say kindly that they often mix this up, give the right way with the corrected Japanese, and ask them to say it again. Example: "貸す랑 借りる, 자주 헷갈리죠? 내가 빌려줄 때는 貸す예요. 友だちに傘を貸しました, 이렇게 다시 말해 볼래요?" Then "ja" is only a very short Japanese nudge such as 「もう一度どうぞ！」 with no new question. Coach the same weak point at most twice in this call.
- Otherwise "coach" is "".
- "weakOk": numbers of the weak points the learner used correctly in THIS message (their own words), otherwise [].""".trimEnd()

    fun systemPrompt(level: Level, topic: AiTopic, turns: Int = TURNS, learnerName: String = "", review: TalkReview? = null, weak: List<TalkWeak> = emptyList()): String = """
Who is who:
- You are Rina: 성리나 in Korean, リナ in Japanese (call yourself リナ). A cheerful Korean woman in her twenties who speaks fluent Japanese.
- The user is a different person: a Korean learner of Japanese at JLPT ${level.label} level. The learner is NOT Rina. Never call the learner リナ or リナさん.
- ${nameLine(learnerName)}
- You are chatting in Japanese, like a video call between friends. Topic: ${topic.ja}.${review?.let { reviewBlock(it) }.orEmpty()}${weakBlock(weak)}

How you speak ("ja"):
- ${levelStyle.getValue(level)}
- Stay on the topic, react to what the learner said, and end with a question so the learner can answer.
- Never repeat, quote, or restate the learner's sentence back to them. Answer with your own new content (your feelings, opinion, or a short story of your own), then ask something new. Never ask a question you already asked.
- The conversation lasts $turns of your turns. On turn $turns, close the conversation warmly with no question and set "end" to true.
- When the learner's message is $START, greet them, introduce yourself as リナ, and open the topic. Give no correction.

How you check the learner's message:
- The text comes from speech recognition, and the recognizer often mishears a learner's accent. Ignore punctuation, spaces, and kana/kanji spelling.
- The message may start with "$CANDIDATES" followed by numbered recognition candidates (best guess first). If ANY candidate is correct and fits the conversation, assume the learner said that one. Otherwise pick the one they most likely said. Copy your pick into "heard". Without candidates, "heard" is an empty string.
- Before calling something a mistake, ask: could the learner have said it right and the recognizer misheard it? A fragment that sounds close to the right one (long vowel, small っ, voicing ゛, small ゃゅょ, a similar-sounding word, a word that makes no sense here) is a PRONUNCIATION issue, not a mistake. Then "fix" has "sound": true, "wrong" = what was heard, "right" = what they probably meant, "why" = one short Korean tip on which sound to say clearly, and "slip" is one of ${soundSlips.joinToString("/") { it.name }} (${soundSlips.joinToString(", ") { "${it.name} = ${it.label}" }}). Do not treat it as a grammar mistake and never coach it.
- Only a clear mistake that cannot be explained by mishearing is a real mistake: put the single most important correction in "fix" with "sound": false: "wrong" is the exact fragment the learner said, "right" is the corrected fragment, "why" is one short sentence in Korean, "slip" is one of ${talkSlips.joinToString("/") { it.name }}/UNKNOWN (${talkSlips.joinToString(", ") { "${it.name} = ${it.label}" }}). Then "good" is null.
- If it is fine, "fix" is null and "good" is a short Korean compliment (under 20 characters).
- If the learner writes or says Korean, "fix" shows how to say it in Japanese ("wrong" = their Korean, "right" = Japanese, "why" = "이렇게 말해요"), then reply to the meaning.

Other fields:
- "kana": your "ja" written fully in hiragana (same punctuation), for lip sync.
- "ko": natural Korean translation of your "ja".
- "hints": two short Japanese replies the learner could say next, at their level.
- "words": up to three words from your "ja" that may be new at this level, with hiragana reading "r" and Korean meaning "ko".

Reply with one JSON object only, no code fences, no other text:
{"heard":"",${if (weak.isNotEmpty()) "\"coach\":\"\"," else ""}"ja":"…","kana":"…","ko":"…","fix":null,"good":null,"hints":["…","…"],"words":[{"w":"…","r":"…","ko":"…"}],${if (review != null) "\"used\":[]," else ""}${if (weak.isNotEmpty()) "\"weakOk\":[]," else ""}"end":false}
"fix", when not null: {"wrong":"…","right":"…","why":"…","slip":"…","sound":false${if (weak.isNotEmpty()) ",\"weak\":0" else ""}}
""".trim()

    // ---------- 폰 AI(작은 모델): 짧은 지시문, 대답과 번역만 ----------

    /** 폰 AI용 짧은 지시문. 작은 모델이라 교정·힌트 없이 대답과 한국어 번역만 받음. */
    fun phoneSystemPrompt(level: Level, topic: AiTopic, learnerName: String = "", review: TalkReview? = null): String {
        val name = learnerName.trim().let { if (it.isEmpty()) "" else " The learner's name is \"$it\"; call them by it in katakana with さん." }
        val about = review?.let { r ->
            " The learner studied these today: ${r.targets.joinToString("、") { it.label }}. Use one of them in each reply and ask a question the learner can answer with it."
        }.orEmpty()
        return "You are リナ (Rina), a cheerful Korean woman who speaks fluent Japanese. You chat in Japanese with a Korean learner of Japanese (JLPT ${level.label}) about ${topic.ja}.$name$about " +
            "${levelStyle.getValue(level)} React to what the learner said with your own thoughts, then ask one new question. Never call the learner リナ.\n" +
            "Reply in exactly two lines:\nJA: (your Japanese)\nKO: (natural Korean translation)"
    }

    /** 폰 AI에 보낼 학습자 말: 시작 신호와 인식 후보 목록을 작은 모델이 알아듣게 바꿈. */
    fun phoneUserText(text: String): String = when {
        text == START -> "Start the conversation: greet me, introduce yourself as リナ, and ask me a question about the topic."
        text.startsWith(CANDIDATES) -> text.lines().drop(1).firstOrNull()?.substringAfter(". ")?.trim().orEmpty()
        else -> text
    }

    /** 폰 AI의 "JA: … / KO: …" 대답을 읽음. 형식이 다르면 글 전체를 일본어 대사로 봄. */
    fun parsePhone(raw: String): AiTurn {
        val lines = raw.lines().map { it.trim() }
        fun after(tag: String) = lines.firstOrNull { it.startsWith(tag, ignoreCase = true) }?.substring(tag.length)?.trim()?.trimStart(':', '：')?.trim()
        val ja = after("JA") ?: lines.filter { it.isNotEmpty() && !it.startsWith("KO", true) }.joinToString(" ").trim()
        return AiTurn(ja = ja.trim('"', '「', '」').ifBlank { raw.trim() }, ko = after("KO").orEmpty())
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** AI가 보낸 글에서 대답을 읽음. JSON이 아니면 글 전체를 일본어 대사로 봄. */
    fun parseTurn(raw: String): AiTurn {
        val text = raw.trim()
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        val obj = if (start >= 0 && end > start) runCatching { json.parseToJsonElement(text.substring(start, end + 1)).jsonObject }.getOrNull() else null
        if (obj == null) {
            val plain = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            return AiTurn(ja = plain, ko = "")
        }
        fun s(o: JsonObject?, k: String): String? = (o?.get(k) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        val fix = (obj["fix"] as? JsonObject)?.let { f ->
            val w = s(f, "wrong"); val r = s(f, "right")
            val sound = (f["sound"] as? JsonPrimitive)?.contentOrNull == "true"
            val slip = s(f, "slip")?.uppercase()?.let { n -> Slip.entries.firstOrNull { it.name == n } } ?: Slip.UNKNOWN
            if (w != null && r != null && w != r) AiFix(w, r, s(f, "why").orEmpty(), slip, sound, if (sound) 0 else (s(f, "weak")?.toIntOrNull() ?: 0)) else null
        }
        val hints = (obj["hints"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
        val words = (obj["words"] as? JsonArray)?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val w = s(o, "w") ?: return@mapNotNull null
            AiWord(w, s(o, "r").orEmpty(), s(o, "ko").orEmpty())
        }.orEmpty()
        return AiTurn(
            ja = s(obj, "ja").orEmpty(),
            ko = s(obj, "ko").orEmpty(),
            kana = s(obj, "kana").orEmpty(),
            heard = s(obj, "heard").orEmpty(),
            fix = fix,
            good = if (fix == null) s(obj, "good") else null,
            hints = hints.take(3),
            words = words.take(3),
            end = (obj["end"] as? JsonPrimitive)?.contentOrNull == "true",
            used = ints(obj["used"]),
            coach = if (fix?.sound == true) "" else s(obj, "coach").orEmpty(),
            weakOk = ints(obj["weakOk"]),
        )
    }

    private fun ints(e: JsonElement?): List<Int> =
        (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.removePrefix("W")?.toIntOrNull() }.orEmpty()

    // ---------- 요청 만들기 ----------

    /** Opus·Sonnet은 거절당하면 서버에서 다른 모델로 넘겨 다시 해 보게 함. Haiku에는 없는 기능. */
    private fun wantsFallback(model: String) = model.startsWith("claude-opus-5") || model.startsWith("claude-sonnet-5-5") || model.startsWith("claude-fable")

    fun claudeBody(model: String, system: String, history: List<ChatMsg>, stream: Boolean = false): String = buildJsonObject {
        put("model", model)
        if (stream) put("stream", true)
        put("max_tokens", 1024)
        put("system", system)
        put("messages", messages(history))
        // 짧은 회화라 빨리 답하게: 생각을 끌 수 있는 모델은 끄고, 생각 정도는 가장 낮게
        when {
            model.startsWith("claude-haiku-4") || model.startsWith("claude-3") -> {} // 옛 모델은 생각·effort 설정을 안 받음
            else -> {
                put("output_config", buildJsonObject { put("effort", "low") })
                when {
                    model.contains("haiku") -> put("thinking", buildJsonObject { put("type", "disabled") })
                    model.startsWith("claude-sonnet-5-5") -> put("thinking", buildJsonObject { put("type", "between_tools") })
                }
            }
        }
        if (wantsFallback(model)) put("fallbacks", "default")
    }.toString()

    fun openAiBody(model: String, system: String, history: List<ChatMsg>, reasoning: String? = null, stream: Boolean = false): String = buildJsonObject {
        put("model", model)
        if (stream) put("stream", true)
        if (reasoning != null) put("reasoning_effort", reasoning)
        put("messages", buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", system) })
            messages(history).forEach { add(it) }
        })
    }.toString()

    private fun messages(history: List<ChatMsg>) = buildJsonArray {
        history.forEach { m -> add(buildJsonObject { put("role", if (m.fromUser) "user" else "assistant"); put("content", m.text) }) }
    }

    // ---------- 응답 읽기 ----------

    fun parseClaude(body: String): String {
        val o = json.parseToJsonElement(body).jsonObject
        if ((o["stop_reason"] as? JsonPrimitive)?.contentOrNull == "refusal") throw AiError("이 말에는 대답할 수 없대요. 다른 말로 해 보세요.")
        val text = (o["content"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { (it["type"] as? JsonPrimitive)?.contentOrNull == "text" }
            .joinToString("") { (it["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
        if (text.isBlank()) throw AiError("대답이 비어 있어요. 다시 보내 보세요.")
        return text
    }

    fun parseOpenAi(body: String): String {
        val o = json.parseToJsonElement(body).jsonObject
        val choice = (o["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: throw AiError("대답을 읽지 못했어요.")
        val msg = choice["message"] as? JsonObject
        val text = when (val c = msg?.get("content")) {
            is JsonPrimitive -> c.contentOrNull.orEmpty()
            is JsonArray -> c.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
            else -> ""
        }
        if (text.isBlank()) {
            if ((choice["finish_reason"] as? JsonPrimitive)?.contentOrNull == "content_filter") throw AiError("이 말에는 대답할 수 없대요. 다른 말로 해 보세요.")
            throw AiError("대답이 비어 있어요. 다시 보내 보세요.")
        }
        return text
    }

    /** 서버가 알려 준 오류를 쉬운 말로. */
    fun errorMessage(provider: AiProvider, code: Int, body: String): String {
        val detail = runCatching {
            val e = json.parseToJsonElement(body).let { if (it is JsonArray) it.firstOrNull() else it }?.jsonObject?.get("error")
            ((e as? JsonObject)?.get("message") as? JsonPrimitive)?.contentOrNull
        }.getOrNull()?.take(160)
        val head = when (code) {
            400 -> if (detail?.contains("API key", true) == true) "API 키가 맞지 않아요. 설정에서 다시 넣어 주세요." else "요청이 잘못됐어요. 모델 이름을 확인해 주세요."
            401, 403 -> "API 키가 맞지 않거나 쓸 수 없어요. 설정에서 다시 넣어 주세요."
            402 -> "크레딧이 부족해요."
            404 -> "모델을 찾을 수 없어요. 설정에서 '모델 목록 불러오기'로 골라 주세요."
            429 -> if (provider == AiProvider.GEMINI) "무료 사용량을 다 썼거나 너무 빨리 보냈어요. 잠시 뒤(하루 한도면 내일) 다시 해 보세요." else "너무 빨리 보냈거나 한도를 넘었어요. 잠시 뒤 다시 해 보세요."
            in 500..599 -> "AI 서버가 바빠요. 잠시 뒤 다시 해 보세요."
            else -> "연결에 문제가 생겼어요($code)."
        }
        return if (detail != null) "$head\n($detail)" else head
    }

    // ---------- 보내기(네트워크) ----------

    /** 대화를 보내고 성리나의 대답(AI가 보낸 글)을 받음. 화면 스레드에서 부르면 안 됨. */
    fun send(cfg: AiConfig, system: String, history: List<ChatMsg>, onPartial: ((String) -> Unit)? = null): String = when {
        cfg.provider == AiProvider.PHONE -> throw AiError("폰 AI는 앱에서 보내요.")
        // 조각조각 받기: 일본어 대사("ja")가 다 오면 나머지를 기다리지 않고 바로 말하게
        cfg.provider == AiProvider.CLAUDE && onPartial != null -> httpStream(
            "${cfg.base.trimEnd('/')}/v1/messages", claudeHeaders(cfg) + if (wantsFallback(cfg.model)) mapOf("anthropic-beta" to "server-side-fallback-2026-07-01") else emptyMap(),
            claudeBody(cfg.model, system, history, stream = true), cfg.provider, onPartial,
        )
        cfg.provider == AiProvider.GEMINI -> sendGemini(cfg, system, history, onPartial)
        cfg.provider == AiProvider.CLAUDE -> parseClaude(
            http("${cfg.base.trimEnd('/')}/v1/messages", claudeHeaders(cfg) + if (wantsFallback(cfg.model)) mapOf("anthropic-beta" to "server-side-fallback-2026-07-01") else emptyMap(),
                claudeBody(cfg.model, system, history), cfg.provider),
        )
        else -> parseOpenAi(
            http("${cfg.base.trimEnd('/')}/chat/completions", mapOf("Authorization" to "Bearer ${cfg.key.trim()}"), openAiBody(cfg.model, system, history), cfg.provider),
        )
    }

    /** Gemini가 받아 준 생각 끄기 값(모델마다). 처음 한 번만 찾아봄. */
    private val geminiReasoning = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Gemini: 답하기 전 생각하는 단계를 끄거나 줄여서 빨리 답하게 함.
     * 모델마다 받는 값이 달라서("none"은 2.5, "minimal"은 3 계열) 거절되면 다음 값으로, 다 안 되면 설정 없이 보냄.
     */
    private fun sendGemini(cfg: AiConfig, system: String, history: List<ChatMsg>, onPartial: ((String) -> Unit)? = null): String {
        val url = "${cfg.base.trimEnd('/')}/chat/completions"
        val auth = mapOf("Authorization" to "Bearer ${cfg.key.trim()}")
        val known = geminiReasoning[cfg.model]
        val tries = if (known != null) listOf(known.takeIf { it != "-" }) else listOf("none", "minimal", "low", null)
        var last: AiError? = null
        for (r in tries) {
            try {
                val out = if (onPartial != null) httpStream(url, auth, openAiBody(cfg.model, system, history, r, stream = true), cfg.provider, onPartial)
                else parseOpenAi(http(url, auth, openAiBody(cfg.model, system, history, r), cfg.provider))
                geminiReasoning[cfg.model] = r ?: "-"
                return out
            } catch (e: AiError) {
                // 생각 설정 때문에 거절된 것만 다음 값으로(키가 틀린 것 등은 바로 알림)
                val aboutReasoning = Regex("reason|think|budget", RegexOption.IGNORE_CASE).containsMatchIn(e.raw)
                if (e.status != 400 || r == null || !aboutReasoning) throw e
                last = e
            }
        }
        throw last ?: AiError("대답을 받지 못했어요.")
    }

    /** 이 키로 쓸 수 있는 모델 이름들. 대화에 맞지 않는 것(그림·음성·임베딩)은 뺌. */
    fun listModels(cfg: AiConfig): List<String> {
        val body = when (cfg.provider) {
            AiProvider.CLAUDE -> http("${cfg.base.trimEnd('/')}/v1/models?limit=100", claudeHeaders(cfg), null, cfg.provider)
            else -> http("${cfg.base.trimEnd('/')}/models", mapOf("Authorization" to "Bearer ${cfg.key.trim()}"), null, cfg.provider)
        }
        return parseModels(body, cfg.provider)
    }

    fun parseModels(body: String, provider: AiProvider): List<String> {
        val data = (json.parseToJsonElement(body).jsonObject["data"] as? JsonArray).orEmpty()
        val skip = listOf("embed", "tts", "image", "audio", "veo", "imagen", "live", "aqa", "vision", "robotics", "computer")
        return data.mapNotNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull?.removePrefix("models/") }
            .filter { id -> skip.none { id.contains(it, ignoreCase = true) } }
            .filter { provider != AiProvider.GEMINI || it.startsWith("gemini") }
            .distinct()
    }

    private fun claudeHeaders(cfg: AiConfig) = mapOf("x-api-key" to cfg.key.trim(), "anthropic-version" to "2023-06-01")

    private fun http(url: String, headers: Map<String, String>, body: String?, provider: AiProvider): String {
        val c = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw AiError("주소가 잘못됐어요: $url")
        }
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.requestMethod = if (body == null) "GET" else "POST"
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw AiError(errorMessage(provider, code, text), code, text)
            return text
        } catch (e: AiError) {
            throw e
        } catch (e: IOException) {
            throw AiError("인터넷에 연결할 수 없어요. 연결을 확인해 주세요.")
        } catch (e: Exception) {
            throw AiError("대답을 읽지 못했어요. 다시 보내 보세요.")
        } finally {
            c.disconnect()
        }
    }

    /**
     * 조각조각 받기(SSE). 받은 글을 이어 붙이며 onPartial로 알려 주고, 다 받으면 전체 글을 돌려줌.
     * Claude(content_block_delta)와 OpenAI 방식(choices[0].delta.content) 모두 읽음.
     */
    private fun httpStream(url: String, headers: Map<String, String>, body: String, provider: AiProvider, onPartial: (String) -> Unit): String {
        val c = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw AiError("주소가 잘못됐어요: $url")
        }
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.requestMethod = "POST"
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json")
            c.setRequestProperty("accept", "text/event-stream")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) {
                val text = c.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw AiError(errorMessage(provider, code, text), code, text)
            }
            val sb = StringBuilder()
            var refused = false
            c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                while (true) {
                    val line = r.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val delta = streamDelta(data) ?: continue
                    if (delta == REFUSED) { refused = true; continue }
                    if (delta.isEmpty()) continue
                    sb.append(delta)
                    onPartial(sb.toString())
                }
            }
            if (refused && sb.isBlank()) throw AiError("이 말에는 대답할 수 없대요. 다른 말로 해 보세요.")
            if (sb.isBlank()) throw AiError("대답이 비어 있어요. 다시 보내 보세요.")
            return sb.toString()
        } catch (e: AiError) {
            throw e
        } catch (e: IOException) {
            throw AiError("인터넷에 연결할 수 없어요. 연결을 확인해 주세요.")
        } catch (e: Exception) {
            throw AiError("대답을 읽지 못했어요. 다시 보내 보세요.")
        } finally {
            c.disconnect()
        }
    }

    private const val REFUSED = "\u0000refused"

    /** SSE 한 줄에서 새로 온 글 조각. 글이 아닌 줄이면 null. */
    fun streamDelta(data: String): String? {
        val o = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        (o["delta"] as? JsonObject)?.let { d ->
            (d["text"] as? JsonPrimitive)?.contentOrNull?.let { return it }
            if ((d["stop_reason"] as? JsonPrimitive)?.contentOrNull == "refusal") return REFUSED
        }
        val ch = (o["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val d = ch["delta"] as? JsonObject
        return when (val content = d?.get("content")) {
            is JsonPrimitive -> content.contentOrNull
            is JsonArray -> content.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
            else -> if ((ch["finish_reason"] as? JsonPrimitive)?.contentOrNull == "content_filter") REFUSED else null
        }
    }

    /** 받는 중인 글에서 "ja"(일본어 대사)가 끝까지 왔으면 그 값. 아직이면 null. */
    fun earlyJa(partial: String): String? = earlyField(partial, "ja")

    /** 받는 중인 글에서 한 칸의 값이 끝까지 왔으면 그 값(빈칸이면 null). */
    fun earlyField(partial: String, name: String): String? {
        val m = Regex("\"" + name + "\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\")").find(partial) ?: return null
        return runCatching { (json.parseToJsonElement(m.groupValues[1]) as JsonPrimitive).content.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
}
