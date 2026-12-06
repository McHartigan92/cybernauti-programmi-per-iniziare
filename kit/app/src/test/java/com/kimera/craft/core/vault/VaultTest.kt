package com.kimera.craft.core.vault

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun chunkedStreamRoundTripAndTamperDetection() {
        val key = VaultCrypto.deriveKey("segreto".toCharArray(), ByteArray(16), 1000)
        for (size in listOf(0, 10, 256 * 1024, 256 * 1024 + 1, 700_000)) {
            val data = Random(size).nextBytes(size)
            val enc = ByteArrayOutputStream().also { VaultCrypto.encryptStream(key, ByteArrayInputStream(data), it) }.toByteArray()
            val dec = ByteArrayOutputStream().also { VaultCrypto.decryptStream(key, ByteArrayInputStream(enc), it) }.toByteArray()
            assertArrayEquals(data, dec)
            if (size > 0) {
                enc[enc.size / 2] = (enc[enc.size / 2].toInt() xor 1).toByte()
                assertTrue(runCatching { VaultCrypto.decryptStream(key, ByteArrayInputStream(enc), ByteArrayOutputStream()) }.isFailure)
            }
        }
        val other = VaultCrypto.deriveKey("altra".toCharArray(), ByteArray(16), 1000)
        val enc = VaultCrypto.encrypt(key, "ciao".toByteArray())
        assertTrue(runCatching { VaultCrypto.decrypt(other, enc) }.isFailure)
    }

    @Test fun setupUnlockEntriesAudioAndPasswordChange() = runBlocking {
        val dir = File(tmp.root, "vault")
        val v = VaultStore(dir)
        assertFalse(v.isSetUp)
        v.setup("1234pass")
        assertTrue(v.unlocked)

        val wav = File(tmp.root, "rec.wav").apply { writeBytes(Random(1).nextBytes(300_000)) }
        val original = wav.readBytes()
        val audio = v.importAudio(wav)
        assertFalse("il file in chiaro va cancellato", wav.exists())
        v.save(VaultEntry(kind = EntryKind.DIARY, text = "Oggi è una bella giornata", createdAt = 1_000))
        v.save(VaultEntry(kind = EntryKind.MEMO, title = "Spesa", audio = audio, durationMs = 9000, transcript = "latte e pane", transcriptState = TranscriptState.DONE))

        // nulla in chiaro su disco
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val s = String(f.readBytes(), Charsets.ISO_8859_1)
            assertFalse(f.name, s.contains("bella giornata") || s.contains("latte e pane"))
        }

        v.lock()
        assertFalse(v.unlocked)
        assertTrue(v.entries.isEmpty())
        assertFalse(VaultStore(dir).unlock("sbagliata"))

        val v2 = VaultStore(dir)
        assertTrue(v2.unlock("1234pass"))
        assertEquals(2, v2.entries.size)
        val memo = v2.entries.first { it.kind == EntryKind.MEMO }
        assertEquals("latte e pane", memo.transcript)
        assertArrayEquals(original, v2.audioToTemp(memo, File(tmp.root, "play")).readBytes())

        assertFalse(v2.changePassword("sbagliata", "nuova123"))
        assertTrue(v2.changePassword("1234pass", "nuova123"))
        val v3 = VaultStore(dir)
        assertFalse(v3.unlock("1234pass"))
        assertTrue(v3.unlock("nuova123"))
        assertArrayEquals(original, v3.audioToTemp(v3.entries.first { it.isVoice }, File(tmp.root, "play2")).readBytes())

        v3.delete(v3.entries.first { it.isVoice })
        assertEquals(1, v3.entries.size)
        assertEquals(0, File(dir, "audio").listFiles()!!.size)
    }

    @Test fun memosMoveOutOfVaultWithAudioAndDueDate() = runBlocking {
        val v = VaultStore(File(tmp.root, "vault"))
        v.setup("pass1234")
        val wav = File(tmp.root, "m.wav").apply { writeBytes(Random(7).nextBytes(50_000)) }
        val original = wav.readBytes()
        val audio = v.importAudio(wav)
        v.save(VaultEntry(kind = EntryKind.DIARY, text = "diario"))
        v.save(VaultEntry(kind = EntryKind.MEMO, title = "Dentista", audio = audio, dueAt = 1_800_000_000_000L))

        val memos = MemoStore(File(tmp.root, "memo"))
        assertEquals(1, v.moveMemosTo(memos))
        assertEquals(listOf(EntryKind.DIARY), v.entries.map { it.kind })
        val m = memos.entries.single()
        assertEquals("Dentista", m.title)
        assertEquals(1_800_000_000_000L, m.dueAt)
        assertArrayEquals(original, memos.audioToTemp(m, File(tmp.root, "p")).readBytes())

        // l'archivio dei memo si rilegge dal disco
        val again = MemoStore(File(tmp.root, "memo"))
        assertEquals(1_800_000_000_000L, again.entries.single().dueAt)
        assertEquals(0, v.moveMemosTo(again))
    }

    @Test fun memoKeepsItsCalendarEventsAcrossRestarts() = runBlocking {
        val dir = File(tmp.root, "memo2")
        val m = MemoStore(dir)
        m.save(VaultEntry(kind = EntryKind.MEMO, title = "Riunione", dueAt = 1_900_000_000_000L, calendarEvents = listOf(11L, 42L)))
        val again = MemoStore(dir).entries.single()
        assertEquals(listOf(11L, 42L), again.calendarEvents)
        assertEquals(1_900_000_000_000L, again.dueAt)
        // le voci salvate dalle versioni precedenti (senza il campo) si leggono ancora
        val old = VaultEntry.fromJson(org.json.JSONObject("""{"id":"x","kind":"MEMO","createdAt":1}"""))
        assertEquals(emptyList<Long>(), old.calendarEvents)
        assertEquals(null, old.dueAt)
    }
}
