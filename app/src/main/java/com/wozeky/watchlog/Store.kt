package com.wozeky.watchlog

import android.content.Context
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.util.UUID

enum class Mode(val label: String, val instructions: String) {
    WATCHED("İzledim", "Log ekranında Medium → Watched seç. İzlemeyi oynayıp bitirme olarak işaretleme."),
    COMPLETED("Oynayıp bitirdim", "Log ekranında Played / Completed seç. Medium alanını bilmiyorsan boş bırak.")
}
enum class State(val label: String) {
    PENDING("Bekliyor"), DONE("Aktarıldı"), FAILED("Başarısız"), ALREADY("Zaten kayıtlı")
}
data class Entry(
    val id: String, val title: String, val query: String, val mode: Mode, val state: State,
    val slug: String = "", val rev: Long = 1L, val actor: String, val dirty: Boolean = true
) {
    fun toJson(): String = JSONObject().put("id",id).put("title",title).put("query",query)
        .put("mode",mode.name).put("state",state.name).put("slug",slug)
        .put("rev",rev).put("actor",actor).toString()
    companion object {
        fun parse(raw: String): Entry? = runCatching {
            val j = JSONObject(raw)
            val id = UUID.fromString(j.getString("id")).toString()
            val title = j.getString("title")
            val query = j.getString("query")
            val slug = j.optString("slug")
            val rev = j.getLong("rev")
            val actor = UUID.fromString(j.getString("actor")).toString()
            require(title.length in 1..250 && query.length in 1..250 && rev in 1..1_000_000_000)
            require(Match.id(title) == id)
            require(slug.isEmpty() || Match.slug("https://backloggd.com/games/$slug/") == slug)
            Entry(id,title,query,Mode.valueOf(j.getString("mode")),State.valueOf(j.getString("state")),slug,rev,actor,false)
        }.getOrNull()
    }
}
data class AddResult(val added: Int, val duplicate: Int, val invalid: Int)
class Store private constructor(context: Context) : SQLiteOpenHelper(context, "watchlog.db", null, 1) {
    private val prefs = context.getSharedPreferences("identity", Context.MODE_PRIVATE)
    val actor: String = prefs.getString("actor", null) ?: UUID.randomUUID().toString().also {
        check(prefs.edit().putString("actor",it).commit())
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY,title TEXT NOT NULL,query TEXT NOT NULL,mode TEXT NOT NULL,state TEXT NOT NULL,slug TEXT NOT NULL,rev INTEGER NOT NULL,actor TEXT NOT NULL,dirty INTEGER NOT NULL,created INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { error("Unsupported database migration") }
    private fun Cursor.entry() = Entry(getString(0),getString(1),getString(2),Mode.valueOf(getString(3)),State.valueOf(getString(4)),getString(5),getLong(6),getString(7),getInt(8)!=0)
    private fun values(e: Entry) = ContentValues().apply {
        put("id",e.id); put("title",e.title); put("query",e.query); put("mode",e.mode.name)
        put("state",e.state.name); put("slug",e.slug); put("rev",e.rev); put("actor",e.actor); put("dirty",if(e.dirty) 1 else 0)
    }
    private val cols = arrayOf("id","title","query","mode","state","slug","rev","actor","dirty")
    @Synchronized fun list(): List<Entry> = readableDatabase.query("entries",cols,null,null,null,null,"created DESC").use { c ->
        buildList { while(c.moveToNext()) add(c.entry()) }
    }
    @Synchronized fun get(id: String): Entry? = readableDatabase.query("entries",cols,"id=?",arrayOf(id),null,null,null).use { if(it.moveToFirst()) it.entry() else null }
    @Synchronized fun addBatch(raw: String, mode: Mode): AddResult {
        val titles = raw.split(Regex("[;,\\r\\n]+")).map { it.trim() }.filter { it.isNotBlank() }
        var added = 0; var duplicate = 0; var invalid = 0
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (title in titles) {
                if (title.length > 250 || Match.normalize(title).isBlank()) { invalid++; continue }
                val id = Match.id(title)
                val query = Match.exactTitle(title) ?: title
                val exists = get(id) != null || list().any { Match.key(it.query) == Match.key(query) }
                if (exists) { duplicate++; continue }
                val e = Entry(id,title,query,mode,State.PENDING,actor=actor)
                db.insertOrThrow("entries",null,values(e).apply { put("created",System.currentTimeMillis()) })
                added++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return AddResult(added,duplicate,invalid)
    }
    @Synchronized fun change(id: String, query: String? = null, slug: String? = null, state: State? = null, mode: Mode? = null): Boolean {
        val old = get(id) ?: return false
        val e = old.copy(query=query ?: old.query,slug=slug ?: old.slug,state=state ?: old.state,
            mode=mode ?: old.mode,rev=old.rev+1,actor=actor,dirty=true)
        if (e.query.length !in 1..250) return false
        if (e.slug.isNotEmpty() && Match.slug("https://backloggd.com/games/${e.slug}/") != e.slug) return false
        if (list().any { it.id != id && (slug != null && e.slug.isNotEmpty() && it.slug == e.slug || query != null && Match.key(it.query)==Match.key(e.query)) }) return false
        writableDatabase.update("entries",values(e),"id=?",arrayOf(id))
        return true
    }
    @Synchronized fun merge(e: Entry): Boolean {
        val old = get(e.id)
        if (old != null && (old.rev > e.rev || old.rev == e.rev && old.actor >= e.actor)) return false
        if (old == null) writableDatabase.insertOrThrow("entries",null,values(e).apply { put("created",System.currentTimeMillis()) })
        else writableDatabase.update("entries",values(e),"id=?",arrayOf(e.id))
        return true
    }
    @Synchronized fun restore(records: List<Entry>): Int {
        val db=writableDatabase
        db.beginTransaction()
        var imported=0
        try {
            for(e in records) if(merge(e.copy(dirty=true))) imported++
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return imported
    }
    @Synchronized fun sent(e: Entry) {
        val v = ContentValues().apply { put("dirty",0) }
        writableDatabase.update("entries",v,"id=? AND rev=? AND actor=?",arrayOf(e.id,e.rev.toString(),e.actor))
    }
    companion object {
        @Volatile private var instance: Store? = null
        fun of(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}
