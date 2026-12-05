package com.example.ui.screens

import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AttendanceRecord
import com.example.model.AttendanceType
import com.example.model.OfficeAttendanceConfig
import com.example.security.SecurityUtils
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    OFFICE("Di Kantor"),
    FIELD("Lapangan"),
    WITH_PHOTO("Ada Foto"),
    OFFLINE("Antrean Offline")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    records: List<AttendanceRecord>,
    officeConfig: OfficeAttendanceConfig? = null,
    isLoading: Boolean,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var selectedRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    val officeCount = remember(records) { records.count { it.type == AttendanceType.office } }
    val fieldCount = remember(records) { records.count { it.type == AttendanceType.field } }
    val photoCount = remember(records) { records.count { it.photoLinks.isNotEmpty() } }

    val offlineCount = remember(records) { records.count { it.isOfflinePending } }

    val filteredRecords = remember(records, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> records
            HistoryFilter.OFFICE -> records.filter { it.type == AttendanceType.office }
            HistoryFilter.FIELD -> records.filter { it.type == AttendanceType.field }
            HistoryFilter.WITH_PHOTO -> records.filter { it.photoLinks.isNotEmpty() }
            HistoryFilter.OFFLINE -> records.filter { it.isOfflinePending }
        }
    }

    val groupedRecords = remember(filteredRecords) {
        val idLocale = Locale("id", "ID")
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayDayFmt = SimpleDateFormat("EEEE, dd MMM yyyy", idLocale)

        val todayCal = Calendar.getInstance()
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val todayKey = dayKeyFmt.format(todayCal.time)
        val yesterdayKey = dayKeyFmt.format(yesterdayCal.time)

        filteredRecords.groupBy { dayKeyFmt.format(it.time) }.map { (key, dayItems) ->
            val label = when (key) {
                todayKey -> "Hari Ini • ${displayDayFmt.format(dayItems.first().time)}"
                yesterdayKey -> "Kemarin • ${displayDayFmt.format(dayItems.first().time)}"
                else -> displayDayFmt.format(dayItems.first().time)
            }
            label to dayItems
        }
    }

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
                            .testTag("history_menu_button")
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
                            text = "Riwayat Absensi",
                            style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Ketuk catatan untuk melihat detail lokasi & foto",
                            style = TextStyle(color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp)
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("refresh_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang riwayat",
                            tint = Color.White
                        )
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

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (records.isNotEmpty()) {
                    // Summary Strip
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HistoryStatCard(
                                label = "Total Catatan",
                                value = "${records.size}",
                                icon = Icons.Rounded.FactCheck,
                                color = PrimaryBlue,
                                modifier = Modifier.weight(1f)
                            )
                            HistoryStatCard(
                                label = "Di Kantor",
                                value = "$officeCount",
                                icon = Icons.Rounded.Domain,
                                color = AccentCyan,
                                modifier = Modifier.weight(1f)
                            )
                            HistoryStatCard(
                                label = "Lapangan",
                                value = "$fieldCount",
                                icon = Icons.Rounded.WaterDrop,
                                color = EmeraldGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Filter Chips
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val counts = mapOf(
                                HistoryFilter.ALL to records.size,
                                HistoryFilter.OFFICE to officeCount,
                                HistoryFilter.FIELD to fieldCount,
                                HistoryFilter.WITH_PHOTO to photoCount,
                                HistoryFilter.OFFLINE to offlineCount
                            )
                            HistoryFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedFilter = filter },
                                    label = {
                                        Text(
                                            text = "${filter.label} (${counts[filter] ?: 0})",
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryBlue,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color.White,
                                        labelColor = DarkNavy
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = BorderLine,
                                        selectedBorderColor = PrimaryBlue
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("history_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredRecords.isEmpty() && !isLoading) {
                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MutedText,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (records.isEmpty()) {
                                        "Belum ada riwayat absensi tercatat."
                                    } else {
                                        "Tidak ada riwayat pada filter ini."
                                    },
                                    style = TextStyle(color = MutedText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }
                } else {
                    groupedRecords.forEach { (dateLabel, dayItems) ->
                        item(key = "hdr_$dateLabel") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = dateLabel,
                                    style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${dayItems.size} log",
                                    style = TextStyle(color = MutedText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }

                        itemsIndexed(
                            items = dayItems,
                            key = { idx, it -> "${it.id}_${it.time.time}_${it.type.name}_$idx" }
                        ) { _, record ->
                            HistoryDetailItemCard(
                                record = record,
                                officeConfig = officeConfig,
                                onClick = { selectedRecord = record }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedRecord?.let { record ->
        AttendanceDetailBottomSheet(
            record = record,
            officeConfig = officeConfig,
            onDismiss = { selectedRecord = null }
        )
    }
}

@Composable
private fun HistoryStatCard(
    label: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = TextStyle(color = DarkNavy, fontSize = 20.sp, fontWeight = FontWeight.Black)
            )
        }
    }
}

@Composable
private fun HistoryDetailItemCard(
    record: AttendanceRecord,
    officeConfig: OfficeAttendanceConfig?,
    onClick: () -> Unit
) {
    val isOffice = record.type == AttendanceType.office
    val accent = if (isOffice) PrimaryBlue else EmeraldGreen
    val icon = if (isOffice) Icons.Rounded.Domain else Icons.Rounded.WaterDrop
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }
    val statusText = resolveStatusLabel(record)
    val statusColor = resolveStatusColor(record, accent)
    val distMeters = resolveDistanceMeters(record, officeConfig)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("history_item_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(accent.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = record.type.title,
                            style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        )
                        Text(
                            text = "• ${timeFormatter.format(record.time)} WITA",
                            style = TextStyle(color = PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val locLabel = record.locationName?.takeIf { it.isNotBlank() && it != "-" }
                        ?: officeConfig?.officeName
                        ?: "Titik GPS tercatat"
                    Text(
                        text = locLabel + (distMeters?.let { " (${it.roundToInt()} m)" } ?: ""),
                        style = TextStyle(color = MutedText, fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Lihat detail absensi",
                    tint = MutedText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = statusText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = TextStyle(color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!record.session.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceBg
                    ) {
                        Text(
                            text = record.session,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = TextStyle(color = DarkNavy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                if (record.photoLinks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldGreen.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                tint = EmeraldGreen,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${record.photoLinks.size} Foto",
                                style = TextStyle(color = EmeraldGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                if (record.accuracy != null) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "±${record.accuracy.roundToInt()} m",
                        style = TextStyle(color = MutedText, fontSize = 10.5.sp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceDetailBottomSheet(
    record: AttendanceRecord,
    officeConfig: OfficeAttendanceConfig?,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val isOffice = record.type == AttendanceType.office
    val accent = if (isOffice) PrimaryBlue else EmeraldGreen
    val statusText = resolveStatusLabel(record)
    val statusColor = resolveStatusColor(record, accent)
    val distMeters = resolveDistanceMeters(record, officeConfig)
    val fullDateFmt = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm:ss", Locale("id", "ID")) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Detail
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isOffice) Icons.Rounded.Domain else Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.type.title,
                        style = TextStyle(color = DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "${fullDateFmt.format(record.time)} WITA",
                        style = TextStyle(color = MutedText, fontSize = 12.sp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = TextStyle(color = statusColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }

            HorizontalDivider(color = BorderLine)

            if (record.isOfflinePending) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = Color(0xFFB45309))
                        Text(
                            text = "Absensi ini tersimpan di antrean offline dan akan otomatis dikirim ke server saat koneksi internet kembali.",
                            style = TextStyle(color = Color(0xFF92400E), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                }
            }

            // Informasi Pegawai & Sesi
            DetailSectionCard(title = "Informasi Presensi") {
                DetailInfoRow("Nama Pegawai", record.staffName.ifBlank { "-" })
                DetailInfoRow("ID Pegawai", record.staffId.ifBlank { "-" })
                DetailInfoRow("Unit Kerja", record.unit.ifBlank { "-" })
                DetailInfoRow("Sesi Absensi", record.session ?: "-")
            }

            // Informasi Lokasi & GPS
            DetailSectionCard(title = "Lokasi & Koordinat GPS") {
                DetailInfoRow(
                    "Lokasi Terdekat",
                    record.locationName?.takeIf { it.isNotBlank() && it != "-" }
                        ?: officeConfig?.officeName
                        ?: "-"
                )
                DetailInfoRow(
                    "Jarak dari Titik",
                    distMeters?.let { "${it.roundToInt()} meter" } ?: "-"
                )
                DetailInfoRow(
                    "Akurasi GPS",
                    record.accuracy?.let { "±${it.roundToInt()} meter" } ?: "-"
                )
                DetailInfoRow(
                    "Koordinat",
                    if (record.latitude != null && record.longitude != null) {
                        String.format(Locale.US, "%.6f, %.6f", record.latitude, record.longitude)
                    } else {
                        "Tidak tersedia"
                    }
                )

                if (record.latitude != null && record.longitude != null) {
                    val mapUrl = SecurityUtils.sanitizeHttpsUrl(
                        "https://www.google.com/maps?q=${record.latitude},${record.longitude}"
                    )
                    if (mapUrl != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(mapUrl) } },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("history_open_map_button")
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buka Titik di Google Maps", color = PrimaryBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Lampiran Foto Google Drive
            DetailSectionCard(title = "Foto Bukti (${record.photoLinks.size})") {
                if (record.photoLinks.isEmpty()) {
                    Text(
                        text = if (record.isOfflinePending) {
                            "Foto yang diambil tersimpan lokal dan siap diunggah ke Google Drive saat sinkronisasi."
                        } else {
                            "Tidak ada lampiran foto pada catatan ini."
                        },
                        style = TextStyle(color = MutedText, fontSize = 12.5.sp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        record.photoLinks.forEachIndexed { idx, rawUrl ->
                            val safeUrl = SecurityUtils.sanitizeHttpsUrl(rawUrl)
                            if (safeUrl != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, BorderLine),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { runCatching { uriHandler.openUri(safeUrl) } }
                                        .testTag("history_photo_link_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = EmeraldGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Foto Bukti #${idx + 1}",
                                                style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "Ketuk untuk membuka di Google Drive",
                                                style = TextStyle(color = MutedText, fontSize = 11.sp)
                                            )
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Buka foto",
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("history_detail_close_button")
            ) {
                Text("Tutup Detail", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceBg,
        border = BorderStroke(1.dp, BorderLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            )
            content()
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = TextStyle(color = MutedText, fontSize = 12.5.sp),
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            textAlign = TextAlign.End,
            style = TextStyle(color = DarkNavy, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(0.58f)
        )
    }
}

private fun resolveDistanceMeters(
    record: AttendanceRecord,
    officeConfig: OfficeAttendanceConfig?
): Double? {
    record.distanceMeters?.let { return it }
    val lat = record.latitude ?: return null
    val lng = record.longitude ?: return null
    val cfgLat = officeConfig?.latitude ?: return null
    val cfgLng = officeConfig.longitude ?: return null
    val res = FloatArray(1)
    Location.distanceBetween(lat, lng, cfgLat, cfgLng, res)
    return res[0].toDouble()
}

private fun resolveStatusLabel(record: AttendanceRecord): String = when {
    record.isOfflinePending -> "Menunggu Sinyal (Offline)"
    !record.locationStatus.isNullOrBlank() && record.locationStatus != "-" -> record.locationStatus
    record.type == AttendanceType.field -> "Lapangan"
    record.photoLinks.isNotEmpty() -> "${record.photoLinks.size} Foto Drive"
    record.accuracy != null -> "Tercatat (±${record.accuracy.roundToInt()} m)"
    else -> "Tercatat"
}

private fun resolveStatusColor(record: AttendanceRecord, defaultColor: Color): Color = when {
    record.isOfflinePending -> Color(0xFFD97706)
    record.locationStatus == "Di Lokasi" -> EmeraldGreen
    record.locationStatus == "Di Luar Area" -> Color(0xFFDC2626)
    record.locationStatus == "Lapangan" -> PrimaryBlue
    record.locationStatus == "Belum ada lokasi terdaftar" -> Color(0xFFD97706)
    else -> defaultColor
}
