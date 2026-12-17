package io.github.lawilap.callguard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LogRow(val num: String, val ts: Long, val blocked: Boolean, val reason: String)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "callguard.db", null, 2) {
    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context) = inst ?: synchronized(this) { inst ?: Db(ctx.applicationContext).also { inst = it } }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE spam(num INTEGER PRIMARY KEY, n INTEGER NOT NULL, last TEXT NOT NULL, kind TEXT NOT NULL)")
        onUpgrade(db, 1, 2)
    }

    // Version 1 (CallGuard 0.1) had only the spam table.
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            db.execSQL("CREATE TABLE rules(pattern TEXT PRIMARY KEY, allow INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, num TEXT NOT NULL, ts INTEGER NOT NULL, blocked INTEGER NOT NULL, reason TEXT NOT NULL)")
        }
    }

    fun spam(num: String): SpamInfo? {
        if (num.length != 10) return null
        readableDatabase.rawQuery("SELECT n, last, kind FROM spam WHERE num = ?", arrayOf(num)).use {
            return if (it.moveToFirst()) SpamInfo(it.getInt(0), it.getString(1), it.getString(2)) else null
        }
    }

    fun spamCount(): Int =
        readableDatabase.rawQuery("SELECT count(*) FROM spam", null).use { it.moveToFirst(); it.getInt(0) }

    fun replaceSpam(rows: Map<Long, SpamInfo>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("spam", null, null)
            val st = db.compileStatement("INSERT INTO spam VALUES(?,?,?,?)")
            for ((num, s) in rows) {
                st.bindLong(1, num); st.bindLong(2, s.reports.toLong()); st.bindString(3, s.last); st.bindString(4, s.kind)
                st.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun rules(): List<Rule> =
        readableDatabase.rawQuery("SELECT pattern, allow FROM rules ORDER BY pattern", null).use {
            buildList { while (it.moveToNext()) add(Rule(it.getString(0), it.getInt(1) == 1)) }
        }

    fun setRule(pattern: String, allow: Boolean) {
        writableDatabase.insertWithOnConflict("rules", null, ContentValues().apply {
            put("pattern", pattern); put("allow", if (allow) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteRule(pattern: String) { writableDatabase.delete("rules", "pattern = ?", arrayOf(pattern)) }

    fun addLog(num: String, blocked: Boolean, reason: String) {
        writableDatabase.insert("log", null, ContentValues().apply {
            put("num", num); put("ts", System.currentTimeMillis()); put("blocked", if (blocked) 1 else 0)
            put("reason", reason)
        })
    }

    fun logs(): List<LogRow> =
        readableDatabase.rawQuery("SELECT num, ts, blocked, reason FROM log ORDER BY id DESC LIMIT 300", null).use {
            buildList { while (it.moveToNext()) add(LogRow(it.getString(0), it.getLong(1), it.getInt(2) == 1, it.getString(3))) }
        }

    fun clearLog() { writableDatabase.delete("log", null, null) }
}

fun prefs(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)!!

fun loadConfig(ctx: Context) = prefs(ctx).run {
    Config(
        getBoolean("blockSpam", true), getInt("threshold", 2), getBoolean("stir", true),
        getBoolean("hidden", false), getBoolean("neighbor", false), getString("myNumber", "")!!,
        getBoolean("silence", false),
    )
}

fun saveConfig(ctx: Context, c: Config) = prefs(ctx).edit()
    .putBoolean("blockSpam", c.blockSpam).putInt("threshold", c.threshold).putBoolean("stir", c.blockStirFailed)
    .putBoolean("hidden", c.blockHidden).putBoolean("neighbor", c.blockNeighbor).putString("myNumber", c.myNumber)
    .putBoolean("silence", c.silence).apply()
