package com.example.security

import android.location.Location
import android.os.Build
import android.os.Debug
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.net.URI
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeviceSecurityStatus(
    val isRooted: Boolean,
    val isDebuggerAttached: Boolean,
    val hasHookIndicators: Boolean
) {
    val hasAnyWarning: Boolean
        get() = isRooted || isDebuggerAttached || hasHookIndicators

    fun summaryMessage(): String? {
        val reasons = mutableListOf<String>()
        if (isRooted) reasons.add("akses root")
        if (isDebuggerAttached) reasons.add("debugger aktif")
        if (hasHookIndicators) reasons.add("framework modifikasi sistem")
        if (reasons.isEmpty()) return null
        return "Peringatan keamanan: perangkat terdeteksi memiliki ${reasons.joinToString(", ")}. Gunakan perangkat resmi tanpa modifikasi untuk menjaga kerahasiaan data."
    }
}

object SecurityUtils {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "blud_spam_aes_gcm_master_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val ENC_STRING_PREFIX = "ENCv1:"
    private val ENC_BYTES_MAGIC = byteArrayOf(0x53, 0x50, 0x41, 0x4D, 0x45, 0x4E, 0x43, 0x31) // SPAMENC1

    private val ALLOWED_API_HOSTS = setOf(
        "script.google.com",
        "script.googleusercontent.com"
    )

    private val ALLOWED_EXTERNAL_HOSTS = setOf(
        "drive.google.com",
        "docs.google.com",
        "lh3.googleusercontent.com",
        "maps.google.com",
        "maps.app.goo.gl",
        "script.google.com",
        "script.googleusercontent.com"
    )

    fun isMockLocation(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
    }

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
        if (latitude == 0.0 && longitude == 0.0) return false
        return true
    }

    fun isAllowedApiUrl(scheme: String, host: String): Boolean {
        if (!scheme.equals("https", ignoreCase = true)) return false
        val normalizedHost = host.trim().lowercase(Locale.US)
        if (normalizedHost.isEmpty()) return false
        return ALLOWED_API_HOSTS.any { allowed ->
            normalizedHost == allowed || normalizedHost.endsWith(".$allowed")
        }
    }

    fun sanitizeHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > 2048) return null
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return null

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (uri.userInfo != null) return null

        val rawAuthority = uri.rawAuthority.orEmpty()
        if (rawAuthority.contains("@")) return null

        val host = uri.host?.trim()?.lowercase(Locale.US).orEmpty()
        if (host.isEmpty()) return null

        val isTrustedHost = ALLOWED_EXTERNAL_HOSTS.any { allowed ->
            host == allowed || host.endsWith(".$allowed")
        } || (host == "www.google.com" && (uri.path.orEmpty().startsWith("/maps")))

        return if (isTrustedHost) uri.toASCIIString() else null
    }

    fun sanitizeIdForFilename(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return cleaned.ifEmpty { "staff" }.take(48)
    }

    fun sanitizeTextInput(
        raw: String?,
        maxLength: Int = 1000,
        allowNewlines: Boolean = true
    ): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(minOf(raw.length, maxLength))
        for (ch in raw) {
            if (sb.length >= maxLength) break
            when {
                ch == '\n' && allowNewlines -> sb.append(ch)
                ch == '\r' && allowNewlines -> continue
                ch.isISOControl() -> continue
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    fun neutralizeFormulaInjection(raw: String, maxLength: Int = 1000): String {
        val cleaned = sanitizeTextInput(raw, maxLength = maxLength, allowNewlines = true)
        if (cleaned.isEmpty()) return ""
        val first = cleaned[0]
        val needsPrefix = when (first) {
            '=', '+', '@' -> true
            '-' -> cleaned.length > 1 && (cleaned[1].isLetter() || cleaned[1] == '(' || cleaned[1] == '+' || cleaned[1] == '=')
            else -> false
        }
        return if (needsPrefix) "'$cleaned" else cleaned
    }

    fun isValidImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 12 || bytes.size > 10 * 1024 * 1024) return false
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isJpeg || isPng || isWebp
    }

    fun resolveSafeChildFile(baseDir: File, fileName: String): File {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val baseCanonical = baseDir.canonicalPath
        val target = File(baseDir, safeName)
        val targetCanonical = target.canonicalPath
        require(targetCanonical.startsWith(baseCanonical + File.separator)) {
            "Jalur penyimpanan file tidak diizinkan."
        }
        return target
    }

    fun isFileInsideDir(baseDir: File, targetFile: File): Boolean {
        return runCatching {
            val baseCanonical = baseDir.canonicalPath
            val targetCanonical = targetFile.canonicalPath
            targetCanonical.startsWith(baseCanonical + File.separator)
        }.getOrDefault(false)
    }

    fun isDevicePotentiallyRooted(): Boolean {
        val testKeys = Build.TAGS?.contains("test-keys", ignoreCase = true) == true
        if (testKeys) return true
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/app/Superuser.apk",
            "/sbin/.magisk",
            "/data/adb/magisk",
            "/data/adb/ksu"
        )
        return suPaths.any { path -> runCatching { File(path).exists() }.getOrDefault(false) }
    }

    fun isDebuggerAttached(): Boolean {
        return runCatching {
            Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        }.getOrDefault(false)
    }

    fun hasHookIndicators(): Boolean {
        val hookPaths = listOf(
            "/system/framework/XposedBridge.jar",
            "/data/local/tmp/frida-server",
            "/data/local/tmp/re.frida.server",
            "/usr/sbin/frida-server"
        )
        return hookPaths.any { path -> runCatching { File(path).exists() }.getOrDefault(false) }
    }

    fun inspectDeviceSecurity(): DeviceSecurityStatus {
        return DeviceSecurityStatus(
            isRooted = isDevicePotentiallyRooted(),
            isDebuggerAttached = isDebuggerAttached(),
            hasHookIndicators = hasHookIndicators()
        )
    }

    // ---------- Encryption at Rest (Android Keystore AES-256-GCM) ----------

    @Synchronized
    private fun getOrCreateKeystoreAesKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    fun encryptString(plaintext: String): String {
        val key = getOrCreateKeystoreAesKey() ?: return plaintext
        return runCatching {
            val encrypted = encryptRawWithKey(plaintext.toByteArray(Charsets.UTF_8), key)
            ENC_STRING_PREFIX + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        }.getOrDefault(plaintext)
    }

    fun decryptString(stored: String?): String? {
        if (stored == null) return null
        if (!stored.startsWith(ENC_STRING_PREFIX)) {
            // Legacy plaintext value before encryption upgrade
            return stored
        }
        val key = getOrCreateKeystoreAesKey() ?: return null
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(ENC_STRING_PREFIX), Base64.NO_WRAP)
            val plainBytes = decryptRawWithKey(raw, key) ?: return@runCatching null
            String(plainBytes, Charsets.UTF_8)
        }.getOrNull()
    }

    fun encryptBytes(plain: ByteArray): ByteArray {
        val key = getOrCreateKeystoreAesKey() ?: return plain
        return runCatching {
            val enc = encryptRawWithKey(plain, key)
            ByteArray(ENC_BYTES_MAGIC.size + enc.size).also { out ->
                System.arraycopy(ENC_BYTES_MAGIC, 0, out, 0, ENC_BYTES_MAGIC.size)
                System.arraycopy(enc, 0, out, ENC_BYTES_MAGIC.size, enc.size)
            }
        }.getOrDefault(plain)
    }

    fun decryptBytes(stored: ByteArray): ByteArray? {
        if (!startsWithMagic(stored)) {
            // Allow legacy unencrypted photo file only if it has valid image signature
            return if (isValidImageBytes(stored)) stored else null
        }
        val key = getOrCreateKeystoreAesKey() ?: return null
        val payload = stored.copyOfRange(ENC_BYTES_MAGIC.size, stored.size)
        return runCatching {
            decryptRawWithKey(payload, key)
        }.getOrNull()
    }

    internal fun encryptRawWithKey(plain: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH_BYTES)
        val cipherBytes = cipher.doFinal(plain)
        return ByteArray(iv.size + cipherBytes.size).also { out ->
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(cipherBytes, 0, out, iv.size, cipherBytes.size)
        }
    }

    internal fun decryptRawWithKey(ivAndCipher: ByteArray, key: SecretKey): ByteArray? {
        if (ivAndCipher.size <= GCM_IV_LENGTH_BYTES) return null
        val iv = ivAndCipher.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val cipherBytes = ivAndCipher.copyOfRange(GCM_IV_LENGTH_BYTES, ivAndCipher.size)
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.doFinal(cipherBytes)
        }.getOrNull()
    }

    private fun startsWithMagic(data: ByteArray): Boolean {
        if (data.size <= ENC_BYTES_MAGIC.size) return false
        for (i in ENC_BYTES_MAGIC.indices) {
            if (data[i] != ENC_BYTES_MAGIC[i]) return false
        }
        return true
    }
}
