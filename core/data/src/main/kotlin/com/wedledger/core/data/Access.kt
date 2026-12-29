package com.wedledger.core.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.DefaultDispatcher
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.SystemTimeSource
import com.wedledger.core.common.TimeSource
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.security.DatabaseKey
import com.wedledger.core.security.KeystoreCipher
import com.wedledger.core.security.SecretFile
import com.wedledger.core.security.SecureFiles
import com.wedledger.core.security.Wrapper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Opens the encrypted database. There is no way back to an empty one: if the key or a migration doesn't fit, opening
 * fails and the file stays as it is.
 */
object Vault {
    fun open(context: Context, key: DatabaseKey, name: String = WedLedgerDatabase.NAME): WedLedgerDatabase {
        System.loadLibrary("sqlcipher")
        return builder(context, name).openHelperFactory { KeyedOnFirstUse(it, key::forSqlCipher) }.build()
    }

    /**
     * How an older database becomes a newer one, step by step. Version 1 is the first that was ever released, so the
     * list is still empty. There is no fallback that would empty the database when a step is missing: the app would
     * then refuse to open it, and SchemaTest fails long before that.
     */
    val MIGRATIONS: Array<Migration> = emptyArray()

    fun builder(context: Context, name: String) =
        Room.databaseBuilder(context, WedLedgerDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(*MIGRATIONS)
            .addCallback(ForeignKeys)

    object ForeignKeys : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }
}

/**
 * Fetches the key when the database is first used, on that background thread, and not while the first screen is being
 * drawn.
 */
private class KeyedOnFirstUse(
    private val config: SupportSQLiteOpenHelper.Configuration,
    private val key: () -> ByteArray,
) : SupportSQLiteOpenHelper {
    private var writeAhead: Boolean? = null
    private var opened: SupportSQLiteOpenHelper? = null

    @Synchronized
    private fun helper() =
        opened
            ?: SupportOpenHelperFactory(key()).create(config).also { h ->
                writeAhead?.let(h::setWriteAheadLoggingEnabled)
                opened = h
            }

    override val databaseName: String?
        get() = config.name

    @Synchronized
    override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
        writeAhead = enabled
        opened?.setWriteAheadLoggingEnabled(enabled)
    }

    override val writableDatabase: SupportSQLiteDatabase
        get() = helper().writableDatabase

    override val readableDatabase: SupportSQLiteDatabase
        get() = helper().readableDatabase

    @Synchronized
    override fun close() {
        opened?.close()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @IoDispatcher fun io(): CoroutineDispatcher = Dispatchers.IO

    @Provides @DefaultDispatcher fun cpu(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton fun time(): TimeSource = SystemTimeSource()

    @Provides @Singleton fun keystore(): Wrapper = KeystoreCipher()

    @Provides
    @Singleton
    fun databaseKey(@ApplicationContext c: Context, k: Wrapper) =
        DatabaseKey(SecretFile(File(c.noBackupFilesDir, "database.key"), k))

    @Provides
    @Singleton
    fun secureFiles(@ApplicationContext c: Context, k: Wrapper) =
        SecureFiles(SecretFile(File(c.noBackupFilesDir, "files.key"), k))

    @Provides
    @Singleton
    fun database(@ApplicationContext c: Context, key: DatabaseKey): WedLedgerDatabase = Vault.open(c, key)
}
