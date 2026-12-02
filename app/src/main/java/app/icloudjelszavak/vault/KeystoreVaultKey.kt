package app.icloudjelszavak.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class KeystoreVaultKey {
    fun getOrCreate(): SecretKey {
        val keystore = androidKeyStore()
        val existing = keystore.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        try {
            generator.init(spec(requireUnlockedDevice = true))
            return generator.generateKey()
        } catch (_: Exception) {
            generator.init(spec(requireUnlockedDevice = false))
            return generator.generateKey()
        }
    }

    fun delete() {
        androidKeyStore().deleteEntry(ALIAS)
    }

    private fun spec(requireUnlockedDevice: Boolean): KeyGenParameterSpec {
        val builder = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
        if (requireUnlockedDevice) {
            builder.setUnlockedDeviceRequired(true)
        }
        return builder.build()
    }

    private fun androidKeyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    companion object {
        const val ALIAS = "icloud_jelszavak_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        val CREDENTIAL_AAD = "credential-v1".toByteArray(Charsets.UTF_8)
        val SESSION_AAD = "session-v1".toByteArray(Charsets.UTF_8)
    }
}
