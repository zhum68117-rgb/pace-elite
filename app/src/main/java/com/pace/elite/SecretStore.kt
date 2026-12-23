package com.pace.elite

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API Key 等敏感值的落盘加密：Android Keystore 里的 AES-256-GCM 密钥，随机 IV。
 * 密文格式 "enc1:" + Base64(IV || ciphertext)；读不到 Keystore 时 encrypt 返回空串（绝不回退为明文落盘）。
 * 旧版明文（不以 enc1: 开头）读取时兼容，并在下次保存时迁移为密文。
 */
internal object SecretStore {
    const val PREFIX = "enc1:"
    private const val ALIAS = "pace_elite_secret_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    /** 加密；空串或加密不可用时返回空串（不会把明文交给调用方）。 */
    fun encrypt(plain: String): String {
        val text = plain.trim()
        if (text.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = cipher.iv
            val ct = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    /** 解密；非 enc1: 前缀的旧版明文原样返回；解密失败返回空串。 */
    fun decrypt(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        if (!raw.startsWith(PREFIX)) return raw
        return try {
            val blob = Base64.decode(raw.removePrefix(PREFIX), Base64.NO_WRAP)
            if (blob.size <= IV_LEN) return ""
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, blob, 0, IV_LEN))
            String(cipher.doFinal(blob, IV_LEN, blob.size - IV_LEN), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
