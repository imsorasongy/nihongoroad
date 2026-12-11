package com.nihongoroad.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nihongoroad.core.Card

/** 진도 저장소(기기 안의 SQLite). 인터넷을 쓰지 않음. */
class ProgressStore(context: Context) : SQLiteOpenHelper(context, "progress.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE cards(key TEXT PRIMARY KEY, reps INTEGER, lapses INTEGER, ease REAL," +
                " interval INTEGER, due INTEGER, last INTEGER, created INTEGER)"
        )
        db.execSQL("CREATE TABLE daylog(day INTEGER, kind TEXT, n INTEGER, PRIMARY KEY(day, kind))")
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)")
        db.execSQL("CREATE TABLE done(key TEXT PRIMARY KEY, at INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun loadCards(): MutableMap<String, Card> {
        val out = HashMap<String, Card>()
        readableDatabase.rawQuery("SELECT key, reps, lapses, ease, interval, due, last FROM cards", null).use { c ->
            while (c.moveToNext()) {
                val card = Card(c.getString(0), c.getInt(1), c.getInt(2), c.getDouble(3), c.getInt(4), c.getLong(5), c.getLong(6))
                out[card.key] = card
            }
        }
        return out
    }

    fun saveCard(card: Card, created: Long) {
        val v = ContentValues().apply {
            put("key", card.key); put("reps", card.reps); put("lapses", card.lapses); put("ease", card.ease)
            put("interval", card.interval); put("due", card.due); put("last", card.last); put("created", created)
        }
        // created는 처음 저장할 때 값을 유지
        val db = writableDatabase
        val updated = db.update(
            "cards",
            ContentValues(v).apply { remove("created") },
            "key = ?", arrayOf(card.key),
        )
        if (updated == 0) db.insert("cards", null, v)
    }

    fun addLog(day: Long, kind: String, n: Int) {
        // 안드로이드 8~10의 SQLite는 UPSERT를 지원하지 않아서 UPDATE 후 INSERT
        val db = writableDatabase
        db.execSQL("UPDATE daylog SET n = n + ? WHERE day = ? AND kind = ?", arrayOf<Any>(n, day, kind))
        db.execSQL("INSERT OR IGNORE INTO daylog(day, kind, n) VALUES(?, ?, ?)", arrayOf<Any>(day, kind, n))
    }

    /** day 이후의 기록: 날짜 → (종류 → 개수). */
    fun logsSince(day: Long): Map<Long, Map<String, Int>> {
        val out = HashMap<Long, HashMap<String, Int>>()
        readableDatabase.rawQuery("SELECT day, kind, n FROM daylog WHERE day >= ?", arrayOf(day.toString())).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getLong(0)) { HashMap() }[c.getString(1)] = c.getInt(2)
        }
        return out
    }

    fun activeDays(): List<Long> {
        val out = ArrayList<Long>()
        readableDatabase.rawQuery("SELECT DISTINCT day FROM daylog ORDER BY day DESC", null).use { c ->
            while (c.moveToNext()) out += c.getLong(0)
        }
        return out
    }

    fun totalSeconds(): Long =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(n), 0) FROM daylog WHERE kind = 'sec'", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }

    fun get(k: String): String? =
        readableDatabase.rawQuery("SELECT v FROM kv WHERE k = ?", arrayOf(k)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    fun put(k: String, v: String) {
        writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun doneKeys(): MutableSet<String> {
        val out = HashSet<String>()
        readableDatabase.rawQuery("SELECT key FROM done", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun markDone(key: String, at: Long) {
        writableDatabase.insertWithOnConflict("done", null, ContentValues().apply { put("key", key); put("at", at) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** 학습 기록만 지우고 설정은 남김. */
    fun resetProgress() {
        writableDatabase.apply {
            delete("cards", null, null)
            delete("daylog", null, null)
            delete("done", null, null)
        }
    }
}
