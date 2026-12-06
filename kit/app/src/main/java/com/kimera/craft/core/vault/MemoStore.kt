package com.kimera.craft.core.vault

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * Archivio dei Memo: senza password, nello spazio privato dell'app
 * (non accessibile ad altre app ed escluso dai backup).
 */
class MemoStore(private val dir: File) : EntryStore {
    private val index = File(dir, "memos.json")
    private val audioDir = File(dir, "audio")

    override var entries by mutableStateOf(load())
        private set

    private fun load(): List<VaultEntry> {
        if (!index.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(index.readText())
            (0 until arr.length()).map { VaultEntry.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        dir.mkdirs()
        val arr = JSONArray()
        entries.sortedBy { it.createdAt }.forEach { arr.put(it.toJson()) }
        val tmp = File(dir, "memos.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(index)
    }

    override suspend fun save(entry: VaultEntry) {
        withContext(Dispatchers.IO) {
            entries = entries.filterNot { it.id == entry.id } + entry
            persist()
        }
    }

    override suspend fun delete(entry: VaultEntry) {
        withContext(Dispatchers.IO) {
            entry.audio?.let { File(audioDir, it).delete() }
            entries = entries.filterNot { it.id == entry.id }
            persist()
        }
    }

    override suspend fun importAudio(wav: File): String = withContext(Dispatchers.IO) {
        audioDir.mkdirs()
        val name = UUID.randomUUID().toString() + ".wav"
        val dest = File(audioDir, name)
        if (!wav.renameTo(dest)) {
            wav.copyTo(dest, overwrite = true)
            wav.delete()
        }
        name
    }

    override suspend fun audioToTemp(entry: VaultEntry, tempDir: File): File = withContext(Dispatchers.IO) {
        tempDir.mkdirs()
        File(audioDir, entry.audio!!).copyTo(File(tempDir, "play-${entry.id}.wav"), overwrite = true)
    }

    companion object {
        @Volatile private var instance: MemoStore? = null

        fun get(context: Context): MemoStore =
            instance ?: synchronized(this) {
                instance ?: MemoStore(File(context.applicationContext.filesDir, "memo")).also { instance = it }
            }
    }
}
