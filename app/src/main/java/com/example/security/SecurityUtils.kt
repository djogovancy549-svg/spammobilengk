package com.example.security

import android.location.Location
import android.os.Build
import java.io.File

object SecurityUtils {
    private val ALLOWED_API_HOSTS = setOf(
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
        val normalizedHost = host.lowercase()
        return ALLOWED_API_HOSTS.any { allowed ->
            normalizedHost == allowed || normalizedHost.endsWith(".$allowed")
        }
    }

    fun sanitizeHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else null
    }

    fun sanitizeIdForFilename(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return cleaned.ifEmpty { "staff" }.take(48)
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

    fun isDevicePotentiallyRooted(): Boolean {
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su"
        )
        return suPaths.any { path -> runCatching { File(path).exists() }.getOrDefault(false) }
    }
}
