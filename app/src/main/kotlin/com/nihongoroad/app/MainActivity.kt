package com.nihongoroad.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.nihongoroad.app.ui.NihongoApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 늘 남색 밤 화면이라 위아래 막대 글자도 늘 밝게
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val state = AppHolder.get(applicationContext)
        setContent { NihongoApp(state) }
    }

    override fun onPause() {
        AppHolder.get(applicationContext).tts.stop()
        super.onPause()
    }
}

/** 앱 프로세스에 하나만 두는 상태. 화면을 돌려도 그대로 유지됨. */
object AppHolder {
    @Volatile private var state: AppState? = null

    fun get(context: Context): AppState =
        state ?: synchronized(this) { state ?: AppState(context.applicationContext).also { state = it } }
}
