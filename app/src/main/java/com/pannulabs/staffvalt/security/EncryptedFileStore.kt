package com.pannulabs.staffvalt.security

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.util.UUID

/** Stores document attachments encrypted on the device's private storage. */
class EncryptedFileStore(private val context: Context, private val keyVault: KeyVault) {
    private val dir: File
        get() = File(context.noBackupFilesDir, "vault_files").apply { mkdirs() }

    private val shareDir: File
        get() = File(context.cacheDir, "shared").apply { mkdirs() }

    private val key: ByteArray by lazy { keyVault.secret(KeyVault.FILE_KEY) }

    /** Copies [uri] into the vault, encrypted. Returns the stored file and the plaintext size. */
    fun importUri(uri: Uri): Pair<File, Long> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open the selected file")
        return input.use { importStream(it) }
    }

    fun importStream(input: InputStream): Pair<File, Long> {
        val target = File(dir, "${UUID.randomUUID()}.enc")
        try {
            val size = target.outputStream().buffered().use { out -> StreamingAead.encrypt(key, input, out) }
            return target to size
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun openPlaintext(file: File): InputStream =
        StreamingAead.decryptingStream(key, file.inputStream().buffered())

    fun readAll(file: File): ByteArray = openPlaintext(file).use { it.readBytes() }

    /**
     * Writes a plaintext copy into the cache so another app can open or receive it through
     * the FileProvider. Copies are deleted by [clearSharedCopies].
     */
    fun exportForSharing(file: File, displayName: String): File {
        val safe = FileNames.safe(displayName)
        val out = File(File(shareDir, UUID.randomUUID().toString()).apply { mkdirs() }, safe)
        openPlaintext(file).use { input -> out.outputStream().use { input.copyTo(it) } }
        return out
    }

    fun clearSharedCopies() {
        shareDir.deleteRecursively()
    }

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }
}
