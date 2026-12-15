package com.nihongoroad.app

import android.util.Log

/** 리나 대답이 늦는 곳을 찾으려는 시간 기록(adb logcat -s NRLAT 로 봄). */
object Lat {
    @Volatile private var t0 = 0L
    @Volatile var first = false
        private set

    fun start(tag: String) {
        t0 = System.currentTimeMillis(); first = true
        Log.i("NRLAT", "---- $tag")
    }

    /** 10초 넘게 지난 기록이면 새로 시작. */
    fun startIfStale(tag: String) { if (System.currentTimeMillis() - t0 > 10_000) start(tag) }

    fun mark(tag: String) {
        if (t0 == 0L) return
        if (tag == "AI 첫 글자") first = false
        Log.i("NRLAT", "$tag +${System.currentTimeMillis() - t0}ms")
    }
}
