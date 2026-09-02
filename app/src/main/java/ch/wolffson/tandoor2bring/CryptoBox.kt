package ch.wolffson.tandoor2bring

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Verschlüsselt einzelne Zugangsdaten-Werte (Tandoor-Token, Bring!-Passwort)
 * mit einem AES-Schlüssel im Android-Keystore, bevor sie im DataStore auf
 * der Disk landen. Der Schlüssel ist hardwaregebunden (falls verfügbar) und
 * verlässt das Gerät nie.
 */
internal object CryptoBox {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "tandoor2bring_settings_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val PREFIX = "enc1:"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        // IV ist pro Verschlüsselung neu (von GCM erzeugt) und wird mitgespeichert,
        // sonst kann später nicht entschlüsselt werden.
        return PREFIX +
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    /**
     * Werte aus Installationen von vor dieser Änderung liegen noch als
     * Klartext (ohne [PREFIX]) im DataStore - die werden unverändert
     * zurückgegeben statt Zugangsdaten beim Update zu verlieren; beim
     * nächsten Speichern werden sie dann verschlüsselt.
     */
    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored
        return try {
            val (ivPart, ciphertextPart) = stored.removePrefix(PREFIX).split(":", limit = 2)
            val iv = Base64.decode(ivPart, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextPart, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            // Beschädigt oder mit einem anderen Schlüssel verschlüsselt (z. B. nach
            // Wiederherstellung auf einem neuen Gerät) - lieber leer als ein Absturz.
            ""
        }
    }
}
