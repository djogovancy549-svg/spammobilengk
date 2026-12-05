package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.DecorativeBannerSlider
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(
    records: List<AttendanceRecord>,
    staff: StaffProfile,
    officeConfig: OfficeAttendanceConfig?,
    canFieldAttendance: Boolean,
    tasksLoading: Boolean,
    banners: List<BannerSlide>,
    performance: StaffPerformance?,
    warningLettersCount: Int = 0,
    leaderAttendance: LeaderAttendanceSummary? = null,
    isOnline: Boolean = true,
    pendingSyncCount: Int = 0,
    isSyncing: Boolean = false,
    onOfficeTap: () -> Unit,
    onFieldTap: () -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenMenu: () -> Unit,
    onManageBanners: () -> Unit,
    onRefresh: () -> Unit,
    onSyncClick: () -> Unit = {},
    onInfoTap: () -> Unit
) {
    val now = Date()
    val calendar = Calendar.getInstance().apply { time = now }
    val currentSession = AttendanceSession.at(
        calendar.get(Calendar.HOUR_OF_DAY),
        calendar.get(Calendar.MINUTE),
        officeConfig
    )

    val todayRecords = records.filter {
        val c = Calendar.getInstance().apply { time = it.time }
        c.get(Calendar.YEAR) == calendar.get(Calendar.YEAR) &&
                c.get(Calendar.DAY_OF_YEAR) == calendar.get(Calendar.DAY_OF_YEAR)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(HeaderGradientStart, HeaderGradientMid, HeaderGradientEnd)
                        ),
                        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BLUD SPAM NAGEKEO",
                                style = TextStyle(color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, letterSpacing = 0.5.sp)
                            )
                            Text(
                                text = "Tirta Nagekeo Berseri",
                                style = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                                .testTag("home_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Sinkronkan data", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onInfoTap,
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                                .testTag("info_button")
                        ) {
                            Icon(Icons.Outlined.NotificationsNone, contentDescription = "Informasi sistem", tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Staff Profile Card (tap to edit profile) + Three-Line Menu Button beside Profile
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(22.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onNavigateTab(4) }
                                .padding(end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatar(
                                photoPath = staff.profilePhotoPath,
                                size = 50.dp,
                                iconSize = 30.dp,
                                backgroundColor = Color.White.copy(alpha = 0.28f),
                                iconTint = Color.White
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = staff.name,
                                        style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = EmeraldGreen
                                    ) {
                                        Text(
                                            text = "Aktif",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${staff.unit} • ID: ${staff.id}",
                                    style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                .testTag("menu_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Buka menu samping",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                // Decorative Auto-Slide Banner (up to 5 user-configurable images)
                DecorativeBannerSlider(
                    banners = banners,
                    onManageClick = onManageBanners
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Live 3-Session Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        color = (if (currentSession != null) PrimaryBlue else Color(0xFFD97706)).copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (currentSession != null) Icons.Rounded.AlarmOn else Icons.Rounded.AlarmOff,
                                    contentDescription = null,
                                    tint = if (currentSession != null) PrimaryBlue else Color(0xFFD97706)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentSession?.label ?: "Di Luar Jam Sesi Aktif",
                                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                )
                                val officeLabel = officeConfig?.officeName ?: "Kantor Pusat (Mbay)"
                                Text(
                                    text = currentSession?.displayRange(officeConfig)
                                        ?: "Acuan: $officeLabel • Sesi 1 lapangan maks ${officeConfig?.fieldSesi1MaxDeadline ?: "11:00"}",
                                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = PrimaryBlue.copy(alpha = 0.1f)
                            ) {
                                Text(
                                    text = "${todayRecords.size}/3 sesi",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = TextStyle(color = PrimaryBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AttendanceSession.values().forEach { s ->
                                val isActive = currentSession == s
                                val doneToday = todayRecords.any { it.session == s.label }
                                val chipColor = when {
                                    doneToday -> EmeraldGreen
                                    isActive -> PrimaryBlue
                                    else -> MutedText
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = chipColor.copy(alpha = if (doneToday || isActive) 0.12f else 0.06f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = s.label.substringBefore(" ("),
                                            style = TextStyle(
                                                color = chipColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = s.shortRange(officeConfig),
                                            style = TextStyle(color = MutedText, fontSize = 9.5.sp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Grab-Style Flexbox Service Menu Grid
                Text(
                    text = "Menu Layanan SPAM",
                    style = TextStyle(color = DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GrabServiceItem(
                                title = "Absen Kantor",
                                icon = Icons.Rounded.Domain,
                                color = PrimaryBlue,
                                modifier = Modifier.weight(1f).testTag("grid_office_attendance"),
                                onClick = onOfficeTap
                            )
                            GrabServiceItem(
                                title = "Absen Lapangan",
                                icon = Icons.Rounded.WaterDrop,
                                color = EmeraldGreen,
                                enabled = canFieldAttendance,
                                statusBadge = when {
                                    tasksLoading && !canFieldAttendance -> "Memuat..."
                                    !canFieldAttendance -> "Perlu Tugas"
                                    else -> null
                                },
                                modifier = Modifier.weight(1f).testTag("grid_field_attendance"),
                                onClick = onFieldTap
                            )
                            GrabServiceItem(
                                title = "Tugas Staf",
                                icon = Icons.Rounded.Assignment,
                                color = Color(0xFFD97706),
                                modifier = Modifier.weight(1f).testTag("grid_tasks"),
                                onClick = { onNavigateTab(1) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GrabServiceItem(
                                title = "Kinerja",
                                icon = Icons.Rounded.Insights,
                                color = Color(0xFF7C3AED),
                                modifier = Modifier.weight(1f).testTag("grid_performance"),
                                onClick = { onNavigateTab(2) }
                            )
                            GrabServiceItem(
                                title = "Riwayat",
                                icon = Icons.Rounded.History,
                                color = AccentCyan,
                                modifier = Modifier.weight(1f).testTag("grid_history"),
                                onClick = { onNavigateTab(3) }
                            )
                            GrabServiceItem(
                                title = "Profil Saya",
                                icon = Icons.Rounded.Person,
                                color = Color(0xFF3B82F6),
                                modifier = Modifier.weight(1f).testTag("grid_profile"),
                                onClick = { onNavigateTab(4) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GrabServiceItem(
                                title = "Laporan Sarana",
                                icon = Icons.Rounded.Plumbing,
                                color = Color(0xFFE11D48),
                                modifier = Modifier.weight(1f).testTag("grid_facility_reports"),
                                onClick = { onNavigateTab(6) }
                            )
                            GrabServiceItem(
                                title = "Sinkron Offline",
                                icon = if (isOnline && pendingSyncCount == 0) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                color = if (pendingSyncCount > 0 || !isOnline) Color(0xFFD97706) else Color(0xFF0D9488),
                                statusBadge = when {
                                    isSyncing -> "Mengirim..."
                                    pendingSyncCount > 0 -> "$pendingSyncCount antrean"
                                    isOnline -> "Tersinkron"
                                    else -> "Offline"
                                },
                                modifier = Modifier.weight(1f).testTag("grid_offline_sync"),
                                onClick = onSyncClick
                            )
                            GrabServiceItem(
                                title = "Panduan & Info",
                                icon = Icons.Rounded.MenuBook,
                                color = Color(0xFF6366F1),
                                modifier = Modifier.weight(1f).testTag("grid_guide_info"),
                                onClick = onInfoTap
                            )
                        }
                        if (!canFieldAttendance) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (tasksLoading) {
                                            "Memeriksa daftar tugas Anda pada sheet Tugas..."
                                        } else {
                                            "Absen Lapangan khusus staf yang tercantum di sheet Tugas. Absen Kantor tetap aktif."
                                        },
                                        style = TextStyle(color = MutedText, fontSize = 11.sp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (staff.isLeader) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onNavigateTab(7) }
                            .testTag("home_leader_sp_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(Color(0xFFFEE2E2), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Gavel,
                                    contentDescription = null,
                                    tint = Color(0xFFB91C1C),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Panel Pimpinan & Surat Peringatan",
                                    style = TextStyle(color = DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                )
                                val attSummary = if (leaderAttendance != null && leaderAttendance.totalStaff > 0) {
                                    "Hadir hari ini: ${leaderAttendance.presentToday}/${leaderAttendance.totalStaff} • $warningLettersCount SP"
                                } else {
                                    "Pantau absensi staf & terbitkan Surat Peringatan (SP)"
                                }
                                Text(
                                    text = attSummary,
                                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Buka Panel Pimpinan",
                                tint = MutedText
                            )
                        }
                    }
                } else if (warningLettersCount > 0 || performance?.salaryDelayed == true || performance?.category.equals("Kritis", true)) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFEF2F2),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onNavigateTab(7) }
                            .testTag("home_staff_sp_alert_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (warningLettersCount > 0) {
                                        "Ada $warningLettersCount Surat Peringatan (SP)"
                                    } else {
                                        "Status Pembinaan / Peringatan Kinerja"
                                    },
                                    style = TextStyle(color = Color(0xFF991B1B), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Ketuk untuk melihat detail surat peringatan dari pimpinan",
                                    style = TextStyle(color = Color(0xFFB91C1C), fontSize = 11.5.sp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Buka Surat Peringatan",
                                tint = Color(0xFFB91C1C)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Summary Metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        title = "Kehadiran",
                        value = "${records.size}",
                        subtitle = "Total tercatat",
                        icon = Icons.Rounded.FactCheck,
                        color = PrimaryBlue,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "Kinerja",
                        value = if (performance != null && performance.hasRowData) {
                            String.format(Locale.US, "%.1f", performance.score)
                        } else {
                            "—"
                        },
                        subtitle = if (performance != null && performance.hasRowData) {
                            "Kategori ${performance.category}"
                        } else {
                            "Bulan berjalan"
                        },
                        icon = Icons.Rounded.VerifiedUser,
                        color = EmeraldGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Riwayat Presensi Terakhir",
                        style = TextStyle(color = DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                    TextButton(onClick = { onNavigateTab(3) }) {
                        Text("Lihat semua", color = PrimaryBlue)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (records.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Belum ada riwayat absensi hari ini.", style = TextStyle(color = MutedText))
                        }
                    }
                } else {
                    records.take(3).forEach { record ->
                        AttendanceRecordTile(record = record)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun GrabServiceItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    statusBadge: String? = null,
    onClick: () -> Unit
) {
    val effectiveTint = if (enabled) color else MutedText.copy(alpha = 0.6f)
    val effectiveTextColor = if (enabled) DarkNavy else MutedText
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(effectiveTint.copy(alpha = if (enabled) 0.15f else 0.10f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = effectiveTint,
                modifier = Modifier.size(28.dp)
            )
            if (!enabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .background(Color.White, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Terkunci",
                        tint = MutedText,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = TextStyle(
                color = effectiveTextColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        if (!statusBadge.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = statusBadge,
                style = TextStyle(
                    color = MutedText,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = TextStyle(color = MutedText, fontSize = 12.sp))
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = TextStyle(color = DarkNavy, fontSize = 22.sp, fontWeight = FontWeight.Black)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = TextStyle(color = MutedText, fontSize = 11.sp))
        }
    }
}

@Composable
fun AttendanceRecordTile(record: AttendanceRecord) {
    val isOffice = record.type == AttendanceType.office
    val color = if (isOffice) PrimaryBlue else EmeraldGreen
    val icon = if (isOffice) Icons.Rounded.Domain else Icons.Rounded.WaterDrop
    val formatter = SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("id", "ID"))

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.type.title,
                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                )
                val subtitleParts = buildList {
                    add(formatter.format(record.time))
                    if (!record.session.isNullOrBlank()) add(record.session)
                    if (!record.locationName.isNullOrBlank() && record.locationName != "-") add(record.locationName)
                }
                Text(
                    text = subtitleParts.joinToString(" • "),
                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                )
            }
            val statusLabel = when {
                record.isOfflinePending -> "Antrean Offline"
                !record.locationStatus.isNullOrBlank() -> record.locationStatus
                record.photoLinks.isNotEmpty() -> "${record.photoLinks.size} Foto Drive"
                record.accuracy != null -> "±${record.accuracy.toInt()} m"
                else -> "Tercatat"
            }
            val badgeColor = when {
                record.isOfflinePending -> Color(0xFFD97706)
                record.locationStatus == "Di Lokasi" -> EmeraldGreen
                record.locationStatus == "Di Luar Area" -> Color(0xFFD97706)
                else -> color
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = badgeColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = statusLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = TextStyle(color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
