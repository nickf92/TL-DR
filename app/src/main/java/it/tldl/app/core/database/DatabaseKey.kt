package it.tldl.app.core.database

import android.content.SharedPreferences
import java.io.File
import java.security.SecureRandom
import java.util.Base64

/** Encrypts the database passphrase with a key that never leaves the device. */
interface KeyCipher {
    /** The encrypted bytes and the IV. */
    fun encrypt(plain: ByteArray): Pair<ByteArray, ByteArray>

    /** @throws KeyLostException when the key is gone or can no longer decrypt. */
    fun decrypt(encrypted: ByteArray, iv: ByteArray): ByteArray

    fun deleteKey()
}

/** The key that protected the passphrase is gone for good: the data it protected cannot be read. */
class KeyLostException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What opening the encrypted history can count on. */
sealed interface KeyState {
    class Ready(val passphrase: ByteArray) : KeyState

    /** The KeyStore failed for now: nothing was written, try again later. */
    class Unavailable(val cause: Throwable) : KeyState

    /** The saved history cannot be decrypted any more; only an explicit reset starts over. */
    data object Lost : KeyState
}

/**
 * Keeps the SQLCipher passphrase encrypted in [prefs]. It never hands out a passphrase that
 * is not saved: a random one would create, or try to open, a database nobody can read again.
 */
class DatabaseKeyManager(
    private val prefs: SharedPreferences,
    private val cipher: KeyCipher,
    /** The database file and its companions (-wal, -shm, -journal). */
    private val databaseFiles: () -> List<File>,
    private val random: SecureRandom = SecureRandom(),
) {

    fun obtain(): KeyState {
        val encrypted = prefs.getString(KEY_ENCRYPTED, null)
        val iv = prefs.getString(KEY_IV, null)
        val legacy = prefs.getString(KEY_LEGACY, null)

        return when {
            encrypted != null && iv != null -> decryptSaved(encrypted, iv).let { state ->
                // A lost key with no database behind it loses nothing: start a new one.
                if (state is KeyState.Lost && databaseFiles().none { it.exists() }) {
                    reset()
                    createFirstKey()
                } else state
            }
            legacy != null -> migrateLegacy(legacy)
            // A database without its key: restored from a backup or a transfer, or the prefs were lost.
            databaseFiles().any { it.exists() } -> KeyState.Lost
            else -> createFirstKey()
        }
    }

    private fun decryptSaved(encrypted: String, iv: String): KeyState = try {
        KeyState.Ready(cipher.decrypt(decode(encrypted), decode(iv)))
    } catch (e: KeyLostException) {
        KeyState.Lost
    } catch (e: IllegalArgumentException) {
        KeyState.Lost // corrupted prefs: not Base64
    } catch (e: Exception) {
        KeyState.Unavailable(e)
    }

    /** The plain passphrase of old versions: still valid, moved under the KeyStore when possible. */
    private fun migrateLegacy(legacy: String): KeyState {
        val plain = try {
            decode(legacy)
        } catch (e: IllegalArgumentException) {
            return KeyState.Lost
        }
        try {
            val (encrypted, iv) = cipher.encrypt(plain)
            val saved = prefs.edit()
                .putString(KEY_ENCRYPTED, encode(encrypted))
                .putString(KEY_IV, encode(iv))
                .remove(KEY_LEGACY)
                .commit()
            if (!saved) return KeyState.Ready(plain) // the legacy key is still there
        } catch (e: Exception) {
            // The KeyStore is not ready: keep the legacy key and migrate next time.
        }
        return KeyState.Ready(plain)
    }

    private fun createFirstKey(): KeyState {
        val fresh = ByteArray(PASSPHRASE_BYTES).also(random::nextBytes)
        return try {
            val (encrypted, iv) = cipher.encrypt(fresh)
            // commit, not apply: the database is created only once the key is on disk.
            val saved = prefs.edit()
                .putString(KEY_ENCRYPTED, encode(encrypted))
                .putString(KEY_IV, encode(iv))
                .commit()
            if (saved) KeyState.Ready(fresh) else KeyState.Unavailable(IllegalStateException("Chiave non salvata"))
        } catch (e: Exception) {
            KeyState.Unavailable(e)
        }
    }

    /** Deletes the history for good: database files, saved passphrase and KeyStore key. */
    fun reset() {
        databaseFiles().forEach { it.delete() }
        prefs.edit().remove(KEY_ENCRYPTED).remove(KEY_IV).remove(KEY_LEGACY).commit()
        try {
            cipher.deleteKey()
        } catch (e: Exception) {
            // A key that cannot be deleted protects nothing any more.
        }
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String) = Base64.getDecoder().decode(text)

    companion object {
        const val PREFS_NAME = "tldl_keystore_prefs"
        const val KEY_ENCRYPTED = "db_passphrase_enc_b64"
        const val KEY_IV = "db_passphrase_iv_b64"
        const val KEY_LEGACY = "db_passphrase_b64"
        private const val PASSPHRASE_BYTES = 32
    }
}
