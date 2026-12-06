package com.kimera.craft.core.vault

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey

enum class EntryKind { DIARY, MEMO }

enum class TranscriptState { NONE, RUNNING, DONE, FAILED }

/** Una voce del diario o un memo: testo, oppure registrazione vocale con trascrizione. */
data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: EntryKind,
    val createdAt: Long = System.currentTimeMillis(),
    val title: String = "",
    val text: String = "",
    /** Nome del file audio cifrato, se è una nota vocale. */
    val audio: String? = null,
    val durationMs: Long = 0,
    val transcript: String = "",
    val transcriptState: TranscriptState = TranscriptState.NONE,
    val pinned: Boolean = false,
    val done: Boolean = false,
    /** Data e ora del promemoria (solo memo), se impostata. */
    val dueAt: Long? = null,
    /** Eventi creati nei calendari del telefono per questo memo (id degli eventi). */
    val calendarEvents: List<Long> = emptyList(),
) {
    val isVoice: Boolean get() = audio != null

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind.name).put("createdAt", createdAt)
        .put("title", title).put("text", text).put("audio", audio ?: JSONObject.NULL)
        .put("durationMs", durationMs).put("transcript", transcript).put("transcriptState", transcriptState.name)
        .put("pinned", pinned).put("done", done).put("dueAt", dueAt ?: JSONObject.NULL)
        .put("calendarEvents", JSONArray(calendarEvents))

    companion object {
        fun fromJson(o: JSONObject) = VaultEntry(
            id = o.getString("id"),
            kind = EntryKind.valueOf(o.getString("kind")),
            createdAt = o.getLong("createdAt"),
            title = o.optString("title"),
            text = o.optString("text"),
            audio = if (o.isNull("audio")) null else o.optString("audio"),
            durationMs = o.optLong("durationMs"),
            transcript = o.optString("transcript"),
            transcriptState = runCatching { TranscriptState.valueOf(o.optString("transcriptState")) }.getOrDefault(TranscriptState.NONE),
            pinned = o.optBoolean("pinned"),
            done = o.optBoolean("done"),
            dueAt = if (o.isNull("dueAt") || !o.has("dueAt")) null else o.optLong("dueAt"),
            calendarEvents = o.optJSONArray("calendarEvents")?.let { a -> (0 until a.length()).map { a.getLong(it) } }.orEmpty(),
        )
    }
}

/** Archivio di voci (diario o memo): la cassaforte cifrata o l'archivio semplice dei memo. */
interface EntryStore {
    val entries: List<VaultEntry>
    suspend fun save(entry: VaultEntry)
    suspend fun delete(entry: VaultEntry)
    /** Archivia una registrazione (il file originale viene cancellato) e ne restituisce il nome. */
    suspend fun importAudio(wav: File): String
    /** Copia temporanea dell'audio per ascoltarlo o trascriverlo (da cancellare dopo l'uso). */
    suspend fun audioToTemp(entry: VaultEntry, tempDir: File): File
}

/**
 * La cassaforte del Diario: una cartella privata dell'app in cui tutto è cifrato
 * con la password dell'utente. La chiave resta solo in memoria mentre la cassaforte è aperta.
 */
class VaultStore(private val dir: File) : EntryStore {
    private val meta = File(dir, "vault.json")
    private val index = File(dir, "index.enc")
    private val audioDir = File(dir, "audio")
    private var key: SecretKey? = null

    var unlocked by mutableStateOf(false)
        private set
    override var entries by mutableStateOf<List<VaultEntry>>(emptyList())
        private set

    val isSetUp: Boolean get() = meta.exists()

    suspend fun setup(password: String) = withContext(Dispatchers.Default) {
        require(password.length >= 4) { "La password deve avere almeno 4 caratteri" }
        check(!isSetUp) { "La cassaforte esiste già" }
        dir.mkdirs(); audioDir.mkdirs()
        val salt = VaultCrypto.randomBytes(16)
        val k = VaultCrypto.deriveKey(password.toCharArray(), salt)
        writeMeta(salt, k)
        key = k
        entries = emptyList()
        persist()
        unlocked = true
    }

    /** Restituisce false se la password è sbagliata. */
    suspend fun unlock(password: String): Boolean = withContext(Dispatchers.Default) {
        val m = JSONObject(meta.readText())
        val salt = b64(m.getString("salt"))
        val k = VaultCrypto.deriveKey(password.toCharArray(), salt, m.getInt("iterations"))
        val ok = runCatching { String(VaultCrypto.decrypt(k, b64(m.getString("check")))) == CHECK }.getOrDefault(false)
        if (!ok) return@withContext false
        key = k
        entries = if (index.exists()) {
            val arr = JSONArray(String(VaultCrypto.decrypt(k, index.readBytes()), Charsets.UTF_8))
            (0 until arr.length()).map { VaultEntry.fromJson(arr.getJSONObject(it)) }
        } else emptyList()
        unlocked = true
        true
    }

    fun lock() {
        key = null
        entries = emptyList()
        unlocked = false
    }

    suspend fun changePassword(old: String, new: String): Boolean = withContext(Dispatchers.Default) {
        require(new.length >= 4) { "La password deve avere almeno 4 caratteri" }
        if (!unlock(old)) return@withContext false
        val oldKey = key!!
        val salt = VaultCrypto.randomBytes(16)
        val newKey = VaultCrypto.deriveKey(new.toCharArray(), salt)
        // ricifra gli audio, poi indice e verifica
        audioDir.listFiles()?.forEach { f ->
            val plain = File(dir, "tmp-${f.name}")
            val re = File(dir, "re-${f.name}")
            VaultCrypto.decryptFile(oldKey, f, plain)
            VaultCrypto.encryptFile(newKey, plain, re)
            plain.delete()
            re.renameTo(f)
        }
        key = newKey
        persist()
        writeMeta(salt, newKey)
        true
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

    /** Cifra una registrazione nella cassaforte e cancella il file in chiaro. Restituisce il nome del file. */
    override suspend fun importAudio(wav: File): String = withContext(Dispatchers.IO) {
        audioDir.mkdirs()
        val name = UUID.randomUUID().toString() + ".wav.enc"
        VaultCrypto.encryptFile(requireKey(), wav, File(audioDir, name))
        wav.delete()
        name
    }

    /** Decifra un audio in un file temporaneo per ascoltarlo (da cancellare dopo l'uso). */
    override suspend fun audioToTemp(entry: VaultEntry, tempDir: File): File = withContext(Dispatchers.IO) {
        tempDir.mkdirs()
        val out = File(tempDir, "play-${entry.id}.wav")
        VaultCrypto.decryptFile(requireKey(), File(audioDir, entry.audio!!), out)
        out
    }

    /**
     * Le versioni precedenti tenevano anche i memo nella cassaforte: li sposta nell'archivio dei memo
     * (audio compresi) e li toglie dalla cassaforte. Restituisce quanti ne ha spostati.
     */
    suspend fun moveMemosTo(memos: MemoStore): Int = withContext(Dispatchers.IO) {
        val old = entries.filter { it.kind == EntryKind.MEMO }
        for (e in old) {
            var moved = e
            if (e.audio != null) {
                val plain = audioToTemp(e, File(dir, "migrate"))
                moved = e.copy(audio = memos.importAudio(plain))
            }
            memos.save(moved)
            delete(e)
        }
        old.size
    }

    private fun requireKey(): SecretKey = key ?: error("La cassaforte è chiusa")

    private fun persist() {
        val arr = JSONArray()
        entries.sortedBy { it.createdAt }.forEach { arr.put(it.toJson()) }
        val tmp = File(dir, "index.tmp")
        tmp.writeBytes(VaultCrypto.encrypt(requireKey(), arr.toString().toByteArray(Charsets.UTF_8)))
        tmp.renameTo(index)
    }

    private fun writeMeta(salt: ByteArray, k: SecretKey) {
        val m = JSONObject()
            .put("version", 1)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iterations", VaultCrypto.ITERATIONS)
            .put("check", Base64.encodeToString(VaultCrypto.encrypt(k, CHECK.toByteArray()), Base64.NO_WRAP))
        val tmp = File(dir, "vault.tmp")
        tmp.writeText(m.toString())
        tmp.renameTo(meta)
    }

    private fun b64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    companion object {
        private const val CHECK = "nautikit-vault-ok"

        @Volatile private var instance: VaultStore? = null

        fun get(context: Context): VaultStore =
            instance ?: synchronized(this) {
                instance ?: VaultStore(File(context.applicationContext.filesDir, "vault")).also { instance = it }
            }
    }
}
