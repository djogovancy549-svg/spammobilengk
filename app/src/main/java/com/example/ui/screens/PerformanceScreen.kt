package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StaffPerformance
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun PerformanceScreen(
    period: String,
    performance: StaffPerformance?,
    error: String?,
    isLoading: Boolean,
    warningCount: Int = 0,
    onOpenWarnings: (() -> Unit)? = null,
    onOpenMenu: () -> Unit,
    onChangePeriod: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val currentMonth = remember {
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }
    val canGoNext = period < currentMonth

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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kinerja & Evaluasi",
                            style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Pemantauan nilai bulanan pegawai",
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
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Pemilih Periode Bulanan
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
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { onChangePeriod(shiftPeriod(period, -1)) },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("period_prev_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Bulan sebelumnya"
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = formatPeriodLabel(period),
                                    style = TextStyle(color = DarkNavy, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                )
                                val subPeriod = when {
                                    performance == null -> "Periode $period"
                                    performance.isFinal && performance.savedAt.isNotBlank() ->
                                        "Final • Disimpan ${performance.savedAt}"
                                    performance.cutoffDate.isNotBlank() ->
                                        "Berjalan s.d. ${performance.cutoffDate}"
                                    else -> "Periode $period"
                                }
                                Text(
                                    text = subPeriod,
                                    style = TextStyle(color = MutedText, fontSize = 11.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (period != currentMonth) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TextButton(
                                        onClick = { onChangePeriod(currentMonth) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text(
                                            text = "Kembali ke Bulan Ini",
                                            style = TextStyle(color = PrimaryBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { if (canGoNext) onChangePeriod(shiftPeriod(period, 1)) },
                                enabled = !isLoading && canGoNext,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("period_next_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Bulan berikutnya",
                                    tint = if (canGoNext) DarkNavy else MutedText.copy(alpha = 0.35f)
                                )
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
                                OutlinedButton(
                                    onClick = onRefresh,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Coba Muat Ulang")
                                }
                            }
                        }
                    }
                } else if (performance != null && performance.hasRowData) {
                    val catColor = categoryColor(performance.category)

                    // 1. Hero Score Gauge & MoM Summary
                    item {
                        HeroPerformanceCard(performance = performance, catColor = catColor)
                    }

                    // 2. Status Penggajian / Evaluasi
                    item {
                        SalaryStatusBanner(performance = performance, catColor = catColor)
                    }

                    if (onOpenWarnings != null && (warningCount > 0 || performance.salaryDelayed || performance.category.equals("Kritis", true))) {
                        item {
                            OutlinedButton(
                                onClick = onOpenWarnings,
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFFFEF2F2),
                                    contentColor = Color(0xFFB91C1C)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("performance_open_sp_button")
                            ) {
                                Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (warningCount > 0) {
                                        "Lihat Surat Peringatan ($warningCount SP)"
                                    } else {
                                        "Lihat Halaman Surat Peringatan (SP)"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    // 3. Ringkasan Hari Kerja & Kehadiran
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MiniStatTile(
                                label = "Hari Kerja",
                                value = "${performance.workingDays}",
                                subtitle = "hari periode",
                                icon = Icons.Rounded.CalendarMonth,
                                tint = PrimaryBlue,
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatTile(
                                label = "Hadir",
                                value = "${performance.presentDays}",
                                subtitle = "${String.format(Locale.US, "%.0f", performance.attendancePct)}%",
                                icon = Icons.Rounded.CheckCircle,
                                tint = EmeraldGreen,
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatTile(
                                label = "Tidak Hadir",
                                value = "${performance.absentDays}",
                                subtitle = "hari alpa",
                                icon = Icons.Rounded.EventBusy,
                                tint = if (performance.absentDays > 0) Color(0xFFDC2626) else MutedText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 4. Rincian 5 Komponen Penilaian
                    item {
                        ComponentsBreakdownCard(performance = performance)
                    }

                    // 5. Catatan Pimpinan (jika ada)
                    if (performance.notes.isNotBlank()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.22f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(PrimaryBlue.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = PrimaryBlue)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Catatan Evaluasi Pimpinan",
                                            style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = performance.notes,
                                            style = TextStyle(color = MutedText, fontSize = 13.sp, lineHeight = 18.sp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. Kriteria & Ambang Kategori
                    item {
                        CriteriaGuideCard(performance = performance)
                    }
                } else if (!isLoading) {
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
                                    Icons.Rounded.Insights,
                                    contentDescription = null,
                                    tint = MutedText,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Belum ada data kinerja untuk periode ini.",
                                    style = TextStyle(color = MutedText, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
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
private fun HeroPerformanceCard(
    performance: StaffPerformance,
    catColor: Color
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (performance.score.toFloat().coerceIn(0f, 100f) / 100f) * 260f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "scoreSweep"
    )
    val delta = performance.previousScore?.let { performance.score - it }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(HeaderGradientStart, PrimaryBlue, AccentCyan)
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RINGKASAN SKOR BULANAN",
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (performance.isFinal) EmeraldGreen else Color.White.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = if (performance.isFinal) "Nilai Final" else "Nilai Sementara",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Radial Gauge
                    Box(
                        modifier = Modifier.size(112.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 11.dp.toPx()
                            val pad = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            drawArc(
                                color = Color.White.copy(alpha = 0.18f),
                                startAngle = 140f,
                                sweepAngle = 260f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            if (animatedSweep > 0f) {
                                drawArc(
                                    color = catColor,
                                    startAngle = 140f,
                                    sweepAngle = animatedSweep,
                                    useCenter = false,
                                    topLeft = Offset(pad, pad),
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(Locale.US, "%.1f", performance.score),
                                style = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                            )
                            Text(
                                text = "dari 100",
                                style = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 10.5.sp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = catColor
                        ) {
                            Text(
                                text = "Kategori: ${performance.category}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                style = TextStyle(color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            )
                        }

                        if (delta != null) {
                            val sign = if (delta > 0) "+" else if (delta < 0) "-" else ""
                            val deltaIcon = when {
                                delta > 0.05 -> Icons.AutoMirrored.Rounded.TrendingUp
                                delta < -0.05 -> Icons.AutoMirrored.Rounded.TrendingDown
                                else -> Icons.AutoMirrored.Rounded.TrendingFlat
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = deltaIcon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "$sign${String.format(Locale.US, "%.1f", abs(delta))} poin vs bulan lalu",
                                    style = TextStyle(color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                )
                            }
                        } else {
                            Text(
                                text = "Hadir ${performance.presentDays} dari ${performance.workingDays} hari kerja",
                                style = TextStyle(color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SalaryStatusBanner(
    performance: StaffPerformance,
    catColor: Color
) {
    val delayed = performance.salaryDelayed
    val bg = if (delayed) Color(0xFFFEF2F2) else Color(0xFFF0FDF4)
    val border = if (delayed) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
    val titleColor = if (delayed) Color(0xFF991B1B) else Color(0xFF166534)
    val bodyColor = if (delayed) Color(0xFFB91C1C) else Color(0xFF15803D)
    val icon = if (delayed) Icons.Rounded.WarningAmber else Icons.Rounded.Verified

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        color = (if (delayed) Color(0xFFDC2626) else EmeraldGreen).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (delayed) Color(0xFFDC2626) else catColor)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = if (delayed) "Penundaan Penerimaan Gaji" else "Status Gaji: Dibayarkan Normal",
                    style = TextStyle(color = titleColor, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                )
                if (performance.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = performance.description,
                        style = TextStyle(color = bodyColor, fontSize = 12.sp, lineHeight = 16.sp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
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
                Text(text = label, style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = value, style = TextStyle(color = DarkNavy, fontSize = 20.sp, fontWeight = FontWeight.Black))
            Text(text = subtitle, style = TextStyle(color = MutedText, fontSize = 10.5.sp))
        }
    }
}

@Composable
private fun ComponentsBreakdownCard(performance: StaffPerformance) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(
                    text = "Rincian Komponen Penilaian",
                    style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                )
                Text(
                    text = "Kontribusi nilai tertimbang per indikator",
                    style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                )
            }

            ComponentScoreRow(
                title = "Kehadiran Harian",
                hint = "${performance.presentDays} dari ${performance.workingDays} hari kerja",
                weight = performance.weightAttendance,
                pct = performance.attendancePct,
                thresholds = performance
            )
            ComponentScoreRow(
                title = "Ketepatan Waktu Masuk",
                hint = "Masuk ≤ ${performance.deadlineTime} + toleransi ${performance.toleranceMinutes} menit",
                weight = performance.weightOnTime,
                pct = performance.onTimePct,
                thresholds = performance
            )
            ComponentScoreRow(
                title = "Kepatuhan Radius Lokasi",
                hint = "Absen masuk tercatat Di Lokasi / Lapangan",
                weight = performance.weightLocation,
                pct = performance.locationPct,
                thresholds = performance
            )
            ComponentScoreRow(
                title = "Absen Pulang / Sesi Sore",
                hint = "Kelengkapan absen pulang pada hari kerja",
                weight = performance.weightCheckout,
                pct = performance.checkoutPct,
                thresholds = performance
            )
            ComponentScoreRow(
                title = "Penyelesaian Tugas",
                hint = "Tugas bertenggat periode ini berstatus Selesai",
                weight = performance.weightTasks,
                pct = performance.tasksPct,
                thresholds = performance
            )
        }
    }
}

@Composable
private fun ComponentScoreRow(
    title: String,
    hint: String,
    weight: Int,
    pct: Double,
    thresholds: StaffPerformance
) {
    val clamped = pct.coerceIn(0.0, 100.0)
    val animatedFraction by animateFloatAsState(
        targetValue = (clamped / 100.0).toFloat(),
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "bar_$title"
    )
    val earnedPoints = (clamped / 100.0) * weight
    val barColor = when {
        clamped >= thresholds.thresholdGood -> EmeraldGreen
        clamped >= thresholds.thresholdMedium -> Color(0xFFD97706)
        clamped >= thresholds.thresholdPoor -> Color(0xFFE11D48)
        else -> Color(0xFF991B1B)
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SurfaceBg
                    ) {
                        Text(
                            text = "Bobot $weight%",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = TextStyle(color = MutedText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                Text(text = hint, style = TextStyle(color = MutedText, fontSize = 11.sp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${String.format(Locale.US, "%.0f", clamped)}%",
                    style = TextStyle(color = barColor, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                )
                Text(
                    text = "${String.format(Locale.US, "%.1f", earnedPoints)}/$weight pt",
                    style = TextStyle(color = MutedText, fontSize = 10.sp)
                )
            }
        }

        // Custom smooth rounded progress bar (no M3 stop-indicator dot at 0%)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(SurfaceBg)
        ) {
            if (animatedFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedFraction)
                        .clip(RoundedCornerShape(99.dp))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun CriteriaGuideCard(performance: StaffPerformance) {
    val g = String.format(Locale.US, "%.0f", performance.thresholdGood)
    val m = String.format(Locale.US, "%.0f", performance.thresholdMedium)
    val p = String.format(Locale.US, "%.0f", performance.thresholdPoor)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Kriteria & Kategori Penilaian",
                style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            )
            CriteriaItemRow("Baik", "≥ $g", performance.descGood, EmeraldGreen, false)
            CriteriaItemRow("Sedang", "$m – < $g", performance.descMedium, Color(0xFFD97706), false)
            CriteriaItemRow("Buruk", "$p – < $m", performance.descPoor, Color(0xFFE11D48), true)
            CriteriaItemRow("Kritis", "< $p", performance.descCritical, Color(0xFF991B1B), true)
        }
    }
}

@Composable
private fun CriteriaItemRow(
    label: String,
    range: String,
    desc: String,
    color: Color,
    delayed: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = color.copy(alpha = 0.14f),
            modifier = Modifier.width(68.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Nilai $range",
                    style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                if (delayed) {
                    Text(
                        text = "• Tunda Gaji",
                        style = TextStyle(color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
            Text(
                text = desc,
                style = TextStyle(color = MutedText, fontSize = 11.sp, lineHeight = 15.sp)
            )
        }
    }
}

private fun categoryColor(category: String): Color = when (category) {
    "Baik" -> EmeraldGreen
    "Sedang" -> Color(0xFFD97706)
    "Buruk" -> Color(0xFFE11D48)
    "Kritis" -> Color(0xFF991B1B)
    else -> PrimaryBlue
}

private fun shiftPeriod(period: String, deltaMonths: Int): String {
    val parts = period.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 12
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
