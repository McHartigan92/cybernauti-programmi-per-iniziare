package com.kimera.craft.core

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class RecentFile(val uri: Uri, val name: String, val mime: String?, val time: Long)

class RecentFiles(context: Context) {
    private val prefs = context.getSharedPreferences("recent_files", Context.MODE_PRIVATE)

    fun load(): List<RecentFile> {
        val arr = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            RecentFile(
                uri = Uri.parse(o.optString("uri")),
                name = o.optString("name"),
                mime = o.optString("mime").ifEmpty { null },
                time = o.optLong("time"),
            )
        }
    }

    fun add(file: RecentFile) = save(listOf(file) + load().filterNot { it.uri == file.uri })

    fun remove(uri: Uri) = save(load().filterNot { it.uri == uri })

    private fun save(list: List<RecentFile>) {
        val arr = JSONArray()
        list.take(MAX).forEach {
            arr.put(
                JSONObject()
                    .put("uri", it.uri.toString())
                    .put("name", it.name)
                    .put("mime", it.mime ?: "")
                    .put("time", it.time)
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "items"
        const val MAX = 30
    }
}
