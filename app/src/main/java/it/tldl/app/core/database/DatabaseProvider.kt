package it.tldl.app.core.database

import android.content.Context
import androidx.room.Room
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/** The encrypted history database, or why it cannot be opened now. */
sealed interface DatabaseState {
    class Open(val database: AppDatabase) : DatabaseState

    /** A temporary failure: nothing was created or overwritten; retry later. */
    class Unavailable(val cause: Throwable) : DatabaseState

    /** The saved history cannot be decrypted; only [DatabaseProvider.reset] starts over. */
    data object KeyLost : DatabaseState
}

object DatabaseProvider {
    const val DATABASE_NAME = "tldl_encrypted.db"

    @Volatile
    private var INSTANCE: AppDatabase? = null

    /**
     * Opens the encrypted history. Only a successful open is kept: after a failure the next
     * call tries again.
     */
    fun open(context: Context): DatabaseState {
        INSTANCE?.let { return DatabaseState.Open(it) }
        return synchronized(this) {
            INSTANCE?.let { return@synchronized DatabaseState.Open(it) }
            val appContext = context.applicationContext
            when (val key = keyManager(appContext).obtain()) {
                is KeyState.Ready -> try {
                    DatabaseState.Open(build(appContext, key.passphrase).also { INSTANCE = it })
                } catch (t: Throwable) {
                    DatabaseState.Unavailable(t)
                }
                is KeyState.Unavailable -> DatabaseState.Unavailable(key.cause)
                KeyState.Lost -> DatabaseState.KeyLost
            }
        }
    }

    /** The open database, or an exception that says why there is none. */
    fun getDatabase(context: Context): AppDatabase = when (val state = open(context)) {
        is DatabaseState.Open -> state.database
        is DatabaseState.Unavailable -> throw IllegalStateException("Cronologia non disponibile", state.cause)
        DatabaseState.KeyLost -> throw IllegalStateException("Chiave della cronologia persa")
    }

    /** Deletes the encrypted history for good, with its passphrase and KeyStore key. */
    fun reset(context: Context) = synchronized(this) {
        INSTANCE?.close()
        INSTANCE = null
        keyManager(context.applicationContext).reset()
    }

    private fun keyManager(context: Context) = DatabaseKeyManager(
        prefs = context.getSharedPreferences(DatabaseKeyManager.PREFS_NAME, Context.MODE_PRIVATE),
        cipher = AndroidKeyStoreCipher(),
        databaseFiles = { databaseFiles(context) },
    )

    internal fun databaseFiles(context: Context): List<File> {
        val main = context.getDatabasePath(DATABASE_NAME)
        return listOf(main) + listOf("-wal", "-shm", "-journal").map { File(main.path + it) }
    }

    private fun build(context: Context, passphrase: ByteArray): AppDatabase {
        // sqlcipher-android does not load its native library by itself.
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            // No destructive fallback: a schema change without a migration fails loudly
            // instead of silently wiping the user's encrypted history.
            .build()
    }
}
