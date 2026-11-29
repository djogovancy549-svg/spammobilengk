package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.model.BannerSlide
import com.example.model.StaffProfile
import com.example.security.SecurityUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class LocalMediaStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("blud_spam_media_prefs", Context.MODE_PRIVATE)

    companion object {
        const val MAX_BANNERS = 5
        private const val KEY_LAST_STAFF_ID = "last_staff_id"
    }

    fun getLastStaffId(): String = prefs.getString(KEY_LAST_STAFF_ID, "")?.trim().orEmpty()

    fun saveLastStaffId(staffId: String) {
        prefs.edit().putString(KEY_LAST_STAFF_ID, staffId.trim()).apply()
    }

    private fun defaultBanners(): List<BannerSlide> = listOf(
        BannerSlide(
            slotIndex = 0,
            title = "Instalasi Pengolahan Air Bersih",
            subtitle = "Pelayanan air minum berkualitas untuk Nagekeo",
            defaultResId = R.drawable.img_banner_water_plant
        ),
        BannerSlide(
            slotIndex = 1,
            title = "Sumber Air Pegunungan Jernih",
            subtitle = "Menjaga kontinuitas & kejernihan distribusi",
            defaultResId = R.drawable.img_banner_clean_water
        ),
        BannerSlide(
            slotIndex = 2,
            title = "Tim Inspeksi Lapangan SPAM",
            subtitle = "Respon cepat perawatan jaringan pipa",
            defaultResId = R.drawable.img_banner_field_team
        ),
        BannerSlide(
            slotIndex = 3,
            title = "Monitoring Jaringan Terpadu",
            subtitle = "Kontrol tekanan & kualitas air secara berkala",
            defaultResId = R.drawable.img_banner_smart_monitoring
        ),
        BannerSlide(
            slotIndex = 4,
            title = "Tirta Nagekeo Berseri",
            subtitle = "Sinergi pelayanan bersih, sehat, dan lestari",
            defaultResId = R.drawable.img_banner_nagekeo_nature
        )
    )

    private fun isInsideFilesDir(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val base = context.filesDir.canonicalPath
            val f = File(path)
            f.exists() && f.canonicalPath.startsWith(base + File.separator)
        }.getOrDefault(false)
    }

    fun loadStaffWithOverrides(base: StaffProfile): StaffProfile {
        val safeKey = SecurityUtils.sanitizeIdForFilename(base.id)
        val prefix = "staff_${safeKey}_"
        val photoPath = prefs.getString("${prefix}photo_path", null)
            ?.takeIf { isInsideFilesDir(it) }
        return base.copy(
            profilePhotoPath = photoPath
        )
    }

    fun saveStaffProfile(staff: StaffProfile): StaffProfile {
        val safeKey = SecurityUtils.sanitizeIdForFilename(staff.id)
        val prefix = "staff_${safeKey}_"
        prefs.edit()
            .putString("${prefix}name", staff.name)
            .putString("${prefix}unit", staff.unit)
            .putString("${prefix}role", staff.role)
            .apply()
        return staff
    }

    fun saveProfilePhotoFromUri(staff: StaffProfile, uri: Uri): Pair<StaffProfile, ByteArray>? {
        val compressed = compressImageToJpeg(uri, maxDimension = 1024, quality = 82) ?: return null
        val updated = saveProfilePhotoBytes(staff, compressed) ?: return null
        return updated to compressed
    }

    fun saveProfilePhotoBytes(staff: StaffProfile, bytes: ByteArray): StaffProfile? {
        val oldPath = staff.profilePhotoPath
        val safeId = SecurityUtils.sanitizeIdForFilename(staff.id)
        val destFile = SecurityUtils.resolveSafeChildFile(
            context.filesDir,
            "profile_${safeId}_${System.currentTimeMillis()}.jpg"
        )
        return try {
            FileOutputStream(destFile).use { output ->
                output.write(bytes)
            }
            if (isInsideFilesDir(oldPath) && oldPath != destFile.absolutePath) {
                runCatching { File(oldPath!!).delete() }
            }
            prefs.edit()
                .putString("staff_${safeId}_photo_path", destFile.absolutePath)
                .apply()
            staff.copy(profilePhotoPath = destFile.absolutePath)
        } catch (e: Exception) {
            Log.e("LocalMediaStore", "Failed to save profile photo bytes", e)
            null
        }
    }

    fun clearProfilePhoto(staff: StaffProfile): StaffProfile {
        val safeId = SecurityUtils.sanitizeIdForFilename(staff.id)
        staff.profilePhotoPath?.takeIf { isInsideFilesDir(it) }?.let { path ->
            runCatching { File(path).delete() }
        }
        prefs.edit()
            .remove("staff_${safeId}_photo_path")
            .apply()
        return staff.copy(profilePhotoPath = null)
    }

    fun compressImageToJpeg(
        uri: Uri,
        maxDimension: Int = 1280,
        quality: Int = 80
    ): ByteArray? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return null
            }

            var inSampleSize = 1
            while (
                boundsOptions.outWidth / inSampleSize > maxDimension * 2 ||
                boundsOptions.outHeight / inSampleSize > maxDimension * 2
            ) {
                inSampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val scaled = scaleBitmapDown(bitmap, maxDimension)
            val output = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
            if (scaled != bitmap) {
                scaled.recycle()
            }
            bitmap.recycle()
            val bytes = output.toByteArray()
            if (bytes.size > 3_500_000) {
                // Extra compression pass if still large for Apps Script 4 MB limit
                val reDecoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
                val smallerOut = ByteArrayOutputStream()
                reDecoded.compress(Bitmap.CompressFormat.JPEG, 60, smallerOut)
                reDecoded.recycle()
                smallerOut.toByteArray()
            } else {
                bytes
            }
        } catch (e: Exception) {
            Log.e("LocalMediaStore", "Failed to compress image", e)
            null
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) {
            return bitmap
        }
        val ratio = maxDimension.toFloat() / maxOf(width, height).toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
    }

    fun loadBanners(): List<BannerSlide> {
        return defaultBanners().map { def ->
            val idx = def.slotIndex
            val customPath = prefs.getString("banner_${idx}_path", null)
                ?.takeIf { isInsideFilesDir(it) }
            val title = prefs.getString("banner_${idx}_title", null) ?: def.title
            val subtitle = prefs.getString("banner_${idx}_subtitle", null) ?: def.subtitle
            val isActive = prefs.getBoolean("banner_${idx}_active", true)
            def.copy(
                title = title,
                subtitle = subtitle,
                customImagePath = customPath,
                isActive = isActive
            )
        }
    }

    fun saveBannerImage(slotIndex: Int, uri: Uri): BannerSlide? {
        if (slotIndex !in 0 until MAX_BANNERS) return null
        val oldPath = prefs.getString("banner_${slotIndex}_path", null)
        val destFile = SecurityUtils.resolveSafeChildFile(
            context.filesDir,
            "banner_${slotIndex}_${System.currentTimeMillis()}.jpg"
        )
        if (!copyUriToFile(uri, destFile)) return null

        if (isInsideFilesDir(oldPath) && oldPath != destFile.absolutePath) {
            runCatching { File(oldPath!!).delete() }
        }

        prefs.edit()
            .putString("banner_${slotIndex}_path", destFile.absolutePath)
            .putBoolean("banner_${slotIndex}_active", true)
            .apply()

        return loadBanners()[slotIndex]
    }

    fun updateBannerMeta(slotIndex: Int, title: String, subtitle: String, isActive: Boolean): List<BannerSlide> {
        if (slotIndex in 0 until MAX_BANNERS) {
            prefs.edit()
                .putString("banner_${slotIndex}_title", title)
                .putString("banner_${slotIndex}_subtitle", subtitle)
                .putBoolean("banner_${slotIndex}_active", isActive)
                .apply()
        }
        return loadBanners()
    }

    fun resetBannerSlot(slotIndex: Int): List<BannerSlide> {
        if (slotIndex in 0 until MAX_BANNERS) {
            prefs.getString("banner_${slotIndex}_path", null)
                ?.takeIf { isInsideFilesDir(it) }
                ?.let { path -> runCatching { File(path).delete() } }
            prefs.edit()
                .remove("banner_${slotIndex}_path")
                .remove("banner_${slotIndex}_title")
                .remove("banner_${slotIndex}_subtitle")
                .putBoolean("banner_${slotIndex}_active", true)
                .apply()
        }
        return loadBanners()
    }

    private fun copyUriToFile(uri: Uri, destFile: File): Boolean {
        return try {
            val maxBytes = 6 * 1024 * 1024L
            var total = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) {
                            runCatching { destFile.delete() }
                            return false
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            destFile.exists() && destFile.length() > 0
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            false
        }
    }
}
