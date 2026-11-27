package com.wozeky.watchlog

import android.content.Context
import android.content.Intent
import androidx.work.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class CatalogGame(val title: String, val description: String, val slug: String)

/** Public Wikidata Action API. P5794 is the IGDB game identifier; Backloggd uses IGDB data.
 * No Backloggd cookies, account identifiers or write requests are ever sent. */
object CatalogApi {
    private const val BASE = "https://www.wikidata.org/w/api.php"
    fun url(params: Map<String,String>): String = BASE + "?" + params.entries.joinToString("&") {
        URLEncoder.encode(it.key,"UTF-8") + "=" + URLEncoder.encode(it.value,"UTF-8")
    }
    private fun request(params: Map<String,String>): JSONObject {
        val conn=URL(url(params)).openConnection() as HttpsURLConnection
        try {
            conn.requestMethod="GET"
            conn.instanceFollowRedirects=false
            conn.connectTimeout=12_000; conn.readTimeout=15_000
            conn.setRequestProperty("User-Agent","WatchLog/1.2.0 (https://github.com/wozeky/WatchLog)")
            conn.setRequestProperty("Accept","application/json")
            val status=conn.responseCode
            if(status!=200) error("Catalogue HTTP $status")
            val body=conn.inputStream.use { input ->
                val output=ByteArrayOutputStream()
                val bytes=ByteArray(8192)
                while(true) {
                    val n=input.read(bytes)
                    if(n<0) break
                    require(output.size()+n<=3_000_000)
                    output.write(bytes,0,n)
                }
                String(output.toByteArray(),Charsets.UTF_8)
            }
            val result=JSONObject(body)
            require(!result.has("error"))
            return result
        } finally { conn.disconnect() }
    }
    fun lookup(title: String): List<CatalogGame> {
        val q=title.trim().take(250)
        if(q.isBlank()) return emptyList()
        val results=request(linkedMapOf("action" to "wbsearchentities","search" to q,
            "language" to "en","format" to "json","type" to "item","limit" to "8"))
        val entries=results.optJSONArray("search") ?: return emptyList()
        val items=(0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
            .filter { it.optString("id").matches(Regex("Q[1-9][0-9]{0,15}")) }
        if(items.isEmpty()) return emptyList()
        val entities=request(linkedMapOf("action" to "wbgetentities","ids" to items.joinToString("|") { it.getString("id") },
            "props" to "claims","format" to "json")).optJSONObject("entities") ?: return emptyList()
        return candidates(items,entities)
    }
    // Only a single exact (or locally known alias) result may be preselected. Editions are never guessed.
    fun exactCandidate(query: String, games: List<CatalogGame>): CatalogGame? =
        games.singleOrNull()?.takeIf { Match.key(query)==Match.key(it.title) }
    fun candidates(items: List<JSONObject>, entities: JSONObject): List<CatalogGame> {
        return items.flatMap { item ->
            val entity=entities.optJSONObject(item.optString("id"))
            val claims=entity?.optJSONObject("claims")?.optJSONArray("P5794") ?: JSONArray()
            val title=item.optString("label").trim().take(250)
            val description=item.optString("description").take(180)
            (0 until claims.length()).mapNotNull { i ->
                val claim=claims.optJSONObject(i) ?: return@mapNotNull null
                if(claim.optString("rank")=="deprecated") return@mapNotNull null
                val slug=claim.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value").orEmpty()
                if(title.isBlank() || Match.slug("https://backloggd.com/games/$slug/")!=slug) null
                else CatalogGame(title,description,slug)
            }
        }.distinctBy { it.slug }.take(8)
    }
}

object Catalog {
    private const val CACHE="catalog_v1"
    private const val UNIQUE="catalog-match"
    private fun prefs(c: Context)=c.getSharedPreferences(CACHE,Context.MODE_PRIVATE)
    fun enabled(c: Context)=prefs(c).getBoolean("enabled",false)
    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("enabled",on).apply()
        if(on) schedule(c) else WorkManager.getInstance(c).cancelUniqueWork(UNIQUE)
    }
    private fun key(q: String)="result_"+Match.id(q)
    private fun record(c: Context,q: String): JSONObject? = runCatching {
        JSONObject(prefs(c).getString(key(q),null) ?: return null)
    }.getOrNull()
    fun fresh(c: Context,q: String): Boolean {
        val r=record(c,q) ?: return false
        val age=System.currentTimeMillis()-r.optLong("time")
        return age in 0L..(if((r.optJSONArray("items")?.length() ?: 0)>0) 604800000L else 86400000L)
    }
    fun games(c: Context,q: String): List<CatalogGame> {
        if(!enabled(c)) return emptyList()
        val items=record(c,q)?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val j=items.optJSONObject(i) ?: return@mapNotNull null
            val slug=j.optString("slug")
            if(Match.slug("https://backloggd.com/games/$slug/")!=slug) null
            else CatalogGame(j.optString("title"),j.optString("description"),slug)
        }
    }
    fun put(c: Context,q: String,games: List<CatalogGame>) {
        val items=JSONArray()
        games.forEach { items.put(JSONObject().put("title",it.title).put("description",it.description).put("slug",it.slug)) }
        prefs(c).edit().putString(key(q),JSONObject().put("time",System.currentTimeMillis()).put("items",items).toString()).apply()
    }
    fun refresh(c: Context,q: String) {
        prefs(c).edit().remove(key(q)).apply()
        schedule(c)
    }
    fun schedule(c: Context) {
        if(Sync.isWatch(c) || !enabled(c)) return
        WorkManager.getInstance(c).enqueueUniqueWork(UNIQUE,ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<CatalogWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
    }
}
class CatalogWorker(context: Context, params: WorkerParameters): Worker(context,params) {
    override fun doWork(): Result {
        val c=applicationContext
        if(Sync.isWatch(c) || !Catalog.enabled(c)) return Result.success()
        val pending=Store.of(c).list().filter { it.slug.isBlank() && (it.state==State.PENDING || it.state==State.FAILED) }
            .map { it.query }.distinctBy(Match::key).filterNot { Catalog.fresh(c,it) }
        try {
            for(q in pending.take(8)) {
                if(isStopped || !Catalog.enabled(c)) return Result.success()
                val games=CatalogApi.lookup(q)
                if(!Catalog.enabled(c)) return Result.success()
                Catalog.put(c,q,games)
                c.sendBroadcast(Intent("com.wozeky.watchlog.CATALOG").setPackage(c.packageName))
                if(pending.size>1) Thread.sleep(1000)
            }
            return if(pending.size>8) Result.retry() else Result.success()
        } catch(_: Exception) {
            return if(runAttemptCount<4) Result.retry() else Result.success()
        }
    }
}
