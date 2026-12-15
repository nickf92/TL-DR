package it.tldl.app.core.database

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM with a key kept in the Android KeyStore. */
class AndroidKeyStoreCipher(private val alias: String = "tldl_db_key_alias") : KeyCipher {

    private fun keyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    override fun encrypt(plain: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        } catch (e: KeyPermanentlyInvalidatedException) {
            // A stale key that protects no saved passphrase yet: replace it.
            deleteKey()
            cipher.init(Cipher.ENCRYPT_MODE, createKey())
        }
        return cipher.doFinal(plain) to cipher.iv
    }

    override fun decrypt(encrypted: ByteArray, iv: ByteArray): ByteArray {
        try {
            // Without its key, the saved passphrase can never be read again.
            val key = existingKey() ?: throw KeyLostException("Chiave KeyStore assente")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(encrypted)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw KeyLostException("Chiave KeyStore invalidata", e)
        } catch (e: UnrecoverableKeyException) {
            throw KeyLostException("Chiave KeyStore non recuperabile", e)
        } catch (e: AEADBadTagException) {
            throw KeyLostException("La chiave non corrisponde alla passphrase salvata", e)
        }
    }

    override fun deleteKey() {
        keyStore().deleteEntry(alias)
    }

    private fun existingKey(): SecretKey? = keyStore().getKey(alias, null) as? SecretKey

    private fun createKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
