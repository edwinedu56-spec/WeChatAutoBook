package com.example.wechatautobook.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.wechatautobook.model.BillRecord
import java.util.Calendar

class BillDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "wechat_autobook.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_BILLS = "bills"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_BILLS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                amount REAL NOT NULL,
                merchant TEXT NOT NULL,
                category TEXT NOT NULL,
                raw_text TEXT NOT NULL,
                source TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_BILLS")
        onCreate(db)
    }

    fun insertBill(record: BillRecord): Long {
        val values = ContentValues().apply {
            put("amount", record.amount)
            put("merchant", record.merchant)
            put("category", record.category)
            put("raw_text", record.rawText)
            put("source", record.source)
            put("timestamp", record.timestamp)
        }
        return writableDatabase.insert(TABLE_BILLS, null, values)
    }

    fun getAllBills(): List<BillRecord> {
        val list = mutableListOf<BillRecord>()
        val cursor = readableDatabase.query(
            TABLE_BILLS,
            null,
            null,
            null,
            null,
            null,
            "timestamp DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    BillRecord(
                        id = it.getLong(it.getColumnIndexOrThrow("id")),
                        amount = it.getDouble(it.getColumnIndexOrThrow("amount")),
                        merchant = it.getString(it.getColumnIndexOrThrow("merchant")),
                        category = it.getString(it.getColumnIndexOrThrow("category")),
                        rawText = it.getString(it.getColumnIndexOrThrow("raw_text")),
                        source = it.getString(it.getColumnIndexOrThrow("source")),
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }
        return list
    }

    fun deleteBill(id: Long) {
        writableDatabase.delete(TABLE_BILLS, "id = ?", arrayOf(id.toString()))
    }

    fun isDuplicateRecent(amount: Double, merchant: String, nowMs: Long): Boolean {
        val windowStart = nowMs - 10_000L
        val cursor = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_BILLS WHERE amount = ? AND merchant = ? AND timestamp >= ?",
            arrayOf(amount.toString(), merchant, windowStart.toString())
        )
        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0) > 0
            }
        }
        return false
    }

    fun getMonthTotal(): Double {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return sumSince(cal.timeInMillis)
    }

    fun getTodayTotal(): Double {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return sumSince(cal.timeInMillis)
    }

    private fun sumSince(startMs: Long): Double {
        val cursor = readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(amount), 0.0) FROM $TABLE_BILLS WHERE timestamp >= ?",
            arrayOf(startMs.toString())
        )
        cursor.use {
            if (it.moveToFirst()) {
                return it.getDouble(0)
            }
        }
        return 0.0
    }
}
