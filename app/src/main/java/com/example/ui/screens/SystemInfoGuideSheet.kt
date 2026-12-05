package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AttendanceSession
import com.example.model.OfficeAttendanceConfig
import com.example.model.StaffPerformance
import com.example.model.StaffProfile
import com.example.security.DeviceSecurityStatus
import com.example.security.SecurityUtils
import com.example.ui.theme.*
import kotlin.math.roundToInt

private enum class InfoSheetTab(val label: String, val icon: ImageVector) {
    INFO("Info & Jadwal", Icons.Rounded.Dns),
    GUIDE("Panduan Pakai", Icons.Rounded.MenuBook)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemInfoGuideSheet(
    staff: StaffProfile,
    officeConfig: OfficeAttendanceConfig?,
    canFieldAttendance: Boolean,
    activeTaskCount: Int,
    performance: StaffPerformance?,
    onRefreshData: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf(InfoSheetTab.INFO) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Gradient Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(HeaderGradientStart, HeaderGradientMid, HeaderGradientEnd)
                        ),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Drag indicator pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(42.dp)
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.35f), CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pusat Informasi & Panduan",
                                style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            )
                            Text(
                                text = "BLUD SPAM Nagekeo • Dashboard Terintegrasi",
                                style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .testTag("info_sheet_close_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup pusat informasi",
                                tint = Color.White
                            )
                        }
                    }

                    // Live Server Connection Pill + Quick Stats
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(EmeraldGreen, CircleShape)
                            )
                            Text(
                                text = "Terhubung otomatis ke server Admin & Google Sheets",
                                style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = Color(0xFFA7F3D0),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Segmented Tab Switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InfoSheetTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("info_sheet_tab_${tab.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) PrimaryBlue else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = TextStyle(
                                        color = if (selected) PrimaryBlue else Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Scrollable Body Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeTab == InfoSheetTab.INFO) {
                    SystemInfoTabContent(
                        staff = staff,
                        officeConfig = officeConfig,
                        canFieldAttendance = canFieldAttendance,
                        activeTaskCount = activeTaskCount,
                        performance = performance,
                        onOpenGuideTab = { activeTab = InfoSheetTab.GUIDE }
                    )
                } else {
                    SystemGuideTabContent(officeConfig = officeConfig)
                }
            }

            // Footer Actions
            Surface(
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onRefreshData()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("info_sheet_sync_button")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sinkronkan", color = PrimaryBlue, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("info_sheet_close_button")
                    ) {
                        Text("Mengerti & Tutup", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemInfoTabContent(
    staff: StaffProfile,
    officeConfig: OfficeAttendanceConfig?,
    canFieldAttendance: Boolean,
    activeTaskCount: Int,
    performance: StaffPerformance?,
    onOpenGuideTab: () -> Unit
) {
    val radiusMeters = (officeConfig?.radiusMeters ?: 35.0).roundToInt()
    val officeName = officeConfig?.officeName ?: "Kantor Pusat (Mbay)"
    val fieldRefRadius = (officeConfig?.effectiveFieldSesi1ReferenceRadiusMeters() ?: 2000.0).roundToInt()
    val securityStatus = remember { SecurityUtils.inspectDeviceSecurity() }

    // 3 Quick Snapshot Tiles
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        InfoSnapshotTile(
            label = "Radius Kantor",
            value = "$radiusMeters m",
            icon = Icons.Rounded.MyLocation,
            accent = PrimaryBlue,
            bg = Color(0xFFE0F2FE),
            modifier = Modifier.weight(1f)
        )
        InfoSnapshotTile(
            label = "Absen Lapangan",
            value = if (canFieldAttendance) "Aktif" else "Terkunci",
            icon = if (canFieldAttendance) Icons.Rounded.WaterDrop else Icons.Rounded.Lock,
            accent = if (canFieldAttendance) EmeraldGreen else Color(0xFFD97706),
            bg = if (canFieldAttendance) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
            modifier = Modifier.weight(1f)
        )
        InfoSnapshotTile(
            label = "Tugas Aktif",
            value = "$activeTaskCount",
            icon = Icons.Rounded.Assignment,
            accent = Color(0xFF7C3AED),
            bg = Color(0xFFF3E8FF),
            modifier = Modifier.weight(1f)
        )
    }

    // Account & Office Configuration Card
    InfoSectionCard(
        title = "Konfigurasi Akun & Lokasi Acuan",
        icon = Icons.Rounded.Domain,
        iconColor = PrimaryBlue,
        iconBg = Color(0xFFE0F2FE)
    ) {
        InfoDetailRow("Pegawai Aktif", "${staff.name} (${staff.id})")
        InfoDetailRow("Unit & Peran", "${staff.unit} • ${staff.role}")
        InfoDetailRow("Titik Acuan", officeName)
        InfoDetailRow(
            "Jenis Lokasi",
            if (officeConfig?.isBranchOffice == true) "Kantor Cabang / Unit" else "Kantor Pusat"
        )
        InfoDetailRow("Toleransi Lapangan", "Acuan $fieldRefRadius m (+1 jam/km di Sesi 1)")
    }

    // 3-Session Schedule Card
    InfoSectionCard(
        title = "Jadwal 3 Sesi Presensi (WITA)",
        icon = Icons.Rounded.Schedule,
        iconColor = Color(0xFF0891B2),
        iconBg = Color(0xFFECFEFF)
    ) {
        SessionScheduleBadgeRow(
            title = "Sesi 1 • Pagi (Masuk)",
            window = AttendanceSession.first.displayRange(officeConfig),
            note = "Lapangan maks ${officeConfig?.fieldSesi1MaxDeadline ?: "11:00"} WITA",
            color = PrimaryBlue
        )
        SessionScheduleBadgeRow(
            title = "Sesi 2 • Siang",
            window = AttendanceSession.second.displayRange(officeConfig),
            note = "Konfirmasi kehadiran tengah hari",
            color = Color(0xFF0891B2)
        )
        SessionScheduleBadgeRow(
            title = "Sesi 3 • Sore (Pulang)",
            window = AttendanceSession.third.displayRange(officeConfig),
            note = "Memengaruhi komponen Absen Pulang",
            color = EmeraldGreen
        )
    }

    // Performance Scoring Weights Card
    val wAtt = performance?.weightAttendance ?: 35
    val wOnTime = performance?.weightOnTime ?: 20
    val wLoc = performance?.weightLocation ?: 15
    val wOut = performance?.weightCheckout ?: 10
    val wTask = performance?.weightTasks ?: 20
    val thGood = (performance?.thresholdGood ?: 85.0).roundToInt()
    val thMed = (performance?.thresholdMedium ?: 70.0).roundToInt()
    val thPoor = (performance?.thresholdPoor ?: 55.0).roundToInt()

    InfoSectionCard(
        title = "Bobot Penilaian Kinerja Bulanan",
        icon = Icons.Rounded.Insights,
        iconColor = Color(0xFF7C3AED),
        iconBg = Color(0xFFF3E8FF)
    ) {
        Text(
            text = "Nilai kinerja bulanan dihitung otomatis dari data presensi & penyelesaian tugas:",
            style = TextStyle(color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WeightChip("Hadir $wAtt%", PrimaryBlue, Modifier.weight(1f))
            WeightChip("Tepat $wOnTime%", Color(0xFF0891B2), Modifier.weight(1f))
            WeightChip("Lokasi $wLoc%", EmeraldGreen, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WeightChip("Pulang $wOut%", Color(0xFFD97706), Modifier.weight(1f))
            WeightChip("Tugas $wTask%", Color(0xFF7C3AED), Modifier.weight(1f))
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SurfaceBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Kategori: Baik ≥ $thGood • Cukup $thMed–${thGood - 1} • Kurang $thPoor–${thMed - 1} • Kritis < $thPoor",
                style = TextStyle(color = DarkNavy, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }

    // Cybersecurity & Data Protection Card
    InfoSectionCard(
        title = "Keamanan Siber & Perlindungan Data",
        icon = Icons.Rounded.Security,
        iconColor = EmeraldGreen,
        iconBg = Color(0xFFDCFCE7)
    ) {
        InfoDetailRow("Jalur Jaringan", "HTTPS/TLS Terverifikasi (Host Resmi)")
        InfoDetailRow("Penyimpanan Lokal", "Enkripsi AES-256-GCM (Keystore)")
        InfoDetailRow("Perlindungan Sentuhan", "Anti-Overlay & Privasi Recent Apps")
        InfoDetailRow("Validasi Lokasi", "Anti-Fake GPS & Batas Radius")
        InfoDetailRow(
            "Integritas Perangkat",
            if (securityStatus.hasAnyWarning) "Perlu Perhatian (Root/Debugger)" else "Aman & Terverifikasi"
        )
        securityStatus.summaryMessage()?.let { warn ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFFFBEB),
                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = warn,
                    style = TextStyle(color = Color(0xFF92400E), fontSize = 11.sp),
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }

    // Callout to Switch to Guide Tab
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PrimaryBlue.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenGuideTab)
            .testTag("info_open_guide_callout")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(PrimaryBlue, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lihat Panduan Penggunaan",
                    style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Langkah absen kantor, lapangan, foto bukti & tugas",
                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                )
            }
            Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = PrimaryBlue)
        }
    }
}

@Composable
private fun SystemGuideTabContent(officeConfig: OfficeAttendanceConfig?) {
    val radiusMeters = (officeConfig?.radiusMeters ?: 35.0).roundToInt()
    val officeName = officeConfig?.officeName ?: "Kantor Pusat / Cabang"

    GuideStepCard(
        stepNumber = "1",
        title = "Absen di Kantor (Berbasis Radius GPS)",
        icon = Icons.Rounded.Domain,
        accentColor = PrimaryBlue,
        bgColor = Color(0xFFE0F2FE),
        steps = listOf(
            "Pastikan GPS aktif dengan akurasi stabil di bawah 25 meter.",
            "Berada dalam radius $radiusMeters meter dari titik $officeName.",
            "Pilih Sesi aktif (Pagi, Siang, atau Sore) lalu ketuk Kirim Presensi."
        )
    )

    GuideStepCard(
        stepNumber = "2",
        title = "Absen Lapangan (Khusus Pemegang Tugas)",
        icon = Icons.Rounded.WaterDrop,
        accentColor = EmeraldGreen,
        bgColor = Color(0xFFDCFCE7),
        steps = listOf(
            "Fitur terbuka otomatis jika Anda memiliki tugas berstatus aktif.",
            "Wajib melampirkan minimal 1 foto bukti kegiatan lapangan.",
            "Foto otomatis diunggah ke Google Drive dan ditautkan ke riwayat Anda."
        )
    )

    GuideStepCard(
        stepNumber = "3",
        title = "Alur Tugas Operasional",
        icon = Icons.Rounded.AssignmentTurnedIn,
        accentColor = Color(0xFF7C3AED),
        bgColor = Color(0xFFF3E8FF),
        steps = listOf(
            "Tugas baru berstatus Belum/Diberikan — ketuk Terima Tugas untuk mulai.",
            "Setelah selesai dikerjakan, isi dan kirim Laporan Selesai.",
            "Pimpinan memverifikasi laporan hingga status menjadi Terverifikasi."
        )
    )

    GuideStepCard(
        stepNumber = "4",
        title = "Pantau Kinerja, Riwayat & Profil",
        icon = Icons.Rounded.VerifiedUser,
        accentColor = Color(0xFFD97706),
        bgColor = Color(0xFFFEF3C7),
        steps = listOf(
            "Ketuk item di menu Riwayat untuk melihat koordinat GPS, Google Maps, dan foto Drive.",
            "Buka Kinerja Saya untuk memantau nilai sementara maupun nilai final bulanan.",
            "Gunakan tombol Sinkronkan kapan saja bila ada jadwal atau tugas terbaru dari Admin."
        )
    )
}

@Composable
private fun InfoSnapshotTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(bg, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Black),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = TextStyle(color = MutedText, fontSize = 10.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoSectionCard(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(iconBg, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(17.dp))
                }
                Text(
                    text = title,
                    style = TextStyle(color = DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
            }
            content()
        }
    }
}

@Composable
private fun InfoDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = TextStyle(color = MutedText, fontSize = 12.sp),
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            textAlign = TextAlign.End,
            style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun SessionScheduleBadgeRow(
    title: String,
    window: String,
    note: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(28.dp)
                    .background(color, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TextStyle(color = DarkNavy, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = note,
                    style = TextStyle(color = MutedText, fontSize = 11.sp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White
            ) {
                Text(
                    text = window,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun WeightChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            style = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun GuideStepCard(
    stepNumber: String,
    title: String,
    icon: ImageVector,
    accentColor: Color,
    bgColor: Color,
    steps: List<String>
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(bgColor, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PANDUAN $stepNumber",
                        style = TextStyle(
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                    )
                    Text(
                        text = title,
                        style = TextStyle(color = DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { idx, line ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                                .background(accentColor.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = TextStyle(color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = line,
                            style = TextStyle(color = DarkNavy, fontSize = 12.5.sp, lineHeight = 18.sp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
