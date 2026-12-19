package com.pannulabs.staffvalt.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pannulabs.staffvalt.data.model.DocumentEntity
import com.pannulabs.staffvalt.security.KeyVault
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * The encrypted document database (SQLCipher). Its passphrase is a random key wrapped by the
 * Android Keystore, see [KeyVault].
 *
 * Schema changes must come with a Room migration: there is no destructive fallback, so an app
 * update can never silently wipe a user's documents. Exported schemas live in app/schemas.
 */
@Database(entities = [DocumentEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao

    companion object {
        const val NAME = "staffvalt_secure.db"

        /** Name of the unencrypted database used by versions before encryption was added. */
        const val LEGACY_NAME = "staff_vault_database"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context, keyVault: KeyVault): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext, keyVault).also { INSTANCE = it }
            }
        }

        private fun build(context: Context, keyVault: KeyVault): AppDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(keyVault.secret(KeyVault.DB_KEY))
            return Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .openHelperFactory(factory)
                .build()
        }
    }
}
