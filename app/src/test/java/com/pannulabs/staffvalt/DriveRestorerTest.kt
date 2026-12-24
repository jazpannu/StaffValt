package com.pannulabs.staffvalt

import com.pannulabs.staffvalt.data.drive.BackupCatalog
import com.pannulabs.staffvalt.data.drive.DriveHttpException
import com.pannulabs.staffvalt.data.drive.DriveRestorer
import com.pannulabs.staffvalt.data.drive.GoogleDriveService
import com.pannulabs.staffvalt.data.drive.RestoreResult
import com.pannulabs.staffvalt.data.drive.RestoreTarget
import com.pannulabs.staffvalt.data.model.DocumentEntity
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Restores from a pretend Google Drive. */
class DriveRestorerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val server = MockWebServer()
    private val pages = mutableListOf<List<JSONObject>>()
    private val contents = mutableMapOf<String, MockResponse>()
    private val saved = mutableListOf<DocumentEntity>()

    private val target = object : RestoreTarget {
        override suspend fun knownDriveIds() = saved.mapNotNull { it.driveFileId }.toSet()
        override fun store(input: InputStream): Pair<File, Long> {
            val file = tmp.newFile()
            return file to file.outputStream().use { input.copyTo(it) }
        }
        override suspend fun insert(document: DocumentEntity) {
            saved += document
        }
    }

    private lateinit var restorer: DriveRestorer

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.getHeader("Authorization") != "Bearer tok") return MockResponse().setResponseCode(401)
                val url = request.requestUrl!!
                val id = url.pathSegments.last()
                if (id != "files") return contents[id]?.clone() ?: MockResponse().setResponseCode(404)
                val page = url.queryParameter("pageToken")?.toInt() ?: 0
                val body = JSONObject().put("files", JSONArray(pages[page]))
                if (page + 1 < pages.size) body.put("nextPageToken", "${page + 1}")
                return MockResponse().setBody(body.toString())
            }
        }
        server.start()
        restorer = DriveRestorer(GoogleDriveService(server.url("/drive/v3").toString()), target)
    }

    @After
    fun stop() = server.shutdown()

    private fun file(id: String, name: String, mime: String, modified: String = "2026-01-01T00:00:00.000Z") =
        JSONObject().put("id", id).put("name", name).put("mimeType", mime).put("modifiedTime", modified)

    private fun catalog(id: String, modified: String) =
        file(id, GoogleDriveService.MANIFEST_NAME, "application/json", modified)

    private fun restore(): RestoreResult = runBlocking {
        val (catalogs, files) = restorer.findMissing("tok")
        restorer.restore("tok", catalogs, files) { _, _ -> }
    }

    private val passport = DocumentEntity(
        title = "Passport", category = "PERSONAL", docType = "Passport", documentNumber = "NEW",
        localFilePath = "x", fileName = "p.pdf", mimeType = "application/pdf", driveFileId = "f1"
    )

    @Test
    fun restoresFilesAndDetailsFromEveryPageAndCatalog() {
        val order = passport.copy(title = "Order", category = "SERVICE", docType = "Transfer Order", documentNumber = "7", driveFileId = "f2")
        pages += listOf(file("f1", "Passport (PERSONAL).pdf", "application/pdf"), catalog("old", "2025-01-01T00:00:00Z"))
        pages += listOf(file("f2", "Order (SERVICE).pdf", "application/pdf"), catalog("new", "2026-01-01T00:00:00Z"))
        // A newer install's catalog doesn't list f2; the older one does, with stale details for f1.
        contents["old"] = MockResponse().setBody(BackupCatalog.toJson(listOf(passport.copy(documentNumber = "OLD"), order)))
        contents["new"] = MockResponse().setBody(BackupCatalog.toJson(listOf(passport)))
        contents["f1"] = MockResponse().setBody("one")
        contents["f2"] = MockResponse().setBody("two!")

        assertEquals(RestoreResult(2, 2, 0), restore())
        assertEquals(listOf("NEW", "7"), saved.map { it.documentNumber })
        assertEquals(listOf("one", "two!"), saved.map { File(it.localFilePath!!).readText() })
        assertEquals(listOf(3L, 4L), saved.map { it.fileSizeBytes })

        // Running it again brings back nothing twice.
        assertEquals(RestoreResult(0, 0, 0), restore())
        assertEquals(2, saved.size)
    }

    @Test
    fun restoresARecordWithoutAnAttachment() {
        val record = passport.copy(localFilePath = null, fileName = null, notes = "Kept at home")
        pages += listOf(file("f1", "Passport (PERSONAL) record.txt", "text/plain"))
        contents["f1"] = MockResponse().setBody(BackupCatalog.recordText(record))
        restore()
        assertNull(saved.single().localFilePath)
        assertEquals("Kept at home", saved.single().notes)
    }

    @Test
    fun aRefusedFileDoesNotStopTheRest() {
        pages += listOf(file("gone", "A (SERVICE).pdf", "application/pdf"), file("f2", "B (SERVICE).pdf", "application/pdf"))
        contents["f2"] = MockResponse().setBody("two")
        assertEquals(RestoreResult(2, 1, 1), restore())
        assertEquals("B", saved.single().title)
    }

    @Test
    fun aBrokenDownloadIsRetriedLaterAndNeverSavedHalfDone() {
        pages += listOf(file("f1", "A (SERVICE).pdf", "application/pdf"), file("f2", "B (SERVICE).pdf", "application/pdf"))
        contents["f1"] = MockResponse().setBody("x".repeat(100_000)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        contents["f2"] = MockResponse().setBody("two")
        try {
            restore()
            fail("expected a network error")
        } catch (e: IOException) {
            assertTrue(e !is DriveHttpException)
        }
        assertEquals(listOf("B"), saved.map { it.title })
        contents["f1"] = MockResponse().setBody("whole")
        assertEquals(RestoreResult(1, 1, 0), restore())
        assertEquals("whole", File(saved.last().localFilePath!!).readText())
    }

    @Test
    fun rateLimitsAreRetryable() {
        assertTrue(DriveHttpException(403, "User Rate Limit Exceeded").isRetryable)
        assertTrue(!DriveHttpException(403, "The user does not have access").isRetryable)
    }
}
