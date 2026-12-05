package com.example.data

import android.content.Context
import com.example.model.*
import com.example.security.SecurityUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class OfflineSyncStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("blud_spam_offline_store", Context.MODE_PRIVATE)
    private val photoDir: File by lazy {
        File(context.filesDir, "offline_queue_photos").apply {
            if (!exists()) mkdirs()
        }
    }

    companion object {
        private const val KEY_ATTENDANCE_QUEUE = "offline_attendance_queue"
        private const val KEY_FACILITY_QUEUE = "offline_facility_queue"
        private const val KEY_TASK_QUEUE = "offline_task_queue"
        private const val KEY_FACILITY_CACHE = "cached_facility_reports"
        private const val KEY_ATTENDANCE_CACHE = "cached_attendance_records"
        private const val KEY_TASKS_CACHE = "cached_tasks"
        private const val KEY_WARNINGS_CACHE = "cached_warning_letters"
        private const val KEY_SESSION_CACHE = "cached_offline_session"
        private const val CURRENT_PBKDF2_ITERATIONS = 60_000
        private const val OFFLINE_SESSION_MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000L
        const val OFFLINE_TOKEN = "__OFFLINE_MODE_TOKEN__"
    }

    private fun putEncrypted(key: String, plainJson: String) {
        prefs.edit().putString(key, SecurityUtils.encryptString(plainJson)).apply()
    }

    private fun getDecrypted(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return SecurityUtils.decryptString(stored)
    }

    // ---------- Offline Verified Session & Caches ----------

    private fun hashPinForOffline(pin: String, saltHex: String, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), saltHex.toByteArray(Charsets.UTF_8), iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    @Synchronized
    fun clearCachedSession() {
        prefs.edit().remove(KEY_SESSION_CACHE).apply()
    }

    @Synchronized
    fun saveVerifiedOfflineSession(staff: StaffProfile, officeConfig: OfficeAttendanceConfig, pin: String) {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
        val hashHex = hashPinForOffline(pin, saltHex, CURRENT_PBKDF2_ITERATIONS)
            .joinToString("") { "%02x".format(it) }

        val obj = JSONObject().apply {
            put("staffId", staff.id)
            put("name", staff.name)
            put("unit", staff.unit)
            put("role", staff.role)
            put("profilePhotoId", staff.profilePhotoId ?: "")
            put("salt", saltHex)
            put("pinHash", hashHex)
            put("pbkdf2Iter", CURRENT_PBKDF2_ITERATIONS)
            put("savedAtMs", System.currentTimeMillis())
            put("officeConfig", JSONObject().apply {
                if (officeConfig.latitude != null) put("latitude", officeConfig.latitude)
                if (officeConfig.longitude != null) put("longitude", officeConfig.longitude)
                put("radiusMeters", officeConfig.radiusMeters)
                put("deadline", officeConfig.deadline)
                put("session1Deadline", officeConfig.session1Deadline)
                put("session2Deadline", officeConfig.session2Deadline)
                put("session3Deadline", officeConfig.session3Deadline)
                put("officeName", officeConfig.officeName)
                put("isBranchOffice", officeConfig.isBranchOffice)
                put("mbayRadiusMeters", officeConfig.mbayRadiusMeters)
                if (officeConfig.branchFieldRadiusMeters != null) {
                    put("branchFieldRadiusMeters", officeConfig.branchFieldRadiusMeters)
                }
                put("fieldSesi1MaxDeadline", officeConfig.fieldSesi1MaxDeadline)
            })
        }
        putEncrypted(KEY_SESSION_CACHE, obj.toString())
    }

    @Synchronized
    fun verifyOfflineLogin(staffId: String, pin: String): LoginSessionData? {
        val raw = getDecrypted(KEY_SESSION_CACHE) ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val savedId = obj.optString("staffId").trim()
        if (!savedId.equals(staffId.trim(), ignoreCase = true)) return null
        val savedAtMs = obj.optLong("savedAtMs", 0L)
        if (savedAtMs > 0L && (System.currentTimeMillis() - savedAtMs) > OFFLINE_SESSION_MAX_AGE_MS) {
            return null
        }
        val saltHex = obj.optString("salt")
        val savedHashHex = obj.optString("pinHash")
        if (saltHex.isBlank() || savedHashHex.isBlank()) return null
        val iterations = obj.optInt("pbkdf2Iter", 20_000).coerceIn(10_000, 200_000)

        val computedHashHex = runCatching {
            hashPinForOffline(pin.trim(), saltHex, iterations).joinToString("") { "%02x".format(it) }
        }.getOrNull() ?: return null

        val isValid = MessageDigest.isEqual(
            computedHashHex.toByteArray(Charsets.UTF_8),
            savedHashHex.toByteArray(Charsets.UTF_8)
        )
        if (!isValid) return null

        val cfgObj = obj.optJSONObject("officeConfig")
        val def = OfficeAttendanceConfig()
        val cfg = if (cfgObj != null) {
            OfficeAttendanceConfig(
                latitude = if (cfgObj.has("latitude") && !cfgObj.isNull("latitude")) cfgObj.optDouble("latitude") else def.latitude,
                longitude = if (cfgObj.has("longitude") && !cfgObj.isNull("longitude")) cfgObj.optDouble("longitude") else def.longitude,
                radiusMeters = cfgObj.optDouble("radiusMeters", def.radiusMeters),
                deadline = cfgObj.optString("deadline", def.deadline),
                session1Deadline = cfgObj.optString("session1Deadline", def.session1Deadline),
                session2Deadline = cfgObj.optString("session2Deadline", def.session2Deadline),
                session3Deadline = cfgObj.optString("session3Deadline", def.session3Deadline),
                officeName = cfgObj.optString("officeName", def.officeName),
                isBranchOffice = cfgObj.optBoolean("isBranchOffice", false),
                mbayRadiusMeters = cfgObj.optDouble("mbayRadiusMeters", def.mbayRadiusMeters),
                branchFieldRadiusMeters = if (cfgObj.has("branchFieldRadiusMeters") && !cfgObj.isNull("branchFieldRadiusMeters")) {
                    cfgObj.optDouble("branchFieldRadiusMeters")
                } else null,
                fieldSesi1MaxDeadline = cfgObj.optString("fieldSesi1MaxDeadline", def.fieldSesi1MaxDeadline)
            )
        } else def

        return LoginSessionData(
            token = OFFLINE_TOKEN,
            staff = StaffProfile(
                id = savedId,
                name = obj.optString("name"),
                unit = obj.optString("unit", "-"),
                role = obj.optString("role", "STAF"),
                profilePhotoId = obj.optString("profilePhotoId").ifBlank { null }
            ),
            officeConfig = cfg
        )
    }

    @Synchronized
    fun saveAttendanceCache(records: List<AttendanceRecord>) {
        val arr = JSONArray()
        records.filterNot { it.isOfflinePending }.take(200).forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("type", r.type.name)
                put("timeMs", r.time.time)
                put("staffId", r.staffId)
                put("staffName", r.staffName)
                put("unit", r.unit)
                if (r.latitude != null) put("latitude", r.latitude)
                if (r.longitude != null) put("longitude", r.longitude)
                if (r.accuracy != null) put("accuracy", r.accuracy.toDouble())
                put("photoLinks", JSONArray(r.photoLinks))
                if (r.session != null) put("session", r.session)
                if (r.locationName != null) put("locationName", r.locationName)
                if (r.locationStatus != null) put("locationStatus", r.locationStatus)
                if (r.distanceMeters != null) put("distanceMeters", r.distanceMeters)
            })
        }
        putEncrypted(KEY_ATTENDANCE_CACHE, arr.toString())
    }

    @Synchronized
    fun loadAttendanceCache(): List<AttendanceRecord> {
        val raw = getDecrypted(KEY_ATTENDANCE_CACHE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<AttendanceRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val linksArr = obj.optJSONArray("photoLinks")
            val links = mutableListOf<String>()
            if (linksArr != null) {
                for (j in 0 until linksArr.length()) {
                    linksArr.optString(j).takeIf { it.isNotBlank() }?.let { links.add(it) }
                }
            }
            list.add(
                AttendanceRecord(
                    id = obj.optString("id"),
                    type = runCatching { AttendanceType.valueOf(obj.optString("type")) }.getOrDefault(AttendanceType.office),
                    time = Date(obj.optLong("timeMs", System.currentTimeMillis())),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    unit = obj.optString("unit"),
                    latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude") else null,
                    longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude") else null,
                    accuracy = if (obj.has("accuracy") && !obj.isNull("accuracy")) obj.optDouble("accuracy").toFloat() else null,
                    photoLinks = links,
                    session = obj.optString("session").ifBlank { null },
                    locationName = obj.optString("locationName").ifBlank { null },
                    locationStatus = obj.optString("locationStatus").ifBlank { null },
                    distanceMeters = if (obj.has("distanceMeters") && !obj.isNull("distanceMeters")) obj.optDouble("distanceMeters") else null,
                    isOfflinePending = false
                )
            )
        }
        return list
    }

    @Synchronized
    fun saveTasksCache(tasks: List<StaffTask>) {
        val arr = JSONArray()
        tasks.take(200).forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                if (t.createdAt != null) put("createdAtMs", t.createdAt.time)
                put("assignerId", t.assignerId)
                put("assignerName", t.assignerName)
                put("staffId", t.staffId)
                put("staffName", t.staffName)
                put("title", t.title)
                put("description", t.description)
                if (t.dueAt != null) put("dueAtMs", t.dueAt.time)
                put("status", t.status)
                if (t.acceptedAt != null) put("acceptedAtMs", t.acceptedAt.time)
                if (t.completedAt != null) put("completedAtMs", t.completedAt.time)
                if (t.report != null) put("report", t.report)
                if (t.verifiedAt != null) put("verifiedAtMs", t.verifiedAt.time)
                if (t.verificationNote != null) put("verificationNote", t.verificationNote)
                put("verifierId", t.verifierId)
                put("verifierName", t.verifierName)
            })
        }
        putEncrypted(KEY_TASKS_CACHE, arr.toString())
    }

    @Synchronized
    fun loadTasksCache(): List<StaffTask> {
        val raw = getDecrypted(KEY_TASKS_CACHE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<StaffTask>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                StaffTask(
                    id = obj.optString("id"),
                    createdAt = if (obj.has("createdAtMs")) Date(obj.optLong("createdAtMs")) else null,
                    assignerId = obj.optString("assignerId"),
                    assignerName = obj.optString("assignerName"),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    title = obj.optString("title"),
                    description = obj.optString("description"),
                    dueAt = if (obj.has("dueAtMs")) Date(obj.optLong("dueAtMs")) else null,
                    status = obj.optString("status", "Diberikan"),
                    acceptedAt = if (obj.has("acceptedAtMs")) Date(obj.optLong("acceptedAtMs")) else null,
                    completedAt = if (obj.has("completedAtMs")) Date(obj.optLong("completedAtMs")) else null,
                    report = obj.optString("report").ifBlank { null },
                    verifiedAt = if (obj.has("verifiedAtMs")) Date(obj.optLong("verifiedAtMs")) else null,
                    verificationNote = obj.optString("verificationNote").ifBlank { null },
                    verifierId = obj.optString("verifierId"),
                    verifierName = obj.optString("verifierName")
                )
            )
        }
        return list
    }

    @Synchronized
    fun saveOfflinePhotos(prefix: String, photos: List<PendingPhotoAttachment>): List<String> {
        val savedPaths = mutableListOf<String>()
        photos.forEachIndexed { idx, photo ->
            if (!SecurityUtils.isValidImageBytes(photo.bytes)) return@forEachIndexed
            val safePrefix = SecurityUtils.sanitizeIdForFilename(prefix)
            val file = SecurityUtils.resolveSafeChildFile(
                photoDir,
                "${safePrefix}_${System.currentTimeMillis()}_$idx.enc"
            )
            runCatching {
                val encryptedBytes = SecurityUtils.encryptBytes(photo.bytes)
                FileOutputStream(file).use { out -> out.write(encryptedBytes) }
                if (file.exists() && file.length() > 0) {
                    savedPaths.add(file.absolutePath)
                }
            }
        }
        return savedPaths
    }

    @Synchronized
    fun loadPhotoAttachments(paths: List<String>, namePrefix: String): List<PendingPhotoAttachment> {
        val list = mutableListOf<PendingPhotoAttachment>()
        val safePrefix = SecurityUtils.sanitizeIdForFilename(namePrefix)
        paths.forEachIndexed { idx, path ->
            val file = File(path)
            if (file.exists() && file.length() > 0 && SecurityUtils.isFileInsideDir(photoDir, file)) {
                runCatching {
                    val rawBytes = file.readBytes()
                    val plainBytes = SecurityUtils.decryptBytes(rawBytes) ?: return@runCatching
                    if (!SecurityUtils.isValidImageBytes(plainBytes)) return@runCatching
                    list.add(
                        PendingPhotoAttachment(
                            fileName = "${safePrefix}_${idx + 1}.jpg",
                            mimeType = "image/jpeg",
                            bytes = plainBytes,
                            previewUriString = file.toURI().toString()
                        )
                    )
                }
            }
        }
        return list
    }

    @Synchronized
    fun deletePhotoFiles(paths: List<String>) {
        paths.forEach { path ->
            runCatching {
                val f = File(path)
                if (f.exists() && SecurityUtils.isFileInsideDir(photoDir, f)) {
                    f.delete()
                }
            }
        }
    }

    // ---------- Offline Attendance Queue ----------

    @Synchronized
    fun enqueueAttendance(
        staff: StaffProfile,
        submission: PendingAttendanceSubmission,
        recordedAtMs: Long = System.currentTimeMillis(),
        lastError: String? = null
    ): PendingOfflineAttendance {
        val localId = "att_${UUID.randomUUID()}"
        val photoPaths = saveOfflinePhotos("att_${staff.id}", submission.photos)
        val item = PendingOfflineAttendance(
            localId = localId,
            staffId = staff.id,
            staffName = staff.name,
            unit = staff.unit,
            type = submission.type,
            session = submission.session,
            latitude = submission.latitude,
            longitude = submission.longitude,
            accuracy = submission.accuracy,
            recordedAtMs = recordedAtMs,
            photoFilePaths = photoPaths,
            lastError = lastError
        )
        val current = getAttendanceQueue().toMutableList()
        current.add(item)
        persistAttendanceQueue(current)
        return item
    }

    @Synchronized
    fun getAttendanceQueue(): List<PendingOfflineAttendance> {
        val raw = getDecrypted(KEY_ATTENDANCE_QUEUE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<PendingOfflineAttendance>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val type = runCatching { AttendanceType.valueOf(obj.optString("type")) }
                .getOrDefault(AttendanceType.office)
            val session = runCatching { AttendanceSession.valueOf(obj.optString("session")) }
                .getOrDefault(AttendanceSession.first)
            val photosArr = obj.optJSONArray("photoFilePaths")
            val photos = mutableListOf<String>()
            if (photosArr != null) {
                for (j in 0 until photosArr.length()) {
                    photosArr.optString(j).takeIf { it.isNotBlank() }?.let { photos.add(it) }
                }
            }
            result.add(
                PendingOfflineAttendance(
                    localId = obj.optString("localId"),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    unit = obj.optString("unit"),
                    type = type,
                    session = session,
                    latitude = obj.optDouble("latitude"),
                    longitude = obj.optDouble("longitude"),
                    accuracy = if (obj.has("accuracy") && !obj.isNull("accuracy")) obj.optDouble("accuracy").toFloat() else null,
                    recordedAtMs = obj.optLong("recordedAtMs", System.currentTimeMillis()),
                    photoFilePaths = photos,
                    lastError = obj.optString("lastError").ifBlank { null }
                )
            )
        }
        return result
    }

    @Synchronized
    fun removeAttendance(localId: String) {
        val current = getAttendanceQueue().toMutableList()
        val removed = current.firstOrNull { it.localId == localId }
        current.removeAll { it.localId == localId }
        persistAttendanceQueue(current)
        if (removed != null) deletePhotoFiles(removed.photoFilePaths)
    }

    @Synchronized
    fun updateAttendanceError(localId: String, error: String?) {
        val current = getAttendanceQueue().map {
            if (it.localId == localId) it.copy(lastError = error) else it
        }
        persistAttendanceQueue(current)
    }

    private fun persistAttendanceQueue(items: List<PendingOfflineAttendance>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("localId", item.localId)
                put("staffId", item.staffId)
                put("staffName", item.staffName)
                put("unit", item.unit)
                put("type", item.type.name)
                put("session", item.session.name)
                put("latitude", item.latitude)
                put("longitude", item.longitude)
                if (item.accuracy != null) put("accuracy", item.accuracy.toDouble())
                put("recordedAtMs", item.recordedAtMs)
                put("photoFilePaths", JSONArray(item.photoFilePaths))
                if (!item.lastError.isNullOrBlank()) put("lastError", item.lastError)
            })
        }
        putEncrypted(KEY_ATTENDANCE_QUEUE, arr.toString())
    }

    // ---------- Offline Facility & Damage Report Queue ----------

    @Synchronized
    fun enqueueFacilityReport(
        staff: StaffProfile,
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
        lastError: String? = null
    ): PendingOfflineFacilityReport {
        val localId = "fac_${UUID.randomUUID()}"
        val photoPaths = saveOfflinePhotos("fac_${staff.id}", photos)
        val item = PendingOfflineFacilityReport(
            localId = localId,
            staffId = staff.id,
            staffName = staff.name,
            unit = staff.unit,
            taskId = taskId,
            locationPoint = locationPoint,
            facilityType = facilityType,
            hasDamage = hasDamage,
            severity = severity,
            suspectedCause = suspectedCause,
            waterQuality = waterQuality,
            pressureBar = pressureBar,
            flowStatus = flowStatus,
            pipeDiameter = pipeDiameter,
            notes = notes,
            latitude = latitude,
            longitude = longitude,
            recordedAtMs = System.currentTimeMillis(),
            photoFilePaths = photoPaths,
            lastError = lastError
        )
        val current = getFacilityQueue().toMutableList()
        current.add(item)
        persistFacilityQueue(current)
        return item
    }

    @Synchronized
    fun getFacilityQueue(): List<PendingOfflineFacilityReport> {
        val raw = getDecrypted(KEY_FACILITY_QUEUE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<PendingOfflineFacilityReport>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val photosArr = obj.optJSONArray("photoFilePaths")
            val photos = mutableListOf<String>()
            if (photosArr != null) {
                for (j in 0 until photosArr.length()) {
                    photosArr.optString(j).takeIf { it.isNotBlank() }?.let { photos.add(it) }
                }
            }
            result.add(
                PendingOfflineFacilityReport(
                    localId = obj.optString("localId"),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    unit = obj.optString("unit"),
                    taskId = obj.optString("taskId"),
                    locationPoint = obj.optString("locationPoint"),
                    facilityType = obj.optString("facilityType"),
                    hasDamage = obj.optBoolean("hasDamage", true),
                    severity = obj.optString("severity", "Sedang"),
                    suspectedCause = obj.optString("suspectedCause"),
                    waterQuality = obj.optString("waterQuality", "Jernih"),
                    pressureBar = if (obj.has("pressureBar") && !obj.isNull("pressureBar")) obj.optDouble("pressureBar") else null,
                    flowStatus = obj.optString("flowStatus", "Lancar"),
                    pipeDiameter = obj.optString("pipeDiameter"),
                    notes = obj.optString("notes"),
                    latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude") else null,
                    longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude") else null,
                    recordedAtMs = obj.optLong("recordedAtMs", System.currentTimeMillis()),
                    photoFilePaths = photos,
                    lastError = obj.optString("lastError").ifBlank { null }
                )
            )
        }
        return result
    }

    @Synchronized
    fun removeFacilityReport(localId: String) {
        val current = getFacilityQueue().toMutableList()
        val removed = current.firstOrNull { it.localId == localId }
        current.removeAll { it.localId == localId }
        persistFacilityQueue(current)
        if (removed != null) deletePhotoFiles(removed.photoFilePaths)
    }

    @Synchronized
    fun updateFacilityReportError(localId: String, error: String?) {
        val current = getFacilityQueue().map {
            if (it.localId == localId) it.copy(lastError = error) else it
        }
        persistFacilityQueue(current)
    }

    private fun persistFacilityQueue(items: List<PendingOfflineFacilityReport>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("localId", item.localId)
                put("staffId", item.staffId)
                put("staffName", item.staffName)
                put("unit", item.unit)
                put("taskId", item.taskId)
                put("locationPoint", item.locationPoint)
                put("facilityType", item.facilityType)
                put("hasDamage", item.hasDamage)
                put("severity", item.severity)
                put("suspectedCause", item.suspectedCause)
                put("waterQuality", item.waterQuality)
                if (item.pressureBar != null) put("pressureBar", item.pressureBar)
                put("flowStatus", item.flowStatus)
                put("pipeDiameter", item.pipeDiameter)
                put("notes", item.notes)
                if (item.latitude != null) put("latitude", item.latitude)
                if (item.longitude != null) put("longitude", item.longitude)
                put("recordedAtMs", item.recordedAtMs)
                put("photoFilePaths", JSONArray(item.photoFilePaths))
                if (!item.lastError.isNullOrBlank()) put("lastError", item.lastError)
            })
        }
        putEncrypted(KEY_FACILITY_QUEUE, arr.toString())
    }

    // ---------- Offline Task Completion Queue ----------

    @Synchronized
    fun enqueueTaskCompletion(
        staffId: String,
        taskId: String,
        taskTitle: String,
        reportText: String,
        lastError: String? = null
    ): PendingOfflineTaskCompletion {
        val item = PendingOfflineTaskCompletion(
            localId = "tsk_${UUID.randomUUID()}",
            staffId = staffId,
            taskId = taskId,
            taskTitle = taskTitle,
            reportText = reportText,
            recordedAtMs = System.currentTimeMillis(),
            lastError = lastError
        )
        val current = getTaskQueue().filterNot { it.taskId == taskId }.toMutableList()
        current.add(item)
        persistTaskQueue(current)
        return item
    }

    @Synchronized
    fun getTaskQueue(): List<PendingOfflineTaskCompletion> {
        val raw = getDecrypted(KEY_TASK_QUEUE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<PendingOfflineTaskCompletion>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            result.add(
                PendingOfflineTaskCompletion(
                    localId = obj.optString("localId"),
                    staffId = obj.optString("staffId"),
                    taskId = obj.optString("taskId"),
                    taskTitle = obj.optString("taskTitle"),
                    reportText = obj.optString("reportText"),
                    recordedAtMs = obj.optLong("recordedAtMs", System.currentTimeMillis()),
                    lastError = obj.optString("lastError").ifBlank { null }
                )
            )
        }
        return result
    }

    @Synchronized
    fun removeTaskCompletion(localId: String) {
        val current = getTaskQueue().filterNot { it.localId == localId }
        persistTaskQueue(current)
    }

    @Synchronized
    fun updateTaskCompletionError(localId: String, error: String?) {
        val current = getTaskQueue().map {
            if (it.localId == localId) it.copy(lastError = error) else it
        }
        persistTaskQueue(current)
    }

    private fun persistTaskQueue(items: List<PendingOfflineTaskCompletion>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("localId", item.localId)
                put("staffId", item.staffId)
                put("taskId", item.taskId)
                put("taskTitle", item.taskTitle)
                put("reportText", item.reportText)
                put("recordedAtMs", item.recordedAtMs)
                if (!item.lastError.isNullOrBlank()) put("lastError", item.lastError)
            })
        }
        putEncrypted(KEY_TASK_QUEUE, arr.toString())
    }

    // ---------- Local Cache for Facility Reports ----------

    @Synchronized
    fun saveFacilityReportsCache(reports: List<FacilityReport>) {
        val arr = JSONArray()
        reports.filterNot { it.isOfflinePending }.take(200).forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("createdAtMs", r.createdAt.time)
                put("staffId", r.staffId)
                put("staffName", r.staffName)
                put("unit", r.unit)
                put("taskId", r.taskId)
                put("locationPoint", r.locationPoint)
                put("facilityType", r.facilityType)
                put("hasDamage", r.hasDamage)
                put("severity", r.severity)
                put("suspectedCause", r.suspectedCause)
                put("waterQuality", r.waterQuality)
                if (r.pressureBar != null) put("pressureBar", r.pressureBar)
                put("flowStatus", r.flowStatus)
                put("pipeDiameter", r.pipeDiameter)
                put("notes", r.notes)
                if (r.latitude != null) put("latitude", r.latitude)
                if (r.longitude != null) put("longitude", r.longitude)
                put("photoLinks", JSONArray(r.photoLinks))
            })
        }
        putEncrypted(KEY_FACILITY_CACHE, arr.toString())
    }

    @Synchronized
    fun loadFacilityReportsCache(): List<FacilityReport> {
        val raw = getDecrypted(KEY_FACILITY_CACHE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<FacilityReport>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val linksArr = obj.optJSONArray("photoLinks")
            val links = mutableListOf<String>()
            if (linksArr != null) {
                for (j in 0 until linksArr.length()) {
                    linksArr.optString(j).takeIf { it.isNotBlank() }?.let { links.add(it) }
                }
            }
            list.add(
                FacilityReport(
                    id = obj.optString("id"),
                    createdAt = Date(obj.optLong("createdAtMs", System.currentTimeMillis())),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    unit = obj.optString("unit"),
                    taskId = obj.optString("taskId"),
                    locationPoint = obj.optString("locationPoint"),
                    facilityType = obj.optString("facilityType"),
                    hasDamage = obj.optBoolean("hasDamage", true),
                    severity = obj.optString("severity", "Sedang"),
                    suspectedCause = obj.optString("suspectedCause"),
                    waterQuality = obj.optString("waterQuality", "Jernih"),
                    pressureBar = if (obj.has("pressureBar") && !obj.isNull("pressureBar")) obj.optDouble("pressureBar") else null,
                    flowStatus = obj.optString("flowStatus", "Lancar"),
                    pipeDiameter = obj.optString("pipeDiameter"),
                    notes = obj.optString("notes"),
                    latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude") else null,
                    longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude") else null,
                    photoLinks = links,
                    isOfflinePending = false
                )
            )
        }
        return list
    }

    // ---------- Local Cache for Warning Letters (SP) ----------

    @Synchronized
    fun saveWarningLettersCache(warnings: List<WarningLetter>) {
        val arr = JSONArray()
        warnings.take(200).forEach { w ->
            arr.put(JSONObject().apply {
                put("id", w.id)
                if (w.issuedAt != null) put("issuedAtMs", w.issuedAt.time)
                put("issuedAtText", w.issuedAtText)
                put("staffId", w.staffId)
                put("staffName", w.staffName)
                put("spType", w.spType)
                put("reason", w.reason)
                put("period", w.period)
                put("salaryDelayed", w.salaryDelayed)
                put("issuedBy", w.issuedBy)
            })
        }
        putEncrypted(KEY_WARNINGS_CACHE, arr.toString())
    }

    @Synchronized
    fun prependWarningLetterCache(warning: WarningLetter): List<WarningLetter> {
        val updated = listOf(warning) + loadWarningLettersCache().filterNot { it.id == warning.id }
        saveWarningLettersCache(updated)
        return updated
    }

    @Synchronized
    fun loadWarningLettersCache(): List<WarningLetter> {
        val raw = getDecrypted(KEY_WARNINGS_CACHE) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<WarningLetter>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                WarningLetter(
                    id = obj.optString("id"),
                    issuedAt = if (obj.has("issuedAtMs")) Date(obj.optLong("issuedAtMs")) else null,
                    issuedAtText = obj.optString("issuedAtText"),
                    staffId = obj.optString("staffId"),
                    staffName = obj.optString("staffName"),
                    spType = obj.optString("spType", "SP1"),
                    reason = obj.optString("reason"),
                    period = obj.optString("period"),
                    salaryDelayed = obj.optBoolean("salaryDelayed", false),
                    issuedBy = obj.optString("issuedBy", "Pimpinan BLUD SPAM")
                )
            )
        }
        return list
    }

    fun totalPendingCount(staffId: String): Int {
        val clean = staffId.trim().lowercase()
        val att = getAttendanceQueue().count { it.staffId.trim().lowercase() == clean }
        val fac = getFacilityQueue().count { it.staffId.trim().lowercase() == clean }
        val tsk = getTaskQueue().count { it.staffId.trim().lowercase() == clean }
        return att + fac + tsk
    }
}
