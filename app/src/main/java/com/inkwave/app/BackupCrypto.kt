package com.inkwave.app

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional password for a backup file. The ZIP is cut into 64 KB pieces and each piece is locked with AES 256 GCM,
 * so even a big backup never has to fit in memory. The key comes from the password with PBKDF2 (SHA 256) and a random salt.
 * Every piece knows its place and whether it is the last one, so a missing, moved or cut off piece is noticed.
 * Free of Android parts so it can be tested on a computer.
 */
object BackupCrypto {
    class PasswordNeeded : Exception("This backup is protected with a password.")
    class WrongPassword : Exception("Wrong password, or the backup is damaged.")

    private val MAGIC = "INKWAVEENC1\n".toByteArray(Charsets.US_ASCII)
    private const val CHUNK = 65536
    private const val ITER = 120000
    private const val SALT = 16
    private const val PREFIX = 8
    private const val TAG_BITS = 128

    fun isEncrypted(file: File): Boolean = try {
        file.inputStream().use { startsEncrypted(it) }
    } catch (e: Exception) { false }

    /** Reads the first bytes only. Use a stream that supports nothing special; it is not rewound. */
    fun startsEncrypted(input: InputStream): Boolean {
        val b = ByteArray(MAGIC.size)
        var n = 0
        while (n < b.size) {
            val r = input.read(b, n, b.size - n)
            if (r < 0) return false
            n += r
        }
        return b.contentEquals(MAGIC)
    }

    private fun key(password: CharArray, salt: ByteArray, iter: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iter, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally { spec.clearPassword() }
    }

    private fun nonce(prefix: ByteArray, index: Int): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(index).array()

    private fun aad(index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(5).putInt(index).put(if (last) 1 else 0).array()

    fun encrypt(input: InputStream, output: OutputStream, password: String, iterations: Int = ITER) {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT).also { rnd.nextBytes(it) }
        val prefix = ByteArray(PREFIX).also { rnd.nextBytes(it) }
        val k = key(password.toCharArray(), salt, iterations)
        val out = DataOutputStream(output)
        out.write(MAGIC)
        out.writeInt(iterations)
        out.write(salt)
        out.write(prefix)
        var cur = ByteArray(CHUNK)
        var curLen = readFull(input, cur)
        var index = 0
        while (true) {
            val next = ByteArray(CHUNK)
            val nextLen = if (curLen == CHUNK) readFull(input, next) else 0
            val last = nextLen == 0
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
            c.updateAAD(aad(index, last))
            val enc = c.doFinal(cur, 0, curLen)
            out.writeInt(enc.size)
            out.write(enc)
            if (last) break
            cur = next
            curLen = nextLen
            index++
        }
        out.flush()
    }

    private fun readFull(input: InputStream, b: ByteArray): Int {
        var n = 0
        while (n < b.size) {
            val r = input.read(b, n, b.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    /** Throws [PasswordNeeded] for an empty password and [WrongPassword] when the password or the file is wrong. */
    fun decrypt(input: InputStream, output: OutputStream, password: String) {
        val push = java.io.PushbackInputStream(input, 1)
        val inp = DataInputStream(push)
        try {
            val head = ByteArray(MAGIC.size)
            inp.readFully(head)
            if (!head.contentEquals(MAGIC)) throw WrongPassword()
            if (password.isEmpty()) throw PasswordNeeded()
            val iter = inp.readInt()
            if (iter < 1000 || iter > 5_000_000) throw WrongPassword()
            val salt = ByteArray(SALT)
            val prefix = ByteArray(PREFIX)
            inp.readFully(salt)
            inp.readFully(prefix)
            val k = key(password.toCharArray(), salt, iter)
            var index = 0
            while (true) {
                val len = inp.readInt()
                if (len < 16 || len > CHUNK + 16) throw WrongPassword()
                val enc = ByteArray(len)
                inp.readFully(enc)
                val peek = push.read()
                val last = peek < 0
                if (!last) push.unread(peek)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
                c.updateAAD(aad(index, last))
                output.write(c.doFinal(enc))
                if (last) break
                index++
            }
            output.flush()
        } catch (e: EOFException) {
            throw WrongPassword()
        } catch (e: AEADBadTagException) {
            throw WrongPassword()
        }
    }
}
