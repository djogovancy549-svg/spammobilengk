package com.example.model

import java.util.Date
import java.util.Locale

enum class AttendanceType(val title: String) {
    office("Absen di Kantor"),
    field("Absen Lapangan")
}

enum class AttendanceSession(
    val number: Int,
    val label: String,
    val startTime: String,
    val defaultDeadline: String,
    val timeRange: String
) {
    first(1, "Sesi 1 (Pagi)", "07:00", "08:00", "07:00 – 08:00 WITA"),
    second(2, "Sesi 2 (Siang)", "12:00", "13:00", "12:00 – 13:00 WITA"),
    third(3, "Sesi 3 (Sore)", "15:00", "22:00", "15:00 – 22:00 WITA");

    fun effectiveDeadline(
        config: OfficeAttendanceConfig?,
        type: AttendanceType = AttendanceType.office,
        distanceMeters: Double? = null
    ): String {
        if (this == first && type == AttendanceType.field && config != null) {
            return config.fieldSesi1DeadlineInfo(distanceMeters).deadline
        }
        return config?.deadlineFor(this)?.takeIf { it.isNotBlank() } ?: defaultDeadline
    }

    fun displayRange(
        config: OfficeAttendanceConfig?,
        type: AttendanceType = AttendanceType.office,
        distanceMeters: Double? = null
    ): String {
        val end = effectiveDeadline(config, type, distanceMeters)
        return "$startTime – $end WITA"
    }

    fun shortRange(
        config: OfficeAttendanceConfig?,
        type: AttendanceType = AttendanceType.office,
        distanceMeters: Double? = null
    ): String {
        val end = effectiveDeadline(config, type, distanceMeters)
        return "$startTime – $end"
    }

    fun startMinutes(): Int = parseMinutes(startTime) ?: 0

    fun deadlineMinutes(
        config: OfficeAttendanceConfig?,
        type: AttendanceType = AttendanceType.office,
        distanceMeters: Double? = null
    ): Int = parseMinutes(effectiveDeadline(config, type, distanceMeters))
        ?: parseMinutes(defaultDeadline)
        ?: 0

    fun isWithinWindow(
        hour: Int,
        minute: Int,
        config: OfficeAttendanceConfig? = null,
        type: AttendanceType = AttendanceType.office,
        distanceMeters: Double? = null
    ): Boolean {
        val current = hour * 60 + minute
        val start = startMinutes()
        val end = deadlineMinutes(config, type, distanceMeters)
        return end >= start && current in start..end
    }

    companion object {
        fun at(
            hour: Int,
            minute: Int,
            config: OfficeAttendanceConfig? = null,
            type: AttendanceType = AttendanceType.office,
            distanceMeters: Double? = null
        ): AttendanceSession? {
            val minutes = hour * 60 + minute
            val d1 = first.deadlineMinutes(config, type, distanceMeters)
            val d2 = second.deadlineMinutes(config, type, distanceMeters)
            val d3 = third.deadlineMinutes(config, type, distanceMeters)
            return when {
                minutes in (7 * 60)..d1 -> first
                minutes in (12 * 60)..d2 -> second
                minutes in (15 * 60)..d3 -> third
                else -> null
            }
        }

        fun recommendedFor(
            hour: Int,
            minute: Int,
            config: OfficeAttendanceConfig? = null,
            type: AttendanceType = AttendanceType.office,
            distanceMeters: Double? = null
        ): AttendanceSession {
            at(hour, minute, config, type, distanceMeters)?.let { return it }
            val minutes = hour * 60 + minute
            val d1 = first.deadlineMinutes(config, type, distanceMeters)
            val secondCutoff = maxOf(11 * 60, d1 + 30)
            return when {
                minutes < secondCutoff -> first
                minutes < 14 * 60 + 30 -> second
                else -> third
            }
        }

        fun fromServerLabel(raw: String?): AttendanceSession? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim().lowercase(Locale.US)
            return when {
                norm.contains("sesi 1") || norm.contains("pagi") || norm == "1" -> first
                norm.contains("sesi 2") || norm.contains("siang") || norm == "2" -> second
                norm.contains("sesi 3") || norm.contains("sore") || norm == "3" -> third
                else -> null
            }
        }

        fun parseMinutes(hhmm: String?): Int? {
            if (hhmm.isNullOrBlank()) return null
            val parts = hhmm.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }

        fun formatMinutes(totalMinutes: Int): String {
            val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
            return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }
    }
}

data class StaffProfile(
    val id: String,
    val name: String,
    val unit: String,
    val role: String = "STAF",
    val profilePhotoId: String? = null,
    val profilePhotoPath: String? = null
) {
    val isLeader: Boolean
        get() = role.equals("PIMPINAN", ignoreCase = true) ||
            role.equals("Admin", ignoreCase = true)

    fun hasActiveTaskIn(tasks: List<StaffTask>): Boolean {
        val cleanId = id.trim()
        val cleanName = name.trim()
        return tasks.any { task ->
            task.isActiveForFieldAttendance() && (
                (cleanId.isNotEmpty() && task.staffId.trim().equals(cleanId, ignoreCase = true)) ||
                    (cleanName.isNotEmpty() && task.staffName.trim().equals(cleanName, ignoreCase = true))
                )
        }
    }
}

data class BannerSlide(
    val slotIndex: Int,
    val title: String,
    val subtitle: String,
    val defaultResId: Int,
    val customImagePath: String? = null,
    val isActive: Boolean = true
)

data class AttendanceRecord(
    val id: String = "",
    val type: AttendanceType,
    val time: Date,
    val staffId: String,
    val staffName: String,
    val unit: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Float? = null,
    val photoLinks: List<String> = emptyList(),
    val session: String? = null,
    val locationName: String? = null,
    val locationStatus: String? = null,
    val distanceMeters: Double? = null,
    val isOfflinePending: Boolean = false
)

data class FieldSession1DeadlineInfo(
    val deadline: String,
    val baseDeadline: String,
    val maxDeadline: String,
    val bonusHours: Int,
    val excessMeters: Double,
    val referenceRadiusMeters: Double,
    val withinReferenceRadius: Boolean
)

data class OfficeAttendanceConfig(
    val latitude: Double? = -8.560708755318950,
    val longitude: Double? = 121.26776008359900,
    val radiusMeters: Double = 35.0,
    val deadline: String = "08:00",
    val session1Deadline: String = "08:00",
    val session2Deadline: String = "13:00",
    val session3Deadline: String = "22:00",
    val officeName: String = "Kantor Pusat (Mbay)",
    val isBranchOffice: Boolean = false,
    val mbayRadiusMeters: Double = 2000.0,
    val branchFieldRadiusMeters: Double? = null,
    val fieldSesi1MaxDeadline: String = "11:00"
) {
    val isConfigured: Boolean
        get() = latitude != null && longitude != null

    fun deadlineFor(session: AttendanceSession): String = when (session) {
        AttendanceSession.first -> session1Deadline
        AttendanceSession.second -> session2Deadline
        AttendanceSession.third -> session3Deadline
    }

    fun effectiveFieldSesi1ReferenceRadiusMeters(): Double = if (isBranchOffice) {
        branchFieldRadiusMeters ?: radiusMeters
    } else {
        mbayRadiusMeters
    }

    fun fieldSesi1DeadlineInfo(distanceMeters: Double?): FieldSession1DeadlineInfo {
        val baseMin = AttendanceSession.parseMinutes(session1Deadline) ?: (8 * 60)
        val maxMin = maxOf(
            baseMin,
            AttendanceSession.parseMinutes(fieldSesi1MaxDeadline) ?: (11 * 60)
        )
        val refRadius = effectiveFieldSesi1ReferenceRadiusMeters().coerceAtLeast(0.0)
        if (distanceMeters == null || distanceMeters <= refRadius) {
            return FieldSession1DeadlineInfo(
                deadline = AttendanceSession.formatMinutes(baseMin),
                baseDeadline = AttendanceSession.formatMinutes(baseMin),
                maxDeadline = AttendanceSession.formatMinutes(maxMin),
                bonusHours = 0,
                excessMeters = 0.0,
                referenceRadiusMeters = refRadius,
                withinReferenceRadius = true
            )
        }
        val excess = (distanceMeters - refRadius).coerceAtLeast(0.0)
        val rawBonusHours = kotlin.math.floor(excess / 1000.0).toInt()
        val maxBonusHours = ((maxMin - baseMin).coerceAtLeast(0)) / 60
        val bonusHours = rawBonusHours.coerceIn(0, maxBonusHours)
        val effectiveMin = (baseMin + bonusHours * 60).coerceAtMost(maxMin)
        return FieldSession1DeadlineInfo(
            deadline = AttendanceSession.formatMinutes(effectiveMin),
            baseDeadline = AttendanceSession.formatMinutes(baseMin),
            maxDeadline = AttendanceSession.formatMinutes(maxMin),
            bonusHours = bonusHours,
            excessMeters = excess,
            referenceRadiusMeters = refRadius,
            withinReferenceRadius = false
        )
    }
}

data class LoginSessionData(
    val token: String,
    val staff: StaffProfile,
    val officeConfig: OfficeAttendanceConfig
)

data class PhotoUploadResult(
    val id: String,
    val url: String
)

data class PendingPhotoAttachment(
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val bytes: ByteArray,
    val previewUriString: String
)

data class PendingAttendanceSubmission(
    val type: AttendanceType,
    val session: AttendanceSession,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val photos: List<PendingPhotoAttachment> = emptyList()
)

data class StaffTask(
    val id: String,
    val createdAt: Date? = null,
    val assignerId: String = "",
    val assignerName: String = "",
    val staffId: String,
    val staffName: String,
    val title: String,
    val description: String,
    val dueAt: Date? = null,
    val status: String = "Diberikan",
    val acceptedAt: Date? = null,
    val completedAt: Date? = null,
    val report: String? = null,
    val verifiedAt: Date? = null,
    val verificationNote: String? = null,
    val verifierId: String = "",
    val verifierName: String = ""
) {
    fun isActiveForFieldAttendance(): Boolean {
        val cleanStatus = status.trim()
        return !cleanStatus.equals("Terverifikasi", ignoreCase = true) &&
            !cleanStatus.equals("Selesai", ignoreCase = true)
    }
}

data class StaffPerformance(
    val period: String,
    val isFinal: Boolean = false,
    val workingDays: Int = 0,
    val presentDays: Int = 0,
    val absentDays: Int = 0,
    val attendancePct: Double = 0.0,
    val onTimePct: Double = 0.0,
    val locationPct: Double = 0.0,
    val checkoutPct: Double = 0.0,
    val tasksPct: Double = 0.0,
    val score: Double = 0.0,
    val category: String = "-",
    val salaryDelayed: Boolean = false,
    val description: String = "",
    val notes: String = "",
    val savedAt: String = "",
    val cutoffDate: String = "",
    val isOngoing: Boolean = true,
    val deadlineTime: String = "08:00",
    val toleranceMinutes: Int = 15,
    val weightAttendance: Int = 35,
    val weightOnTime: Int = 20,
    val weightLocation: Int = 15,
    val weightCheckout: Int = 10,
    val weightTasks: Int = 20,
    val thresholdGood: Double = 85.0,
    val thresholdMedium: Double = 70.0,
    val thresholdPoor: Double = 55.0,
    val descGood: String = "Kinerja sesuai harapan. Gaji dibayarkan normal.",
    val descMedium: String = "Perlu peningkatan. Gaji dibayarkan normal dan dipantau atasan.",
    val descPoor: String = "Penundaan penerimaan gaji sampai evaluasi dan pembinaan selesai.",
    val descCritical: String = "Penundaan penerimaan gaji dan pemanggilan pembinaan (Surat Peringatan).",
    val previousScore: Double? = null,
    val previousAttendancePct: Double? = null,
    val hasRowData: Boolean = true
)

data class TaskAssignee(
    val id: String,
    val name: String,
    val unit: String = ""
)

data class TaskDirectory(
    val tasks: List<StaffTask>,
    val staff: List<TaskAssignee>
)

data class FacilityReport(
    val id: String,
    val createdAt: Date,
    val staffId: String,
    val staffName: String,
    val unit: String = "",
    val taskId: String = "",
    val locationPoint: String,
    val facilityType: String,
    val hasDamage: Boolean = true,
    val severity: String = "Sedang",
    val suspectedCause: String = "",
    val waterQuality: String = "Jernih",
    val pressureBar: Double? = null,
    val flowStatus: String = "Lancar",
    val pipeDiameter: String = "",
    val notes: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val photoLinks: List<String> = emptyList(),
    val isOfflinePending: Boolean = false
)

data class DamageHotspotAnalysis(
    val locationPoint: String,
    val incidentCount: Int,
    val facilityType: String,
    val highestSeverity: String,
    val topCause: String,
    val topCauseCount: Int,
    val causeBreakdown: List<Pair<String, Int>>,
    val lastIncidentAt: Date,
    val latestLatitude: Double? = null,
    val latestLongitude: Double? = null,
    val latestWaterQuality: String = ""
)

data class PendingOfflineAttendance(
    val localId: String,
    val staffId: String,
    val staffName: String,
    val unit: String,
    val type: AttendanceType,
    val session: AttendanceSession,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val recordedAtMs: Long,
    val photoFilePaths: List<String> = emptyList(),
    val lastError: String? = null
)

data class PendingOfflineFacilityReport(
    val localId: String,
    val staffId: String,
    val staffName: String,
    val unit: String,
    val taskId: String = "",
    val locationPoint: String,
    val facilityType: String,
    val hasDamage: Boolean,
    val severity: String,
    val suspectedCause: String,
    val waterQuality: String,
    val pressureBar: Double? = null,
    val flowStatus: String,
    val pipeDiameter: String,
    val notes: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val recordedAtMs: Long,
    val photoFilePaths: List<String> = emptyList(),
    val lastError: String? = null
)

data class PendingOfflineTaskCompletion(
    val localId: String,
    val staffId: String,
    val taskId: String,
    val taskTitle: String,
    val reportText: String,
    val recordedAtMs: Long,
    val lastError: String? = null
)

data class WarningLetter(
    val id: String,
    val issuedAt: Date? = null,
    val issuedAtText: String = "",
    val staffId: String,
    val staffName: String,
    val spType: String = "SP1",
    val reason: String = "",
    val period: String = "",
    val salaryDelayed: Boolean = false,
    val issuedBy: String = "Pimpinan BLUD SPAM"
)

data class LeaderAttendanceSummary(
    val dateText: String,
    val totalStaff: Int,
    val presentToday: Int,
    val records: List<AttendanceRecord>
)
