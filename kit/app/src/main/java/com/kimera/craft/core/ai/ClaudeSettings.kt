package com.kimera.craft.core.ai

import android.content.Context

/**
 * Impostazioni del collegamento a Claude.
 * La chiave API è cifrata con una chiave del Keystore di Android: non esce mai dal telefono
 * (è esclusa anche dai backup) e viene inviata solo ad Anthropic quando usi una funzione di Claude.
 */
class ClaudeSettings(context: Context) {
    private val prefs = context.getSharedPreferences("claude", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    val hasKey: Boolean get() = prefs.contains("key")

    /** Claude è utilizzabile: chiave presente e funzione attiva (la rete si controlla a parte). */
    val ready: Boolean get() = enabled && hasKey

    fun apiKey(): String? = prefs.getString("key", null)?.let(SecretBox::decrypt)

    fun saveKey(key: String) {
        prefs.edit().putString("key", SecretBox.encrypt(key.trim())).apply()
    }

    fun clearKey() {
        prefs.edit().remove("key").apply()
    }
}
