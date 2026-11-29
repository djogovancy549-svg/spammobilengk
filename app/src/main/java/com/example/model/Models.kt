package com.example.model

import java.util.Date

enum class AttendanceType(val title: String) {
    office("Absen di Kantor"),
    field("Absen Lapangan")
}

enum class AttendanceSession(val label: String, val timeRange: String) {
    first("Sesi 1 (Pagi)", "07:00 – 08:00 WITA"),
    second("Sesi 2 (Siang)", "12:00 – 13:00 WITA"),
    third("Sesi 3 (Sore)", "15:00 – 22:00 WITA");

    companion object {
        fun at(hour: Int, minute: Int): AttendanceSession? {
            val minutes = hour * 60 + minute
            return when {
                minutes in (7 * 60)..(8 * 60 - 1) -> first
                minutes in (12 * 60)..(13 * 60 - 1) -> second
                minutes in (15 * 60)..(22 * 60) -> third
                else -> null
            }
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
    val locationStatus: String? = null
)

data class OfficeAttendanceConfig(
    val latitude: Double? = -8.560708755318950,
    val longitude: Double? = 121.26776008359900,
    val radiusMeters: Double = 35.0,
    val deadline: String = "08:00"
) {
    val isConfigured: Boolean
        get() = latitude != null && longitude != null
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
)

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
