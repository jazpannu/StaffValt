package com.pannulabs.staffvalt.security

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chunked AES-256-GCM so large files can be encrypted and decrypted as streams, without
 * holding the whole file in memory.
 *
 * File layout:
 *   magic "SVE1" (4 bytes) | nonce prefix (8 bytes) | segment* 
 * Each segment holds up to [SEGMENT_SIZE] bytes of plaintext plus a 16-byte GCM tag. Its nonce is
 * the 8-byte prefix followed by the 4-byte segment index, and its associated data is one byte that
 * is 1 for the last segment and 0 otherwise. That stops segments being reordered, dropped or the
 * file being cut short without the decryption failing.
 */
object StreamingAead {
    const val SEGMENT_SIZE = 64 * 1024
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val PREFIX_BYTES = 8
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
    private val random = SecureRandom()

    /** Encrypts everything in [input] to [output]. Neither stream is closed. Returns plaintext bytes read. */
    fun encrypt(key: ByteArray, input: InputStream, output: OutputStream): Long {
        require(key.size == 32) { "Key must be 256 bits" }
        val keySpec = SecretKeySpec(key, "AES")
        val prefix = ByteArray(PREFIX_BYTES).also { random.nextBytes(it) }
        output.write(MAGIC)
        output.write(prefix)

        var current = ByteArray(SEGMENT_SIZE)
        var currentLen = readFully(input, current)
        var next = ByteArray(SEGMENT_SIZE)
        var index = 0
        var total = 0L
        while (true) {
            val nextLen = if (currentLen == SEGMENT_SIZE) readFully(input, next) else 0
            val isLast = nextLen == 0
            output.write(sealSegment(keySpec, prefix, index, isLast, current, currentLen))
            total += currentLen
            if (isLast) break
            index++
            val tmp = current; current = next; next = tmp
            currentLen = nextLen
        }
        return total
    }

    /** Returns a stream that yields the plaintext of [input], verifying every segment. */
    fun decryptingStream(key: ByteArray, input: InputStream): InputStream {
        require(key.size == 32) { "Key must be 256 bits" }
        return DecryptingInputStream(SecretKeySpec(key, "AES"), input)
    }

    fun isEncryptedHeader(header: ByteArray): Boolean =
        header.size >= MAGIC.size && MAGIC.indices.all { header[it] == MAGIC[it] }

    private fun nonce(prefix: ByteArray, index: Int): ByteArray =
        ByteBuffer.allocate(PREFIX_BYTES + 4).put(prefix).putInt(index).array()

    private fun sealSegment(key: SecretKeySpec, prefix: ByteArray, index: Int, isLast: Boolean, data: ByteArray, len: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
        cipher.updateAAD(byteArrayOf(if (isLast) 1 else 0))
        return cipher.doFinal(data, 0, len)
    }

    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) break
            off += n
        }
        return off
    }

    private class DecryptingInputStream(
        private val key: SecretKeySpec,
        private val source: InputStream
    ) : InputStream() {
        private val prefix = ByteArray(PREFIX_BYTES)
        private var index = 0
        private var plain = ByteArray(0)
        private var pos = 0
        private var finished = false
        private var current = ByteArray(SEGMENT_SIZE + TAG_BYTES)
        private var currentLen: Int
        private var next = ByteArray(SEGMENT_SIZE + TAG_BYTES)

        init {
            val magic = ByteArray(MAGIC.size)
            if (readFully(source, magic) != MAGIC.size || !isEncryptedHeader(magic)) {
                throw IOException("Not a StaffValt encrypted file")
            }
            if (readFully(source, prefix) != PREFIX_BYTES) throw EOFException("Truncated header")
            currentLen = readFully(source, current)
            if (currentLen < TAG_BYTES) throw EOFException("Truncated file")
        }

        private fun fill(): Boolean {
            if (finished) return false
            val full = currentLen == current.size
            val nextLen = if (full) readFully(source, next) else 0
            val isLast = nextLen == 0
            if (!isLast && nextLen < TAG_BYTES) throw EOFException("Truncated segment")
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
                cipher.updateAAD(byteArrayOf(if (isLast) 1 else 0))
                plain = cipher.doFinal(current, 0, currentLen)
            } catch (e: GeneralSecurityException) {
                throw IOException("Encrypted file is damaged or was tampered with", e)
            }
            pos = 0
            if (isLast) {
                finished = true
            } else {
                index++
                val tmp = current; current = next; next = tmp
                currentLen = nextLen
            }
            return true
        }

        override fun read(): Int {
            while (pos >= plain.size) if (!fill()) return -1
            return plain[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= plain.size) if (!fill()) return -1
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun close() = source.close()
    }
}
