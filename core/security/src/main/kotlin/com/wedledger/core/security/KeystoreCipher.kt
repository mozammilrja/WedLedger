package com.wedledger.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Turns secrets into something only this phone can turn back. */
interface Wrapper {
    fun wrap(plain: ByteArray): ByteArray

    fun unwrap(blob: ByteArray): ByteArray
}

/**
 * An AES-256-GCM key that lives in the Android Keystore and can't be read out of it. It only wraps the app's other
 * keys, which never leave the phone either.
 */
class KeystoreCipher(private val alias: String = "wedledger_device_key") : Wrapper {
    private val store: KeyStore by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    @Synchronized
    private fun key(): SecretKey {
        (store.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
            .apply {
                init(
                    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
            }
            .generateKey()
    }

    /** The 12-byte nonce, chosen by the Keystore, then the encrypted bytes with their tag. */
    override fun wrap(plain: ByteArray): ByteArray =
        Cipher.getInstance(GCM).run {
            init(Cipher.ENCRYPT_MODE, key())
            iv + doFinal(plain)
        }

    override fun unwrap(blob: ByteArray): ByteArray =
        Cipher.getInstance(GCM).run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, 12))
            doFinal(blob, 12, blob.size - 12)
        }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val GCM = "AES/GCM/NoPadding"
    }
}
