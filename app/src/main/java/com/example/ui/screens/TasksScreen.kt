package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TasksScreen(
    staff: StaffProfile,
    tasks: List<StaffTask>,
    assignees: List<TaskAssignee>,
    isLoading: Boolean,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onCreateTask: (String, String, String, Date?) -> Unit,
    onAcceptTask: (StaffTask) -> Unit,
    onCompleteTask: (StaffTask, String) -> Unit,
    onVerifyTask: (StaffTask, String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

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
                    Text(
                        text = "Tugas Operasional",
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

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (tasks.isEmpty() && !isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Assignment, contentDescription = null, tint = MutedText, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Belum ada tugas aktif.", style = TextStyle(color = MutedText, fontSize = 15.sp))
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = tasks,
                            key = { index, task ->
                                val cleanId = task.id.trim()
                                if (cleanId.isNotEmpty()) "${cleanId}_$index" else "row_$index"
                            }
                        ) { _, task ->
                            TaskCard(
                                currentStaff = staff,
                                task = task,
                                onAccept = { onAcceptTask(task) },
                                onComplete = { report -> onCompleteTask(task, report) },
                                onVerify = { note -> onVerifyTask(task, note) }
                            )
                        }
                    }
                }
            }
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
fun TaskCard(
    currentStaff: StaffProfile,
    task: StaffTask,
    onAccept: () -> Unit,
    onComplete: (String) -> Unit,
    onVerify: (String) -> Unit
) {
    var showReportDialog by remember { mutableStateOf(false) }
    var reportText by remember { mutableStateOf("") }
    var reportError by remember { mutableStateOf<String?>(null) }

    var showVerifyDialog by remember { mutableStateOf(false) }
    var verifyNote by remember { mutableStateOf("") }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }

    val normalizedStatus = task.status.trim()
    val statusColor = when {
        normalizedStatus.equals("Diberikan", ignoreCase = true) ||
            normalizedStatus.equals("Belum", ignoreCase = true) -> Color(0xFFD97706)
        normalizedStatus.equals("Diterima", ignoreCase = true) ||
            normalizedStatus.equals("Proses", ignoreCase = true) -> PrimaryBlue
        normalizedStatus.equals("Dilaksanakan", ignoreCase = true) -> Color(0xFF7C3AED)
        normalizedStatus.equals("Terverifikasi", ignoreCase = true) ||
            normalizedStatus.equals("Selesai", ignoreCase = true) -> EmeraldGreen
        else -> MutedText
    }

    val isAssignee = (currentStaff.id.isNotBlank() &&
        task.staffId.trim().equals(currentStaff.id.trim(), ignoreCase = true)) ||
        (currentStaff.name.isNotBlank() &&
            task.staffName.trim().equals(currentStaff.name.trim(), ignoreCase = true))

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.title,
                    style = TextStyle(fontWeight = FontWeight.Bold, color = DarkNavy, fontSize = 16.sp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = normalizedStatus.ifEmpty { "Belum" },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = TextStyle(color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (task.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = task.description, style = TextStyle(color = MutedText, fontSize = 13.sp))
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Penerima: ${task.staffName}",
                style = TextStyle(color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            )
            if (task.assignerName.isNotBlank()) {
                Text(
                    text = "Pemberi tugas: ${task.assignerName}",
                    style = TextStyle(color = MutedText, fontSize = 11.sp)
                )
            }
            if (task.dueAt != null) {
                Text(
                    text = "Tenggat: ${dateFormatter.format(task.dueAt)}",
                    style = TextStyle(color = Color(0xFFD97706), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                )
            }

            if (!task.report.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Laporan: ${task.report}",
                        style = TextStyle(color = DarkNavy, fontSize = 12.sp),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!task.verificationNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Catatan Verifikasi (${task.verifierName.ifBlank { "Pimpinan" }}): ${task.verificationNote}",
                    style = TextStyle(color = EmeraldGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }

            val canAccept = (normalizedStatus.equals("Diberikan", ignoreCase = true) ||
                normalizedStatus.equals("Belum", ignoreCase = true)) && isAssignee
            val canComplete = (normalizedStatus.equals("Diterima", ignoreCase = true) ||
                normalizedStatus.equals("Proses", ignoreCase = true)) && isAssignee
            val canVerify = normalizedStatus.equals("Dilaksanakan", ignoreCase = true) && currentStaff.isLeader
            val showActions = canAccept || canComplete || canVerify

            if (showActions) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    when {
                        canAccept -> {
                            OutlinedButton(
                                onClick = onAccept,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Terima Tugas")
                            }
                        }
                        canComplete -> {
                            Button(
                                onClick = {
                                    reportText = ""
                                    reportError = null
                                    showReportDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Kirim Laporan Selesai")
                            }
                        }
                        canVerify -> {
                            Button(
                                onClick = {
                                    verifyNote = ""
                                    showVerifyDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verifikasi Tugas")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Laporan Pelaksanaan Tugas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reportText,
                        onValueChange = { reportText = it; reportError = null },
                        label = { Text("Catatan hasil pengerjaan (min. 3 karakter)") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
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
                        if (trimmed.length < 3) {
                            reportError = "Laporan pelaksanaan minimal 3 karakter."
                        } else {
                            onComplete(trimmed)
                            showReportDialog = false
                        }
                    }
                ) {
                    Text("Kirim")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyDialog = false },
            title = { Text("Verifikasi Pelaksanaan Tugas") },
            text = {
                OutlinedTextField(
                    value = verifyNote,
                    onValueChange = { verifyNote = it },
                    label = { Text("Catatan Verifikasi (Opsional)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerify(verifyNote.trim())
                        showVerifyDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Verifikasi")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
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
