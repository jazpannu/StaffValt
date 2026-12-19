package com.pannulabs.staffvalt.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.pannulabs.staffvalt.data.model.DocumentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM employee_documents ORDER BY updatedAt DESC")
    fun getAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM employee_documents WHERE category = :category ORDER BY updatedAt DESC")
    fun getDocumentsByCategory(category: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM employee_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): DocumentEntity?

    @Query("SELECT * FROM employee_documents WHERE id = :id LIMIT 1")
    fun getDocumentByIdFlow(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM employee_documents WHERE syncStatus != 'SYNCED'")
    suspend fun getUnsyncedDocuments(): List<DocumentEntity>

    @Query("SELECT * FROM employee_documents ORDER BY id")
    suspend fun getAllDocumentsOnce(): List<DocumentEntity>

    @Query("SELECT * FROM employee_documents WHERE expiryDate IS NOT NULL AND expiryDate != ''")
    suspend fun getDocumentsWithExpiry(): List<DocumentEntity>

    @Query("UPDATE employee_documents SET syncStatus = :status, syncErrorMessage = :errorMessage WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, errorMessage: String?)

    @Query("SELECT COUNT(*) FROM employee_documents")
    fun getTotalDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM employee_documents WHERE category = 'PERSONAL'")
    fun getPersonalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM employee_documents WHERE category = 'SERVICE'")
    fun getServiceCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM employee_documents WHERE syncStatus = 'SYNCED'")
    fun getSyncedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Delete
    suspend fun deleteDocument(document: DocumentEntity)

    @Query("DELETE FROM employee_documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("""
        UPDATE employee_documents 
        SET syncStatus = :status, 
            driveFileId = :driveFileId, 
            driveWebViewLink = :driveLink, 
            driveFolderId = :folderId,
            lastSyncedAt = :syncedAt,
            syncErrorMessage = :errorMessage,
            updatedAt = :now
        WHERE id = :id
    """)
    suspend fun updateSyncStatus(
        id: Long,
        status: String,
        driveFileId: String?,
        driveLink: String?,
        folderId: String?,
        syncedAt: Long?,
        errorMessage: String?,
        now: Long = System.currentTimeMillis()
    )
}
