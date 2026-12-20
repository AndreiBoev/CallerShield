package com.example.callershieldapp

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import org.json.JSONObject

internal data class PendingMissedCall(val id: Long, val number: String, val fromScreening: Boolean)

internal data class MissedNumber(
    val key: String,
    val number: String,
    val count: Long,
    val latestId: Long,
    val latestAtMs: Long
)

internal data class CallHistoryEntry(
    val id: Long,
    val number: String,
    val startedAtMs: Long,
    val outcome: CallOutcome,
    val contactName: String?
)

/** Состояние вызова и запись о пропуске сохраняются одной транзакцией. */
internal class MissedCallStore(context: Context) : SQLiteOpenHelper(context, "missed_calls.db", null, 3) {
    companion object {
        private const val HISTORY_LIMIT = 100
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE call_lifecycle (id INTEGER PRIMARY KEY, state TEXT NOT NULL)")
        db.execSQL(
            """CREATE TABLE missed_call (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                phone_key TEXT NOT NULL,
                number TEXT NOT NULL,
                ended_at INTEGER NOT NULL,
                pending INTEGER NOT NULL,
                from_screening INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX missed_by_number ON missed_call(phone_key, id)")
        createHistoryTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createHistoryTable(db)
            // Старая версия хранила только непросмотренные пропущенные и время их окончания.
            db.execSQL(
                """INSERT INTO call_history (number, started_at, outcome)
                   SELECT number, ended_at, 'MISSED'
                   FROM (SELECT id, number, ended_at FROM missed_call WHERE pending = 0
                         ORDER BY ended_at DESC, id DESC LIMIT ?)
                   ORDER BY ended_at, id""",
                arrayOf(HISTORY_LIMIT)
            )
        } else if (oldVersion < 3) {
            db.execSQL("ALTER TABLE call_history ADD COLUMN contact_name TEXT")
            db.execSQL("ALTER TABLE call_history ADD COLUMN event_token TEXT")
            createHistoryTokenIndex(db)
            db.execSQL("UPDATE call_history SET outcome = 'UNKNOWN' WHERE outcome = 'RINGING'")
        }
    }

    private fun createHistoryTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE call_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                number TEXT,
                started_at INTEGER NOT NULL,
                outcome TEXT NOT NULL,
                contact_name TEXT,
                event_token TEXT
            )"""
        )
        createHistoryTokenIndex(db)
    }

    private fun createHistoryTokenIndex(db: SQLiteDatabase) {
        db.execSQL("CREATE UNIQUE INDEX history_by_token ON call_history(event_token)")
    }

    fun readLifecycle(): CallLifecycle {
        val json = readableDatabase.rawQuery("SELECT state FROM call_lifecycle WHERE id = 1", null)
            .use { if (it.moveToFirst()) JSONObject(it.getString(0)) else return CallLifecycle() }
        val call = json.optJSONObject("call")?.let {
            RingingCall(
                it.getString("number"),
                if (it.isNull("created")) null else it.getLong("created"),
                CallVisibility.valueOf(it.getString("visibility")),
                HistoryAccess.valueOf(it.optString("historyAccess", HistoryAccess.NON_CONTACTS_ONLY.name))
            )
        }
        return CallLifecycle(
            call, json.optBoolean("ringing"), json.optBoolean("offhook"),
            json.optBoolean("ambiguous"), json.optLong("started"), json.optLong("lastEnd"),
            if (json.isNull("line")) null else json.getInt("line"),
            if (json.isNull("historyToken")) null else json.getString("historyToken")
        )
    }

    private fun CallLifecycle.toJson(): String = JSONObject().apply {
        put("ringing", ringing)
        put("offhook", offhook)
        put("ambiguous", ambiguous)
        put("started", startedAtMs)
        put("lastEnd", lastEndAtMs)
        put("line", ringingLine ?: JSONObject.NULL)
        put("historyToken", historyToken ?: JSONObject.NULL)
        call?.let {
            put("call", JSONObject().apply {
                put("number", it.number)
                put("created", it.createdAtMs ?: JSONObject.NULL)
                put("visibility", it.visibility.name)
                put("historyAccess", it.historyAccess.name)
            })
        }
    }.toString()

    fun saveLifecycle(
        state: CallLifecycle,
        missed: RingingCall?,
        key: String?
    ) = writableDatabase.transaction {
        execSQL("INSERT OR REPLACE INTO call_lifecycle VALUES (1, ?)", arrayOf(state.toJson()))
        if (missed != null && key != null) {
            insertOrThrow("missed_call", null, ContentValues().apply {
                put("phone_key", key)
                put("number", missed.number)
                put("ended_at", state.lastEndAtMs)
                put("pending", if (missed.visibility == CallVisibility.CHECK_CONTACTS) 1 else 0)
                put("from_screening", if (missed.createdAtMs == null) 0 else 1)
            })
        }
    }

    fun updateHistoryOutcome(token: String, outcome: CallOutcome): Boolean {
        if (outcome == CallOutcome.RINGING) {
            return readableDatabase.rawQuery("SELECT 1 FROM call_history WHERE event_token = ?", arrayOf(token))
                .use { it.moveToFirst() }
        }
        val values = ContentValues().apply { put("outcome", outcome.name) }
        val where = if (outcome == CallOutcome.UNKNOWN) "event_token = ? AND outcome = 'RINGING'" else "event_token = ?"
        return writableDatabase.update("call_history", values, where, arrayOf(token)) > 0
    }

    fun addHistory(token: String, number: String, startedAtMs: Long, outcome: CallOutcome, contactName: String?) {
        writableDatabase.transaction {
            insertWithOnConflict("call_history", null, ContentValues().apply {
                put("number", number)
                put("started_at", startedAtMs)
                put("outcome", outcome.name)
                put("contact_name", contactName)
                put("event_token", token)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            execSQL(
                """DELETE FROM call_history WHERE id IN
                   (SELECT id FROM call_history WHERE number IS NOT NULL
                    ORDER BY started_at DESC, id DESC LIMIT -1 OFFSET ?)""",
                arrayOf(HISTORY_LIMIT)
            )
        }
    }

    fun callHistory(): List<CallHistoryEntry> = readableDatabase.rawQuery(
        """SELECT id, number, started_at, outcome, contact_name FROM call_history WHERE number IS NOT NULL
           ORDER BY started_at DESC, id DESC LIMIT ?""",
        arrayOf(HISTORY_LIMIT.toString())
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(CallHistoryEntry(
                    cursor.getLong(0), cursor.getString(1), cursor.getLong(2),
                    CallOutcome.valueOf(cursor.getString(3)), cursor.getString(4)
                ))
            }
        }
    }

    fun pendingCalls(): List<PendingMissedCall> =
        readableDatabase.rawQuery("SELECT id, number, from_screening FROM missed_call WHERE pending = 1", null)
            .use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(PendingMissedCall(cursor.getLong(0), cursor.getString(1), cursor.getInt(2) != 0))
                    }
                }
            }

    fun resolvePending(id: Long, allowed: Boolean) {
        val args = arrayOf(id.toString())
        writableDatabase.transaction {
            if (allowed) {
                // Номер записи для смахивания выдаётся только после допуска к публикации.
                execSQL(
                    """INSERT INTO missed_call (phone_key, number, ended_at, pending, from_screening)
                       SELECT phone_key, number, ended_at, 0, from_screening
                       FROM missed_call WHERE id = ? AND pending = 1""",
                    args
                )
            }
            delete("missed_call", "id = ? AND pending = 1", args)
        }
    }

    fun missedNumbers(): List<MissedNumber> = readableDatabase.rawQuery(
        """SELECT latest.phone_key, latest.number, grouped.total, latest.id, grouped.latest_at
            FROM (SELECT MAX(id) AS latest_id, COUNT(*) AS total, MAX(ended_at) AS latest_at FROM missed_call
                  WHERE pending = 0 GROUP BY phone_key) AS grouped
            JOIN missed_call AS latest ON latest.id = grouped.latest_id
            ORDER BY grouped.latest_at DESC, latest.id DESC""",
        null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(MissedNumber(
                    cursor.getString(0), cursor.getString(1), cursor.getLong(2),
                    cursor.getLong(3), cursor.getLong(4)
                ))
            }
        }
    }

    fun dismiss(key: String, throughId: Long) {
        writableDatabase.delete(
            "missed_call", "phone_key = ? AND id <= ? AND pending = 0",
            arrayOf(key, throughId.toString())
        )
    }
}
