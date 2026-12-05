package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Locale

private enum class LeaderWarningTab(val label: String) {
    WARNINGS("Surat Peringatan"),
    ATTENDANCE("Pantauan Absensi")
}

@Composable
fun WarningLetterScreen(
    staff: StaffProfile,
    warnings: List<WarningLetter>,
    assignees: List<TaskAssignee>,
    leaderAttendance: LeaderAttendanceSummary?,
    performance: StaffPerformance?,
    defaultPeriod: String,
    isLoadingWarnings: Boolean,
    isLoadingAttendance: Boolean,
    isSubmittingWarning: Boolean,
    listSpSupported: Boolean,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onIssueWarning: (WarningLetter, onSuccess: () -> Unit) -> Unit
) {
    var activeTab by remember(staff.isLeader) { mutableStateOf(LeaderWarningTab.WARNINGS) }
    var spFilter by remember { mutableStateOf("SEMUA") }
    var attendanceQuery by remember { mutableStateOf("") }
    var showIssueDialog by remember { mutableStateOf(false) }
    var prefillStaffId by remember { mutableStateOf("") }
    var prefillStaffName by remember { mutableStateOf("") }
    var selectedWarning by remember { mutableStateOf<WarningLetter?>(null) }

    val staffCandidates = remember(assignees, leaderAttendance) {
        val map = LinkedHashMap<String, TaskAssignee>()
        assignees.forEach { a ->
            val key = a.id.trim().lowercase(Locale.US)
            if (key.isNotEmpty()) map[key] = a
        }
        leaderAttendance?.records.orEmpty().forEach { rec ->
            val key = rec.staffId.trim().lowercase(Locale.US)
            if (key.isNotEmpty() && !map.containsKey(key)) {
                map[key] = TaskAssignee(id = rec.staffId.trim(), name = rec.staffName.trim(), unit = rec.unit.trim())
            }
        }
        map.values.sortedBy { it.name.lowercase(Locale.US) }
    }

    val visibleWarnings = remember(warnings, staff.id, staff.name, staff.isLeader, spFilter) {
        val base = if (staff.isLeader) {
            warnings
        } else {
            val myId = staff.id.trim()
            val myName = staff.name.trim()
            warnings.filter { w ->
                (myId.isNotEmpty() && w.staffId.trim().equals(myId, ignoreCase = true)) ||
                    (myName.isNotEmpty() && w.staffName.trim().equals(myName, ignoreCase = true))
            }
        }
        if (spFilter == "SEMUA") base else base.filter { it.spType.equals(spFilter, ignoreCase = true) }
    }

    val filteredAttendance = remember(leaderAttendance, attendanceQuery) {
        val list = leaderAttendance?.records.orEmpty()
        val q = attendanceQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) list else {
            list.filter {
                it.staffName.lowercase(Locale.US).contains(q) ||
                    it.staffId.lowercase(Locale.US).contains(q) ||
                    it.unit.lowercase(Locale.US).contains(q) ||
                    it.session.orEmpty().lowercase(Locale.US).contains(q)
            }
        }
    }

    val isLoading = isLoadingWarnings || (staff.isLeader && isLoadingAttendance)

    Scaffold(
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(HeaderGradientStart, HeaderGradientMid, HeaderGradientEnd)
                        ),
                        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("sp_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Buka menu samping",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (staff.isLeader) "Pimpinan & SP" else "Surat Peringatan",
                            style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (staff.isLeader) {
                                "Pantauan absensi & penerbitan SP staf"
                            } else {
                                "Riwayat surat peringatan & pembinaan"
                            },
                            style = TextStyle(color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("refresh_sp_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang data SP dan absensi",
                            tint = Color.White
                        )
                    }
                    if (staff.isLeader) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FloatingActionButton(
                            onClick = {
                                prefillStaffId = ""
                                prefillStaffName = ""
                                showIssueDialog = true
                            },
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_sp_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Terbitkan Surat Peringatan")
                        }
                    }
                }
            }
        },
        containerColor = SurfaceBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryBlue)
            }

            if (staff.isLeader) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LeaderWarningTab.values().forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) PrimaryBlue else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeTab = tab }
                                .testTag("sp_tab_${tab.name.lowercase(Locale.US)}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = tab.label,
                                    style = TextStyle(
                                        color = if (selected) Color.White else MutedText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (!staff.isLeader || activeTab == LeaderWarningTab.WARNINGS) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (staff.isLeader) {
                        item {
                            LeaderWarningSummaryRow(
                                totalWarnings = visibleWarnings.size,
                                delayedCount = visibleWarnings.count { it.salaryDelayed },
                                presentToday = leaderAttendance?.presentToday ?: 0,
                                totalStaff = leaderAttendance?.totalStaff ?: staffCandidates.size
                            )
                        }

                        item {
                            Button(
                                onClick = {
                                    prefillStaffId = ""
                                    prefillStaffName = ""
                                    showIssueDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("issue_sp_banner_button")
                            ) {
                                Icon(Icons.Rounded.Gavel, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Terbitkan Surat Peringatan (SP) Baru",
                                    style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                )
                            }
                        }
                    } else if (performance != null && (performance.salaryDelayed || performance.category.equals("Kritis", true))) {
                        item {
                            PerformanceSpNoticeCard(performance = performance)
                        }
                    }

                    if (!listSpSupported && staff.isLeader) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFEFF6FF),
                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "SP yang Anda terbitkan langsung tersimpan ke tab SuratPeringatan di Google Sheets dan tercatat di riwayat perangkat ini.",
                                        style = TextStyle(color = DarkNavy, fontSize = 11.5.sp, lineHeight = 16.sp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("SEMUA", "SP1", "SP2", "SP3").forEach { code ->
                                val selected = spFilter == code
                                FilterChip(
                                    selected = selected,
                                    onClick = { spFilter = code },
                                    label = {
                                        Text(
                                            text = if (code == "SEMUA") "Semua SP" else code,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (visibleWarnings.isEmpty() && !isLoadingWarnings) {
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = EmeraldGreen,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (staff.isLeader) {
                                            "Belum ada Surat Peringatan tercatat"
                                        } else {
                                            "Tidak ada Surat Peringatan untuk Anda"
                                        },
                                        style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (staff.isLeader) {
                                            "Gunakan tombol di atas untuk menerbitkan SP1, SP2, atau SP3 ke sheet SuratPeringatan."
                                        } else {
                                            "Tetap pertahankan kedisiplinan absensi dan ketepatan penyelesaian tugas."
                                        },
                                        style = TextStyle(color = MutedText, fontSize = 12.sp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(visibleWarnings, key = { it.id }) { item ->
                            WarningLetterCard(
                                warning = item,
                                onClick = { selectedWarning = item }
                            )
                        }
                    }
                }
            } else {
                // Tab 2: Pantauan Absensi Pimpinan (listSemuaAbsensi)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        LeaderAttendanceOverviewCard(summary = leaderAttendance)
                    }

                    item {
                        OutlinedTextField(
                            value = attendanceQuery,
                            onValueChange = { attendanceQuery = it },
                            placeholder = { Text("Cari nama staf, ID, unit, atau sesi...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (attendanceQuery.isNotEmpty()) {
                                    IconButton(onClick = { attendanceQuery = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Hapus pencarian")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_leader_attendance_input")
                        )
                    }

                    if (filteredAttendance.isEmpty() && !isLoadingAttendance) {
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (attendanceQuery.isBlank()) {
                                            "Belum ada data absensi hari ini."
                                        } else {
                                            "Tidak ditemukan absensi yang cocok."
                                        },
                                        style = TextStyle(color = MutedText, fontSize = 13.sp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredAttendance, key = { "${it.id}_${it.time.time}" }) { record ->
                            LeaderAttendanceStaffCard(
                                record = record,
                                onIssueSpClick = {
                                    prefillStaffId = record.staffId
                                    prefillStaffName = record.staffName
                                    showIssueDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showIssueDialog) {
        IssueWarningLetterDialog(
            staffCandidates = staffCandidates,
            initialStaffId = prefillStaffId,
            initialStaffName = prefillStaffName,
            defaultPeriod = defaultPeriod,
            isSubmitting = isSubmittingWarning,
            onDismiss = { showIssueDialog = false },
            onSubmit = { warning ->
                onIssueWarning(warning) {
                    showIssueDialog = false
                }
            }
        )
    }

    selectedWarning?.let { warning ->
        WarningLetterDetailDialog(
            warning = warning,
            onDismiss = { selectedWarning = null }
        )
    }
}

@Composable
private fun LeaderWarningSummaryRow(
    totalWarnings: Int,
    delayedCount: Int,
    presentToday: Int,
    totalStaff: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SummaryStatPill(
            label = "Total SP",
            value = "$totalWarnings",
            color = Color(0xFFB91C1C),
            modifier = Modifier.weight(1f)
        )
        SummaryStatPill(
            label = "Tunda Gaji",
            value = "$delayedCount",
            color = Color(0xFFD97706),
            modifier = Modifier.weight(1f)
        )
        SummaryStatPill(
            label = "Hadir Hari Ini",
            value = if (totalStaff > 0) "$presentToday/$totalStaff" else "$presentToday",
            color = EmeraldGreen,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, style = TextStyle(color = color, fontSize = 20.sp, fontWeight = FontWeight.Black))
        }
    }
}

@Composable
private fun PerformanceSpNoticeCard(performance: StaffPerformance) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFEF2F2),
        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFDC2626))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Evaluasi Kinerja Periode ${performance.period}: ${performance.category}",
                    style = TextStyle(color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = performance.description.ifBlank {
                        "Kategori kinerja memerlukan pembinaan dan evaluasi dari pimpinan."
                    },
                    style = TextStyle(color = Color(0xFFB91C1C), fontSize = 12.sp, lineHeight = 16.sp)
                )
            }
        }
    }
}

@Composable
private fun WarningLetterCard(
    warning: WarningLetter,
    onClick: () -> Unit
) {
    val meta = resolveSpMeta(warning.spType)
    val dateLabel = warning.issuedAt?.let {
        SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("id", "ID")).format(it)
    } ?: warning.issuedAtText.ifBlank { "-" }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sp_card_${warning.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = meta.bgColor) {
                        Text(
                            text = meta.code,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = TextStyle(color = meta.color, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                        )
                    }
                    if (warning.salaryDelayed) {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEE2E2)) {
                            Text(
                                text = "Tunda Gaji",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = TextStyle(color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            )
                        }
                    }
                }
                Text(
                    text = warning.id,
                    style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                )
            }

            Text(
                text = "${warning.staffName.ifBlank { warning.staffId }} (ID: ${warning.staffId})",
                style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = warning.reason.ifBlank { "-" },
                style = TextStyle(color = MutedText, fontSize = 12.5.sp, lineHeight = 18.sp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Periode ${warning.period.ifBlank { "-" }} • $dateLabel",
                    style = TextStyle(color = MutedText, fontSize = 11.sp)
                )
                Text(
                    text = "Lihat Surat →",
                    style = TextStyle(color = PrimaryBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun LeaderAttendanceOverviewCard(summary: LeaderAttendanceSummary?) {
    val total = summary?.totalStaff ?: 0
    val present = summary?.presentToday ?: 0
    val pct = if (total > 0) (present.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Rekap Absensi Hari Ini",
                        style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Tanggal ${summary?.dateText?.ifBlank { "Hari ini" } ?: "Hari ini"}",
                        style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                    )
                }
                Surface(shape = RoundedCornerShape(10.dp), color = PrimaryBlue.copy(alpha = 0.12f)) {
                    Text(
                        text = "$present / $total tercatat",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = TextStyle(color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(SurfaceBg)
            ) {
                if (pct > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(pct)
                            .clip(RoundedCornerShape(99.dp))
                            .background(EmeraldGreen)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderAttendanceStaffCard(
    record: AttendanceRecord,
    onIssueSpClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }
    val statusColor = when (record.locationStatus) {
        "Di Lokasi", "Lapangan" -> EmeraldGreen
        "Di Luar Area" -> Color(0xFFD97706)
        else -> PrimaryBlue
    }

    Card(
        shape = RoundedCornerShape(16.dp),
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
                    .size(42.dp)
                    .background(statusColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (record.type == AttendanceType.office) Icons.Rounded.Domain else Icons.Rounded.WaterDrop,
                    contentDescription = null,
                    tint = statusColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.staffName.ifBlank { record.staffId },
                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.staffId} • ${record.unit.ifBlank { "-" }}",
                    style = TextStyle(color = MutedText, fontSize = 11.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatter.format(record.time)} WITA • ${record.session ?: record.type.title} • ${record.locationStatus ?: "-"}",
                    style = TextStyle(color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onIssueSpClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("row_issue_sp_${record.staffId}")
            ) {
                Text(
                    text = "Beri SP",
                    style = TextStyle(color = Color(0xFFB91C1C), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
