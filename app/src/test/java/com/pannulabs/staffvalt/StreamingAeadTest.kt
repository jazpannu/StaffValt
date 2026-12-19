package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.security.StreamingAead
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Random

class StreamingAeadTest {
    private val key = ByteArray(32) { it.toByte() }

    private fun encrypt(plain: ByteArray, k: ByteArray = key): ByteArray {
        val out = ByteArrayOutputStream()
        val n = StreamingAead.encrypt(k, ByteArrayInputStream(plain), out)
        assertEquals(plain.size.toLong(), n)
        return out.toByteArray()
    }

    private fun decrypt(cipher: ByteArray, k: ByteArray = key): ByteArray =
        StreamingAead.decryptingStream(k, ByteArrayInputStream(cipher)).use { it.readBytes() }

    @Test
    fun roundTrip_variousSizes() {
        val seg = StreamingAead.SEGMENT_SIZE
        for (size in listOf(0, 1, 100, seg - 1, seg, seg + 1, 3 * seg, 3 * seg + 17)) {
            val plain = ByteArray(size).also { Random(size.toLong()).nextBytes(it) }
            assertArrayEquals("size $size", plain, decrypt(encrypt(plain)))
        }
    }

    @Test
    fun ciphertext_doesNotContainPlaintext() {
        val plain = "PASSPORT Z1234567 PASSPORT Z1234567".toByteArray()
        val cipher = String(encrypt(plain), Charsets.ISO_8859_1)
        assertFalse(cipher.contains("Z1234567"))
    }

    @Test
    fun sameInput_givesDifferentCiphertext() {
        val plain = ByteArray(1000)
        assertFalse(encrypt(plain).contentEquals(encrypt(plain)))
    }

    @Test(expected = IOException::class)
    fun tamperedByte_isRejected() {
        val cipher = encrypt(ByteArray(5000) { 7 })
        cipher[cipher.size / 2] = (cipher[cipher.size / 2].toInt() xor 1).toByte()
        decrypt(cipher)
    }

    @Test(expected = IOException::class)
    fun truncatedAtSegmentBoundary_isRejected() {
        val seg = StreamingAead.SEGMENT_SIZE
        val cipher = encrypt(ByteArray(2 * seg + 10))
        // Header (12 bytes) plus exactly one full segment: looks complete but is not the last one.
        decrypt(cipher.copyOf(12 + seg + 16))
    }

    @Test(expected = IOException::class)
    fun wrongKey_isRejected() {
        val cipher = encrypt(ByteArray(10))
        decrypt(cipher, ByteArray(32) { 9 })
    }

    @Test(expected = IOException::class)
    fun plainFile_isRejected() {
        decrypt("just a normal file".toByteArray())
    }
}
