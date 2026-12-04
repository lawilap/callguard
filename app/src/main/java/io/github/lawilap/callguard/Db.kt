package io.github.lawilap.callguard

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "callguard.db", null, 1) {
    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context) = inst ?: synchronized(this) { inst ?: Db(ctx.applicationContext).also { inst = it } }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE spam(num INTEGER PRIMARY KEY, n INTEGER NOT NULL, last TEXT NOT NULL, kind TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}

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
}

fun prefs(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)!!
