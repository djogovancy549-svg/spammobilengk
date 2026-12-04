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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class TaskFilter(
    val label: String,
    val icon: ImageVector,
    val color: Color
) {
    ALL("Semua", Icons.Rounded.Dashboard, PrimaryBlue),
    PENDING("Belum", Icons.Rounded.NotificationsActive, Color(0xFFD97706)),
    IN_PROGRESS("Diterima", Icons.Rounded.Engineering, Color(0xFF0284C7)),
    EXECUTED("Dilaksanakan", Icons.Rounded.FactCheck, Color(0xFF7C3AED)),
    DONE("Selesai", Icons.Rounded.Verified, EmeraldGreen)
}

private data class TaskVisualStyle(
    val statusLabel: String,
    val accentColor: Color,
    val badgeBg: Color,
    val textColor: Color,
    val icon: ImageVector,
    val stageIndex: Int
)

private fun resolveTaskVisualStyle(rawStatus: String): TaskVisualStyle {
    val norm = rawStatus.trim()
    return when {
        norm.equals("Diberikan", ignoreCase = true) ||
            norm.equals("Belum", ignoreCase = true) ||
            norm.isEmpty() -> TaskVisualStyle(
            statusLabel = norm.ifEmpty { "Belum" },
            accentColor = Color(0xFFF59E0B),
            badgeBg = Color(0xFFFEF3C7),
            textColor = Color(0xFFB45309),
            icon = Icons.Rounded.NotificationsActive,
            stageIndex = 0
        )
        norm.equals("Diterima", ignoreCase = true) ||
            norm.equals("Proses", ignoreCase = true) -> TaskVisualStyle(
            statusLabel = norm,
            accentColor = Color(0xFF0284C7),
            badgeBg = Color(0xFFE0F2FE),
            textColor = Color(0xFF0369A1),
            icon = Icons.Rounded.Engineering,
            stageIndex = 1
        )
        norm.equals("Dilaksanakan", ignoreCase = true) -> TaskVisualStyle(
            statusLabel = norm,
            accentColor = Color(0xFF7C3AED),
            badgeBg = Color(0xFFF3E8FF),
            textColor = Color(0xFF6D28D9),
            icon = Icons.Rounded.FactCheck,
            stageIndex = 2
        )
        norm.equals("Terverifikasi", ignoreCase = true) ||
            norm.equals("Selesai", ignoreCase = true) -> TaskVisualStyle(
            statusLabel = norm,
            accentColor = EmeraldGreen,
            badgeBg = Color(0xFFDCFCE7),
            textColor = Color(0xFF047857),
            icon = Icons.Rounded.Verified,
            stageIndex = 3
        )
        else -> TaskVisualStyle(
            statusLabel = norm,
            accentColor = PrimaryBlue,
            badgeBg = PrimaryBlue.copy(alpha = 0.14f),
            textColor = PrimaryBlue,
            icon = Icons.Rounded.Assignment,
            stageIndex = 0
        )
    }
}

private fun isTaskOverdue(task: StaffTask): Boolean {
    val due = task.dueAt ?: return false
    if (!task.isActiveForFieldAttendance()) return false
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time
    return due.before(startOfToday)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    staff: StaffProfile,
    tasks: List<StaffTask>,
    assignees: List<TaskAssignee>,
    isLoading: Boolean,
    isOnline: Boolean = true,
    knownLocationPoints: List<String> = emptyList(),
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onCreateTask: (String, String, String, Date?) -> Unit,
    onAcceptTask: (StaffTask) -> Unit,
    onCompleteTask: (StaffTask, String) -> Unit,
    onCompleteWithFacilityDamage: ((
        task: StaffTask,
        report: String,
        locationPoint: String,
        facilityType: String,
        hasDamage: Boolean,
        severity: String,
        suspectedCause: String,
        waterQuality: String,
        pressureBar: Double?,
        flowStatus: String,
        pipeDiameter: String
    ) -> Unit)? = null,
    onVerifyTask: (StaffTask, String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(TaskFilter.ALL) }
    var selectedTask by remember { mutableStateOf<StaffTask?>(null) }

    var reportTargetTask by remember { mutableStateOf<StaffTask?>(null) }
    var verifyTargetTask by remember { mutableStateOf<StaffTask?>(null) }

    val pendingCount = remember(tasks) {
        tasks.count { resolveTaskVisualStyle(it.status).stageIndex == 0 }
    }
    val inProgressCount = remember(tasks) {
        tasks.count { resolveTaskVisualStyle(it.status).stageIndex == 1 }
    }
    val executedCount = remember(tasks) {
        tasks.count { resolveTaskVisualStyle(it.status).stageIndex == 2 }
    }
    val doneCount = remember(tasks) {
        tasks.count { resolveTaskVisualStyle(it.status).stageIndex == 3 }
    }

    val filteredTasks = remember(tasks, selectedFilter) {
        when (selectedFilter) {
            TaskFilter.ALL -> tasks
            TaskFilter.PENDING -> tasks.filter { resolveTaskVisualStyle(it.status).stageIndex == 0 }
            TaskFilter.IN_PROGRESS -> tasks.filter { resolveTaskVisualStyle(it.status).stageIndex == 1 }
            TaskFilter.EXECUTED -> tasks.filter { resolveTaskVisualStyle(it.status).stageIndex == 2 }
            TaskFilter.DONE -> tasks.filter { resolveTaskVisualStyle(it.status).stageIndex == 3 }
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
                            .testTag("tasks_menu_button")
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
                            text = "Tugas Operasional",
                            style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Ketuk kartu tugas untuk melihat detail & progres",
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
                            .testTag("refresh_tasks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang tugas",
                            tint = Color.White
                        )
                    }
                    if (staff.isLeader) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FloatingActionButton(
                            onClick = { showCreateDialog = true },
                            containerColor = AccentCyan,
                            contentColor = Color.White,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_task_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Tugas")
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
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = PrimaryBlue
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (tasks.isNotEmpty()) {
                    // Colorful Summary Strip
                    item(key = "tasks_summary") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TaskStatTile(
                                label = "Menunggu",
                                value = "$pendingCount",
                                icon = Icons.Rounded.NotificationsActive,
                                iconColor = Color(0xFFD97706),
                                iconBg = Color(0xFFFEF3C7),
                                modifier = Modifier.weight(1f)
                            )
                            TaskStatTile(
                                label = "Berjalan",
                                value = "${inProgressCount + executedCount}",
                                icon = Icons.Rounded.Engineering,
                                iconColor = Color(0xFF0284C7),
                                iconBg = Color(0xFFE0F2FE),
                                modifier = Modifier.weight(1f)
                            )
                            TaskStatTile(
                                label = "Selesai",
                                value = "$doneCount",
                                icon = Icons.Rounded.Verified,
                                iconColor = EmeraldGreen,
                                iconBg = Color(0xFFDCFCE7),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Colorful Filter Chips
                    item(key = "tasks_filters") {
                        val counts = mapOf(
                            TaskFilter.ALL to tasks.size,
                            TaskFilter.PENDING to pendingCount,
                            TaskFilter.IN_PROGRESS to inProgressCount,
                            TaskFilter.EXECUTED to executedCount,
                            TaskFilter.DONE to doneCount
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TaskFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedFilter = filter },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = filter.icon,
                                            contentDescription = null,
                                            tint = if (selected) Color.White else filter.color,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "${filter.label} (${counts[filter] ?: 0})",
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
                                        .testTag("tasks_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredTasks.isEmpty() && !isLoading) {
                    item(key = "tasks_empty") {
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
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .background(PrimaryBlue.copy(alpha = 0.1f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Assignment,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (tasks.isEmpty()) {
                                        "Belum ada tugas aktif."
                                    } else {
                                        "Tidak ada tugas pada filter ini."
                                    },
                                    style = TextStyle(color = MutedText, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredTasks,
                        key = { index, task ->
                            val cleanId = task.id.trim()
                            if (cleanId.isNotEmpty()) "${cleanId}_$index" else "row_$index"
                        }
                    ) { index, task ->
                        TaskCard(
                            index = index,
                            currentStaff = staff,
                            task = task,
                            onClick = { selectedTask = task },
                            onAccept = { onAcceptTask(task) },
                            onOpenCompleteDialog = { reportTargetTask = task },
                            onOpenVerifyDialog = { verifyTargetTask = task }
                        )
                    }
                }
            }
        }

        selectedTask?.let { task ->
            TaskDetailBottomSheet(
                task = task,
                currentStaff = staff,
                onDismiss = { selectedTask = null },
                onAccept = {
                    selectedTask = null
                    onAcceptTask(task)
                },
                onOpenCompleteDialog = {
                    selectedTask = null
                    reportTargetTask = task
                },
                onOpenVerifyDialog = {
                    selectedTask = null
                    verifyTargetTask = task
                }
            )
        }

        reportTargetTask?.let { target ->
            TaskReportDialog(
                taskTitle = target.title,
                isOnline = isOnline,
                knownLocationPoints = knownLocationPoints,
                onDismiss = { reportTargetTask = null },
                onSubmit = { report, attachFacility, locPoint, facType, hasDmg, sev, cause, quality, press, flow, pipe ->
                    if (attachFacility && onCompleteWithFacilityDamage != null) {
                        onCompleteWithFacilityDamage(
                            target, report, locPoint, facType, hasDmg, sev, cause, quality, press, flow, pipe
                        )
                    } else {
                        onCompleteTask(target, report)
                    }
                    reportTargetTask = null
                }
            )
        }

        verifyTargetTask?.let { target ->
            TaskVerifyDialog(
                taskTitle = target.title,
                onDismiss = { verifyTargetTask = null },
                onSubmit = { note ->
                    onVerifyTask(target, note)
                    verifyTargetTask = null
                }
            )
        }

        if (showCreateDialog) {
            CreateTaskDialog(
                assignees = assignees,
                onDismiss = { showCreateDialog = false },
                onSubmit = { staffId, title, desc, due ->
                    onCreateTask(staffId, title, desc, due)
                    showCreateDialog = false
                }
            )
        }
    }
}

@Composable
private fun TaskStatTile(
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
                    style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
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
private fun TaskCard(
    index: Int,
    currentStaff: StaffProfile,
    task: StaffTask,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    onOpenCompleteDialog: () -> Unit,
    onOpenVerifyDialog: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }
    val style = remember(task.status) { resolveTaskVisualStyle(task.status) }
    val overdue = remember(task) { isTaskOverdue(task) }

    val isAssignee = (currentStaff.id.isNotBlank() &&
        task.staffId.trim().equals(currentStaff.id.trim(), ignoreCase = true)) ||
        (currentStaff.name.isNotBlank() &&
            task.staffName.trim().equals(currentStaff.name.trim(), ignoreCase = true))

    val canAccept = style.stageIndex == 0 && isAssignee
    val canComplete = style.stageIndex == 1 && isAssignee
    val canVerify = style.stageIndex == 2 && currentStaff.isLeader
    val showActions = canAccept || canComplete || canVerify

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, style.accentColor.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("task_card_${task.id.ifBlank { index.toString() }}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle colored top accent bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(style.accentColor, style.accentColor.copy(alpha = 0.35f))
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    // Distinct Colorful Status Icon Tile
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(style.badgeBg, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = null,
                            tint = style.accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = task.title,
                                style = TextStyle(fontWeight = FontWeight.Bold, color = DarkNavy, fontSize = 15.5.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = style.badgeBg
                            ) {
                                Text(
                                    text = style.statusLabel,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = TextStyle(color = style.textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        if (task.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = task.description,
                                style = TextStyle(color = MutedText, fontSize = 12.5.sp, lineHeight = 18.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Lihat detail tugas",
                        tint = MutedText,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                }

                // Colorful Metadata Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TaskMiniBadge(
                        icon = Icons.Rounded.Person,
                        text = task.staffName.ifBlank { "-" },
                        iconColor = Color(0xFF0891B2),
                        bgColor = Color(0xFFECFEFF),
                        textColor = Color(0xFF155E75)
                    )
                    if (task.dueAt != null) {
                        val dueColor = if (overdue) Color(0xFFDC2626) else Color(0xFFEA580C)
                        val dueBg = if (overdue) Color(0xFFFEE2E2) else Color(0xFFFFEDD5)
                        TaskMiniBadge(
                            icon = if (overdue) Icons.Rounded.EventBusy else Icons.Rounded.EventAvailable,
                            text = (if (overdue) "Lewat • " else "Tenggat • ") + dateFormatter.format(task.dueAt),
                            iconColor = dueColor,
                            bgColor = dueBg,
                            textColor = dueColor
                        )
                    }
                    if (!task.report.isNullOrBlank()) {
                        TaskMiniBadge(
                            icon = Icons.Rounded.Description,
                            text = "Ada Laporan",
                            iconColor = Color(0xFF7C3AED),
                            bgColor = Color(0xFFF3E8FF),
                            textColor = Color(0xFF6D28D9)
                        )
                    }
                    if (!task.verificationNote.isNullOrBlank()) {
                        TaskMiniBadge(
                            icon = Icons.Rounded.VerifiedUser,
                            text = "Terverifikasi",
                            iconColor = EmeraldGreen,
                            bgColor = Color(0xFFDCFCE7),
                            textColor = Color(0xFF047857)
                        )
                    }
                }

                if (!task.report.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, BorderLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RateReview,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Laporan: ${task.report}",
                                style = TextStyle(color = DarkNavy, fontSize = 12.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (showActions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        when {
                            canAccept -> {
                                OutlinedButton(
                                    onClick = onAccept,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, style.accentColor),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = style.textColor),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Terima Tugas", fontWeight = FontWeight.Bold)
                                }
                            }
                            canComplete -> {
                                Button(
                                    onClick = onOpenCompleteDialog,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Kirim Laporan Selesai", fontWeight = FontWeight.Bold)
                                }
                            }
                            canVerify -> {
                                Button(
                                    onClick = onOpenVerifyDialog,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verifikasi Tugas", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskMiniBadge(
    icon: ImageVector,
    text: String,
    iconColor: Color,
    bgColor: Color,
    textColor: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = TextStyle(color = textColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskDetailBottomSheet(
    task: StaffTask,
    currentStaff: StaffProfile,
    onDismiss: () -> Unit,
    onAccept: () -> Unit,
    onOpenCompleteDialog: () -> Unit,
    onOpenVerifyDialog: () -> Unit
) {
    val style = remember(task.status) { resolveTaskVisualStyle(task.status) }
    val overdue = remember(task) { isTaskOverdue(task) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }
    val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("id", "ID")) }

    val isAssignee = (currentStaff.id.isNotBlank() &&
        task.staffId.trim().equals(currentStaff.id.trim(), ignoreCase = true)) ||
        (currentStaff.name.isNotBlank() &&
            task.staffName.trim().equals(currentStaff.name.trim(), ignoreCase = true))

    val canAccept = style.stageIndex == 0 && isAssignee
    val canComplete = style.stageIndex == 1 && isAssignee
    val canVerify = style.stageIndex == 2 && currentStaff.isLeader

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
            // Hero Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(style.badgeBg, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.accentColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = TextStyle(color = DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = style.badgeBg
                        ) {
                            Text(
                                text = style.statusLabel,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                style = TextStyle(color = style.textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        if (task.id.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceBg
                            ) {
                                Text(
                                    text = "#${task.id}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderLine)

            // Progres Tahapan Tugas (4 Step Timeline)
            TaskDetailSection(
                title = "Progres Pelaksanaan",
                icon = Icons.Rounded.Timeline,
                iconColor = PrimaryBlue,
                iconBg = Color(0xFFE0F2FE)
            ) {
                TaskStageRow(
                    stepTitle = "Tugas Diberikan",
                    subtitle = task.createdAt?.let { "${dateTimeFmt.format(it)} WITA" } ?: "Tercatat",
                    icon = Icons.Rounded.NotificationsActive,
                    activeColor = Color(0xFFD97706),
                    activeBg = Color(0xFFFEF3C7),
                    reached = style.stageIndex >= 0
                )
                TaskStageRow(
                    stepTitle = "Diterima Staf",
                    subtitle = task.acceptedAt?.let { "${dateTimeFmt.format(it)} WITA" }
                        ?: if (style.stageIndex >= 1) "Sudah diterima" else "Menunggu penerimaan",
                    icon = Icons.Rounded.Engineering,
                    activeColor = Color(0xFF0284C7),
                    activeBg = Color(0xFFE0F2FE),
                    reached = style.stageIndex >= 1
                )
                TaskStageRow(
                    stepTitle = "Laporan Dikirim",
                    subtitle = task.completedAt?.let { "${dateTimeFmt.format(it)} WITA" }
                        ?: if (style.stageIndex >= 2) "Sudah dilaksanakan" else "Belum dikirim",
                    icon = Icons.Rounded.FactCheck,
                    activeColor = Color(0xFF7C3AED),
                    activeBg = Color(0xFFF3E8FF),
                    reached = style.stageIndex >= 2
                )
                TaskStageRow(
                    stepTitle = "Verifikasi Pimpinan",
                    subtitle = task.verifiedAt?.let { "${dateTimeFmt.format(it)} WITA" }
                        ?: if (style.stageIndex >= 3) "Terverifikasi" else "Menunggu verifikasi",
                    icon = Icons.Rounded.Verified,
                    activeColor = EmeraldGreen,
                    activeBg = Color(0xFFDCFCE7),
                    reached = style.stageIndex >= 3
                )
            }

            // Uraian Tugas
            TaskDetailSection(
                title = "Uraian Tugas",
                icon = Icons.Rounded.Subject,
                iconColor = Color(0xFF0284C7),
                iconBg = Color(0xFFE0F2FE)
            ) {
                Text(
                    text = task.description.ifBlank { "Tidak ada uraian tambahan." },
                    style = TextStyle(
                        color = if (task.description.isBlank()) MutedText else DarkNavy,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp
                    )
                )
            }

            // Informasi Penugasan
            TaskDetailSection(
                title = "Informasi Penugasan",
                icon = Icons.Rounded.Group,
                iconColor = Color(0xFF4F46E5),
                iconBg = Color(0xFFE0E7FF)
            ) {
                TaskDetailRow(
                    icon = Icons.Rounded.Person,
                    iconColor = Color(0xFF0891B2),
                    label = "Penerima Tugas",
                    value = buildString {
                        append(task.staffName.ifBlank { "-" })
                        if (task.staffId.isNotBlank()) append(" (${task.staffId})")
                    }
                )
                TaskDetailRow(
                    icon = Icons.Rounded.SupervisorAccount,
                    iconColor = Color(0xFF4F46E5),
                    label = "Pemberi Tugas",
                    value = task.assignerName.ifBlank { "-" }
                )
                TaskDetailRow(
                    icon = Icons.Rounded.CalendarToday,
                    iconColor = PrimaryBlue,
                    label = "Tanggal Dibuat",
                    value = task.createdAt?.let { "${dateTimeFmt.format(it)} WITA" } ?: "-"
                )
                TaskDetailRow(
                    icon = if (overdue) Icons.Rounded.EventBusy else Icons.Rounded.EventAvailable,
                    iconColor = if (overdue) Color(0xFFDC2626) else Color(0xFFEA580C),
                    label = "Tenggat Waktu",
                    value = task.dueAt?.let {
                        dateFmt.format(it) + if (overdue) " (Terlewati)" else ""
                    } ?: "Tanpa tenggat",
                    valueColor = if (overdue) Color(0xFFDC2626) else DarkNavy
                )
            }

            // Laporan Pelaksanaan
            if (!task.report.isNullOrBlank()) {
                TaskDetailSection(
                    title = "Laporan Pelaksanaan",
                    icon = Icons.Rounded.RateReview,
                    iconColor = Color(0xFF7C3AED),
                    iconBg = Color(0xFFF3E8FF)
                ) {
                    Text(
                        text = task.report,
                        style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, lineHeight = 20.sp)
                    )
                    if (task.completedAt != null) {
                        Text(
                            text = "Dikirim pada ${dateTimeFmt.format(task.completedAt)} WITA",
                            style = TextStyle(color = Color(0xFF6D28D9), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                }
            }

            // Catatan Verifikasi Pimpinan
            if (!task.verificationNote.isNullOrBlank() || task.verifiedAt != null) {
                TaskDetailSection(
                    title = "Hasil Verifikasi",
                    icon = Icons.Rounded.VerifiedUser,
                    iconColor = EmeraldGreen,
                    iconBg = Color(0xFFDCFCE7)
                ) {
                    if (!task.verificationNote.isNullOrBlank()) {
                        Text(
                            text = task.verificationNote,
                            style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, lineHeight = 20.sp)
                        )
                    }
                    Text(
                        text = buildString {
                            append("Oleh: ${task.verifierName.ifBlank { "Pimpinan" }}")
                            if (task.verifiedAt != null) append(" • ${dateTimeFmt.format(task.verifiedAt)} WITA")
                        },
                        style = TextStyle(color = Color(0xFF047857), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }

            // Bottom Sheet Actions
            when {
                canAccept -> {
                    Button(
                        onClick = onAccept,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("task_detail_accept_button")
                    ) {
                        Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Terima Tugas Ini", fontWeight = FontWeight.Bold)
                    }
                }
                canComplete -> {
                    Button(
                        onClick = onOpenCompleteDialog,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("task_detail_complete_button")
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kirim Laporan Selesai", fontWeight = FontWeight.Bold)
                    }
                }
                canVerify -> {
                    Button(
                        onClick = onOpenVerifyDialog,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("task_detail_verify_button")
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifikasi Tugas", fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderLine),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("task_detail_close_button")
            ) {
                Text("Tutup Detail", color = DarkNavy, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun TaskDetailSection(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(iconBg, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = title,
                    style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                )
            }
            content()
        }
    }
}

@Composable
private fun TaskStageRow(
    stepTitle: String,
    subtitle: String,
    icon: ImageVector,
    activeColor: Color,
    activeBg: Color,
    reached: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(if (reached) activeBg else Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (reached) icon else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (reached) activeColor else MutedText.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stepTitle,
                style = TextStyle(
                    color = if (reached) DarkNavy else MutedText,
                    fontSize = 12.5.sp,
                    fontWeight = if (reached) FontWeight.Bold else FontWeight.Medium
                )
            )
            Text(
                text = subtitle,
                style = TextStyle(
                    color = if (reached) activeColor else MutedText,
                    fontSize = 11.sp
                )
            )
        }
    }
}

@Composable
private fun TaskDetailRow(
    icon: ImageVector,
    iconColor: Color,
    label: String,
    value: String,
    valueColor: Color = DarkNavy
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = TextStyle(color = MutedText, fontSize = 12.5.sp),
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            textAlign = TextAlign.End,
            style = TextStyle(color = valueColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun TaskReportDialog(
    taskTitle: String,
    isOnline: Boolean,
    knownLocationPoints: List<String>,
    onDismiss: () -> Unit,
    onSubmit: (
        reportText: String,
        attachFacility: Boolean,
        locationPoint: String,
        facilityType: String,
        hasDamage: Boolean,
        severity: String,
        suspectedCause: String,
        waterQuality: String,
        pressureBar: Double?,
        flowStatus: String,
        pipeDiameter: String
    ) -> Unit
) {
    var reportText by remember { mutableStateOf("") }
    var reportError by remember { mutableStateOf<String?>(null) }

    var attachFacility by remember { mutableStateOf(false) }
    var locationPoint by remember { mutableStateOf("") }
    var facilityType by remember { mutableStateOf("Pipa Distribusi") }
    var hasDamage by remember { mutableStateOf(true) }
    var severity by remember { mutableStateOf("Sedang") }
    var suspectedCause by remember { mutableStateOf("Usia Pipa / Korosi") }
    var waterQuality by remember { mutableStateOf("Jernih") }
    var flowStatus by remember { mutableStateOf("Lancar") }
    var pressureText by remember { mutableStateOf("") }
    var pipeDiameter by remember { mutableStateOf("") }

    val facilityTypes = listOf(
        "Pipa Transmisi", "Pipa Distribusi", "Pompa / Booster",
        "Intake / Sumber Air", "Reservoir / Bak", "Meteran / Sambungan Rumah",
        "Valve / Aksesoris", "Kualitas & Kekeruhan Air"
    )
    val causes = listOf(
        "Tekanan Berlebih", "Usia Pipa / Korosi", "Galian Pihak Ketiga",
        "Pergeseran Tanah", "Sumbatan / Sedimen", "Gangguan Listrik / Pompa", "Cuaca / Banjir"
    )
    val severities = listOf("Ringan", "Sedang", "Berat", "Darurat")
    val qualities = listOf("Jernih", "Agak Keruh", "Keruh", "Berbau")
    val flows = listOf("Lancar", "Kecil / Tersendat", "Mati Total")

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.RateReview, contentDescription = null, tint = PrimaryBlue)
        },
        title = { Text("Laporan Pelaksanaan Tugas") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = taskTitle,
                    style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
                if (!isOnline) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                            Text(
                                text = "Mode Offline: laporan disimpan di perangkat & otomatis dikirim saat sinyal tersedia.",
                                style = TextStyle(color = Color(0xFFB45309), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = reportText,
                    onValueChange = { reportText = it; reportError = null },
                    label = { Text("Catatan hasil pengerjaan (min. 3 karakter)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (attachFacility) Color(0xFFFFF1F2) else SurfaceBg,
                    border = BorderStroke(1.dp, if (attachFacility) Color(0xFFFECDD3) else BorderLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Plumbing,
                            contentDescription = null,
                            tint = if (attachFacility) Color(0xFFE11D48) else MutedText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Catat Titik Kerusakan / Sarana Air",
                                style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Masuk ke analisis titik rawan Admin",
                                style = TextStyle(color = MutedText, fontSize = 10.5.sp)
                            )
                        }
                        Switch(checked = attachFacility, onCheckedChange = { attachFacility = it; reportError = null })
                    }
                }

                if (attachFacility) {
                    OutlinedTextField(
                        value = locationPoint,
                        onValueChange = { locationPoint = it; reportError = null },
                        label = { Text("Titik Lokasi / Jaringan *") },
                        placeholder = { Text("Mis. Pipa Distribusi Mbay KM 2") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (knownLocationPoints.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            knownLocationPoints.take(6).forEach { pt ->
                                SuggestionChip(
                                    onClick = { locationPoint = pt; reportError = null },
                                    label = { Text(pt, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    Text("Jenis Sarana", style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        facilityTypes.forEach { t ->
                            val st = resolveFacilityStyle(t)
                            val sel = facilityType == t
                            FilterChip(
                                selected = sel,
                                onClick = { facilityType = t },
                                leadingIcon = {
                                    Icon(st.icon, contentDescription = null, tint = if (sel) Color.White else st.color, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(t, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = st.color,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Ada Kerusakan / Kebocoran?", style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Switch(checked = hasDamage, onCheckedChange = { hasDamage = it })
                    }
                    if (hasDamage) {
                        Text("Tingkat Keparahan", style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            severities.forEach { sev ->
                                val (sc, _) = resolveSeverityColor(sev, true)
                                FilterChip(
                                    selected = severity == sev,
                                    onClick = { severity = sev },
                                    label = { Text(sev, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = sc,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        Text("Perkiraan Penyebab", style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            causes.forEach { c ->
                                FilterChip(
                                    selected = suspectedCause == c,
                                    onClick = { suspectedCause = c },
                                    label = { Text(c, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    Text("Kondisi Air & Aliran", style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        qualities.forEach { q ->
                            FilterChip(
                                selected = waterQuality == q,
                                onClick = { waterQuality = q },
                                label = { Text("Air: $q", fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        flows.forEach { f ->
                            FilterChip(
                                selected = flowStatus == f,
                                onClick = { flowStatus = f },
                                label = { Text("Aliran: $f", fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = pressureText,
                            onValueChange = { pressureText = it },
                            label = { Text("Tekanan (bar)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pipeDiameter,
                            onValueChange = { pipeDiameter = it },
                            label = { Text("Diameter/Bahan") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (reportError != null) {
                    Text(
                        text = reportError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = TextStyle(fontSize = 12.sp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = reportText.trim()
                    val cleanPoint = locationPoint.trim()
                    when {
                        trimmed.length < 3 -> reportError = "Laporan pelaksanaan minimal 3 karakter."
                        attachFacility && cleanPoint.length < 3 -> reportError = "Nama titik lokasi sarana minimal 3 karakter."
                        else -> onSubmit(
                            trimmed,
                            attachFacility,
                            cleanPoint,
                            facilityType,
                            hasDamage,
                            if (hasDamage) severity else "Normal",
                            if (hasDamage) suspectedCause else "Tidak Ada",
                            waterQuality,
                            pressureText.trim().replace(",", ".").toDoubleOrNull(),
                            flowStatus,
                            pipeDiameter.trim()
                        )
                    }
                }
            ) {
                Text(if (isOnline) "Kirim" else "Simpan Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun TaskVerifyDialog(
    taskTitle: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var verifyNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.Verified, contentDescription = null, tint = EmeraldGreen)
        },
        title = { Text("Verifikasi Pelaksanaan Tugas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = taskTitle,
                    style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
                OutlinedTextField(
                    value = verifyNote,
                    onValueChange = { verifyNote = it },
                    label = { Text("Catatan Verifikasi (Opsional)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(verifyNote.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
            ) {
                Text("Verifikasi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTaskDialog(
    assignees: List<TaskAssignee>,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, Date?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDateText by remember { mutableStateOf("") }
    var selectedAssignee by remember(assignees) { mutableStateOf(assignees.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delegasikan Tugas Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedAssignee?.let { "${it.name} (${it.id})" } ?: "Tidak ada staf aktif",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Staf Penerima") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        assignees.forEach { person ->
                            DropdownMenuItem(
                                text = { Text("${person.name} (${person.id})") },
                                onClick = {
                                    selectedAssignee = person
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("Judul Tugas (3–120 karakter)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorMsg = null },
                    label = { Text("Uraian Tugas") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueDateText,
                    onValueChange = { dueDateText = it; errorMsg = null },
                    label = { Text("Tenggat (YYYY-MM-DD, opsional)") },
                    placeholder = { Text("2026-12-05") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = TextStyle(fontSize = 12.sp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = selectedAssignee
                    val cleanTitle = title.trim()
                    val cleanDue = dueDateText.trim()
                    var parsedDue: Date? = null
                    if (cleanDue.isNotEmpty()) {
                        parsedDue = try {
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                            sdf.parse(cleanDue)
                        } catch (_: Exception) {
                            null
                        }
                        if (parsedDue == null) {
                            errorMsg = "Format tenggat harus YYYY-MM-DD."
                            return@Button
                        }
                    }
                    when {
                        target == null -> errorMsg = "Pilih staf penerima tugas."
                        cleanTitle.length < 3 -> errorMsg = "Judul tugas minimal 3 karakter."
                        else -> onSubmit(target.id, cleanTitle, description.trim(), parsedDue)
                    }
                }
            ) {
                Text("Delegasikan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
