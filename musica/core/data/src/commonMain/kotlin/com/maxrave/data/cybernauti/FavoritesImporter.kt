// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: importazione dei preferiti da un backup di SimpMusic (o di un suo fork).
package com.maxrave.data.cybernauti

import androidx.room.Transactor
import androidx.room.execSQL
import androidx.room.useWriterConnection
import com.maxrave.data.db.MusicDatabase

/**
 * Copia dal database di un backup SimpMusic SOLO la libreria personale: brani preferiti, playlist locali
 * (con i loro brani), album e playlist salvati, artisti seguiti. Non sovrascrive niente: i dati già
 * presenti restano, quelli nuovi si aggiungono. Gli stati di download vengono azzerati perché i file
 * scaricati appartengono all'altra app.
 *
 * Le colonne copiate sono quelle presenti in entrambi i database, così funziona anche con backup di
 * versioni di SimpMusic un po' più vecchie o più nuove.
 */
class FavoritesImporter(
    private val database: MusicDatabase,
) {
    data class Result(
        val likedSongs: Int,
        val localPlaylists: Int,
        val albums: Int,
        val savedPlaylists: Int,
        val artists: Int,
    ) {
        val isEmpty: Boolean get() = likedSongs + localPlaylists + albums + savedPlaylists + artists == 0
    }

    class NotABackupException : IllegalArgumentException("Il file non contiene una libreria di SimpMusic")

    /** [backupDbPath]: il file "Music Database" estratto dallo zip di backup. */
    suspend fun importFrom(backupDbPath: String): Result {
        val result =
            database.useWriterConnection { c ->
                c.execSQL("ATTACH DATABASE '${backupDbPath.replace("'", "''")}' AS bk")
                try {
                    c.importAll()
                } finally {
                    c.execSQL("DETACH DATABASE bk")
                }
            }
        // Le liste aperte nell'app si aggiornano subito.
        database.invalidationTracker.refreshAsync()
        return result
    }

    private suspend fun Transactor.importAll(): Result {
        if (!tableExists("song")) throw NotABackupException()
        val hasPairs = tableExists("pair_song_local_playlist")

        // 1. Brani: i preferiti e quelli che compaiono nelle playlist locali.
        val songWhere =
            if (hasPairs) {
                "liked = 1 OR videoId IN (SELECT songId FROM bk.pair_song_local_playlist)"
            } else {
                "liked = 1"
            }
        copy("song", songWhere, overrides = mapOf("downloadState" to "0"))
        // Data di aggiunta ai preferiti presa dal backup (serve per ordinarli per momento).
        val favoriteAt =
            if ("favoriteAt" in columns("bk", "song")) {
                ", favoriteAt = (SELECT b.favoriteAt FROM bk.song b WHERE b.videoId = song.videoId)"
            } else {
                ""
            }
        execSQL(
            "UPDATE song SET liked = 1$favoriteAt " +
                "WHERE liked = 0 AND videoId IN (SELECT videoId FROM bk.song WHERE liked = 1)",
        )
        val likedSongs = count("SELECT COUNT(*) FROM bk.song WHERE liked = 1")

        // 2. Artisti seguiti, album e playlist salvati.
        var artists = 0
        if (tableExists("artist")) {
            copy("artist", "followed = 1")
            execSQL("UPDATE artist SET followed = 1 WHERE followed = 0 AND channelId IN (SELECT channelId FROM bk.artist WHERE followed = 1)")
            artists = count("SELECT COUNT(*) FROM bk.artist WHERE followed = 1")
        }
        var albums = 0
        if (tableExists("album")) {
            copy("album", "liked = 1", overrides = mapOf("downloadState" to "0"))
            execSQL("UPDATE album SET liked = 1 WHERE liked = 0 AND browseId IN (SELECT browseId FROM bk.album WHERE liked = 1)")
            albums = count("SELECT COUNT(*) FROM bk.album WHERE liked = 1")
        }
        var savedPlaylists = 0
        if (tableExists("playlist")) {
            copy("playlist", "liked = 1", overrides = mapOf("downloadState" to "0"))
            execSQL("UPDATE playlist SET liked = 1 WHERE liked = 0 AND id IN (SELECT id FROM bk.playlist WHERE liked = 1)")
            savedPlaylists = count("SELECT COUNT(*) FROM bk.playlist WHERE liked = 1")
        }

        // 3. Playlist locali: nuovi id, brani ricollegati, niente sincronizzazione con YouTube.
        var localPlaylists = 0
        if (tableExists("local_playlist")) {
            val mainCols = columns("main", "local_playlist")
            val bkCols = columns("bk", "local_playlist")
            val common = mainCols.filter { it in bkCols && it != "id" }
            val overrides =
                mapOf(
                    "downloadState" to "0",
                    "syncState" to "0",
                    "youtubePlaylistId" to "NULL",
                    // syncId è unico: lo teniamo solo se non c'è già, così un secondo import non duplica.
                    "syncId" to "CASE WHEN syncId IN (SELECT syncId FROM main.local_playlist WHERE syncId IS NOT NULL) THEN NULL ELSE syncId END",
                )
            val playlists = mutableListOf<Pair<Long, String?>>()
            usePrepared("SELECT id, ${if ("syncId" in bkCols) "syncId" else "NULL"} FROM bk.local_playlist") { st ->
                while (st.step()) playlists += st.getLong(0) to (if (st.isNull(1)) null else st.getText(1))
            }
            for ((oldId, syncId) in playlists) {
                // Già importata in precedenza (stesso syncId): salta.
                if (syncId != null && "syncId" in mainCols &&
                    count("SELECT COUNT(*) FROM main.local_playlist WHERE syncId = '${syncId.replace("'", "''")}'") > 0
                ) {
                    continue
                }
                val select = common.joinToString { overrides[it] ?: "\"$it\"" }
                execSQL(
                    "INSERT INTO main.local_playlist (${common.joinToString { "\"$it\"" }}) " +
                        "SELECT $select FROM bk.local_playlist WHERE id = $oldId",
                )
                val newId = count("SELECT last_insert_rowid()").toLong()
                if (hasPairs) {
                    val pairMain = columns("main", "pair_song_local_playlist")
                    val pairBk = columns("bk", "pair_song_local_playlist")
                    val pairCols = pairMain.filter { it in pairBk && it != "id" }
                    val pairSelect = pairCols.joinToString { if (it == "playlistId") "$newId" else "\"$it\"" }
                    execSQL(
                        "INSERT OR IGNORE INTO main.pair_song_local_playlist (${pairCols.joinToString { "\"$it\"" }}) " +
                            "SELECT $pairSelect FROM bk.pair_song_local_playlist WHERE playlistId = $oldId " +
                            "AND songId IN (SELECT videoId FROM main.song)",
                    )
                }
                localPlaylists++
            }
        }

        return Result(likedSongs, localPlaylists, albums, savedPlaylists, artists)
    }

    /** INSERT OR IGNORE delle righe di bk.[table] che soddisfano [where], sulle colonne comuni. */
    private suspend fun Transactor.copy(
        table: String,
        where: String,
        overrides: Map<String, String> = emptyMap(),
    ) {
        val bkCols = columns("bk", table)
        val cols = columns("main", table).filter { it in bkCols }
        if (cols.isEmpty()) return
        val select = cols.joinToString { overrides[it] ?: "\"$it\"" }
        execSQL(
            "INSERT OR IGNORE INTO main.\"$table\" (${cols.joinToString { "\"$it\"" }}) " +
                "SELECT $select FROM bk.\"$table\" WHERE $where",
        )
    }

    private suspend fun Transactor.columns(
        schema: String,
        table: String,
    ): List<String> =
        usePrepared("PRAGMA $schema.table_info(\"$table\")") { st ->
            buildList { while (st.step()) add(st.getText(1)) }
        }

    private suspend fun Transactor.tableExists(table: String): Boolean =
        count("SELECT COUNT(*) FROM bk.sqlite_master WHERE type = 'table' AND name = '$table'") > 0

    private suspend fun Transactor.count(sql: String): Int =
        usePrepared(sql) { st -> if (st.step()) st.getLong(0).toInt() else 0 }
}
