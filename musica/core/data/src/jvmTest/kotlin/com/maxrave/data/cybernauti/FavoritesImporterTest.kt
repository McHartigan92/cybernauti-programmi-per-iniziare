// SPDX-License-Identifier: GPL-3.0-only
package com.maxrave.data.cybernauti

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.maxrave.data.db.Converters
import com.maxrave.data.db.MusicDatabase
import com.maxrave.domain.data.entities.ArtistEntity
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.PairSongLocalPlaylist
import com.maxrave.domain.data.entities.SongEntity
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FavoritesImporterTest {
    private val dir: File = Files.createTempDirectory("cn-import").toFile()

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    private fun open(name: String): MusicDatabase =
        Room
            .databaseBuilder<MusicDatabase>(name = File(dir, name).absolutePath)
            .addTypeConverter(Converters())
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun song(
        id: String,
        liked: Boolean,
        downloadState: Int = 0,
    ) = SongEntity(
        videoId = id,
        artistName = listOf("Artista $id"),
        duration = "3:00",
        durationSeconds = 180,
        isAvailable = true,
        isExplicit = false,
        likeStatus = "INDIFFERENT",
        title = "Brano $id",
        videoType = "MUSIC_VIDEO_TYPE_ATV",
        category = null,
        resultType = null,
        liked = liked,
        downloadState = downloadState,
    )

    @Test
    fun importsOnlyTheLibraryAndKeepsWhatIsAlreadyHere() =
        runBlocking {
            // Il backup di SimpMusic
            val backup = open("backup.db")
            backup.getDatabaseDao().apply {
                insertSong(song("a", liked = true, downloadState = 3))
                insertSong(song("b", liked = true))
                insertSong(song("c", liked = false)) // solo in playlist
                insertSong(song("d", liked = false)) // né preferito né in playlist: non va importato
                insertSong(song("x", liked = true)) // già presente qui ma non preferito
                insertArtist(ArtistEntity(channelId = "art1", name = "Artista 1", thumbnails = null, followed = true))
                insertArtist(ArtistEntity(channelId = "art2", name = "Artista 2", thumbnails = null, followed = false))
                val pl = insertLocalPlaylist(LocalPlaylistEntity(title = "Viaggio", syncId = "sync-1"))
                insertPairSongLocalPlaylist(PairSongLocalPlaylist(playlistId = pl, songId = "c", position = 0))
                insertPairSongLocalPlaylist(PairSongLocalPlaylist(playlistId = pl, songId = "a", position = 1))
            }
            backup.close()

            // La nostra libreria, con dati già presenti
            val ours = open("ours.db")
            ours.getDatabaseDao().apply {
                insertSong(song("x", liked = false))
                insertSong(song("mine", liked = true))
                insertLocalPlaylist(LocalPlaylistEntity(title = "La mia playlist"))
            }

            val result = FavoritesImporter(ours).importFrom(File(dir, "backup.db").absolutePath)
            assertEquals(3, result.likedSongs)
            assertEquals(1, result.localPlaylists)
            assertEquals(1, result.artists)

            val dao = ours.getDatabaseDao()
            val liked = dao.getLikedSongs(100, 0).map { it.videoId }.toSet()
            assertEquals(setOf("a", "b", "x", "mine"), liked)
            assertEquals(null, dao.getSong("d"))
            assertEquals(0, dao.getSong("a")!!.downloadState) // i download dell'altra app non valgono qui
            assertTrue(dao.getSong("c") != null)

            val playlists = dao.getAllLocalPlaylists(100, 0)
            assertEquals(setOf("La mia playlist", "Viaggio"), playlists.map { it.title }.toSet())
            val viaggio = playlists.first { it.title == "Viaggio" }
            assertEquals(listOf("c", "a"), dao.getPlaylistPairSong(viaggio.id, 100, 0).map { it.songId })

            // Un secondo import dello stesso backup non duplica la playlist
            val again = FavoritesImporter(ours).importFrom(File(dir, "backup.db").absolutePath)
            assertEquals(0, again.localPlaylists)
            assertEquals(2, dao.getAllLocalPlaylists(100, 0).size)
            ours.close()
        }

    @Test
    fun rejectsAFileThatIsNotABackup() =
        runBlocking {
            val other = File(dir, "other.db")
            BundledSQLiteDriver().open(other.absolutePath).apply {
                prepare("CREATE TABLE foo (x INTEGER)").use { it.step() }
                close()
            }
            val ours = open("ours2.db")
            assertFailsWith<FavoritesImporter.NotABackupException> {
                FavoritesImporter(ours).importFrom(other.absolutePath)
            }
            ours.close()
        }
}
