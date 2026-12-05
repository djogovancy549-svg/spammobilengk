package com.example.data

import android.util.Base64
import com.example.model.*
import com.example.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class SessionExpiredException(message: String) : Exception(message)
open class ApiException(message: String) : Exception(message)
class NetworkUnavailableException(message: String) : ApiException(message)

class SheetsApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .cache(null)
        .retryOnConnectionFailure(false)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            if (!SecurityUtils.isAllowedApiUrl(url.scheme, url.host)) {
                throw IOException("Koneksi atau pengalihan ke host tidak tepercaya diblokir.")
            }
            chain.proceed(request)
        }
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val isConfigured: Boolean = true

    companion object {
        const val SERVER_URL =
            "https://script.google.com/macros/s/AKfycbxYWADoBt-yu4KYkiStuMTk_r0Xdv2Hd8LaT5H0DlDpZvadMME8ZYwAthuynBqWuUwj/exec"
        private const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024
        private const val MAX_UPLOAD_PHOTO_BYTES = 4 * 1024 * 1024
        private val ALLOWED_IMAGE_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }

    private fun requireValidToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty() ||
            clean == OfflineSyncStore.OFFLINE_TOKEN ||
            clean.length > 512 ||
            clean.any { it.isISOControl() || it.isWhitespace() }
        ) {
            throw SessionExpiredException("Token sesi tidak valid. Silakan masuk kembali.")
        }
    }

    suspend fun login(staffId: String, pin: String): LoginSessionData {
        val cleanId = staffId.trim()
        val cleanPin = pin.trim()
        if (cleanId.isEmpty() || cleanId.length > 64 || cleanId.any { it.isISOControl() }) {
            throw ApiException("Format ID Pegawai tidak valid.")
        }
        if (cleanPin.length !in 6..32 || cleanPin.any { it.isISOControl() }) {
            throw ApiException("PIN harus terdiri dari minimal 6 karakter yang valid.")
        }
        val payload = JSONObject().apply {
            put("action", "login")
            put("staffId", cleanId)
            put("pin", cleanPin)
        }
        val data = postObject(payload)
        val token = data.optString("token")
        if (token.isBlank()) {
            throw ApiException("Token sesi tidak diterima dari server.")
        }

        // Supports both Mobile Code.gs ("staff") and Dashboard Code.gs ("user")
        val staffJson = data.optJSONObject("staff") ?: data.optJSONObject("user")
            ?: throw ApiException("Data staf tidak ditemukan pada respons server.")

        val staff = StaffProfile(
            id = staffJson.optString("id").ifBlank { staffId.trim() },
            name = staffJson.optString("name").ifBlank { staffJson.optString("nama") },
            unit = staffJson.optString("unit", "-"),
            role = staffJson.optString("role", "STAF").ifBlank { "STAF" },
            profilePhotoId = staffJson.optNullableString("profilePhotoId")
        )

        val defaultCfg = OfficeAttendanceConfig()
        val configJson = data.optJSONObject("officeConfig")
        val officeConfig = if (configJson != null) {
            val deadlinesObj = configJson.optJSONObject("deadlines")
            val legacyDeadline = configJson.optString("deadline", defaultCfg.deadline)
                .trim()
                .ifBlank { defaultCfg.deadline }
            val s1 = pickValidDeadline(
                deadlinesObj?.optNullableString("session1"),
                deadlinesObj?.optNullableString("s1"),
                deadlinesObj?.optNullableString("1"),
                configJson.optNullableString("session1Deadline"),
                configJson.optNullableString("deadline1"),
                legacyDeadline,
                fallback = defaultCfg.session1Deadline
            )
            val s2 = pickValidDeadline(
                deadlinesObj?.optNullableString("session2"),
                deadlinesObj?.optNullableString("s2"),
                deadlinesObj?.optNullableString("2"),
                configJson.optNullableString("session2Deadline"),
                configJson.optNullableString("deadline2"),
                fallback = defaultCfg.session2Deadline
            )
            val s3 = pickValidDeadline(
                deadlinesObj?.optNullableString("session3"),
                deadlinesObj?.optNullableString("s3"),
                deadlinesObj?.optNullableString("3"),
                configJson.optNullableString("session3Deadline"),
                configJson.optNullableString("deadline3"),
                fallback = defaultCfg.session3Deadline
            )
            val officeName = configJson.optNullableString("officeName")
                ?: defaultCfg.officeName
            val isBranchOffice = configJson.optBoolean("isBranchOffice", false)
            val mbayRadiusMeters = configJson.optNullableDouble("mbayRadiusMeters")
                ?.takeIf { it > 0.0 }
                ?: defaultCfg.mbayRadiusMeters
            val branchFieldRadiusMeters = configJson.optNullableDouble("branchFieldRadiusMeters")
                ?.takeIf { it > 0.0 }
            val fieldSesi1MaxDeadline = pickValidDeadline(
                configJson.optNullableString("fieldSesi1MaxDeadline"),
                deadlinesObj?.optNullableString("fieldSession1Max"),
                fallback = defaultCfg.fieldSesi1MaxDeadline
            )
            OfficeAttendanceConfig(
                latitude = configJson.optNullableDouble("latitude") ?: defaultCfg.latitude,
                longitude = configJson.optNullableDouble("longitude") ?: defaultCfg.longitude,
                radiusMeters = configJson.optDouble("radiusMeters", defaultCfg.radiusMeters),
                deadline = s1,
                session1Deadline = s1,
                session2Deadline = s2,
                session3Deadline = s3,
                officeName = officeName,
                isBranchOffice = isBranchOffice,
                mbayRadiusMeters = mbayRadiusMeters,
                branchFieldRadiusMeters = branchFieldRadiusMeters,
                fieldSesi1MaxDeadline = fieldSesi1MaxDeadline
            )
        } else {
            defaultCfg
        }

        return LoginSessionData(
            token = token,
            staff = staff,
            officeConfig = officeConfig
        )
    }

    suspend fun getAttendance(token: String): List<AttendanceRecord> {
        requireValidToken(token)
        val mobilePayload = JSONObject().apply {
            put("action", "listAttendance")
            put("token", token)
        }
        val array = try {
            postArray(mobilePayload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            val dashPayload = JSONObject().apply {
                put("name", "listAbsensi")
                put("token", token)
                put("args", JSONArray())
            }
            postArray(dashPayload)
        }

        val list = ArrayList<AttendanceRecord>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawTime = obj.optString("time").ifBlank { obj.optString("waktu") }
            val time = parseServerDate(rawTime) ?: Date()
            val cal = Calendar.getInstance().apply { this.time = time }
            val session = AttendanceSession.fromServerLabel(obj.optNullableString("session"))?.label
                ?: AttendanceSession.at(
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )?.label

            val linksArr = obj.optJSONArray("photoLinks")
            val links = mutableListOf<String>()
            if (linksArr != null) {
                for (j in 0 until linksArr.length()) {
                    val safeLink = SecurityUtils.sanitizeHttpsUrl(linksArr.optString(j))
                    if (safeLink != null) links.add(safeLink)
                }
            }

            val typeStr = obj.optString("type").ifBlank { obj.optString("jenis") }
            val type = if (typeStr.equals("field", ignoreCase = true) || typeStr.equals("Pulang", ignoreCase = true)) {
                AttendanceType.field
            } else {
                AttendanceType.office
            }

            val rawDist = obj.optNullableDouble("jarak")
                ?: obj.optNullableDouble("distance")
                ?: obj.optNullableString("jarak")?.toDoubleOrNull()

            list.add(
                AttendanceRecord(
                    id = obj.optString("id").ifBlank { "${time.time}_$i" },
                    type = type,
                    time = time,
                    staffId = obj.optString("staffId").ifBlank { obj.optString("id") },
                    staffName = obj.optString("staffName").ifBlank { obj.optString("nama") },
                    unit = obj.optString("unit"),
                    latitude = obj.optNullableDouble("latitude") ?: obj.optNullableDouble("lat"),
                    longitude = obj.optNullableDouble("longitude") ?: obj.optNullableDouble("lng"),
                    accuracy = (obj.optNullableDouble("accuracy") ?: obj.optNullableDouble("akurasi"))?.toFloat(),
                    photoLinks = links,
                    session = session,
                    locationName = obj.optNullableString("lokasi") ?: obj.optNullableString("locationName"),
                    locationStatus = obj.optNullableString("status") ?: obj.optNullableString("locationStatus"),
                    distanceMeters = rawDist
                )
            )
        }
        return list
    }

    suspend fun uploadPhoto(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray
    ): PhotoUploadResult {
        requireValidToken(token)
        if (bytes.isEmpty() || bytes.size > MAX_UPLOAD_PHOTO_BYTES || !SecurityUtils.isValidImageBytes(bytes)) {
            throw ApiException("Format atau ukuran file foto tidak valid (maks. 4 MB).")
        }
        val safeMime = mimeType.trim().lowercase(Locale.US).takeIf { it in ALLOWED_IMAGE_MIME_TYPES }
            ?: "image/jpeg"
        val safeName = SecurityUtils.sanitizeIdForFilename(name.substringBeforeLast(".")) + ".jpg"

        val payload = JSONObject().apply {
            put("action", "uploadPhoto")
            put("token", token)
            put("name", safeName)
            put("mimeType", safeMime)
            put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        val data = postObject(payload)
        val id = SecurityUtils.sanitizeTextInput(data.optString("id"), 128, false)
        val url = SecurityUtils.sanitizeHttpsUrl(data.optString("url")).orEmpty()
        if (id.isBlank()) {
            throw ApiException("Server tidak mengembalikan ID foto Google Drive.")
        }
        return PhotoUploadResult(id = id, url = url)
    }

    suspend fun saveAttendance(
        token: String,
        type: AttendanceType,
        session: AttendanceSession,
        latitude: Double,
        longitude: Double,
        accuracy: Float?,
        photoIds: List<String>,
        recordedAtMs: Long? = null
    ) {
        requireValidToken(token)
        if (!SecurityUtils.isValidCoordinate(latitude, longitude)) {
            throw ApiException("Koordinat GPS tidak valid.")
        }
        val attendanceObj = JSONObject().apply {
            put("type", type.name)
            put("session", session.label)
            put("sessionNumber", session.number)
            put("latitude", latitude)
            put("longitude", longitude)
            if (accuracy != null) {
                put("accuracy", accuracy.toDouble())
            }
            if (recordedAtMs != null) {
                put("recordedAt", formatIsoUtc(Date(recordedAtMs)))
                put("offlineQueued", true)
            }
            put("photoIds", JSONArray(photoIds.take(2)))
        }
        val payload = JSONObject().apply {
            put("action", "saveAttendance")
            put("token", token)
            put("attendance", attendanceObj)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            val jenis = if (type == AttendanceType.office) "Masuk" else "Pulang"
            val dashPayload = JSONObject().apply {
                put("name", "absen")
                put("token", token)
                put("args", JSONArray().apply {
                    put(jenis)
                    put(latitude)
                    put(longitude)
                    put((accuracy ?: 10f).toDouble())
                    put(System.currentTimeMillis())
                })
            }
            postObject(dashPayload)
        }
    }

    suspend fun saveAttendanceWithOptionalPhotos(
        token: String,
        submission: PendingAttendanceSubmission,
        recordedAtMs: Long? = null,
        onStatus: (String) -> Unit
    ) {
        val photosToUpload = submission.photos.take(2)
        val uploadedPhotoIds = mutableListOf<String>()
        if (photosToUpload.isNotEmpty()) {
            for ((idx, photo) in photosToUpload.withIndex()) {
                onStatus("Mengunggah foto (${idx + 1}/${photosToUpload.size})...")
                try {
                    val uploaded = uploadPhoto(
                        token = token,
                        name = photo.fileName,
                        mimeType = photo.mimeType,
                        bytes = photo.bytes
                    )
                    uploadedPhotoIds.add(uploaded.id)
                } catch (e: ApiException) {
                    if (isUnknownActionError(e)) {
                        break
                    }
                    throw e
                }
            }
        }
        onStatus("Menyimpan presensi (${submission.session.label})...")
        try {
            saveAttendance(
                token = token,
                type = submission.type,
                session = submission.session,
                latitude = submission.latitude,
                longitude = submission.longitude,
                accuracy = submission.accuracy,
                photoIds = uploadedPhotoIds,
                recordedAtMs = recordedAtMs
            )
        } catch (e: ApiException) {
            val msg = e.message.orEmpty()
            if (submission.type == AttendanceType.office &&
                uploadedPhotoIds.isNotEmpty() &&
                msg.contains("Jumlah foto", ignoreCase = true)
            ) {
                saveAttendance(
                    token = token,
                    type = submission.type,
                    session = submission.session,
                    latitude = submission.latitude,
                    longitude = submission.longitude,
                    accuracy = submission.accuracy,
                    photoIds = emptyList(),
                    recordedAtMs = recordedAtMs
                )
            } else {
                throw e
            }
        }
    }

    suspend fun updateProfilePhoto(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray
    ): String? {
        requireValidToken(token)
        if (bytes.isEmpty() || bytes.size > MAX_UPLOAD_PHOTO_BYTES || !SecurityUtils.isValidImageBytes(bytes)) {
            throw ApiException("Format atau ukuran foto profil tidak valid.")
        }
        val safeMime = mimeType.trim().lowercase(Locale.US).takeIf { it in ALLOWED_IMAGE_MIME_TYPES }
            ?: "image/jpeg"
        val safeName = SecurityUtils.sanitizeIdForFilename(name.substringBeforeLast(".")) + ".jpg"
        val payload = JSONObject().apply {
            put("action", "updateProfilePhoto")
            put("token", token)
            put("name", safeName)
            put("mimeType", safeMime)
            put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        return try {
            val data = postObject(payload)
            SecurityUtils.sanitizeTextInput(data.optString("id"), 128, false).ifBlank { null }
        } catch (e: ApiException) {
            if (isUnknownActionError(e)) null else throw e
        }
    }

    suspend fun getProfilePhoto(token: String): ByteArray? {
        requireValidToken(token)
        val payload = JSONObject().apply {
            put("action", "getProfilePhoto")
            put("token", token)
        }
        return try {
            val data = postObject(payload)
            val base64Str = data.optString("base64")
            if (base64Str.isBlank()) {
                null
            } else {
                val decoded = runCatching { Base64.decode(base64Str, Base64.DEFAULT) }.getOrNull()
                decoded?.takeIf { SecurityUtils.isValidImageBytes(it) }
            }
        } catch (e: ApiException) {
            if (isUnknownActionError(e)) null else throw e
        }
    }

    suspend fun listTasks(token: String, isLeader: Boolean = false): TaskDirectory {
        requireValidToken(token)
        val mobilePayload = JSONObject().apply {
            put("action", "listTasks")
            put("token", token)
        }
        try {
            val data = postObject(mobilePayload)
            val tasksArr = data.optJSONArray("tasks") ?: JSONArray()
            val tasks = ArrayList<StaffTask>(tasksArr.length())
            for (i in 0 until tasksArr.length()) {
                val obj = tasksArr.optJSONObject(i) ?: continue
                tasks.add(
                    StaffTask(
                        id = obj.optString("id"),
                        createdAt = parseServerDate(obj.optNullableString("createdAt")),
                        assignerId = obj.optString("assignerId"),
                        assignerName = obj.optString("assignerName"),
                        staffId = obj.optString("staffId"),
                        staffName = obj.optString("staffName"),
                        title = obj.optString("title"),
                        description = obj.optString("description"),
                        dueAt = parseServerDate(obj.optNullableString("dueAt")),
                        status = obj.optString("status", "Diberikan"),
                        acceptedAt = parseServerDate(obj.optNullableString("acceptedAt")),
                        completedAt = parseServerDate(obj.optNullableString("completedAt")),
                        report = obj.optNullableString("report"),
                        verifiedAt = parseServerDate(obj.optNullableString("verifiedAt")),
                        verificationNote = obj.optNullableString("verificationNote"),
                        verifierId = obj.optString("verifierId"),
                        verifierName = obj.optString("verifierName")
                    )
                )
            }

            val staffArr = data.optJSONArray("staff") ?: JSONArray()
            val assignees = ArrayList<TaskAssignee>(staffArr.length())
            for (i in 0 until staffArr.length()) {
                val obj = staffArr.optJSONObject(i) ?: continue
                assignees.add(
                    TaskAssignee(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        unit = obj.optString("unit", "")
                    )
                )
            }
            return TaskDirectory(tasks = tasks, staff = assignees)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            // Fallback to Dashboard Code.gs (listTugas + listStaf)
            val dashTasksArr = postArray(JSONObject().apply {
                put("name", "listTugas")
                put("token", token)
                put("args", JSONArray())
            })
            val tasks = ArrayList<StaffTask>(dashTasksArr.length())
            for (i in 0 until dashTasksArr.length()) {
                val obj = dashTasksArr.optJSONObject(i) ?: continue
                tasks.add(
                    StaffTask(
                        id = obj.optString("id"),
                        createdAt = parseServerDate(obj.optNullableString("dibuat")),
                        staffId = obj.optString("idPegawai"),
                        staffName = obj.optString("nama"),
                        title = obj.optString("judul"),
                        description = obj.optString("deskripsi"),
                        dueAt = parseServerDate(obj.optNullableString("tenggat")),
                        status = obj.optString("status", "Belum")
                    )
                )
            }

            val assignees = mutableListOf<TaskAssignee>()
            if (isLeader) {
                runCatching {
                    val stafArr = postArray(JSONObject().apply {
                        put("name", "listStaf")
                        put("token", token)
                        put("args", JSONArray())
                    })
                    for (i in 0 until stafArr.length()) {
                        val obj = stafArr.optJSONObject(i) ?: continue
                        if (obj.optString("aktif") == "Aktif") {
                            assignees.add(
                                TaskAssignee(
                                    id = obj.optString("id"),
                                    name = obj.optString("nama"),
                                    unit = obj.optString("unit")
                                )
                            )
                        }
                    }
                }
            }
            return TaskDirectory(tasks = tasks, staff = assignees)
        }
    }

    suspend fun createTask(
        token: String,
        staffId: String,
        title: String,
        description: String,
        dueAt: Date?
    ) {
        requireValidToken(token)
        val cleanStaffId = SecurityUtils.sanitizeTextInput(staffId, 64, false)
        val cleanTitle = SecurityUtils.neutralizeFormulaInjection(title, 160)
        val cleanDesc = SecurityUtils.neutralizeFormulaInjection(description, 1000)
        if (cleanStaffId.isEmpty() || cleanTitle.isEmpty()) {
            throw ApiException("Penerima dan judul tugas wajib diisi.")
        }
        val taskObj = JSONObject().apply {
            put("staffId", cleanStaffId)
            put("title", cleanTitle)
            put("description", cleanDesc)
            if (dueAt != null) {
                put("dueAt", formatIsoUtc(dueAt))
            }
        }
        val payload = JSONObject().apply {
            put("action", "createTask")
            put("token", token)
            put("task", taskObj)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            val dueYmd = if (dueAt != null) SimpleDateFormat("yyyy-MM-dd", Locale.US).format(dueAt) else ""
            val dashObj = JSONObject().apply {
                put("idPegawai", cleanStaffId)
                put("judul", cleanTitle)
                put("deskripsi", cleanDesc)
                put("lokasi", "")
                put("tenggat", dueYmd)
                put("status", "Belum")
            }
            postObject(JSONObject().apply {
                put("name", "saveTugas")
                put("token", token)
                put("args", JSONArray().apply { put(dashObj) })
            })
        }
    }

    suspend fun acceptTask(token: String, taskId: String) {
        requireValidToken(token)
        val cleanTaskId = SecurityUtils.sanitizeTextInput(taskId, 64, false)
        val payload = JSONObject().apply {
            put("action", "acceptTask")
            put("token", token)
            put("taskId", cleanTaskId)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            postObject(JSONObject().apply {
                put("name", "setStatus")
                put("token", token)
                put("args", JSONArray().apply {
                    put(cleanTaskId)
                    put("Proses")
                })
            })
        }
    }

    suspend fun completeTask(token: String, taskId: String, report: String) {
        requireValidToken(token)
        val cleanTaskId = SecurityUtils.sanitizeTextInput(taskId, 64, false)
        val cleanReport = SecurityUtils.neutralizeFormulaInjection(report, 1000)
        val payload = JSONObject().apply {
            put("action", "completeTask")
            put("token", token)
            put("taskId", cleanTaskId)
            put("report", cleanReport)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            postObject(JSONObject().apply {
                put("name", "setStatus")
                put("token", token)
                put("args", JSONArray().apply {
                    put(cleanTaskId)
                    put("Selesai")
                })
            })
        }
    }

    suspend fun verifyTask(token: String, taskId: String, note: String) {
        requireValidToken(token)
        val cleanTaskId = SecurityUtils.sanitizeTextInput(taskId, 64, false)
        val cleanNote = SecurityUtils.neutralizeFormulaInjection(note, 500)
        val payload = JSONObject().apply {
            put("action", "verifyTask")
            put("token", token)
            put("taskId", cleanTaskId)
            put("note", cleanNote)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            postObject(JSONObject().apply {
                put("name", "setStatus")
                put("token", token)
                put("args", JSONArray().apply {
                    put(cleanTaskId)
                    put("Selesai")
                })
            })
        }
    }

    suspend fun getMyPerformance(token: String, period: String): StaffPerformance = coroutineScope {
        requireValidToken(token)
        val currentDeferred = async { fetchPerformancePeriod(token, period) }
        val prevPeriod = previousMonthPeriod(period)
        val prevDeferred = async {
            if (prevPeriod != null) runCatching { fetchPerformancePeriod(token, prevPeriod) }.getOrNull() else null
        }

        val current = currentDeferred.await()
        val prev = prevDeferred.await()
        val hasPrev = prev != null && prev.hasRowData && prev.workingDays > 0
        current.copy(
            previousScore = if (hasPrev) prev!!.score else null,
            previousAttendancePct = if (hasPrev) prev!!.attendancePct else null
        )
    }

    private suspend fun fetchPerformancePeriod(token: String, period: String): StaffPerformance {
        val payload = JSONObject().apply {
            put("name", "kinerjaSaya")
            put("token", token)
            put("args", JSONArray().apply { put(period) })
        }
        val data = postObject(payload)
        val row = data.optJSONObject("row")
        val cfg = data.optJSONObject("cfg")
        val p = row?.optJSONObject("p")
        val bobot = cfg?.optJSONObject("bobot")
        val ambang = cfg?.optJSONObject("ambang")
        val ket = cfg?.optJSONObject("ket")

        return StaffPerformance(
            period = data.optString("periode", period),
            isFinal = data.optBoolean("final", false),
            workingDays = row?.optInt("hk", data.optInt("hariKerja", 0)) ?: data.optInt("hariKerja", 0),
            presentDays = row?.optInt("hadir", 0) ?: 0,
            absentDays = row?.optInt("alpa", 0) ?: 0,
            attendancePct = p?.optDouble("hadir", 0.0) ?: 0.0,
            onTimePct = p?.optDouble("tepat", 0.0) ?: 0.0,
            locationPct = p?.optDouble("lokasi", 0.0) ?: 0.0,
            checkoutPct = p?.optDouble("pulang", 0.0) ?: 0.0,
            tasksPct = p?.optDouble("tugas", 0.0) ?: 0.0,
            score = row?.optDouble("nilai", 0.0) ?: 0.0,
            category = row?.optString("kategori", "-") ?: "-",
            salaryDelayed = row?.optBoolean("tundaGaji", false) ?: false,
            description = row?.optString("keterangan", "") ?: "",
            notes = row?.optString("catatan", "") ?: "",
            savedAt = row?.optString("disimpan", "") ?: "",
            cutoffDate = data.optString("akhir", ""),
            isOngoing = data.optBoolean("berjalan", true),
            deadlineTime = cfg?.optString("jamMasuk", "08:00") ?: "08:00",
            toleranceMinutes = cfg?.optInt("toleransi", 15) ?: 15,
            weightAttendance = bobot?.optInt("hadir", 35) ?: 35,
            weightOnTime = bobot?.optInt("tepat", 20) ?: 20,
            weightLocation = bobot?.optInt("lokasi", 15) ?: 15,
            weightCheckout = bobot?.optInt("pulang", 10) ?: 10,
            weightTasks = bobot?.optInt("tugas", 20) ?: 20,
            thresholdGood = ambang?.optDouble("baik", 85.0) ?: 85.0,
            thresholdMedium = ambang?.optDouble("sedang", 70.0) ?: 70.0,
            thresholdPoor = ambang?.optDouble("buruk", 55.0) ?: 55.0,
            descGood = ket?.optString("Baik", "Kinerja sesuai harapan. Gaji dibayarkan normal.")
                ?.ifBlank { "Kinerja sesuai harapan. Gaji dibayarkan normal." }
                ?: "Kinerja sesuai harapan. Gaji dibayarkan normal.",
            descMedium = ket?.optString("Sedang", "Perlu peningkatan. Gaji dibayarkan normal dan dipantau atasan.")
                ?.ifBlank { "Perlu peningkatan. Gaji dibayarkan normal dan dipantau atasan." }
                ?: "Perlu peningkatan. Gaji dibayarkan normal dan dipantau atasan.",
            descPoor = ket?.optString("Buruk", "Penundaan penerimaan gaji sampai evaluasi dan pembinaan selesai.")
                ?.ifBlank { "Penundaan penerimaan gaji sampai evaluasi dan pembinaan selesai." }
                ?: "Penundaan penerimaan gaji sampai evaluasi dan pembinaan selesai.",
            descCritical = ket?.optString("Kritis", "Penundaan penerimaan gaji dan pemanggilan pembinaan (Surat Peringatan).")
                ?.ifBlank { "Penundaan penerimaan gaji dan pemanggilan pembinaan (Surat Peringatan)." }
                ?: "Penundaan penerimaan gaji dan pemanggilan pembinaan (Surat Peringatan).",
            hasRowData = row != null
        )
    }

    private fun previousMonthPeriod(period: String): String? {
        val parts = period.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val total = y * 12 + (m - 1) - 1
        if (total < 2020 * 12) return null
        return String.format(Locale.US, "%04d-%02d", total / 12, (total % 12) + 1)
    }

    suspend fun listFacilityReports(token: String): List<FacilityReport> {
        requireValidToken(token)
        val mobilePayload = JSONObject().apply {
            put("action", "listFacilityReports")
            put("token", token)
        }
        val array = try {
            postArray(mobilePayload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            try {
                postArray(JSONObject().apply {
                    put("name", "listSarana")
                    put("token", token)
                    put("args", JSONArray())
                })
            } catch (e2: ApiException) {
                if (isUnknownActionError(e2)) return emptyList() else throw e2
            }
        }

        val list = ArrayList<FacilityReport>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawTime = obj.optString("createdAt")
                .ifBlank { obj.optString("waktu") }
                .ifBlank { obj.optString("time") }
            val createdAt = parseServerDate(rawTime) ?: Date()
            val linksArr = obj.optJSONArray("photoLinks") ?: obj.optJSONArray("foto")
            val links = mutableListOf<String>()
            if (linksArr != null) {
                for (j in 0 until linksArr.length()) {
                    val safeLink = SecurityUtils.sanitizeHttpsUrl(linksArr.optString(j))
                    if (safeLink != null) links.add(safeLink)
                }
            }
            list.add(
                FacilityReport(
                    id = obj.optString("id").ifBlank { "${createdAt.time}_$i" },
                    createdAt = createdAt,
                    staffId = obj.optString("staffId").ifBlank { obj.optString("idPegawai") },
                    staffName = obj.optString("staffName").ifBlank { obj.optString("nama") },
                    unit = obj.optString("unit"),
                    taskId = obj.optString("taskId").ifBlank { obj.optString("idTugas") },
                    locationPoint = obj.optString("locationPoint").ifBlank { obj.optString("titik") },
                    facilityType = obj.optString("facilityType").ifBlank { obj.optString("jenis") },
                    hasDamage = obj.optBoolean("hasDamage", obj.optString("adaKerusakan", "Ya").equals("Ya", true)),
                    severity = obj.optString("severity").ifBlank { obj.optString("keparahan", "Sedang") },
                    suspectedCause = obj.optString("suspectedCause").ifBlank { obj.optString("penyebab") },
                    waterQuality = obj.optString("waterQuality").ifBlank { obj.optString("kualitasAir", "Jernih") },
                    pressureBar = obj.optNullableDouble("pressureBar") ?: obj.optNullableDouble("tekanan"),
                    flowStatus = obj.optString("flowStatus").ifBlank { obj.optString("aliran", "Lancar") },
                    pipeDiameter = obj.optString("pipeDiameter").ifBlank { obj.optString("diameter") },
                    notes = obj.optString("notes").ifBlank { obj.optString("catatan") },
                    latitude = obj.optNullableDouble("latitude") ?: obj.optNullableDouble("lat"),
                    longitude = obj.optNullableDouble("longitude") ?: obj.optNullableDouble("lng"),
                    photoLinks = links,
                    isOfflinePending = false
                )
            )
        }
        return list
    }

    suspend fun saveFacilityReport(
        token: String,
        taskId: String,
        locationPoint: String,
        facilityType: String,
        hasDamage: Boolean,
        severity: String,
        suspectedCause: String,
        waterQuality: String,
        pressureBar: Double?,
        flowStatus: String,
        pipeDiameter: String,
        notes: String,
        latitude: Double?,
        longitude: Double?,
        photos: List<PendingPhotoAttachment>,
        recordedAtMs: Long? = null,
        onStatus: (String) -> Unit = {}
    ) {
        requireValidToken(token)
        val uploadedPhotoIds = mutableListOf<String>()
        val photosToUpload = photos.take(2)
        for ((idx, photo) in photosToUpload.withIndex()) {
            onStatus("Mengunggah foto sarana (${idx + 1}/${photosToUpload.size})...")
            try {
                val uploaded = uploadPhoto(
                    token = token,
                    name = photo.fileName,
                    mimeType = photo.mimeType,
                    bytes = photo.bytes
                )
                uploadedPhotoIds.add(uploaded.id)
            } catch (e: ApiException) {
                if (isUnknownActionError(e)) break else throw e
            }
        }

        onStatus("Menyimpan laporan sarana...")
        val reportObj = JSONObject().apply {
            put("taskId", SecurityUtils.sanitizeTextInput(taskId, 64, false))
            put("locationPoint", SecurityUtils.neutralizeFormulaInjection(locationPoint, 160))
            put("facilityType", SecurityUtils.sanitizeTextInput(facilityType, 80, false))
            put("hasDamage", hasDamage)
            put("severity", SecurityUtils.sanitizeTextInput(severity, 40, false))
            put("suspectedCause", SecurityUtils.neutralizeFormulaInjection(suspectedCause, 160))
            put("waterQuality", SecurityUtils.sanitizeTextInput(waterQuality, 60, false))
            if (pressureBar != null && pressureBar.isFinite()) put("pressureBar", pressureBar)
            put("flowStatus", SecurityUtils.sanitizeTextInput(flowStatus, 60, false))
            put("pipeDiameter", SecurityUtils.neutralizeFormulaInjection(pipeDiameter, 80))
            put("notes", SecurityUtils.neutralizeFormulaInjection(notes, 1000))
            if (latitude != null && longitude != null && SecurityUtils.isValidCoordinate(latitude, longitude)) {
                put("latitude", latitude)
                put("longitude", longitude)
            }
            if (recordedAtMs != null) {
                put("recordedAt", formatIsoUtc(Date(recordedAtMs)))
                put("offlineQueued", true)
            }
            put("photoIds", JSONArray(uploadedPhotoIds))
        }
        val payload = JSONObject().apply {
            put("action", "saveFacilityReport")
            put("token", token)
            put("report", reportObj)
        }
        try {
            postObject(payload)
        } catch (e: ApiException) {
            if (!isUnknownActionError(e)) throw e
            val dashPayload = JSONObject().apply {
                put("name", "saveSarana")
                put("token", token)
                put("args", JSONArray().apply { put(reportObj) })
            }
            postObject(dashPayload)
        }
    }

    suspend fun listAllAttendanceForLeader(token: String): LeaderAttendanceSummary {
        requireValidToken(token)
        val payload = JSONObject().apply {
            put("action", "listSemuaAbsensi")
            put("token", token)
        }
        val data = postObject(payload)
        val absArr = data.optJSONArray("absensi") ?: JSONArray()
        val records = ArrayList<AttendanceRecord>(absArr.length())
        for (i in 0 until absArr.length()) {
            val obj = absArr.optJSONObject(i) ?: continue
            val rawTime = obj.optString("Waktu").ifBlank { obj.optString("time") }
            val parsedTime = parseServerDate(rawTime) ?: Date()
            val rawType = obj.optString("Jenis Absensi")
                .ifBlank { obj.optString("Jenis") }
                .ifBlank { obj.optString("type") }
            val type = if (rawType.equals("field", ignoreCase = true) ||
                rawType.equals("Lapangan", ignoreCase = true) ||
                rawType.equals("Pulang", ignoreCase = true)
            ) {
                AttendanceType.field
            } else {
                AttendanceType.office
            }
            val rawLinks = obj.optString("Tautan Foto Drive (JSON)")
            val links = mutableListOf<String>()
            if (rawLinks.startsWith("[")) {
                runCatching {
                    val jArr = JSONArray(rawLinks)
                    for (j in 0 until jArr.length()) {
                        SecurityUtils.sanitizeHttpsUrl(jArr.optString(j))?.let { links.add(it) }
                    }
                }
            }
            val dist = obj.optNullableString("Jarak (m)")?.replace(",", ".")?.toDoubleOrNull()
                ?: obj.optNullableDouble("Jarak (m)")
                ?: obj.optNullableDouble("jarak")
            val lat = obj.optNullableString("Latitude")?.replace(",", ".")?.toDoubleOrNull()
                ?: obj.optNullableDouble("Latitude")
            val lng = obj.optNullableString("Longitude")?.replace(",", ".")?.toDoubleOrNull()
                ?: obj.optNullableDouble("Longitude")
            val acc = (obj.optNullableString("Akurasi (m)")?.replace(",", ".")?.toDoubleOrNull()
                ?: obj.optNullableDouble("Akurasi (m)"))?.toFloat()
            val cal = Calendar.getInstance().apply { time = parsedTime }
            val session = AttendanceSession.fromServerLabel(obj.optNullableString("Sesi"))?.label
                ?: AttendanceSession.at(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))?.label

            records.add(
                AttendanceRecord(
                    id = obj.optString("ID Absensi").ifBlank { "${parsedTime.time}_$i" },
                    type = type,
                    time = parsedTime,
                    staffId = obj.optString("ID Pegawai").ifBlank { obj.optString("staffId") },
                    staffName = obj.optString("Nama").ifBlank { obj.optString("staffName") },
                    unit = obj.optString("Unit Kerja").ifBlank { obj.optString("unit") },
                    latitude = lat,
                    longitude = lng,
                    accuracy = acc,
                    photoLinks = links,
                    session = session,
                    locationName = obj.optNullableString("Lokasi Terdekat") ?: obj.optNullableString("lokasi"),
                    locationStatus = obj.optNullableString("Status Lokasi") ?: obj.optNullableString("status"),
                    distanceMeters = dist
                )
            )
        }
        return LeaderAttendanceSummary(
            dateText = data.optString("tanggal"),
            totalStaff = data.optInt("totalStaf", 0),
            presentToday = data.optInt("totalHadirHariIni", records.size),
            records = records.sortedByDescending { it.time.time }
        )
    }

    suspend fun sendWarningLetter(
        token: String,
        warning: WarningLetter
    ): String {
        requireValidToken(token)
        val cleanStaffId = SecurityUtils.sanitizeTextInput(warning.staffId, 64, false)
        val cleanStaffName = SecurityUtils.neutralizeFormulaInjection(warning.staffName, 120)
        val cleanReason = SecurityUtils.neutralizeFormulaInjection(warning.reason, 1000)
        val cleanSpType = SecurityUtils.sanitizeTextInput(warning.spType, 16, false).ifBlank { "SP1" }
        val cleanPeriod = SecurityUtils.sanitizeTextInput(warning.period, 16, false)
        if (cleanStaffId.isBlank() && cleanStaffName.isBlank()) {
            throw ApiException("Pilih staf penerima Surat Peringatan.")
        }
        if (cleanReason.length < 3) {
            throw ApiException("Alasan penerbitan SP wajib diisi (minimal 3 karakter).")
        }
        val spObj = JSONObject().apply {
            if (warning.id.isNotBlank()) put("id", SecurityUtils.sanitizeTextInput(warning.id, 64, false))
            put("idPegawai", cleanStaffId)
            put("namaPegawai", cleanStaffName)
            put("jenisSP", cleanSpType)
            put("alasan", cleanReason)
            if (cleanPeriod.isNotBlank()) put("periode", cleanPeriod)
            put("tundaGaji", warning.salaryDelayed)
        }
        val payload = JSONObject().apply {
            put("action", "kirimSP")
            put("token", token)
            put("sp", spObj)
        }
        val data = postObject(payload)
        return data.optString("status").ifBlank { "SP berhasil diterbitkan dan tersimpan." }
    }

    /**
     * Memuat riwayat SP jika endpoint `listSP` sudah tersedia di Code.gs.
     * Mengembalikan null jika server belum mengaktifkan action `listSP`.
     */
    suspend fun listWarningLetters(token: String): List<WarningLetter>? {
        requireValidToken(token)
        val actions = listOf("listSP", "listSp", "listSuratPeringatan", "getSP")
        var envelope: JSONObject? = null
        for (act in actions) {
            val payload = JSONObject().apply {
                put("action", act)
                put("token", token)
            }
            try {
                envelope = executePost(payload)
                break
            } catch (e: ApiException) {
                if (!isUnknownActionError(e)) throw e
            }
        }
        if (envelope == null) return null

        val array = envelope.optJSONArray("data") ?: run {
            val obj = envelope.optJSONObject("data")
            obj?.optJSONArray("sp")
                ?: obj?.optJSONArray("list")
                ?: obj?.optJSONArray("rows")
                ?: obj?.optJSONArray("items")
                ?: obj?.optJSONArray("data")
                ?: JSONArray()
        }

        val list = ArrayList<WarningLetter>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawTime = obj.optString("Waktu Terbit")
                .ifBlank { obj.optString("waktuTerbit") }
                .ifBlank { obj.optString("issuedAt") }
                .ifBlank { obj.optString("createdAt") }
            val parsedDate = parseServerDate(rawTime)
            val tundaRaw = obj.optString("Tunda Gaji")
                .ifBlank { obj.optString("tundaGaji") }
                .trim()
            val delayed = obj.optBoolean("salaryDelayed", false) ||
                obj.optBoolean("tundaGaji", false) ||
                tundaRaw.equals("Ya", ignoreCase = true) ||
                tundaRaw.equals("true", ignoreCase = true)

            list.add(
                WarningLetter(
                    id = obj.optString("ID SP").ifBlank { obj.optString("idSp").ifBlank { obj.optString("id").ifBlank { "SP-$i" } } },
                    issuedAt = parsedDate,
                    issuedAtText = rawTime,
                    staffId = obj.optString("ID Pegawai").ifBlank { obj.optString("idPegawai").ifBlank { obj.optString("staffId") } },
                    staffName = obj.optString("Nama Staf").ifBlank { obj.optString("namaStaf").ifBlank { obj.optString("namaPegawai").ifBlank { obj.optString("staffName") } } },
                    spType = obj.optString("Jenis SP").ifBlank { obj.optString("jenisSP").ifBlank { obj.optString("spType", "SP1") } },
                    reason = obj.optString("Alasan").ifBlank { obj.optString("alasan").ifBlank { obj.optString("reason") } },
                    period = obj.optString("Periode").ifBlank { obj.optString("periode").ifBlank { obj.optString("period") } },
                    salaryDelayed = delayed,
                    issuedBy = obj.optString("Diterbitkan Oleh").ifBlank { obj.optString("diterbitkanOleh").ifBlank { obj.optString("issuedBy", "Pimpinan BLUD SPAM") } }
                )
            )
        }
        return list.sortedByDescending { it.issuedAt?.time ?: 0L }
    }

    suspend fun logout(token: String) {
        val payload = JSONObject().apply {
            put("action", "logout")
            put("token", token)
        }
        runCatching { postObject(payload) }
    }

    private fun isUnknownActionError(e: ApiException): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("Permintaan tidak dikenal", ignoreCase = true) ||
            msg.contains("Aksi tidak dikenal", ignoreCase = true)
    }

    private suspend fun postObject(payload: JSONObject): JSONObject {
        val envelope = executePost(payload)
        return envelope.optJSONObject("data") ?: JSONObject()
    }

    private suspend fun postArray(payload: JSONObject): JSONArray {
        val envelope = executePost(payload)
        return envelope.optJSONArray("data") ?: JSONArray()
    }

    private suspend fun executePost(payload: JSONObject): JSONObject {
        val maxAttempts = 3
        for (attempt in 1..maxAttempts) {
            val (statusCode, responseBody) = withContext(Dispatchers.IO) {
                val body = payload.toString().toRequestBody(jsonMediaType)
                val request = Request.Builder()
                    .url(SERVER_URL)
                    .post(body)
                    .header("Accept", "application/json")
                    .build()

                try {
                    client.newCall(request).execute().use { response ->
                        val bodyStream = response.body?.byteStream()
                        val bodyText = if (bodyStream != null) {
                            readBoundedUtf8(bodyStream, MAX_RESPONSE_BYTES)
                        } else {
                            ""
                        }
                        response.code to bodyText
                    }
                } catch (e: ApiException) {
                    throw e
                } catch (_: IOException) {
                    throw NetworkUnavailableException("Tidak ada koneksi internet atau server tidak terjangkau.")
                }
            }

            if ((statusCode == 429 || statusCode == 503) && attempt < maxAttempts) {
                delay(700L * attempt + (0L..450L).random())
                continue
            }

            val trimmed = responseBody.trim()
            if (trimmed.isEmpty()) {
                throw ApiException("Server mengembalikan respons kosong (HTTP $statusCode).")
            }
            if (trimmed.startsWith("<")) {
                if (statusCode == 429 || statusCode == 503) {
                    throw ApiException("Server sedang sibuk melayani banyak pengguna. Coba kirim ulang beberapa detik lagi.")
                }
                throw ApiException(
                    "Server tidak mengembalikan JSON (HTTP $statusCode). Pastikan akses Web App diatur ke 'Anyone'."
                )
            }

            val json = try {
                JSONObject(trimmed)
            } catch (_: Exception) {
                throw ApiException("Format respons server tidak valid.")
            }

            val ok = json.optBoolean("ok", false)
            if (!ok) {
                val code = json.optString("code")
                val errMsg = json.optString("error")
                    .ifBlank { json.optString("msg") }
                    .ifBlank { "Terjadi kesalahan pada server." }
                if (code == "SESI_HABIS" || errMsg.contains("Sesi berakhir", ignoreCase = true)) {
                    throw SessionExpiredException(errMsg)
                }
                throw ApiException(errMsg)
            }

            return json
        }
        throw ApiException("Server sedang sibuk. Silakan coba lagi.")
    }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw ApiException("Ukuran respons server melebihi batas aman.")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun parseServerDate(raw: String?): Date? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to TimeZone.getTimeZone("UTC"),
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to TimeZone.getTimeZone("UTC"),
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ" to TimeZone.getDefault(),
            "yyyy-MM-dd'T'HH:mm:ssZ" to TimeZone.getDefault(),
            "yyyy-MM-dd HH:mm:ss" to TimeZone.getDefault(),
            "yyyy-MM-dd" to TimeZone.getDefault()
        )
        for ((pattern, tz) in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = tz
                    isLenient = false
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun formatIsoUtc(date: Date): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(date)
    }

    private fun pickValidDeadline(vararg candidates: String?, fallback: String): String {
        for (c in candidates) {
            val trimmed = c?.trim() ?: continue
            if (AttendanceSession.parseMinutes(trimmed) != null) {
                return trimmed
            }
        }
        return fallback
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val s = optString(key).trim()
        return s.ifEmpty { null }
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN() || v.isInfinite()) null else v
    }
}
