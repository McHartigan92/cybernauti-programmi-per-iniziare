package com.kimera.craft.core.vault

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Cifratura della cassaforte: chiave AES-256 derivata dalla password (PBKDF2), dati in AES-GCM. */
object VaultCrypto {
    const val ITERATIONS = 150_000
    private const val IV = 12
    private const val TAG_BITS = 128
    private const val CHUNK = 256 * 1024
    private val MAGIC = "NKV1".toByteArray()
    private val random = SecureRandom()

    fun randomBytes(n: Int) = ByteArray(n).also(random::nextBytes)

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(key: SecretKey, plain: ByteArray): ByteArray {
        val iv = randomBytes(IV)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return iv + c.doFinal(plain)
    }

    /** Lancia un'eccezione se la chiave è sbagliata o i dati sono stati alterati. */
    fun decrypt(key: SecretKey, data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, data, 0, IV))
        return c.doFinal(data, IV, data.size - IV)
    }

    /**
     * Cifra un flusso a blocchi da 256 KB (ognuno con il suo IV e controllo di integrità):
     * così anche registrazioni lunghe non vanno tenute tutte in memoria.
     */
    fun encryptStream(key: SecretKey, input: InputStream, output: OutputStream) {
        val out = DataOutputStream(output)
        out.write(MAGIC)
        val buf = ByteArray(CHUNK)
        while (true) {
            var n = 0
            while (n < CHUNK) {
                val r = input.read(buf, n, CHUNK - n)
                if (r < 0) break
                n += r
            }
            if (n == 0) break
            val enc = encrypt(key, buf.copyOf(n))
            out.writeInt(enc.size)
            out.write(enc)
            if (n < CHUNK) break
        }
        out.flush()
    }

    fun decryptStream(key: SecretKey, input: InputStream, output: OutputStream) {
        val inp = DataInputStream(input)
        val magic = ByteArray(MAGIC.size)
        inp.readFully(magic)
        require(magic.contentEquals(MAGIC)) { "File della cassaforte non valido" }
        while (true) {
            val len = try { inp.readInt() } catch (e: EOFException) { break }
            require(len in 1..(CHUNK + 64)) { "File della cassaforte danneggiato" }
            val enc = ByteArray(len)
            inp.readFully(enc)
            output.write(decrypt(key, enc))
        }
        output.flush()
    }

    fun encryptFile(key: SecretKey, src: File, dest: File) =
        src.inputStream().use { i -> dest.outputStream().use { o -> encryptStream(key, i, o) } }

    fun decryptFile(key: SecretKey, src: File, dest: File) =
        src.inputStream().use { i -> dest.outputStream().use { o -> decryptStream(key, i, o) } }
}
