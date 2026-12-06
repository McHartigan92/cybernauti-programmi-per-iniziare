package com.kimera.craft.core.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Cosa chiedere all'IA: istruzioni, testo e, se serve, un PDF allegato. */
data class AiRequest(
    val system: String,
    val prompt: String,
    val pdf: ByteArray? = null,
    val pdfTitle: String? = null,
)

class AiException(message: String) : Exception(message)

/** Che tipo di collegamento usa un'IA. */
enum class AiKind { DEVICE, CLAUDE, OPENAI, LOCAL }

/**
 * Le IA che CyberNautiKit sa usare. Tutte quelle "OpenAI" parlano lo stesso protocollo
 * (chat/completions), quindi basta indirizzo, chiave e modello.
 */
enum class AiProvider(
    val id: String,
    val label: String,
    val kind: AiKind,
    val baseUrl: String = "",
    val model: String = "",
    val keyUrl: String? = null,
) {
    DEVICE("device", "IA del telefono", AiKind.DEVICE),
    CLAUDE("claude", "Claude", AiKind.CLAUDE, model = Claude.MODEL, keyUrl = "https://console.anthropic.com/settings/keys"),
    OPENAI("openai", "ChatGPT", AiKind.OPENAI, "https://api.openai.com/v1", "gpt-4o-mini", "https://platform.openai.com/api-keys"),
    GEMINI("gemini", "Gemini", AiKind.OPENAI, "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "https://aistudio.google.com/apikey"),
    MISTRAL("mistral", "Mistral", AiKind.OPENAI, "https://api.mistral.ai/v1", "mistral-small-latest", "https://console.mistral.ai/api-keys"),
    OPENROUTER("openrouter", "OpenRouter", AiKind.OPENAI, "https://openrouter.ai/api/v1", "openrouter/auto", "https://openrouter.ai/keys"),
    GROQ("groq", "Groq", AiKind.OPENAI, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "https://console.groq.com/keys"),
    CUSTOM("custom", "Altra IA", AiKind.OPENAI),
    LOCAL("local", "IA sul tuo PC", AiKind.LOCAL, "http://192.168.1.10:11434/v1", "llama3.2"),
    ;

    /** Funziona senza internet (l'IA del telefono) o con la sola rete di casa (il PC). */
    val offline: Boolean get() = kind == AiKind.DEVICE

    companion object {
        val ONLINE = listOf(OPENAI, GEMINI, MISTRAL, OPENROUTER, GROQ, CUSTOM)
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** Quale IA usare e con quali credenziali. Le chiavi sono cifrate nel telefono. */
class AiSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    val claude = ClaudeSettings(context)

    /** L'IA scelta. Se non hai mai scelto: Claude se l'avevi già collegato, altrimenti l'IA del telefono. */
    var provider: AiProvider
        get() = AiProvider.byId(prefs.getString("provider", null)) ?: if (claude.hasKey) AiProvider.CLAUDE else AiProvider.DEVICE
        set(p) = prefs.edit().putString("provider", p.id).apply()

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", claude.enabled)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    fun key(p: AiProvider): String? = when (p) {
        AiProvider.CLAUDE -> claude.apiKey()
        else -> prefs.getString("key_${p.id}", null)?.let(SecretBox::decrypt)
    }

    fun hasKey(p: AiProvider) = if (p == AiProvider.CLAUDE) claude.hasKey else prefs.contains("key_${p.id}")

    fun saveKey(p: AiProvider, key: String) {
        if (p == AiProvider.CLAUDE) claude.saveKey(key)
        else prefs.edit().putString("key_${p.id}", SecretBox.encrypt(key.trim())).apply()
    }

    fun clearKey(p: AiProvider) {
        if (p == AiProvider.CLAUDE) claude.clearKey() else prefs.edit().remove("key_${p.id}").apply()
    }

    fun baseUrl(p: AiProvider): String = prefs.getString("url_${p.id}", null) ?: p.baseUrl
    fun setBaseUrl(p: AiProvider, url: String) = prefs.edit().putString("url_${p.id}", url.trim().trimEnd('/')).apply()
    fun model(p: AiProvider): String = prefs.getString("model_${p.id}", null) ?: p.model
    fun setModel(p: AiProvider, model: String) = prefs.edit().putString("model_${p.id}", model.trim()).apply()

    /** L'IA ha quello che le serve per partire (la disponibilità del telefono si controlla a parte). */
    fun configured(p: AiProvider): Boolean = when (p.kind) {
        AiKind.DEVICE -> true
        AiKind.CLAUDE -> claude.hasKey
        AiKind.LOCAL -> baseUrl(p).startsWith("http") && model(p).isNotBlank()
        AiKind.OPENAI -> hasKey(p) && baseUrl(p).startsWith("http") && model(p).isNotBlank()
    }
}

object Ai {
    fun isOnline(context: Context): Boolean = Claude.isOnline(context)

    /** C'è una rete qualsiasi (anche solo il Wi-Fi di casa, per l'IA sul PC). */
    fun hasNetwork(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /** Pronta per partire adesso? Restituisce il motivo se no. */
    fun blocker(context: Context, settings: AiSettings, p: AiProvider): String? = when {
        !settings.configured(p) -> "non configurata"
        p.kind == AiKind.LOCAL && !hasNetwork(context) -> "nessuna rete"
        (p.kind == AiKind.CLAUDE || p.kind == AiKind.OPENAI) && !isOnline(context) -> "offline"
        else -> null
    }

    /** Testo del PDF allegato, per le IA che non leggono i PDF direttamente. */
    fun pdfText(bytes: ByteArray, maxChars: Int): String = runCatching {
        PDDocument.load(bytes).use { doc -> PDFTextStripper().getText(doc) }
    }.getOrDefault("").trim().let { if (it.length > maxChars) it.take(maxChars) + "\n[…testo troncato]" else it }

    /** Tutto in un unico testo: per le IA senza allegati e per "invia a un'app IA". */
    fun flatten(req: AiRequest, maxChars: Int = 150_000): String {
        val doc = req.pdf?.let { pdfText(it, maxChars) }.orEmpty()
        return buildString {
            if (doc.isNotBlank()) {
                append("Documento").append(req.pdfTitle?.let { " \"$it\"" } ?: "").append(":\n\n").append(doc).append("\n\n---\n\n")
            }
            append(req.prompt)
        }
    }

    /** Invia la richiesta all'IA scelta e passa il testo a [onText] man mano che arriva. */
    suspend fun stream(context: Context, settings: AiSettings, p: AiProvider, req: AiRequest, onText: (String) -> Unit): String =
        when (p.kind) {
            AiKind.DEVICE -> DeviceAi.stream(req, onText)
            AiKind.CLAUDE -> {
                val key = settings.key(p) ?: throw AiException("Chiave di Claude non disponibile: ricollegala nelle impostazioni.")
                val client = Claude.client(key)
                try { Claude.stream(client, req, onText) } finally { client.close() }
            }
            AiKind.OPENAI, AiKind.LOCAL -> OpenAiCompat.stream(
                settings.baseUrl(p), settings.key(p), settings.model(p), p.label, req.system, flatten(req), onText,
            )
        }

    /** Verifica il collegamento. Restituisce una frase da mostrare. */
    suspend fun check(settings: AiSettings, p: AiProvider): String = when (p.kind) {
        AiKind.DEVICE -> DeviceAi.statusText(DeviceAi.status())
        AiKind.CLAUDE -> "Collegato a " + Claude.check(settings.key(p) ?: throw AiException("Manca la chiave."))
        else -> {
            val models = OpenAiCompat.models(settings.baseUrl(p), settings.key(p))
            val m = settings.model(p)
            if (models.isEmpty() || m in models) "Collegato · modello $m" else "Collegato, ma il modello \"$m\" non è nella lista: sceglilo da \"Modelli\"."
        }
    }
}

/**
 * Qualsiasi IA che parla il protocollo di OpenAI (chat/completions):
 * ChatGPT, Gemini, Mistral, OpenRouter, Groq, Ollama e LM Studio sul PC…
 */
object OpenAiCompat {
    private fun open(url: String, key: String?, post: Boolean): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 120_000
            if (!key.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Accept", if (post) "text/event-stream" else "application/json")
            if (post) {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }

    private fun fail(conn: HttpURLConnection, label: String): Nothing {
        val code = conn.responseCode
        val body = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        val msg = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
            ?: runCatching { JSONArray(body).optJSONObject(0)?.optJSONObject("error")?.optString("message") }.getOrNull()
        throw AiException(
            when (code) {
                401, 403 -> "Chiave non valida o senza accesso ($label)."
                404 -> "Indirizzo o modello non trovato ($label). Controlla le impostazioni."
                429 -> "Troppe richieste o credito esaurito ($label): riprova tra poco."
                else -> "Errore di $label ($code)" + (msg?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ".")
            },
        )
    }

    suspend fun models(baseUrl: String, key: String?): List<String> = withContext(Dispatchers.IO) {
        val conn = try { open("$baseUrl/models", key, post = false) } catch (e: IOException) { throw AiException("Indirizzo non raggiungibile.") }
        try {
            if (conn.responseCode !in 200..299) fail(conn, "IA")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val data = json.optJSONArray("data") ?: json.optJSONArray("models") ?: JSONArray()
            (0 until data.length()).mapNotNull { i ->
                data.optJSONObject(i)?.let { o -> o.optString("id").ifBlank { o.optString("name") }.removePrefix("models/") }
            }.filter { it.isNotBlank() }.sorted()
        } catch (e: IOException) {
            throw AiException("Indirizzo non raggiungibile: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun stream(
        baseUrl: String, key: String?, model: String, label: String,
        system: String, prompt: String, onText: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", model)
            .put("stream", true)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", prompt)),
            )
        val out = StringBuilder()
        val conn = open("$baseUrl/chat/completions", key, post = true)
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode !in 200..299) fail(conn, label)
            conn.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    currentCoroutineContext().ensureActive()
                    val data = line.removePrefix("data:").trim()
                    if (!line.startsWith("data:") || data.isEmpty()) continue
                    if (data == "[DONE]") break
                    val choice = runCatching { JSONObject(data).optJSONArray("choices")?.optJSONObject(0) }.getOrNull() ?: continue
                    val piece = choice.optJSONObject("delta")?.optString("content").orEmpty()
                    if (piece.isNotEmpty() && piece != "null") {
                        out.append(piece)
                        onText(out.toString())
                    }
                    if (choice.optString("finish_reason") == "length") out.append("\n\n[Risposta interrotta: troppo lunga]")
                }
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException("$label non raggiungibile: ${e.message ?: "errore di rete"}")
        } finally {
            conn.disconnect()
        }
        out.toString()
    }
}
