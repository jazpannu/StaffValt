package com.example.data.drive

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class DriveFolderInfo(
    val id: String,
    val name: String,
    val webViewLink: String
)

data class DriveUploadResult(
    val fileId: String,
    val name: String,
    val webViewLink: String,
    val sizeBytes: Long
)

class GoogleDriveService(private val context: Context) {
    private val tag = "GoogleDriveService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val folderName = "StaffVault Documents"

    /**
     * Finds or creates the dedicated "StaffVault Documents" folder in user's Google Drive.
     */
    suspend fun getOrCreateStaffVaultFolder(accessToken: String): DriveFolderInfo = withContext(Dispatchers.IO) {
        // First, check if folder already exists
        val query = "name = '$folderName' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val searchUrl = "https://www.googleapis.com/drive/v3/files?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,webViewLink)"

        val searchRequest = Request.Builder()
            .url(searchUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(searchRequest).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                val json = JSONObject(body)
                val filesArray = json.optJSONArray("files")
                if (filesArray != null && filesArray.length() > 0) {
                    val folderObj = filesArray.getJSONObject(0)
                    val id = folderObj.getString("id")
                    val name = folderObj.getString("name")
                    val link = folderObj.optString("webViewLink", "https://drive.google.com/drive/folders/$id")
                    Log.d(tag, "Found existing Drive folder: $id")
                    return@withContext DriveFolderInfo(id, name, link)
                }
            } else {
                Log.w(tag, "Search folder failed with HTTP ${response.code}: $body")
            }
        }

        // Folder not found; create it
        val createUrl = "https://www.googleapis.com/drive/v3/files?fields=id,name,webViewLink"
        val folderMeta = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
            put("description", "Dedicated storage folder for StaffVault employee personal and service documents.")
        }

        val createRequest = Request.Builder()
            .url(createUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .post(folderMeta.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        client.newCall(createRequest).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Failed to create Drive folder: HTTP ${response.code} - $body")
            }
            val json = JSONObject(body)
            val id = json.getString("id")
            val name = json.optString("name", folderName)
            val link = json.optString("webViewLink", "https://drive.google.com/drive/folders/$id")
            Log.d(tag, "Successfully created new Drive folder: $id")
            return@withContext DriveFolderInfo(id, name, link)
        }
    }

    /**
     * Uploads a document file to the designated Google Drive folder via multipart upload.
     */
    suspend fun uploadDocumentFile(
        accessToken: String,
        folderId: String,
        file: File,
        displayName: String,
        mimeType: String,
        description: String
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        val uploadUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink,size"
        val boundary = "StaffVaultBoundary" + System.currentTimeMillis()

        val metadataJson = JSONObject().apply {
            put("name", displayName)
            put("parents", JSONArray().put(folderId))
            put("description", description)
        }

        val baos = ByteArrayOutputStream()
        val writer = baos.bufferedWriter(Charsets.UTF_8)

        // Part 1: Metadata
        writer.write("--$boundary\r\n")
        writer.write("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writer.write(metadataJson.toString())
        writer.write("\r\n")
        writer.flush()

        // Part 2: File content
        writer.write("--$boundary\r\n")
        writer.write("Content-Type: $mimeType\r\n\r\n")
        writer.flush()

        file.inputStream().use { input ->
            input.copyTo(baos)
        }
        baos.flush()

        writer.write("\r\n--$boundary--\r\n")
        writer.flush()

        val requestBody = baos.toByteArray().toRequestBody("multipart/related; boundary=$boundary".toMediaType())

        val request = Request.Builder()
            .url(uploadUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Google Drive upload failed: HTTP ${response.code} - $body")
            }
            val json = JSONObject(body)
            val id = json.getString("id")
            val name = json.optString("name", displayName)
            val webLink = json.optString("webViewLink", "https://drive.google.com/file/d/$id/view?usp=drivesdk")
            val size = json.optLong("size", file.length())

            Log.d(tag, "Uploaded $displayName to Drive, ID: $id")
            DriveUploadResult(id, name, webLink, size)
        }
    }

    /**
     * Uploads or updates an entire catalog manifest to the folder.
     */
    suspend fun uploadCatalogManifest(
        accessToken: String,
        folderId: String,
        manifestJsonString: String
    ): String = withContext(Dispatchers.IO) {
        val uploadUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink"
        val boundary = "StaffVaultCatalogBoundary" + System.currentTimeMillis()

        val metadata = JSONObject().apply {
            put("name", "StaffVault_Catalog_Manifest.json")
            put("parents", JSONArray().put(folderId))
            put("description", "Index manifest of employee documents backed up by StaffVault.")
        }

        val baos = ByteArrayOutputStream()
        val writer = baos.bufferedWriter(Charsets.UTF_8)

        writer.write("--$boundary\r\n")
        writer.write("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writer.write(metadata.toString())
        writer.write("\r\n--$boundary\r\n")
        writer.write("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writer.write(manifestJsonString)
        writer.write("\r\n--$boundary--\r\n")
        writer.flush()

        val requestBody = baos.toByteArray().toRequestBody("multipart/related; boundary=$boundary".toMediaType())
        val request = Request.Builder()
            .url(uploadUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                Log.w(tag, "Manifest sync warning: HTTP ${response.code}")
                return@withContext ""
            }
            val json = JSONObject(body)
            json.optString("id", "")
        }
    }

    /**
     * Deletes a file from Google Drive.
     */
    suspend fun deleteDriveFile(accessToken: String, fileId: String): Boolean = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/drive/v3/files/$fileId"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                response.isSuccessful || response.code == 404
            }
        } catch (e: Exception) {
            Log.e(tag, "Error deleting drive file $fileId", e)
            false
        }
    }
}
