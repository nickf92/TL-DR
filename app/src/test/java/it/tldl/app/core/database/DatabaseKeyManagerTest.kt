package it.tldl.app.core.database

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.nio.file.Files
import java.util.Base64

/** A KeyStore stand-in: XOR with a key that can be lost, or fail for now. */
private class FakeKeyCipher : KeyCipher {
    var key: Byte? = null
    var temporaryFailure = false
    var encryptions = 0

    override fun encrypt(plain: ByteArray): Pair<ByteArray, ByteArray> {
        if (temporaryFailure) throw java.security.ProviderException("KeyStore occupato")
        encryptions++
        val k = key ?: 0x5A.toByte().also { key = it }
        return ByteArray(plain.size) { (plain[it].toInt() xor k.toInt()).toByte() } to byteArrayOf(1, 2, 3)
    }

    override fun decrypt(encrypted: ByteArray, iv: ByteArray): ByteArray {
        if (temporaryFailure) throw java.security.ProviderException("KeyStore occupato")
        val k = key ?: throw KeyLostException("chiave assente")
        return ByteArray(encrypted.size) { (encrypted[it].toInt() xor k.toInt()).toByte() }
    }

    override fun deleteKey() {
        key = null
    }
}

@RunWith(RobolectricTestRunner::class)
class DatabaseKeyManagerTest {

    private lateinit var prefs: SharedPreferences
    private lateinit var cipher: FakeKeyCipher
    private lateinit var dbDir: File
    private val dbFile get() = File(dbDir, "tldl_encrypted.db")

    private fun manager() = DatabaseKeyManager(prefs, cipher, { listOf(dbFile, File(dbFile.path + "-wal")) })

    @Before
    fun setUp() {
        prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("key_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        cipher = FakeKeyCipher()
        dbDir = Files.createTempDirectory("db").toFile()
    }

    private fun ready(state: KeyState): ByteArray {
        assertTrue("expected Ready, got $state", state is KeyState.Ready)
        return (state as KeyState.Ready).passphrase
    }

    @Test
    fun `first install creates and saves a key`() {
        val passphrase = ready(manager().obtain())

        assertEquals(32, passphrase.size)
        assertNotNull(prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
    }

    @Test
    fun `a restart gives the same passphrase`() {
        val first = ready(manager().obtain())
        dbFile.writeText("db")

        val second = ready(manager().obtain())

        assertArrayEquals(first, second)
        assertEquals(1, cipher.encryptions)
    }

    @Test
    fun `a KeyStore failure on first install creates nothing`() {
        cipher.temporaryFailure = true

        val state = manager().obtain()

        assertTrue(state is KeyState.Unavailable)
        assertNull(prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
    }

    @Test
    fun `a temporary KeyStore failure keeps the saved key and the data`() {
        val first = ready(manager().obtain())
        dbFile.writeText("db")
        val saved = prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null)

        cipher.temporaryFailure = true
        assertTrue(manager().obtain() is KeyState.Unavailable)

        cipher.temporaryFailure = false
        assertArrayEquals(first, ready(manager().obtain()))
        assertEquals(saved, prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
        assertTrue(dbFile.exists())
    }

    @Test
    fun `an invalidated key is reported, and nothing is overwritten`() {
        ready(manager().obtain())
        dbFile.writeText("db")
        val saved = prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null)
        cipher.key = null // invalidated, e.g. a new screen lock

        assertSame(KeyState.Lost, manager().obtain())
        assertEquals(saved, prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
        assertTrue(dbFile.exists())
    }

    @Test
    fun `a restored database without its key is reported, and no new key replaces it`() {
        dbFile.writeText("db from a backup")

        assertSame(KeyState.Lost, manager().obtain())
        assertNull(prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
        assertEquals(0, cipher.encryptions)
    }

    @Test
    fun `corrupted prefs are a lost key`() {
        dbFile.writeText("db")
        prefs.edit()
            .putString(DatabaseKeyManager.KEY_ENCRYPTED, "not base64 !!")
            .putString(DatabaseKeyManager.KEY_IV, "AQID")
            .commit()

        assertSame(KeyState.Lost, manager().obtain())
    }

    @Test
    fun `a lost key with no database behind it starts over`() {
        ready(manager().obtain())
        cipher.key = null

        val state = manager().obtain()

        assertEquals(32, ready(state).size)
    }

    @Test
    fun `reset deletes the database, the passphrase and the key`() {
        ready(manager().obtain())
        dbFile.writeText("db")
        File(dbFile.path + "-wal").writeText("wal")

        manager().reset()

        assertFalse(dbFile.exists())
        assertFalse(File(dbFile.path + "-wal").exists())
        assertNull(prefs.getString(DatabaseKeyManager.KEY_ENCRYPTED, null))
        assertNull(cipher.key)
        assertEquals(32, ready(manager().obtain()).size)
    }

    @Test
    fun `the plain key of old versions still opens the database and moves under the KeyStore`() {
        val legacy = ByteArray(32) { it.toByte() }
        prefs.edit().putString(DatabaseKeyManager.KEY_LEGACY, Base64.getEncoder().encodeToString(legacy)).commit()
        dbFile.writeText("db")

        assertArrayEquals(legacy, ready(manager().obtain()))
        assertNull(prefs.getString(DatabaseKeyManager.KEY_LEGACY, null))
        assertArrayEquals(legacy, ready(manager().obtain()))
    }
}
