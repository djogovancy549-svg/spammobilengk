package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LocalMediaStore
import com.example.model.*
import com.example.security.SecurityUtils
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class FacilityTab(val label: String, val icon: ImageVector) {
    REPORTS("Daftar Laporan", Icons.Rounded.FactCheck),
    ANALYSIS("Analisis Titik Rawan", Icons.Rounded.Analytics)
}

private enum class FacilityFilter(val label: String, val color: Color) {
    ALL("Semua", PrimaryBlue),
    DAMAGE("Ada Kerusakan", Color(0xFFE11D48)),
    CRITICAL("Berat / Darurat", Color(0xFFDC2626)),
    NORMAL("Normal", EmeraldGreen),
    OFFLINE("Antrean Offline", Color(0xFFD97706))
}

data class FacilityVisualStyle(
    val icon: ImageVector,
    val color: Color,
    val bg: Color
)

fun resolveFacilityStyle(type: String): FacilityVisualStyle {
    val norm = type.trim().lowercase(Locale.US)
    return when {
        norm.contains("transmisi") -> FacilityVisualStyle(
            icon = Icons.Rounded.Timeline,
            color = Color(0xFF0284C7),
            bg = Color(0xFFE0F2FE)
        )
        norm.contains("distribusi") || norm.contains("pipa") -> FacilityVisualStyle(
            icon = Icons.Rounded.Hub,
            color = Color(0xFF0D9488),
            bg = Color(0xFFCCFBF1)
        )
        norm.contains("pompa") || norm.contains("booster") -> FacilityVisualStyle(
            icon = Icons.Rounded.ElectricBolt,
            color = Color(0xFF4F46E5),
            bg = Color(0xFFE0E7FF)
        )
        norm.contains("intake") || norm.contains("sumber") -> FacilityVisualStyle(
            icon = Icons.Rounded.Waves,
            color = Color(0xFF059669),
            bg = Color(0xFFDCFCE7)
        )
        norm.contains("reservoir") || norm.contains("bak") -> FacilityVisualStyle(
            icon = Icons.Rounded.WaterDamage,
            color = Color(0xFF0891B2),
            bg = Color(0xFFECFEFF)
        )
        norm.contains("meter") || norm.contains("sambungan") -> FacilityVisualStyle(
            icon = Icons.Rounded.Speed,
            color = Color(0xFFD97706),
            bg = Color(0xFFFEF3C7)
        )
        norm.contains("valve") || norm.contains("aksesoris") -> FacilityVisualStyle(
            icon = Icons.Rounded.BuildCircle,
            color = Color(0xFF7C3AED),
            bg = Color(0xFFF3E8FF)
        )
        norm.contains("kualitas") || norm.contains("air") -> FacilityVisualStyle(
            icon = Icons.Rounded.Science,
            color = Color(0xFFE11D48),
            bg = Color(0xFFFFE4E6)
        )
        else -> FacilityVisualStyle(
            icon = Icons.Rounded.Plumbing,
            color = PrimaryBlue,
            bg = Color(0xFFE0F2FE)
        )
    }
}

fun resolveSeverityColor(severity: String, hasDamage: Boolean): Pair<Color, Color> {
    if (!hasDamage || severity.equals("Normal", ignoreCase = true)) {
        return EmeraldGreen to Color(0xFFDCFCE7)
    }
    return when {
        severity.equals("Darurat", ignoreCase = true) -> Color(0xFFB91C1C) to Color(0xFFFEE2E2)
        severity.equals("Berat", ignoreCase = true) -> Color(0xFFE11D48) to Color(0xFFFFE4E6)
        severity.equals("Sedang", ignoreCase = true) -> Color(0xFFEA580C) to Color(0xFFFFEDD5)
        severity.equals("Ringan", ignoreCase = true) -> Color(0xFFD97706) to Color(0xFFFEF3C7)
        else -> PrimaryBlue to Color(0xFFE0F2FE)
    }
}

private fun severityWeight(severity: String): Int = when {
    severity.equals("Darurat", ignoreCase = true) -> 4
    severity.equals("Berat", ignoreCase = true) -> 3
    severity.equals("Sedang", ignoreCase = true) -> 2
    severity.equals("Ringan", ignoreCase = true) -> 1
    else -> 0
}

fun buildHotspotAnalyses(reports: List<FacilityReport>): List<DamageHotspotAnalysis> {
    val damageReports = reports.filter { it.hasDamage && it.locationPoint.isNotBlank() }
    if (damageReports.isEmpty()) return emptyList()

    return damageReports
        .groupBy { it.locationPoint.trim().lowercase(Locale.US) }
        .map { (_, group) ->
            val sortedLatest = group.sortedByDescending { it.createdAt.time }
            val latest = sortedLatest.first()
            val causeCounts = group
                .map { it.suspectedCause.trim().ifBlank { "Belum diketahui" } }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
            val topCause = causeCounts.firstOrNull()
            val highestSev = group.maxByOrNull { severityWeight(it.severity) }?.severity ?: "Sedang"

            DamageHotspotAnalysis(
                locationPoint = latest.locationPoint.trim(),
                incidentCount = group.size,
                facilityType = latest.facilityType,
                highestSeverity = highestSev,
                topCause = topCause?.first ?: "Belum diketahui",
                topCauseCount = topCause?.second ?: 0,
                causeBreakdown = causeCounts,
                lastIncidentAt = latest.createdAt,
                latestLatitude = sortedLatest.firstOrNull { it.latitude != null }?.latitude,
                latestLongitude = sortedLatest.firstOrNull { it.longitude != null }?.longitude,
                latestWaterQuality = latest.waterQuality
            )
        }
        .sortedWith(compareByDescending<DamageHotspotAnalysis> { it.incidentCount }
            .thenByDescending { severityWeight(it.highestSeverity) }
            .thenByDescending { it.lastIncidentAt.time })
}

@Composable
fun FacilityReportScreen(
    reports: List<FacilityReport>,
    isOnline: Boolean,
    isLoading: Boolean,
    mediaStore: LocalMediaStore,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onSubmitReport: (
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
        photos: List<PendingPhotoAttachment>
    ) -> Unit
) {
    var activeTab by remember { mutableStateOf(FacilityTab.REPORTS) }
    var selectedFilter by remember { mutableStateOf(FacilityFilter.ALL) }
    var selectedReport by remember { mutableStateOf<FacilityReport?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var prefillLocationPoint by remember { mutableStateOf("") }

    val hotspots = remember(reports) { buildHotspotAnalyses(reports) }
    val recurringCount = remember(hotspots) { hotspots.count { it.incidentCount >= 2 } }
    val criticalCount = remember(reports) {
        reports.count {
            it.hasDamage && (it.severity.equals("Berat", true) || it.severity.equals("Darurat", true))
        }
    }

    val knownPoints = remember(reports) {
        reports.map { it.locationPoint.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(12)
    }

    val filteredReports = remember(reports, selectedFilter) {
        when (selectedFilter) {
            FacilityFilter.ALL -> reports
            FacilityFilter.DAMAGE -> reports.filter { it.hasDamage }
            FacilityFilter.CRITICAL -> reports.filter {
                it.hasDamage && (it.severity.equals("Berat", true) || it.severity.equals("Darurat", true))
            }
            FacilityFilter.NORMAL -> reports.filter { !it.hasDamage }
            FacilityFilter.OFFLINE -> reports.filter { it.isOfflinePending }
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
                            .testTag("facility_menu_button")
                    ) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Buka menu samping", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Laporan Sarana Air",
                            style = TextStyle(color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Titik kerusakan, penyebab & kondisi air bersih",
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
                            .testTag("facility_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang laporan", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FloatingActionButton(
                        onClick = {
                            prefillLocationPoint = ""
                            showCreateSheet = true
                        },
                        containerColor = Color(0xFFF43F5E),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("add_facility_report_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Buat laporan sarana")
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
                // Summary Tiles
                item(key = "facility_stats") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FacilitySummaryTile(
                            label = "Total Laporan",
                            value = "${reports.size}",
                            icon = Icons.Rounded.FactCheck,
                            iconColor = PrimaryBlue,
                            iconBg = Color(0xFFE0F2FE),
                            modifier = Modifier.weight(1f)
                        )
                        FacilitySummaryTile(
                            label = "Titik Rawan",
                            value = "$recurringCount",
                            icon = Icons.Rounded.WarningAmber,
                            iconColor = Color(0xFFD97706),
                            iconBg = Color(0xFFFEF3C7),
                            modifier = Modifier.weight(1f)
                        )
                        FacilitySummaryTile(
                            label = "Berat / Darurat",
                            value = "$criticalCount",
                            icon = Icons.Rounded.CrisisAlert,
                            iconColor = Color(0xFFE11D48),
                            iconBg = Color(0xFFFFE4E6),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Interactive Tab Bar
                item(key = "facility_tabs") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, BorderLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FacilityTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) PrimaryBlue else Color.Transparent)
                                        .clickable { activeTab = tab }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("facility_tab_${tab.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tab.label,
                                        style = TextStyle(
                                            color = if (selected) Color.White else DarkNavy,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == FacilityTab.REPORTS) {
                    item(key = "facility_filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FacilityFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedFilter = filter },
                                    label = {
                                        Text(
                                            text = filter.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = filter.color,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color.White,
                                        labelColor = DarkNavy
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = BorderLine,
                                        selectedBorderColor = filter.color
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("facility_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }

                    if (filteredReports.isEmpty()) {
                        item(key = "facility_empty") {
                            FacilityEmptyState(
                                title = "Belum ada laporan sarana",
                                subtitle = "Ketuk tombol + di kanan atas untuk mencatat titik kerusakan atau pemeriksaan sarana air bersih.",
                                onCreateClick = { showCreateSheet = true }
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = filteredReports,
                            key = { idx, item -> "${item.id}_${item.createdAt.time}_$idx" }
                        ) { idx, report ->
                            FacilityReportCard(
                                index = idx,
                                report = report,
                                onClick = { selectedReport = report }
                            )
                        }
                    }
                } else {
                    // Tab 2: Analisis Titik Rawan & Penyebab Kerusakan
                    if (hotspots.isEmpty()) {
                        item(key = "hotspot_empty") {
                            FacilityEmptyState(
                                title = "Belum ada data kerusakan untuk dianalisis",
                                subtitle = "Catat laporan titik kerusakan agar sistem otomatis menganalisis frekuensi dan perkiraan penyebabnya.",
                                onCreateClick = { showCreateSheet = true }
                            )
                        }
                    } else {
                        item(key = "cause_breakdown") {
                            CauseBreakdownCard(reports = reports.filter { it.hasDamage })
                        }

                        item(key = "hotspot_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Peringkat Titik Rawan Kerusakan",
                                    style = TextStyle(color = DarkNavy, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${hotspots.size} titik",
                                    style = TextStyle(color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }

                        itemsIndexed(
                            items = hotspots,
                            key = { idx, item -> "${item.locationPoint}_$idx" }
                        ) { idx, hotspot ->
                            HotspotAnalysisCard(
                                rank = idx + 1,
                                hotspot = hotspot,
                                onReportAgain = {
                                    prefillLocationPoint = hotspot.locationPoint
                                    showCreateSheet = true
                                }
                            )
                        }
                    }
                }
            }
        }

        selectedReport?.let { report ->
            FacilityReportDetailSheet(
                report = report,
                onDismiss = { selectedReport = null },
                onReportSamePoint = {
                    prefillLocationPoint = report.locationPoint
                    selectedReport = null
                    showCreateSheet = true
                }
            )
        }

        if (showCreateSheet) {
            CreateFacilityReportSheet(
                initialLocationPoint = prefillLocationPoint,
                knownLocationPoints = knownPoints,
                isOnline = isOnline,
                mediaStore = mediaStore,
                onDismiss = { showCreateSheet = false },
                onSubmit = { loc, type, hasDmg, sev, cause, quality, press, flow, pipe, notes, lat, lng, photos ->
                    showCreateSheet = false
                    onSubmitReport("", loc, type, hasDmg, sev, cause, quality, press, flow, pipe, notes, lat, lng, photos)
                }
            )
        }
    }
}

@Composable
private fun FacilitySummaryTile(
    label: String,
    value: String,
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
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
                    style = TextStyle(color = MutedText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(iconBg, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(15.dp))
                }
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
private fun FacilityReportCard(
    index: Int,
    report: FacilityReport,
    onClick: () -> Unit
) {
    val style = remember(report.facilityType) { resolveFacilityStyle(report.facilityType) }
    val (sevColor, sevBg) = remember(report.severity, report.hasDamage) {
        resolveSeverityColor(report.severity, report.hasDamage)
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("id", "ID")) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, style.color.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("facility_report_card_${report.id.ifBlank { index.toString() }}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Brush.horizontalGradient(listOf(style.color, sevColor)))
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(style.bg, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(24.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = report.locationPoint.ifBlank { report.facilityType },
                            style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${report.facilityType} • ${dateFmt.format(report.createdAt)}",
                            style = TextStyle(color = MutedText, fontSize = 11.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Lihat detail laporan",
                        tint = MutedText
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(10.dp), color = sevBg) {
                        Text(
                            text = if (report.hasDamage) "Rusak: ${report.severity}" else "Normal",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = TextStyle(color = sevColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    if (report.isOfflinePending) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFEF3C7)) {
                            Text(
                                text = "Menunggu Sinyal (Offline)",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = TextStyle(color = Color(0xFFB45309), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if (report.hasDamage && report.suspectedCause.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFF3E8FF)) {
                            Text(
                                text = report.suspectedCause,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = TextStyle(color = Color(0xFF6D28D9), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFECFEFF)) {
                        Text(
                            text = "Air: ${report.waterQuality}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = TextStyle(color = Color(0xFF0E7490), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                    if (report.pressureBar != null) {
                        Surface(shape = RoundedCornerShape(10.dp), color = SurfaceBg) {
                            Text(
                                text = "${report.pressureBar} bar",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = TextStyle(color = DarkNavy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CauseBreakdownCard(reports: List<FacilityReport>) {
    val total = reports.size.coerceAtLeast(1)
    val causes = remember(reports) {
        reports.map { it.suspectedCause.ifBlank { "Belum diketahui" } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }
    val palette = listOf(
        Color(0xFFE11D48),
        Color(0xFFD97706),
        Color(0xFF7C3AED),
        Color(0xFF0284C7),
        EmeraldGreen
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFFF3E8FF), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Troubleshoot, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(
                        text = "Perkiraan Penyebab Kerusakan Terbanyak",
                        style = TextStyle(color = DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Berdasarkan ${reports.size} kejadian kerusakan tercatat",
                        style = TextStyle(color = MutedText, fontSize = 11.sp)
                    )
                }
            }

            causes.forEachIndexed { idx, entry ->
                val pct = (entry.value * 100f / total).coerceIn(0f, 100f)
                val barColor = palette[idx % palette.size]
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = entry.key,
                            style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "${entry.value}x (${pct.roundToInt()}%)",
                            style = TextStyle(color = barColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((pct / 100f).coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HotspotAnalysisCard(
    rank: Int,
    hotspot: DamageHotspotAnalysis,
    onReportAgain: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val style = remember(hotspot.facilityType) { resolveFacilityStyle(hotspot.facilityType) }
    val (sevColor, sevBg) = remember(hotspot.highestSeverity) {
        resolveSeverityColor(hotspot.highestSeverity, true)
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }
    val isRecurring = hotspot.incidentCount >= 2

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, if (isRecurring) Color(0xFFFCA5A5) else BorderLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            if (rank == 1) Color(0xFFFEE2E2) else if (isRecurring) Color(0xFFFFEDD5) else SurfaceBg,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$rank",
                        style = TextStyle(
                            color = if (rank == 1) Color(0xFFB91C1C) else if (isRecurring) Color(0xFFEA580C) else DarkNavy,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hotspot.locationPoint,
                        style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${hotspot.facilityType} • Terakhir ${dateFmt.format(hotspot.lastIncidentAt)}",
                        style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isRecurring) Color(0xFFFEE2E2) else Color(0xFFE0F2FE)
                ) {
                    Text(
                        text = "${hotspot.incidentCount}x rusak",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = TextStyle(
                            color = if (isRecurring) Color(0xFFB91C1C) else PrimaryBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = RoundedCornerShape(10.dp), color = sevBg) {
                    Text(
                        text = "Tertinggi: ${hotspot.highestSeverity}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = TextStyle(color = sevColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                }
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFF3E8FF)) {
                    Text(
                        text = "Penyebab utama: ${hotspot.topCause} (${hotspot.topCauseCount}x)",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = TextStyle(color = Color(0xFF6D28D9), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            if (hotspot.causeBreakdown.size > 1) {
                Text(
                    text = "Rincian penyebab: " + hotspot.causeBreakdown.joinToString(", ") { "${it.first} (${it.second}x)" },
                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hotspot.latestLatitude != null && hotspot.latestLongitude != null) {
                    val mapUrl = SecurityUtils.sanitizeHttpsUrl(
                        "https://www.google.com/maps?q=${hotspot.latestLatitude},${hotspot.latestLongitude}"
                    )
                    if (mapUrl != null) {
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(mapUrl) } },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka Peta", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                FilledTonalButton(
                    onClick = onReportAgain,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Catat Ulang Titik", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FacilityEmptyState(
    title: String,
    subtitle: String,
    onCreateClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(Color(0xFFFFE4E6), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Plumbing, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(30.dp))
            }
            Text(text = title, style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text(text = subtitle, style = TextStyle(color = MutedText, fontSize = 12.5.sp))
            Button(
                onClick = onCreateClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buat Laporan Sarana", fontWeight = FontWeight.Bold)
            }
        }
    }
}
