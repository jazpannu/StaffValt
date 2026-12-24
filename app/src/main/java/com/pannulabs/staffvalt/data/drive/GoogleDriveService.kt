package com.pannulabs.staffvalt.data.drive

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.util.concurrent.TimeUnit

data class DriveFolderInfo(val id: String, val name: String, val webViewLink: String)

data class DriveUploadResult(val fileId: String, val name: String, val webViewLink: String)

data class DriveProfile(val email: String, val displayName: String?, val photoUrl: String?)

/** A file this app put on Google Drive. Times are in epoch milliseconds. */
data class DriveFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val description: String? = null,
    val webViewLink: String? = null,
    val parentId: String? = null,
    val createdAt: Long? = null,
    val modifiedAt: Long? = null
)

/** An HTTP error from the Drive API. [isRetryable] is true for rate limits and server errors. */
class DriveHttpException(val code: Int, message: String) : IOException(message) {
    val isRetryable: Boolean get() = code == 408 || code == 429 || code >= 500 ||
        // Drive also reports rate limits as 403.
        (code == 403 && message.orEmpty().contains(Regex("rate ?limit", RegexOption.IGNORE_CASE)))
    val isAuthError: Boolean get() = code == 401
    val isNotFound: Boolean get() = code == 404
}

/** Content to upload, opened as a fresh stream for each attempt. */
class UploadSource(
    val mimeType: String,
    val length: Long,
    val open: () -> InputStream
)

/** Calls the Google Drive REST API v3 directly with OkHttp. */
class GoogleDriveService(private val api: String = API) {
    private val tag = "GoogleDriveService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=UTF-8".toMediaType()

    suspend fun fetchProfile(accessToken: String): DriveProfile = withContext(Dispatchers.IO) {
        val url = "$api/about".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "user(displayName,emailAddress,photoLink)")
            .build()
        val json = execute(Request.Builder().url(url).bearer(accessToken).get().build())
        val user = json.getJSONObject("user")
        DriveProfile(
            email = user.getString("emailAddress"),
            displayName = user.optString("displayName").takeIf { it.isNotBlank() },
            photoUrl = user.optString("photoLink").takeIf { it.isNotBlank() }
        )
    }

    /**
     * Returns the "StaffVault Documents" folder: the one saved earlier if it still exists,
     * otherwise one this app created before, otherwise a new one.
     */
    suspend fun getOrCreateFolder(accessToken: String, knownFolderId: String?): DriveFolderInfo =
        withContext(Dispatchers.IO) {
            if (!knownFolderId.isNullOrBlank()) {
                try {
                    val url = "$api/files/$knownFolderId".toHttpUrl().newBuilder()
                        .addQueryParameter("fields", "id,name,webViewLink,trashed")
                        .build()
                    val json = execute(Request.Builder().url(url).bearer(accessToken).get().build())
                    if (!json.optBoolean("trashed", false)) return@withContext json.toFolder()
                } catch (e: DriveHttpException) {
                    if (!e.isNotFound) throw e
                }
            }

            val query = "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false"
            val searchUrl = "$api/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("spaces", "drive")
                .addQueryParameter("fields", "files(id,name,webViewLink)")
                .build()
            val found = execute(Request.Builder().url(searchUrl).bearer(accessToken).get().build())
                .optJSONArray("files")
            if (found != null && found.length() > 0) {
                return@withContext found.getJSONObject(0).toFolder()
            }

            val meta = JSONObject()
                .put("name", FOLDER_NAME)
                .put("mimeType", FOLDER_MIME)
                .put("description", "StaffVault backups of personal and service documents.")
            val createUrl = "$api/files".toHttpUrl().newBuilder()
                .addQueryParameter("fields", "id,name,webViewLink")
                .build()
            val created = execute(
                Request.Builder().url(createUrl).bearer(accessToken)
                    .post(meta.toString().toRequestBody(jsonType)).build()
            )
            Log.d(tag, "Created Drive folder ${created.getString("id")}")
            created.toFolder()
        }

    /**
     * Uploads [source] with a resumable upload, which works for files of any size and streams the
     * content instead of loading it into memory. When [existingFileId] is given the existing Drive
     * file is updated in place, so re-syncing never creates duplicates. If that file is gone, a
     * new one is created in [folderId].
     */
    suspend fun upload(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        name: String,
        description: String,
        source: UploadSource
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        if (!existingFileId.isNullOrBlank()) {
            try {
                return@withContext resumableUpload(accessToken, existingFileId, null, name, description, source)
            } catch (e: DriveHttpException) {
                if (!e.isNotFound) throw e
                Log.i(tag, "Drive file $existingFileId no longer exists; uploading a new copy")
            }
        }
        resumableUpload(accessToken, null, folderId, name, description, source)
    }

    private fun resumableUpload(
        accessToken: String,
        fileId: String?,
        parentId: String?,
        name: String,
        description: String,
        source: UploadSource
    ): DriveUploadResult {
        val meta = JSONObject().put("name", name).put("description", description)
        if (parentId != null) meta.put("parents", JSONArray().put(parentId))
        val base = if (fileId == null) "$UPLOAD_API/files" else "$UPLOAD_API/files/$fileId"
        val url = base.toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "resumable")
            .addQueryParameter("fields", "id,name,webViewLink")
            .build()
        val startBuilder = Request.Builder().url(url).bearer(accessToken)
            .header("X-Upload-Content-Type", source.mimeType)
        if (source.length >= 0) startBuilder.header("X-Upload-Content-Length", source.length.toString())
        val metaBody = meta.toString().toRequestBody(jsonType)
        val start = if (fileId == null) startBuilder.post(metaBody).build() else startBuilder.patch(metaBody).build()

        val sessionUrl = client.newCall(start).execute().use { response ->
            if (!response.isSuccessful) {
                throw DriveHttpException(response.code, "Drive upload start failed: HTTP ${response.code} ${response.body?.string().orEmpty().take(300)}")
            }
            response.header("Location") ?: throw IOException("Drive did not return an upload session")
        }

        val content = object : RequestBody() {
            override fun contentType(): MediaType = source.mimeType.toMediaType()
            override fun contentLength(): Long = source.length
            override fun writeTo(sink: BufferedSink) {
                source.open().source().use { sink.writeAll(it) }
            }
        }
        val json = execute(Request.Builder().url(sessionUrl).put(content).build())
        val id = json.getString("id")
        return DriveUploadResult(
            fileId = id,
            name = json.optString("name", name),
            webViewLink = json.optString("webViewLink").ifBlank { "https://drive.google.com/file/d/$id/view" }
        )
    }

    /**
     * Lists every file this app put on the user's Drive, except folders and the trash. The
     * drive.file scope hides everything else, so nothing needs filtering by folder and files the
     * user moved are still found.
     */
    suspend fun listFiles(accessToken: String): List<DriveFile> = withContext(Dispatchers.IO) {
        val files = mutableListOf<DriveFile>()
        var pageToken: String? = null
        do {
            val url = "$api/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", "mimeType != '$FOLDER_MIME' and trashed = false")
                .addQueryParameter("spaces", "drive")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter(
                    "fields",
                    "nextPageToken,files(id,name,mimeType,description,webViewLink,parents,createdTime,modifiedTime)"
                )
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = execute(Request.Builder().url(url).bearer(accessToken).get().build())
            json.optJSONArray("files")?.let { page ->
                for (i in 0 until page.length()) files += page.getJSONObject(i).toDriveFile()
            }
            pageToken = json.optString("nextPageToken").ifBlank { null }
        } while (pageToken != null)
        files
    }

    /** Downloads a file's content, passing it to [read] as a stream. */
    suspend fun <T> download(accessToken: String, fileId: String, read: (InputStream) -> T): T =
        withContext(Dispatchers.IO) {
            val url = "$api/files/$fileId".toHttpUrl().newBuilder().addQueryParameter("alt", "media").build()
            client.newCall(Request.Builder().url(url).bearer(accessToken).get().build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw DriveHttpException(response.code, "Drive download failed: HTTP ${response.code} ${response.body?.string().orEmpty().take(300)}")
                }
                val body = response.body ?: throw IOException("Drive returned no content")
                read(body.byteStream())
            }
        }

    suspend fun deleteDriveFile(accessToken: String, fileId: String): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$api/files/$fileId").bearer(accessToken).delete().build()
        try {
            client.newCall(request).execute().use { it.isSuccessful || it.code == 404 }
        } catch (e: IOException) {
            Log.e(tag, "Error deleting Drive file $fileId", e)
            false
        }
    }

    private fun execute(request: Request): JSONObject =
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveHttpException(response.code, "Drive request failed: HTTP ${response.code} ${body.take(300)}")
            }
            if (body.isBlank()) JSONObject() else JSONObject(body)
        }

    private fun Request.Builder.bearer(token: String) = header("Authorization", "Bearer $token")

    private fun JSONObject.toDriveFile() = DriveFile(
        id = getString("id"),
        name = optString("name"),
        mimeType = optString("mimeType").ifBlank { "application/octet-stream" },
        description = optString("description").ifBlank { null },
        webViewLink = optString("webViewLink").ifBlank { null },
        parentId = optJSONArray("parents")?.optString(0)?.ifBlank { null },
        createdAt = time("createdTime"),
        modifiedAt = time("modifiedTime")
    )

    private fun JSONObject.time(key: String): Long? =
        optString(key).ifBlank { null }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

    private fun JSONObject.toFolder(): DriveFolderInfo {
        val id = getString("id")
        return DriveFolderInfo(
            id = id,
            name = optString("name", FOLDER_NAME),
            webViewLink = optString("webViewLink").ifBlank { "https://drive.google.com/drive/folders/$id" }
        )
    }

    companion object {
        const val FOLDER_NAME = "StaffVault Documents"
        const val MANIFEST_NAME = "StaffVault_Catalog_Manifest.json"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD_API = "https://www.googleapis.com/upload/drive/v3"
    }
}
