package com.nihongoroad.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import org.json.JSONObject

/**
 * 단어 그림. assets/wordpics/map.json(단어 id → 그림 이름)과 assets/wordpics/<이름>.webp.
 * 그림은 잉글리시 카페와 같이 쓰는 공용 그림 모음에서 가져옴.
 */
object WordPics {
    @Volatile private var map: Map<String, String>? = null
    private val cache = LruCache<String, ImageBitmap>(40)

    fun ids(context: Context): Map<String, String> = map ?: synchronized(this) {
        map ?: runCatching {
            val o = JSONObject(context.assets.open("wordpics/map.json").bufferedReader().readText())
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap()).also { map = it }
    }

    fun has(context: Context, vocabId: String) = vocabId in ids(context)

    fun bitmap(context: Context, vocabId: String): ImageBitmap? {
        val name = ids(context)[vocabId] ?: return null
        cache.get(name)?.let { return it }
        return runCatching {
            context.assets.open("wordpics/$name.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap()
        }.getOrNull()?.also { cache.put(name, it) }
    }
}

/** 단어 그림 하나(없으면 아무것도 안 그림). */
@Composable
fun WordPic(vocabId: String, size: Dp, modifier: Modifier = Modifier): Boolean {
    val context = LocalContext.current
    val bmp = remember(vocabId) { WordPics.bitmap(context, vocabId) } ?: return false
    Image(bmp, null, modifier.size(size))
    return true
}

/** 그림 왼쪽, 읽기·단어·뜻 오른쪽. 그림이 없는 단어는 같은 모양으로 가운데에. */
@Composable
fun PicWordHead(vocabId: String, word: String, reading: String, meaning: String, onSpeak: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val p = palette()
    val ctx = LocalContext.current
    val hasPic = remember(vocabId) { WordPics.has(ctx, vocabId) }
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = if (hasPic) androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp) else androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (hasPic) WordPic(vocabId, 112.dp)
        androidx.compose.foundation.layout.Column(if (hasPic) androidx.compose.ui.Modifier.weight(1f) else androidx.compose.ui.Modifier, horizontalAlignment = if (hasPic) androidx.compose.ui.Alignment.Start else androidx.compose.ui.Alignment.CenterHorizontally) {
            if (reading != word) androidx.compose.material3.Text(reading, fontSize = 15.sp, color = p.sub)
            // 스피커 · 단어 · 별표를 한 줄에
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                SpeakerIcon(onSpeak, 34.dp)
                // 글자 수에 맞춰 크기를 줄여 늘 한 줄에
                val fs = when { word.length <= 2 -> 42; word.length == 3 -> 36; word.length == 4 -> if (hasPic) 28 else 36; word.length <= 6 -> if (hasPic) 22 else 28; else -> 20 }
                androidx.compose.material3.Text(word, fontSize = fs.sp, lineHeight = (fs * 1.2f).sp, maxLines = 1, softWrap = false, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink, modifier = androidx.compose.ui.Modifier.weight(1f, fill = false))
                trailing?.invoke()
            }
            androidx.compose.material3.Text(meaning, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = androidx.compose.ui.graphics.Color(0xFFFFE2C6))
        }
    }
}

/** 오늘 배울 단어 한눈에: 4칸 격자, 그림이 있으면 그림, 없으면 글자. 배운 단어는 흐리게 ✓. */
@Composable
fun WordGrid(content: com.nihongoroad.core.Content, keys: List<String>) {
    val p = palette()
    keys.chunked(4).forEach { row ->
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp)) {
            row.forEach { k ->
                val v = content.vocab(k)
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.weight(1f)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .background(p.card)
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    if (!WordPic(k, 56.dp)) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(56.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        androidx.compose.material3.Text(v?.w?.take(3) ?: "", fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink)
                    }
                    androidx.compose.material3.Text(v?.w ?: "", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink, maxLines = 1)
                    androidx.compose.material3.Text(v?.ko?.substringBefore(',') ?: "", fontSize = 10.sp, color = p.sub, maxLines = 1)
                }
            }
            repeat(4 - row.size) { androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.weight(1f)) }
        }
    }
}
