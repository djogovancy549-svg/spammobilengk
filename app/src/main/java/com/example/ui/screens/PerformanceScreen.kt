package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StaffPerformance
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun PerformanceScreen(
    period: String,
    performance: StaffPerformance?,
    error: String?,
    isLoading: Boolean,
    onOpenMenu: () -> Unit,
    onChangePeriod: (String) -> Unit,
    onRefresh: () -> Unit
) {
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
                            .testTag("performance_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Buka menu samping",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Kinerja Saya",
                        style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("refresh_performance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang kinerja",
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
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Month Period Selector
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { onChangePeriod(shiftPeriod(period, -1)) },
                                enabled = !isLoading
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatPeriodLabel(period),
                                    style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Periode $period",
                                    style = TextStyle(color = MutedText, fontSize = 11.sp)
                                )
                            }
                            IconButton(
                                onClick = { onChangePeriod(shiftPeriod(period, 1)) },
                                enabled = !isLoading
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Bulan berikutnya")
                            }
                        }
                    }
                }

                if (error != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "Data Kinerja Belum Tersedia",
                                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = error,
                                    style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(12.dp)) {
                                    Text("Coba Muat Ulang")
                                }
                            }
                        }
                    }
                } else if (performance != null && performance.hasRowData) {
                    item {
                        val catColor = when (performance.category) {
                            "Baik" -> EmeraldGreen
                            "Sedang" -> Color(0xFFD97706)
                            "Buruk", "Kritis" -> Color(0xFFDC2626)
                            else -> PrimaryBlue
                        }

                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        brush = Brush.linearGradient(
                                            colors = listOf(PrimaryBlue, AccentCyan)
                                        )
                                    )
                                    .padding(24.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "NILAI KINERJA",
                                            style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White.copy(alpha = 0.22f)
                                        ) {
                                            Text(
                                                text = if (performance.isFinal) "Final" else "Nilai Sementara",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = String.format(Locale.US, "%.1f", performance.score),
                                        style = TextStyle(color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Black)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = catColor
                                        ) {
                                            Text(
                                                text = "Kategori: ${performance.category}",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            )
                                        }
                                        Text(
                                            text = "Hadir ${performance.presentDays}/${performance.workingDays} hari kerja",
                                            style = TextStyle(color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (performance.salaryDelayed) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xFFFEF2F2),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFDC2626))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Penundaan Penerimaan Gaji",
                                            style = TextStyle(color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        )
                                        if (performance.description.isNotBlank()) {
                                            Text(
                                                text = performance.description,
                                                style = TextStyle(color = Color(0xFFB91C1C), fontSize = 12.sp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (performance.description.isNotBlank()) {
                        item {
                            Text(
                                text = performance.description,
                                style = TextStyle(color = MutedText, fontSize = 13.sp)
                            )
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text(
                                    text = "Komponen Penilaian (Kinerja.gs)",
                                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                )
                                PerformanceBarRow("Kehadiran (Bobot ${performance.weightAttendance}%)", performance.attendancePct)
                                PerformanceBarRow("Tepat Waktu ≤ ${performance.deadlineTime} + ${performance.toleranceMinutes}m (${performance.weightOnTime}%)", performance.onTimePct)
                                PerformanceBarRow("Absen Di Lokasi (Bobot ${performance.weightLocation}%)", performance.locationPct)
                                PerformanceBarRow("Absen Pulang (Bobot ${performance.weightCheckout}%)", performance.checkoutPct)
                                PerformanceBarRow("Penyelesaian Tugas (Bobot ${performance.weightTasks}%)", performance.tasksPct)

                                if (performance.notes.isNotBlank()) {
                                    HorizontalDivider(color = BorderLine)
                                    Text(
                                        text = "Catatan Pimpinan: ${performance.notes}",
                                        style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    )
                                }
                            }
                        }
                    }
                } else if (!isLoading) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Belum ada data kinerja untuk periode ini.",
                                    style = TextStyle(color = MutedText, fontSize = 13.sp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformanceBarRow(title: String, pct: Double) {
    val clamped = pct.coerceIn(0.0, 100.0)
    val barColor = when {
        clamped >= 85.0 -> EmeraldGreen
        clamped >= 70.0 -> Color(0xFFD97706)
        else -> Color(0xFFDC2626)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = TextStyle(color = MutedText, fontSize = 12.5.sp), modifier = Modifier.weight(1f))
            Text(
                text = "${String.format(Locale.US, "%.0f", clamped)}%",
                style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            )
        }
        LinearProgressIndicator(
            progress = { (clamped / 100.0).toFloat() },
            color = barColor,
            trackColor = SurfaceBg,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    }
}

private fun shiftPeriod(period: String, deltaMonths: Int): String {
    val parts = period.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
    var totalMonths = year * 12 + (month - 1) + deltaMonths
    if (totalMonths < 2020 * 12) totalMonths = 2020 * 12
    val nextYear = totalMonths / 12
    val nextMonth = (totalMonths % 12) + 1
    return String.format(Locale.US, "%04d-%02d", nextYear, nextMonth)
}

private fun formatPeriodLabel(period: String): String {
    val months = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )
    val parts = period.split("-")
    val year = parts.getOrNull(0) ?: ""
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val mName = months.getOrElse(m - 1) { period }
    return "$mName $year"
}
