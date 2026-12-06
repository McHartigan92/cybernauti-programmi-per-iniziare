// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: i brani trovati con Shazam (riconosciuti nell'app o condivisi dall'app Shazam).
package com.maxrave.simpmusic.cybernauti

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ShazamFind(
    val title: String,
    val artist: String,
    val coverArt: String? = null,
    val foundAt: Long,
    /** "riconosciuto" (microfono, in Cerca) oppure "app Shazam" (condiviso dall'app). */
    val source: String,
    /** Il brano di YouTube Music aggiunto ai preferiti, se già importato. */
    val videoId: String? = null,
) {
    val key: String get() = "${title.trim().lowercase()}|${artist.trim().lowercase()}"
}

/** Cronologia locale, sul telefono: niente server. I più recenti per primi, massimo [MAX] voci. */
object ShazamHistory {
    private const val PREFS = "cybernauti"
    private const val KEY = "shazam_history"
    private const val MAX = 500
    private val json = Json { ignoreUnknownKeys = true }

    fun list(context: Context): List<ShazamFind> =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?.let { runCatching { json.decodeFromString<List<ShazamFind>>(it) }.getOrNull() }
            .orEmpty()

    private fun save(
        context: Context,
        items: List<ShazamFind>,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json.encodeToString(items.take(MAX)))
            .apply()
    }

    /** Aggiunge (o riporta in cima) un brano trovato. */
    @Synchronized
    fun add(
        context: Context,
        title: String,
        artist: String,
        coverArt: String?,
        source: String,
    ) {
        if (title.isBlank()) return
        val new = ShazamFind(title.trim(), artist.trim(), coverArt, System.currentTimeMillis(), source)
        val old = list(context)
        val existing = old.firstOrNull { it.key == new.key }
        save(context, listOf(new.copy(videoId = existing?.videoId, coverArt = coverArt ?: existing?.coverArt)) + old.filter { it.key != new.key })
    }

    @Synchronized
    fun markImported(
        context: Context,
        key: String,
        videoId: String,
    ) {
        save(context, list(context).map { if (it.key == key) it.copy(videoId = videoId) else it })
    }

    @Synchronized
    fun remove(
        context: Context,
        key: String,
    ) {
        save(context, list(context).filter { it.key != key })
    }

    /**
     * Legge il testo che l'app Shazam mette nella condivisione, per esempio
     * "Ho usato Shazam per scoprire Titolo di Artista. https://www.shazam.com/track/123/titolo"
     * o "I used Shazam to discover Title by Artist. https://www.shazam.com/track/…".
     * Restituisce titolo e artista, oppure null se il testo non viene da Shazam.
     */
    fun parseShare(
        text: String?,
        subject: String? = null,
    ): Pair<String, String>? {
        if (text == null || !text.contains("shazam.com", ignoreCase = true)) return null
        val beforeUrl = text.substringBefore("http").trim().trimEnd('.', ' ', ':', '-')
        val patterns =
            listOf(
                Regex("""(?i)scoprire\s+(.+?)\s+di\s+(.+)$"""),
                Regex("""(?i)discover\s+(.+?)\s+by\s+(.+)$"""),
                Regex("""(?i)entdecken:?\s+(.+?)\s+von\s+(.+)$"""),
                Regex("""(?i)descubrir\s+(.+?)\s+de\s+(.+)$"""),
                Regex("""(?i)découvrir\s+(.+?)\s+de\s+(.+)$"""),
            )
        for (p in patterns) {
            p.find(beforeUrl)?.let { m -> return m.groupValues[1].trim('"', '“', '”', ' ') to m.groupValues[2].trim('"', '“', '”', ' ') }
        }
        // Formati alternativi: "Titolo - Artista" o "Titolo by Artista" nell'oggetto o nel testo.
        for (candidate in listOfNotNull(subject, beforeUrl)) {
            Regex("""^(.+?)\s+[-–—]\s+(.+)$""").find(candidate.trim())?.let { m ->
                return m.groupValues[1].trim() to m.groupValues[2].trim()
            }
        }
        // Ultima spiaggia: il nome nel link (shazam.com/track/<id>/<titolo-artista>).
        Regex("""shazam\.com/(?:[a-z]{2}/)?(?:[a-z-]+/)?track/\d+/([A-Za-z0-9-]+)""").find(text)?.let { m ->
            return m.groupValues[1].replace('-', ' ').trim() to ""
        }
        return null
    }
}
