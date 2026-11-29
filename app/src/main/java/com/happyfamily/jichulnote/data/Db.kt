package com.happyfamily.jichulnote.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow

data class Tx(
    val id: Long, val ts: Long, val amount: Long, val type: String, val merchant: String?, val category: String?,
    val method: String?, val memo: String?, val status: String, val askReason: String?, val suggest: String?,
    val mergeState: String, val mergeWith: Long?, val manual: Boolean, val pg: Boolean,
) {
    val isOut get() = type == "OUT"
    val signed get() = when (type) { "OUT" -> -amount; else -> amount }
}

data class Raw(
    val id: Long, val kind: String, val sender: String, val senderName: String?, val body: String, val ts: Long,
    val txId: Long?, val state: String, val note: String?,
) { val sourceKey get() = "${kind.lowercase()}:$sender" }

data class Sender(
    val key: String, val kind: String, val label: String?, val state: String, val total: Int, val hits: Int,
    val sample: String?, val asked: Boolean,
)

data class Rule(
    val id: Long, val keyword: String, val label: String, val minAmt: Long, val maxAmt: Long, val category: String,
    val merchant: String?, val mode: String, val origin: String, val createdAt: Long, val hits: Int,
)

data class MRule(val id: Long, val combo: String, val label: String, val mode: String, val createdAt: Long, val hits: Int)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "jichul.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE raw(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, sender TEXT NOT NULL,
            senderName TEXT, body TEXT NOT NULL, ts INTEGER NOT NULL, hash TEXT UNIQUE, txId INTEGER, state TEXT NOT NULL, note TEXT)""")
        db.execSQL("CREATE INDEX raw_tx ON raw(txId)")
        db.execSQL("CREATE INDEX raw_state ON raw(state)")
        db.execSQL("""CREATE TABLE tx(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, amount INTEGER NOT NULL, type TEXT NOT NULL,
            merchant TEXT, category TEXT, method TEXT, memo TEXT, status TEXT NOT NULL, askReason TEXT, suggest TEXT,
            mergeState TEXT NOT NULL DEFAULT 'NONE', mergeWith INTEGER, manual INTEGER NOT NULL DEFAULT 0, pg INTEGER NOT NULL DEFAULT 0,
            createdAt INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX tx_ts ON tx(ts)")
        db.execSQL("""CREATE TABLE sender(key TEXT PRIMARY KEY, kind TEXT NOT NULL, label TEXT, state TEXT NOT NULL,
            total INTEGER NOT NULL DEFAULT 0, hits INTEGER NOT NULL DEFAULT 0, sample TEXT, asked INTEGER NOT NULL DEFAULT 0)""")
        db.execSQL("""CREATE TABLE rule(id INTEGER PRIMARY KEY AUTOINCREMENT, keyword TEXT NOT NULL, label TEXT NOT NULL,
            minAmt INTEGER NOT NULL DEFAULT -1, maxAmt INTEGER NOT NULL DEFAULT -1, category TEXT NOT NULL, merchant TEXT,
            mode TEXT NOT NULL, origin TEXT NOT NULL, createdAt INTEGER NOT NULL, hits INTEGER NOT NULL DEFAULT 0)""")
        db.execSQL("""CREATE TABLE mrule(id INTEGER PRIMARY KEY AUTOINCREMENT, combo TEXT UNIQUE NOT NULL, label TEXT NOT NULL,
            mode TEXT NOT NULL, createdAt INTEGER NOT NULL, hits INTEGER NOT NULL DEFAULT 0)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) { inst ?: Db(ctx.applicationContext).also { inst = it } }
        /** 데이터가 바뀔 때마다 증가 → 화면이 다시 읽는다 */
        val version = MutableStateFlow(0L)
        fun bump() { version.value = version.value + 1 }
        /** 테스트용: 새 DB로 시작 */
        fun resetForTest(ctx: Context) { inst?.close(); inst = null; ctx.deleteDatabase("jichul.db") }
    }

    private val w get() = writableDatabase
    private val r get() = readableDatabase

    // ---------- 공통 ----------
    private fun Cursor.str(c: String): String? = getColumnIndex(c).let { if (isNull(it)) null else getString(it) }
    private fun Cursor.lng(c: String): Long = getLong(getColumnIndexOrThrow(c))
    private fun Cursor.lngN(c: String): Long? = getColumnIndex(c).let { if (isNull(it)) null else getLong(it) }
    private fun Cursor.int(c: String): Int = getInt(getColumnIndexOrThrow(c))

    private fun <T> query(sql: String, args: Array<String> = emptyArray(), map: (Cursor) -> T): List<T> =
        r.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(map(c)) } }

    private fun txOf(c: Cursor) = Tx(
        c.lng("id"), c.lng("ts"), c.lng("amount"), c.str("type")!!, c.str("merchant"), c.str("category"), c.str("method"),
        c.str("memo"), c.str("status")!!, c.str("askReason"), c.str("suggest"), c.str("mergeState")!!, c.lngN("mergeWith"),
        c.int("manual") == 1, c.int("pg") == 1,
    )

    private fun rawOf(c: Cursor) = Raw(
        c.lng("id"), c.str("kind")!!, c.str("sender")!!, c.str("senderName"), c.str("body")!!, c.lng("ts"), c.lngN("txId"),
        c.str("state")!!, c.str("note"),
    )

    private fun senderOf(c: Cursor) = Sender(
        c.str("key")!!, c.str("kind")!!, c.str("label"), c.str("state")!!, c.int("total"), c.int("hits"), c.str("sample"), c.int("asked") == 1,
    )

    private fun ruleOf(c: Cursor) = Rule(
        c.lng("id"), c.str("keyword")!!, c.str("label")!!, c.lng("minAmt"), c.lng("maxAmt"), c.str("category")!!, c.str("merchant"),
        c.str("mode")!!, c.str("origin")!!, c.lng("createdAt"), c.int("hits"),
    )

    private fun mruleOf(c: Cursor) = MRule(c.lng("id"), c.str("combo")!!, c.str("label")!!, c.str("mode")!!, c.lng("createdAt"), c.int("hits"))

    fun <T> tx(block: () -> T): T {
        val d = w; d.beginTransaction()
        try { val v = block(); d.setTransactionSuccessful(); return v } finally { d.endTransaction() }
    }

    // ---------- raw ----------
    /** 같은 내용이 이미 있으면 null */
    fun insertRaw(kind: String, sender: String, senderName: String?, body: String, ts: Long, hash: String, state: String): Long? {
        val cv = ContentValues().apply {
            put("kind", kind); put("sender", sender); put("senderName", senderName); put("body", body); put("ts", ts)
            put("hash", hash); put("state", state)
        }
        val id = w.insertWithOnConflict("raw", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        return if (id == -1L) null else id
    }

    fun setRaw(id: Long, txId: Long?, state: String, note: String? = null) {
        w.update("raw", ContentValues().apply { put("txId", txId); put("state", state); put("note", note) }, "id=?", arrayOf("$id"))
    }

    fun raw(id: Long) = query("SELECT * FROM raw WHERE id=?", arrayOf("$id"), ::rawOf).firstOrNull()
    fun rawsOfTx(txId: Long) = query("SELECT * FROM raw WHERE txId=? ORDER BY ts", arrayOf("$txId"), ::rawOf)
    fun rawsByState(state: String) = query("SELECT * FROM raw WHERE state=? ORDER BY ts DESC", arrayOf(state), ::rawOf)
    fun rawsOfSender(kind: String, sender: String, state: String) =
        query("SELECT * FROM raw WHERE kind=? AND sender=? AND state=? ORDER BY ts", arrayOf(kind, sender, state), ::rawOf)

    // ---------- tx ----------
    fun insertTx(t: Tx): Long = w.insert("tx", null, txCv(t).apply { put("createdAt", System.currentTimeMillis()) })

    fun updateTx(t: Tx) { w.update("tx", txCv(t), "id=?", arrayOf("${t.id}")) }

    private fun txCv(t: Tx) = ContentValues().apply {
        put("ts", t.ts); put("amount", t.amount); put("type", t.type); put("merchant", t.merchant); put("category", t.category)
        put("method", t.method); put("memo", t.memo); put("status", t.status); put("askReason", t.askReason); put("suggest", t.suggest)
        put("mergeState", t.mergeState); put("mergeWith", t.mergeWith); put("manual", if (t.manual) 1 else 0); put("pg", if (t.pg) 1 else 0)
    }

    fun deleteTx(id: Long) { w.delete("tx", "id=?", arrayOf("$id")) }

    fun insertTxWithId(t: Tx) {
        w.insertWithOnConflict("tx", null, txCv(t).apply { put("id", t.id); put("createdAt", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun txById(id: Long) = query("SELECT * FROM tx WHERE id=?", arrayOf("$id"), ::txOf).firstOrNull()

    fun txBetween(from: Long, to: Long) = query("SELECT * FROM tx WHERE ts>=? AND ts<? ORDER BY ts DESC", arrayOf("$from", "$to"), ::txOf)

    fun recentTx(limit: Int) = query("SELECT * FROM tx WHERE mergeWith IS NULL ORDER BY ts DESC LIMIT $limit", map = ::txOf)

    fun allTx() = query("SELECT * FROM tx ORDER BY ts", map = ::txOf)

    fun askTx() = query("SELECT * FROM tx WHERE status='ASK' AND mergeWith IS NULL ORDER BY ts DESC", map = ::txOf)

    fun pendingMerges() = query("SELECT * FROM tx WHERE mergeWith IS NOT NULL ORDER BY ts DESC", map = ::txOf)

    fun mergedTx(state: String) = query("SELECT * FROM tx WHERE mergeState=? ORDER BY ts DESC", arrayOf(state), ::txOf)

    fun nearTx(type: String, amount: Long, from: Long, to: Long, exclude: Long) =
        query("SELECT * FROM tx WHERE type=? AND amount=? AND ts>=? AND ts<=? AND id<>? AND mergeWith IS NULL AND manual=0 ORDER BY ts",
            arrayOf(type, "$amount", "$from", "$to", "$exclude"), ::txOf)

    fun moveRaws(fromTx: Long, toTx: Long) { w.update("raw", ContentValues().apply { put("txId", toTx) }, "txId=?", arrayOf("$fromTx")) }
    fun moveRaw(rawId: Long, toTx: Long) { w.update("raw", ContentValues().apply { put("txId", toTx) }, "id=?", arrayOf("$rawId")) }

    fun clearMergeWith(target: Long) { w.execSQL("UPDATE tx SET mergeWith=NULL WHERE mergeWith=?", arrayOf(target)) }

    // ---------- sender ----------
    fun sender(key: String) = query("SELECT * FROM sender WHERE key=?", arrayOf(key), ::senderOf).firstOrNull()
    fun senders(kind: String) = query("SELECT * FROM sender WHERE kind=? ORDER BY hits DESC, total DESC", arrayOf(kind), ::senderOf)
    fun askSenders() = query("SELECT * FROM sender WHERE state='UNSURE' AND asked=1 ORDER BY hits DESC", map = ::senderOf)

    fun upsertSender(s: Sender) {
        w.insertWithOnConflict("sender", null, ContentValues().apply {
            put("key", s.key); put("kind", s.kind); put("label", s.label); put("state", s.state); put("total", s.total)
            put("hits", s.hits); put("sample", s.sample); put("asked", if (s.asked) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun setSenderState(key: String, state: String) {
        w.update("sender", ContentValues().apply { put("state", state); put("asked", 0) }, "key=?", arrayOf(key))
    }

    // ---------- rule ----------
    fun rules() = query("SELECT * FROM rule ORDER BY createdAt DESC", map = ::ruleOf)
    fun addRule(keyword: String, label: String, minAmt: Long, maxAmt: Long, category: String, merchant: String?, mode: String, origin: String): Long {
        w.delete("rule", "keyword=? AND minAmt=? AND maxAmt=? AND mode=?", arrayOf(keyword, "$minAmt", "$maxAmt", mode))
        return w.insert("rule", null, ContentValues().apply {
            put("keyword", keyword); put("label", label); put("minAmt", minAmt); put("maxAmt", maxAmt); put("category", category)
            put("merchant", merchant); put("mode", mode); put("origin", origin); put("createdAt", System.currentTimeMillis())
        })
    }
    fun countMerchant(name: String): Int = r.rawQuery("SELECT COUNT(*) FROM tx WHERE merchant=?", arrayOf(name)).use { it.moveToFirst(); it.getInt(0) }
    fun renameMerchantAll(old: String, new: String) { w.execSQL("UPDATE tx SET merchant=? WHERE merchant=?", arrayOf(new, old)) }
    fun setRuleMerchant(id: Long, merchant: String?, label: String) {
        w.update("rule", ContentValues().apply { put("merchant", merchant); put("label", label) }, "id=?", arrayOf("$id"))
    }
    fun deleteRule(id: Long) { w.delete("rule", "id=?", arrayOf("$id")) }
    fun setRuleCategory(id: Long, category: String) { w.update("rule", ContentValues().apply { put("category", category) }, "id=?", arrayOf("$id")) }
    fun hitRule(id: Long) { w.execSQL("UPDATE rule SET hits=hits+1 WHERE id=?", arrayOf(id)) }

    // ---------- merge rule ----------
    fun mrules() = query("SELECT * FROM mrule ORDER BY createdAt DESC", map = ::mruleOf)
    fun mrule(combo: String) = query("SELECT * FROM mrule WHERE combo=?", arrayOf(combo), ::mruleOf).firstOrNull()
    fun setMRule(combo: String, label: String, mode: String) {
        val ex = mrule(combo)
        if (ex == null) w.insert("mrule", null, ContentValues().apply {
            put("combo", combo); put("label", label); put("mode", mode); put("createdAt", System.currentTimeMillis())
        }) else w.update("mrule", ContentValues().apply { put("mode", mode) }, "id=?", arrayOf("${ex.id}"))
    }
    fun hitMRule(combo: String) { w.execSQL("UPDATE mrule SET hits=hits+1 WHERE combo=?", arrayOf(combo)) }
    fun deleteMRule(id: Long) { w.delete("mrule", "id=?", arrayOf("$id")) }
}
