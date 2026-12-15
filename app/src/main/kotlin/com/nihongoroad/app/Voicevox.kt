package com.nihongoroad.app

import android.content.Context
import android.media.MediaPlayer
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.hiroshiba.voicevoxcore.blocking.Onnxruntime
import jp.hiroshiba.voicevoxcore.blocking.OpenJtalk
import jp.hiroshiba.voicevoxcore.blocking.Synthesizer
import jp.hiroshiba.voicevoxcore.blocking.VoiceModelFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * 앱의 일본어 소리(리나·학습: VOICEVOX:九州そら)를 폰 안에서 바로 만들어 읽어 줌.
 * 목소리 모델 세 개와 읽기 사전(약 200MB)은 처음 한 번 공식 배포처에서 내려받아 앱 저장소에 둠.
 * 준비가 안 됐거나 이 폰에서 안 돌아가면 폰 TTS로 대신 읽음.
 */
class Voicevox(private val context: Context, private val tts: Tts) {
    enum class State { NONE, DOWNLOADING, LOADING, READY, FAILED }

    var state by mutableStateOf(State.NONE)
        private set
    /** 내려받기 진행(0~1). */
    var progress by mutableFloatStateOf(0f)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** 마지막 문장을 만드는 데 걸린 시간(ms). 시험용으로 설정 화면에 보여 줌. */
    var lastMs by mutableStateOf(0L)
        private set

    private val dir = File(context.filesDir, "voicevox")
    /** 2: 九州そら(리나·학습), 0: 四国めたん·春日部つむぎ(대화 여자), 4: 玄野武宏·剣崎雌雄(대화 남자). */
    private val models = listOf("2.vvm" to 59_308_683L, "0.vvm" to 59_308_488L, "4.vvm" to 59_304_904L)
    private fun modelFile(name: String) = File(dir, name)
    private val cacheDir = File(context.cacheDir, "vv")
    private val dicDir = File(dir, "open_jtalk_dic_utf_8-1.11")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var synth: Synthesizer? = null
    private var playJob: Job? = null
    private var player: MediaPlayer? = null

    /** 목소리 파일을 이미 받았는지. */
    val downloaded: Boolean get() = models.all { (n, size) -> modelFile(n).length() == size } && File(dicDir, "sys.dic").exists()

    init {
        if (downloaded) scope.launch { load() }
    }

    /** 목소리 모델과 사전을 내려받고 불러옴. */
    fun prepare() {
        if (state == State.DOWNLOADING || state == State.LOADING || state == State.READY) return
        scope.launch {
            try {
                error = null
                if (!downloaded) {
                    state = State.DOWNLOADING
                    progress = 0f
                    dir.mkdirs()
                    withContext(Dispatchers.IO) {
                        // 사전(23MB)을 먼저, 그다음 목소리 모델 세 개(각 60MB쯤)
                        if (!File(dicDir, "sys.dic").exists()) download(DIC_URL, 23_700_000L, 0f, 0.1f) { input -> untarGz(input, dir) }
                        models.forEachIndexed { i, (n, size) ->
                            if (modelFile(n).length() == size) return@forEachIndexed
                            val tmp = File(dir, "$n.part")
                            val a = 0.1f + 0.3f * i
                            download(MODEL_BASE + n, size, a, a + 0.3f) { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
                            modelFile(n).delete()
                            tmp.renameTo(modelFile(n))
                        }
                    }
                }
                load()
            } catch (e: Throwable) {
                state = State.FAILED
                error = e.message ?: e.javaClass.simpleName
            }
        }
    }

    private suspend fun load() = withContext(Dispatchers.IO) {
        try {
            state = State.LOADING
            // 예전 버전에서 받았지만 이제 안 쓰는 목소리 파일은 지움(공간 확보)
            dir.listFiles()?.filter { it.name.endsWith(".vvm") && models.none { (n, _) -> n == it.name } }?.forEach { it.delete() }
            Os.setenv("TMPDIR", context.cacheDir.absolutePath, true)
            val ort = Onnxruntime.loadOnce().filename("libvoicevox_onnxruntime.so").perform()
            val s = Synthesizer.builder(ort, OpenJtalk(dicDir.absolutePath))
                .cpuNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 6)).build()
            models.forEach { (n, _) -> VoiceModelFile(modelFile(n).absolutePath).use { s.loadVoiceModel(it).perform() } }
            synth = s
            state = State.READY
        } catch (e: Throwable) {
            state = State.FAILED
            error = e.message ?: e.javaClass.simpleName
        }
    }

    /** 받은 목소리 파일을 지움. */
    fun delete() {
        stop()
        synth = null
        dir.deleteRecursively()
        state = State.NONE
    }

    /** 한 사람(기본은 리나)이 읽음. speed: 1.0이 보통, 0.7이면 느리게. */
    fun speak(text: String, speed: Float = 1f, voice: VoiceSpec? = null, quick: Boolean = false): Boolean = speakLines(listOf(text to voice), 0, speed, lines = false, quick = quick)

    /**
     * 여러 줄을 사람마다 다른 목소리로 이어서 읽음. 문장마다 나눠서, 앞 문장을 읽는 동안 다음 문장을 만듦.
     * 한 번 만든 소리는 저장해 두고 다시 쓰므로 두 번째부터는 바로 나옴.
     * lines가 true면 읽는 줄 번호를 tts.lineIndex로 알려 줌(대화 화면).
     * 미리 만든 팩이나 저장해 둔 소리가 있으면 그것을, 없으면 폰에서 만듦. 속도는 재생할 때 바꿈.
     * 맡아서 읽으면 true, 목소리가 준비 안 됐고 팩에도 없으면 false(폰 TTS가 대신 읽음).
     */
    fun speakLines(items: List<Pair<String, VoiceSpec?>>, first: Int, speed: Float, lines: Boolean = true, quick: Boolean = false): Boolean {
        val s = synth
        data class Part(val line: Int, val text: String, val style: Int, val gap: Boolean)
        val parts = ArrayList<Part>()
        for (i in first until items.size) {
            val (text, spec) = items[i]
            partsOf(text, quick && i == first).forEachIndexed { j, p -> parts += Part(if (lines) i else -1, p, styleOf(spec), j == 0 && parts.isNotEmpty()) }
        }
        if (parts.isEmpty()) return false
        val call = System.currentTimeMillis()
        android.util.Log.i("NRVV", "읽기 요청: 조각 ${parts.size}개, 저장된 것 ${parts.count { found(it.style, it.text) != null }}개, 미리 만드는 중=${aheadJob?.isActive}")
        if (s == null && parts.any { found(it.style, it.text) == null }) return false
        stop()
        // 소리를 만드는 동안에도 '읽는 중'으로 보이게(멈추기 버튼, 대화 진행이 기다리도록)
        tts.externalBegin()
        val ready = Channel<Pair<Part, File>>(capacity = 2)
        // 다음 소리는 지금 소리를 읽는 동안 미리 열어 둠(문장 사이 틈이 들쭉날쭉하지 않게)
        val opened = Channel<Pair<Part, MediaPlayer>>(capacity = 1) { runCatching { it.second.release() } }
        playJob = scope.launch {
            launch(Dispatchers.IO) {
                cacheDir.mkdirs()
                wanted.incrementAndGet()
                try { parts.forEachIndexed { i, p ->
                    ensureActive() // 멈췄으면 남은 조각은 만들지 않음
                    val f = found(p.style, p.text) ?: File(cacheDir, cacheName(p.style, p.text) + ".wav")
                    if (!f.exists() && s != null) {
                        val t0 = System.currentTimeMillis()
                        // 한 조각이 실패해도 멈춰 버리지 않고 다음 조각으로 넘어감
                        // 기다리는 동안 미리 만들기가 같은 소리를 만들었으면 그걸 씀
                        val wav = runCatching { synthLock.withLock { ensureActive(); if (f.exists()) null else s.synthesis(makeQuery(s, p.text, p.style), p.style).perform() } }
                            .onFailure { android.util.Log.w("Voicevox", "만들기 실패: ${p.text.take(30)}", it) }.getOrNull()
                        if (i == 0) lastMs = System.currentTimeMillis() - t0
                        android.util.Log.i("NRVV", "조각 $i 만듦 ${p.text.length}자 ${System.currentTimeMillis() - t0}ms (요청 후 +${System.currentTimeMillis() - call}ms)")
                        if (wav != null) {
                            val tmp = File(cacheDir, f.name + ".tmp")
                            tmp.writeBytes(wav)
                            tmp.renameTo(f)
                        }
                        if (!f.exists()) return@forEachIndexed
                    } else if (i == 0) lastMs = 0
                    f.setLastModified(System.currentTimeMillis())
                    ready.send(p to f)
                } } finally { wanted.decrementAndGet() }
                ready.close()
                trimCache()
            }
            launch {
                try {
                    for ((p, f) in ready) opened.send(p to open(f, speed))
                } finally {
                    opened.close()
                }
            }
            // 문장 사이 쉼은 소리 파일 끝에 넣어 두어서 따로 기다리지 않음
            var firstPlay = true
            for ((p, mp) in opened) {
                if (firstPlay) { firstPlay = false; android.util.Log.i("NRVV", "첫 소리 +${System.currentTimeMillis() - call}ms") }
                play(shown(p.text), mp, p.line)
            }
            tts.externalEnd()
        }
        return true
    }

    /** 저장해 둔 소리. */
    private fun found(style: Int, text: String): File? = File(cacheDir, cacheName(style, text) + ".wav").takeIf { it.exists() }

    /**
     * 읽을 단위로 나눔: 문단(줄 바꿈)마다 통째로 한 번에 만듦(문장마다 따로 만들면 억양이 매번 끊겨 툭툭 끊기게 들림).
     * 아주 긴 문단만 문장 경계에서 CHUNK 글자쯤으로 나눔(첫 소리가 너무 늦지 않게).
     */
    private fun partsOf(text: String, quick: Boolean = false): List<String> {
        // 첫 문장은 따로 먼저 만들어 빨리 말하기 시작(나머지는 읽는 동안 만듦)
        run {
            val t = text.trim()
            val cut = Regex("[。！？!?]").find(t)?.range?.last
            if (cut != null && cut < t.length - 1) {
                if (cut > 0) return firstBits(t.substring(0, cut + 1).trim()) + rest(t.substring(cut + 1))
            }
        }
        return rest(text)
    }

    /** 첫 문장이 길면 앞쪽 、에서 한 번 더 잘라 첫 소리를 더 빨리. */
    private fun firstBits(s: String): List<String> {
        if (s.length <= 16) return listOf(s)
        val c = s.indexOf('、', 4)
        return if (c in 4..(s.length - 4)) listOf(s.substring(0, c + 1), s.substring(c + 1)) else listOf(s)
    }

    /** 문단마다, 긴 문단은 문장 경계에서 CHUNK 글자쯤으로 나눔. */
    private fun rest(text: String): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val ss = para.split(Regex("(?<=[。！？!?])")).map { it.trim() }.filter { it.isNotEmpty() }
            var cur = ""
            for (x in ss) {
                if (cur.isNotEmpty() && cur.length + x.length > CHUNK) { out += cur; cur = "" }
                cur += x
            }
            if (cur.isNotEmpty()) out += cur
        }
        return out
    }

    /**
     * 읽기 정보를 만듦. "漢字|よみ" 꼴(단어)은 한자로 만들어 악센트를 맞추고, 만든 읽기가 정답 읽기와 다르면 읽기로 다시 만듦.
     * 짧은 말은 앞뒤에 여유를 조금 더 둠(잘린 느낌이 안 나게).
     */
    private fun makeQuery(s: Synthesizer, text: String, style: Int): jp.hiroshiba.voicevoxcore.AudioQuery {
        val bar = text.indexOf('|')
        val q = if (bar > 0) {
            val w = text.substring(0, bar)
            val r = text.substring(bar + 1)
            val kq = runCatching { s.createAudioQuery(w, style) }.getOrNull()
            if (kq != null && sameSound(kq, r)) kq else s.createAudioQuery(r, style)
        } else s.createAudioQuery(text, style)
        val short = bar > 0 || text.length <= 8
        q.prePhonemeLength = if (short) 0.15 else 0.05
        q.postPhonemeLength = if (short) 0.25 else 0.3
        q.intonationScale = INTONATION
        q.outputSamplingRate = 24000
        return q
    }

    private fun open(f: File, speed: Float): MediaPlayer {
        val mp = MediaPlayer()
        try {
            mp.setDataSource(f.absolutePath)
            mp.prepare()
            if (speed != 1f) runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
        } catch (e: Throwable) {
            mp.release()
            throw e
        }
        return mp
    }

    // ---------- 미리 만들어 두기 ----------
    // 소리는 한 번에 하나씩 만듦(여럿이 동시에 만들면 서로 느려짐). 누른 소리가 기다리는 중이면 미리 만들기는 쉼.
    private val synthLock = Mutex()
    private val wanted = java.util.concurrent.atomic.AtomicInteger(0)
    private val ahead = ArrayDeque<Pair<Int, String>>()
    private var aheadJob: Job? = null

    /**
     * 곧 읽을 문장들을 뒤에서 미리 만들어 저장해 둠(누르면 바로 나오게).
     * 새로 부른 목록을 맨 앞에 두고(지금 화면 것 먼저), 남은 이전 목록은 뒤에 둠. 읽어 주는 중에는 쉬었다가 이어서 만듦.
     */
    /** 곧 누를 짧은 소리(단어 팝업)를 바로 먼저 만들어 둠. 미리 만들기보다 앞서고, 읽는 중이어도 끼어듦. */
    fun warm(text: String) {
        val s = synth ?: return
        val parts = partsOf(text).filter { found(styleOf(null), it) == null }
        if (parts.isEmpty()) return
        wanted.incrementAndGet()
        scope.launch(Dispatchers.IO) {
            try {
                for (t in parts) {
                    val st = styleOf(null)
                    runCatching {
                        synthLock.withLock {
                            if (found(st, t) == null) {
                                val pt = System.currentTimeMillis()
                                val wav = s.synthesis(makeQuery(s, t, st), st).perform()
                                cacheDir.mkdirs()
                                val f = File(cacheDir, cacheName(st, t) + ".wav")
                                val tmp = File(cacheDir, f.name + ".w")
                                tmp.writeBytes(wav); tmp.renameTo(f)
                                android.util.Log.i("NRVV", "단어 먼저 만듦 ${t.length}자 ${System.currentTimeMillis() - pt}ms")
                            }
                        }
                    }
                }
            } finally { wanted.decrementAndGet() }
        }
    }

    fun prefetch(items: List<Pair<String, VoiceSpec?>>) {
        if (synth == null) return
        val list = items.flatMap { (t, spec) -> partsOf(t).map { styleOf(spec) to it } }.distinct()
            .filter { (st, t) -> found(st, t) == null }.take(PREFETCH_MAX)
        synchronized(ahead) {
            val rest = ahead.filter { it !in list }
            ahead.clear(); ahead.addAll(list); ahead.addAll(rest.take(PREFETCH_MAX * 2))
        }
        if (list.isEmpty() || aheadJob?.isActive == true) return
        aheadJob = scope.launch(Dispatchers.IO) {
            while (true) {
                // 읽어 주는 중이면 기다림(지금 읽는 소리를 먼저 만들도록)
                while (playJob?.isActive == true || wanted.get() > 0) delay(150)
                val (st, t) = synchronized(ahead) { ahead.removeFirstOrNull() } ?: break
                val s = synth ?: break
                if (found(st, t) != null) continue
                runCatching {
                    val pt = System.currentTimeMillis()
                    val wav = synthLock.withLock { s.synthesis(makeQuery(s, t, st), st).perform() }
                    android.util.Log.i("NRVV", "미리 만듦 ${t.length}자 ${System.currentTimeMillis() - pt}ms")
                    cacheDir.mkdirs()
                    val f = File(cacheDir, cacheName(st, t) + ".wav")
                    val tmp = File(cacheDir, f.name + ".p")
                    tmp.writeBytes(wav)
                    tmp.renameTo(f)
                }
            }
            trimCache()
        }
    }

    /** 학습 음성 팩을 만드는 PC 스크립트(art/audio/gen.js)와 같은 규칙. */
    private fun cacheName(style: Int, text: String): String {
        val md = java.security.MessageDigest.getInstance("MD5").digest("v3|$style|$text".toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    /** 저장해 둔 소리가 너무 많아지면 오래 안 쓴 것부터 지움. */
    private fun trimCache() {
        val files = cacheDir.listFiles()?.filter { it.name.endsWith(".wav") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= CACHE_MAX) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= CACHE_MAX * 3 / 4) break
            total -= f.length()
            f.delete()
        }
    }

    private suspend fun play(text: String, mp: MediaPlayer, line: Int = -1) {
        player = mp
        try {
            Lat.mark("소리 시작(만드는 데 ${lastMs}ms)")
            tts.externalStart(text, line)
            val done = Job()
            mp.setOnCompletionListener { done.complete() }
            mp.start()
            val dur = mp.duration.coerceAtLeast(1)
            // 입 모양: 재생 위치를 글자 위치로 바꿔 알려 줌
            while (done.isActive) {
                val pos = runCatching { mp.currentPosition }.getOrDefault(dur)
                tts.externalChar((text.length * pos / dur).coerceIn(0, text.length))
                delay(60)
            }
        } finally {
            runCatching { mp.release() }
            if (player === mp) player = null
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        player?.let { runCatching { it.stop(); it.release() } }
        player = null
        tts.externalEnd()
    }

    private fun download(url: String, expected: Long, from: Float, to: Float, sink: (InputStream) -> Unit) {
        var conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        // github → objects.githubusercontent.com 으로 넘어감(같은 https라 자동으로 따라감)
        if (conn.responseCode !in 200..299) throw IllegalStateException("내려받기 실패 (${conn.responseCode})")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: expected
        var read = 0L
        val counting = object : InputStream() {
            val inner = conn.inputStream
            override fun read(): Int = inner.read().also { if (it >= 0) bump(1) }
            override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) bump(it) }
            override fun close() = inner.close()
            private fun bump(n: Int) {
                read += n
                progress = from + (to - from) * (read.toFloat() / total).coerceIn(0f, 1f)
            }
        }
        counting.use(sink)
        conn.disconnect()
    }

    /** tar.gz를 풀어 dest 아래에 둠(사전 파일들). */
    private fun untarGz(input: InputStream, dest: File) {
        val tar = GZIPInputStream(input, 1 shl 16)
        val header = ByteArray(512)
        while (true) {
            if (readFully(tar, header) < 512) break
            if (header.all { it.toInt() == 0 }) break
            val name = String(header, 0, 100).trimEnd('\u0000')
            val prefix = String(header, 345, 155).trimEnd('\u0000')
            val size = String(header, 124, 12).trim('\u0000', ' ').toLongOrNull(8) ?: 0L
            val type = header[156].toInt().toChar()
            val full = if (prefix.isNotEmpty()) "$prefix/$name" else name
            val out = File(dest, full)
            if (!out.canonicalPath.startsWith(dest.canonicalPath)) throw IllegalStateException("잘못된 파일 이름")
            if (type == '5') {
                out.mkdirs()
            } else if (type == '0' || type == '\u0000') {
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    var left = size
                    val buf = ByteArray(1 shl 16)
                    while (left > 0) {
                        val n = tar.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) break
                        o.write(buf, 0, n)
                        left -= n
                    }
                }
            } else {
                skip(tar, size)
            }
            val pad = (512 - size % 512) % 512
            if (pad > 0) skip(tar, pad)
        }
    }

    private fun skip(input: InputStream, n: Long) {
        var left = n
        val buf = ByteArray(8192)
        while (left > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) break
            left -= r
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) break
            off += n
        }
        return off
    }

    companion object {
        /** 리나와 학습 음성: VOICEVOX:九州そら 노멀. */
        const val STYLE = 16
        const val CREDIT = "VOICEVOX:九州そら, 四国めたん, 春日部つむぎ, 玄野武宏, 剣崎雌雄"
        /** 한 번에 만드는 최대 길이(글자 수). 문단이 이보다 길 때만 나눔. */
        const val CHUNK = 30
        /** 억양 폭(1.0이 기본). 낮추면 음이 덜 튀고 차분해짐. */
        const val INTONATION = 0.7
        const val MODEL_BASE = "https://github.com/VOICEVOX/voicevox_vvm/releases/download/0.17.1/"
        const val CACHE_MAX = 150L * 1024 * 1024
        /** 한 번에 미리 만드는 문장 수(배터리를 생각해 제한). */
        const val PREFETCH_MAX = 80

        /** 대화 인물 목소리: 여자 둘(四国めたん·春日部つむぎ), 남자 둘(玄野武宏·剣崎雌雄). null이면 리나·학습(九州そら). */
        fun styleOf(spec: VoiceSpec?): Int = when {
            spec == null -> STYLE
            spec.male -> if (spec.alt) 21 else 11
            else -> if (spec.alt) 8 else 2
        }

        /** 화면·폰 TTS용 글: "漢字|よみ"면 읽기만. */
        fun shown(text: String): String = if ('|' in text) text.substringAfter('|') else text

        private const val ROWS = "aアカガサザタダナハバパマヤャラワァ/iイキギシジチヂニヒビピミリィ/uウクグスズツヅヌフブプムユュルゥ/eエケゲセゼテデネヘベペメレェ/oオコゴソゾトドノホボポモヨョロヲォ"
        private fun vowelOf(c: Char): Char? = ROWS.split('/').firstOrNull { c in it.substring(1) }?.first()
        private fun vowelKana(v: Char) = when (v) { 'a' -> 'ア'; 'i' -> 'イ'; 'u' -> 'ウ'; 'e' -> 'エ'; else -> 'オ' }

        /** 소리 나는 대로 맞춰 비교하려고 고침(장음 ー, 오우→오오, 에이→에에 등). */
        fun soundKey(s: String): String {
            val sb = StringBuilder()
            for (ch in s) {
                var c = if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch
                if (c == 'ヲ') c = 'オ'
                if (c == 'ヅ') c = 'ズ'
                if (c == 'ヂ') c = 'ジ'
                val prev = sb.lastOrNull()?.let { vowelOf(it) }
                if (c == 'ー' && prev != null) c = vowelKana(prev)
                else if (c == 'ウ' && prev == 'o') c = 'オ'
                else if (c == 'イ' && prev == 'e') c = 'エ'
                if (c in 'ァ'..'ヶ') sb.append(c)
            }
            return sb.toString()
        }

        private fun sameSound(q: jp.hiroshiba.voicevoxcore.AudioQuery, reading: String): Boolean =
            soundKey(q.accentPhrases.joinToString("") { a -> a.moras.joinToString("") { it.text } }) == soundKey(reading)
        const val DIC_URL = "https://github.com/r9y9/open_jtalk/releases/download/v1.11.1/open_jtalk_dic_utf_8-1.11.tar.gz"
    }
}
