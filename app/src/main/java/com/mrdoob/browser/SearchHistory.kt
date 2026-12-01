package com.mrdoob.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Recent search queries typed in the address bar (not visited pages), newest first. */
object SearchHistory {

    private data class Entry(val query: String, val time: Long)

    private const val PREFS = "netex_search_history"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 100
    private const val MAX_LENGTH = 200

    private val lock = Any()
    private var appContext: Context? = null
    private var loaded = false
    private val entries = ArrayList<Entry>()

    fun init(context: Context) {
        synchronized(lock) { if (appContext == null) appContext = context.applicationContext }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val ctx = appContext ?: return
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val q = o.optString("q")
                if (q.isNotBlank()) entries += Entry(q, o.optLong("t"))
            }
        } catch (_: Exception) {  }
    }

    private fun save() {
        val ctx = appContext ?: return
        val json = JSONArray().also { arr ->
            entries.forEach { arr.put(JSONObject().put("q", it.query).put("t", it.time)) }
        }.toString()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).apply()
    }

    private fun normalize(query: String) = query.trim().replace(Regex("\\s+"), " ")

    fun add(query: String) {
        val q = normalize(query)
        if (q.isEmpty() || q.length > MAX_LENGTH) return
        synchronized(lock) {
            ensureLoaded()
            entries.removeAll { it.query.equals(q, ignoreCase = true) }
            entries.add(0, Entry(q, System.currentTimeMillis()))
            while (entries.size > MAX_ENTRIES) entries.removeAt(entries.size - 1)
            save()
        }
    }

    fun remove(query: String) {
        synchronized(lock) {
            ensureLoaded()
            if (entries.removeAll { it.query.equals(query, ignoreCase = true) }) save()
        }
    }

    fun clear() = clearSince(0L)

    /** Removes searches made at or after [sinceMs]; used together with the browsing-history clear. */
    fun clearSince(sinceMs: Long) {
        synchronized(lock) {
            ensureLoaded()
            if (entries.removeAll { it.time >= sinceMs }) save()
        }
    }

    /**
     * Previous searches matching what is typed, newest first (prefix matches ahead of the rest).
     * An empty [typed] returns the most recent searches.
     */
    fun suggest(typed: String, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val q = normalize(typed).lowercase()
        synchronized(lock) {
            ensureLoaded()
            if (q.isEmpty()) return entries.take(limit).map { it.query }
            val tokens = q.split(' ')
            val matches = entries.filter { e ->
                val low = e.query.lowercase()
                low != q && tokens.all { low.contains(it) }
            }
            val (prefix, rest) = matches.partition { it.query.lowercase().startsWith(q) }
            return (prefix + rest).take(limit).map { it.query }
        }
    }
}
