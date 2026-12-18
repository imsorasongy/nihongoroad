package com.nihongoroad.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nihongoroad.core.Card

/** 푼 문제 하나. slip·note·tested는 틀린 까닭을 알아낼 때 씀. */
data class Attempt(
    val at: Long, val day: Long, val key: String, val qtype: String, val skill: String, val ok: Boolean,
    val given: String, val answer: String, val slip: String, val note: String, val tested: String, val ms: Long, val src: String,
    val other: String = "",
)

/** 진도 저장소(기기 안의 SQLite). 인터넷을 쓰지 않음. */
class ProgressStore(context: Context) : SQLiteOpenHelper(context, "progress.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE cards(key TEXT PRIMARY KEY, reps INTEGER, lapses INTEGER, ease REAL," +
                " interval INTEGER, due INTEGER, last INTEGER, created INTEGER)"
        )
        db.execSQL("CREATE TABLE daylog(day INTEGER, kind TEXT, n INTEGER, PRIMARY KEY(day, kind))")
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)")
        db.execSQL("CREATE TABLE done(key TEXT PRIMARY KEY, at INTEGER)")
        createV2(db)
        createV3(db)
        createV4(db)
    }

    /** 2판: 단어장 별표, 내 단어, 모의고사 기록. */
    private fun createV2(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS star(key TEXT PRIMARY KEY, at INTEGER)")
        db.execSQL("CREATE TABLE IF NOT EXISTS myword(id TEXT PRIMARY KEY, w TEXT, r TEXT, ko TEXT, ex TEXT, at INTEGER)")
        db.execSQL("CREATE TABLE IF NOT EXISTS mock(at INTEGER, level TEXT, score INTEGER, pass INTEGER)")
    }

    /**
     * 3판: 푼 문제 하나하나의 기록(틀린 까닭을 찾는 데 씀)과 모의고사 과목별 점수.
     * slip: 틀린 까닭, tested: 그 문제 보기에 들어 있던 착각들(쉼표로), ms: 고르는 데 걸린 시간.
     */
    private fun createV3(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS attempt(at INTEGER, day INTEGER, key TEXT, qtype TEXT, skill TEXT, ok INTEGER," +
                " given TEXT, answer TEXT, slip TEXT, note TEXT, tested TEXT, ms INTEGER, src TEXT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS attempt_day ON attempt(day)")
        db.execSQL("CREATE INDEX IF NOT EXISTS attempt_key ON attempt(key)")
        try { db.execSQL("ALTER TABLE mock ADD COLUMN sections TEXT") } catch (_: Exception) {}
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createV2(db)
        if (oldVersion < 3) createV3(db)
        if (oldVersion < 4) createV4(db)
    }

    /** 4판: FSRS 안정성·어려움, 기록에 헷갈린 상대 항목, 틀린 것 다시 보기(유령 복습). */
    private fun createV4(db: SQLiteDatabase) {
        for (sql in listOf(
            "ALTER TABLE cards ADD COLUMN stab REAL DEFAULT 0",
            "ALTER TABLE cards ADD COLUMN diff REAL DEFAULT 0",
            "ALTER TABLE attempt ADD COLUMN other TEXT DEFAULT ''",
        )) try { db.execSQL(sql) } catch (_: Exception) {}
        db.execSQL("CREATE TABLE IF NOT EXISTS ghost(key TEXT PRIMARY KEY, stage INTEGER, due INTEGER)")
    }

    /** day 이후의 기록(분석용). */
    fun attemptsSince(day: Long): List<com.nihongoroad.core.AttemptRow> {
        val out = ArrayList<com.nihongoroad.core.AttemptRow>()
        readableDatabase.rawQuery(
            "SELECT day, key, skill, ok, given, answer, slip, tested, other, src FROM attempt WHERE day >= ? AND qtype NOT IN ('SPEAK', 'AI') ORDER BY at",
            arrayOf(day.toString()),
        ).use { c ->
            while (c.moveToNext()) out += com.nihongoroad.core.AttemptRow(
                c.getLong(0), c.getString(1), c.getString(2) ?: "", c.getInt(3) == 1, c.getString(4) ?: "", c.getString(5) ?: "",
                c.getString(6) ?: "", c.getString(7) ?: "", c.getString(8) ?: "", c.getString(9) ?: "",
            )
        }
        return out
    }

    /** 다시 보기: 항목 → (단계, 다음 날짜). */
    fun ghosts(): MutableMap<String, Pair<Int, Long>> {
        val out = HashMap<String, Pair<Int, Long>>()
        readableDatabase.rawQuery("SELECT key, stage, due FROM ghost", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getInt(1) to c.getLong(2) }
        return out
    }

    fun setGhost(key: String, stage: Int, due: Long) {
        writableDatabase.insertWithOnConflict("ghost", null, ContentValues().apply { put("key", key); put("stage", stage); put("due", due) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteGhost(key: String) { writableDatabase.delete("ghost", "key = ?", arrayOf(key)) }

    /** 푼 문제 하나 기록. */
    fun addAttempt(a: Attempt) {
        writableDatabase.insert("attempt", null, ContentValues().apply {
            put("at", a.at); put("day", a.day); put("key", a.key); put("qtype", a.qtype); put("skill", a.skill)
            put("ok", if (a.ok) 1 else 0); put("given", a.given); put("answer", a.answer); put("slip", a.slip)
            put("note", a.note); put("tested", a.tested); put("ms", a.ms); put("src", a.src); put("other", a.other)
        })
    }

    /** day 이후에 이 까닭으로 틀린 횟수. */
    fun slipCount(slip: String, sinceDay: Long): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM attempt WHERE ok = 0 AND slip = ? AND day >= ?", arrayOf(slip, sinceDay.toString()))
            .use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun attemptCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM attempt", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    /** 종류별 전체 합계(레벨·배지 계산용). */
    fun totals(): Map<String, Int> {
        val out = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT kind, SUM(n) FROM daylog GROUP BY kind", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getInt(1) }
        return out
    }

    fun stars(): MutableMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        readableDatabase.rawQuery("SELECT key, at FROM star ORDER BY at DESC", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        return out
    }

    fun setStar(key: String, on: Boolean, at: Long) {
        if (on) writableDatabase.insertWithOnConflict("star", null, ContentValues().apply { put("key", key); put("at", at) }, SQLiteDatabase.CONFLICT_REPLACE)
        else writableDatabase.delete("star", "key = ?", arrayOf(key))
    }

    fun myWords(): List<com.nihongoroad.core.Vocab> {
        val out = ArrayList<com.nihongoroad.core.Vocab>()
        readableDatabase.rawQuery("SELECT id, w, r, ko, ex FROM myword ORDER BY at DESC", null).use { c ->
            while (c.moveToNext()) out += com.nihongoroad.core.Vocab(c.getString(0), c.getString(1), c.getString(2), c.getString(3), "", c.getString(4) ?: "")
        }
        return out
    }

    fun addMyWord(v: com.nihongoroad.core.Vocab, at: Long) {
        writableDatabase.insertWithOnConflict("myword", null, ContentValues().apply {
            put("id", v.id); put("w", v.w); put("r", v.r); put("ko", v.ko); put("ex", v.ex); put("at", at)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMyWord(id: String) {
        writableDatabase.delete("myword", "id = ?", arrayOf(id))
        writableDatabase.delete("cards", "key = ?", arrayOf(id))
        writableDatabase.delete("star", "key = ?", arrayOf(id))
    }

    /** 모의고사 기록: (날짜, 점수, 합격). 최근 것부터. */
    fun mocks(level: String): List<Triple<Long, Int, Boolean>> {
        val out = ArrayList<Triple<Long, Int, Boolean>>()
        readableDatabase.rawQuery("SELECT at, score, pass FROM mock WHERE level = ? ORDER BY at DESC LIMIT 5", arrayOf(level)).use { c ->
            while (c.moveToNext()) out += Triple(c.getLong(0), c.getInt(1), c.getInt(2) == 1)
        }
        return out
    }

    fun addMock(at: Long, level: String, score: Int, pass: Boolean, sections: String = "") {
        writableDatabase.insert("mock", null, ContentValues().apply { put("at", at); put("level", level); put("score", score); put("pass", if (pass) 1 else 0); put("sections", sections) })
    }

    fun mockPassedCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM mock WHERE pass = 1", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun loadCards(): MutableMap<String, Card> {
        val out = HashMap<String, Card>()
        readableDatabase.rawQuery("SELECT key, reps, lapses, ease, interval, due, last, stab, diff FROM cards", null).use { c ->
            while (c.moveToNext()) {
                val card = Card(c.getString(0), c.getInt(1), c.getInt(2), c.getDouble(3), c.getInt(4), c.getLong(5), c.getLong(6), c.getDouble(7), c.getDouble(8))
                out[card.key] = card
            }
        }
        return out
    }

    fun saveCard(card: Card, created: Long) {
        val v = ContentValues().apply {
            put("key", card.key); put("reps", card.reps); put("lapses", card.lapses); put("ease", card.ease)
            put("interval", card.interval); put("due", card.due); put("last", card.last); put("created", created)
            put("stab", card.stab); put("diff", card.diff)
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
            delete("mock", null, null)
            delete("attempt", null, null)
            delete("ghost", null, null)
        }
    }
}
