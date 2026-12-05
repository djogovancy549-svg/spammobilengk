package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.TaskAssignee
import com.example.model.WarningLetter
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SpTypeMeta(
    val code: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val bgColor: Color
)

fun resolveSpMeta(spType: String): SpTypeMeta {
    return when (spType.trim().uppercase(Locale.US)) {
        "SP3" -> SpTypeMeta(
            code = "SP3",
            title = "Surat Peringatan III",
            subtitle = "Peringatan terakhir / evaluasi berat",
            color = Color(0xFF991B1B),
            bgColor = Color(0xFFFEE2E2)
        )
        "SP2" -> SpTypeMeta(
            code = "SP2",
            title = "Surat Peringatan II",
            subtitle = "Pelanggaran berulang / pembinaan lanjutan",
            color = Color(0xFFEA580C),
            bgColor = Color(0xFFFFEDD5)
        )
        else -> SpTypeMeta(
            code = "SP1",
            title = "Surat Peringatan I",
            subtitle = "Pembinaan awal kedisiplinan / kinerja",
            color = Color(0xFFB45309),
            bgColor = Color(0xFFFEF3C7)
        )
    }
}

@Composable
fun IssueWarningLetterDialog(
    staffCandidates: List<TaskAssignee>,
    initialStaffId: String = "",
    initialStaffName: String = "",
    defaultPeriod: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (WarningLetter) -> Unit
) {
    var manualInput by remember(staffCandidates, initialStaffId) {
        mutableStateOf(
            staffCandidates.isEmpty() ||
                (initialStaffId.isNotBlank() && staffCandidates.none { it.id.equals(initialStaffId, ignoreCase = true) })
        )
    }
    var selectedCandidate by remember(staffCandidates, initialStaffId) {
        mutableStateOf(
            staffCandidates.firstOrNull { it.id.equals(initialStaffId, ignoreCase = true) }
                ?: staffCandidates.firstOrNull()
        )
    }
    var staffIdText by remember(initialStaffId, selectedCandidate, manualInput) {
        mutableStateOf(
            if (manualInput) initialStaffId else selectedCandidate?.id.orEmpty()
        )
    }
    var staffNameText by remember(initialStaffName, selectedCandidate, manualInput) {
        mutableStateOf(
            if (manualInput) initialStaffName else selectedCandidate?.name.orEmpty()
        )
    }

    var spType by remember { mutableStateOf("SP1") }
    var period by remember(defaultPeriod) { mutableStateOf(defaultPeriod) }
    var reason by remember { mutableStateOf("") }
    var salaryDelayed by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var expandedDropdown by remember { mutableStateOf(false) }

    val quickTemplates = remember {
        listOf(
            "Alpha / tidak hadir tanpa keterangan",
            "Kinerja bulanan masuk kategori Kritis",
            "Terlambat absen masuk berulang kali",
            "Pelanggaran pelaksanaan tugas lapangan"
        )
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color(0xFFFEE2E2), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Gavel,
                            contentDescription = null,
                            tint = Color(0xFFB91C1C)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Terbitkan Surat Peringatan",
                            style = TextStyle(color = DarkNavy, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = "Tersimpan langsung ke sheet SuratPeringatan",
                            style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup dialog", tint = MutedText)
                    }
                }

                HorizontalDivider(color = BorderLine)

                if (staffCandidates.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Staf Penerima SP",
                            style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        )
                        TextButton(
                            onClick = {
                                manualInput = !manualInput
                                validationError = null
                                if (!manualInput && selectedCandidate != null) {
                                    staffIdText = selectedCandidate!!.id
                                    staffNameText = selectedCandidate!!.name
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text(
                                text = if (manualInput) "Pilih dari Daftar" else "Input Manual",
                                style = TextStyle(color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                if (!manualInput && staffCandidates.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedCard(
                            onClick = { expandedDropdown = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BorderLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sp_staff_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = PrimaryBlue)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedCandidate?.name ?: "Pilih Pegawai",
                                        style = TextStyle(color = DarkNavy, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = selectedCandidate?.let { "${it.id} • ${it.unit.ifBlank { "Staf" }}" }
                                            ?: "Ketuk untuk memilih",
                                        style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                                    )
                                }
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = MutedText)
                            }
                        }

                        DropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false },
                            modifier = Modifier.widthIn(min = 260.dp, max = 380.dp)
                        ) {
                            staffCandidates.forEach { candidate ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = candidate.name.ifBlank { candidate.id },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp
                                            )
                                            Text(
                                                text = "ID: ${candidate.id}" +
                                                    if (candidate.unit.isNotBlank()) " • ${candidate.unit}" else "",
                                                fontSize = 11.sp,
                                                color = MutedText
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedCandidate = candidate
                                        staffIdText = candidate.id
                                        staffNameText = candidate.name
                                        expandedDropdown = false
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = staffIdText,
                            onValueChange = {
                                staffIdText = it
                                validationError = null
                            },
                            label = { Text("ID Pegawai") },
                            placeholder = { Text("Mis. STF01") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("sp_staff_id_input")
                        )
                        OutlinedTextField(
                            value = staffNameText,
                            onValueChange = {
                                staffNameText = it
                                validationError = null
                            },
                            label = { Text("Nama Staf") },
                            placeholder = { Text("Nama lengkap") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("sp_staff_name_input")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tingkat Surat Peringatan",
                        style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("SP1", "SP2", "SP3").forEach { code ->
                            val meta = resolveSpMeta(code)
                            val selected = spType == code
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) meta.bgColor else SurfaceBg,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) meta.color else BorderLine
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        spType = code
                                        if (code == "SP3") salaryDelayed = true
                                    }
                                    .testTag("sp_type_${code.lowercase(Locale.US)}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = code,
                                        style = TextStyle(
                                            color = if (selected) meta.color else DarkNavy,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                    )
                                    Text(
                                        text = when (code) {
                                            "SP1" -> "Pertama"
                                            "SP2" -> "Kedua"
                                            else -> "Ketiga"
                                        },
                                        style = TextStyle(color = MutedText, fontSize = 10.5.sp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Pemilih Periode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceBg,
                    border = BorderStroke(1.dp, BorderLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { period = shiftSpPeriod(period, -1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Periode sebelumnya")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Periode Evaluasi",
                                style = TextStyle(color = MutedText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = period,
                                style = TextStyle(color = DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        IconButton(
                            onClick = { period = shiftSpPeriod(period, 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Periode berikutnya")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Alasan / Dasar Penerbitan SP",
                        style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickTemplates.forEach { tpl ->
                            SuggestionChip(
                                onClick = {
                                    reason = tpl
                                    validationError = null
                                },
                                label = { Text(tpl, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = {
                            reason = it
                            validationError = null
                        },
                        label = { Text("Uraian pelanggaran / catatan pembinaan") },
                        placeholder = { Text("Jelaskan alasan penerbitan surat peringatan...") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sp_reason_input")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (salaryDelayed) Color(0xFFFEF2F2) else SurfaceBg,
                    border = BorderStroke(1.dp, if (salaryDelayed) Color(0xFFFCA5A5) else BorderLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Penundaan Penerimaan Gaji",
                                style = TextStyle(
                                    color = if (salaryDelayed) Color(0xFF991B1B) else DarkNavy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = "Tandai status Tunda Gaji hingga pembinaan selesai",
                                style = TextStyle(color = MutedText, fontSize = 11.sp)
                            )
                        }
                        Switch(
                            checked = salaryDelayed,
                            onCheckedChange = { salaryDelayed = it },
                            modifier = Modifier.testTag("sp_salary_delay_switch")
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = TextStyle(color = Color(0xFFB91C1C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val cleanId = staffIdText.trim()
                            val cleanName = staffNameText.trim()
                            val cleanReason = reason.trim()
                            when {
                                cleanId.isEmpty() && cleanName.isEmpty() ->
                                    validationError = "ID Pegawai atau Nama Staf wajib diisi."
                                cleanReason.length < 3 ->
                                    validationError = "Alasan penerbitan SP minimal 3 karakter."
                                else -> {
                                    val generatedId = "SP-" + SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
                                    onSubmit(
                                        WarningLetter(
                                            id = generatedId,
                                            issuedAt = Date(),
                                            issuedAtText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
                                            staffId = cleanId,
                                            staffName = cleanName.ifBlank { cleanId },
                                            spType = spType,
                                            reason = cleanReason,
                                            period = period,
                                            salaryDelayed = salaryDelayed,
                                            issuedBy = "Pimpinan BLUD SPAM"
                                        )
                                    )
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("submit_sp_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mengirim...", color = Color.White, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Terbitkan SP", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WarningLetterDetailDialog(
    warning: WarningLetter,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val meta = resolveSpMeta(warning.spType)
    val dateLabel = warning.issuedAt?.let {
        SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID")).format(it)
    } ?: warning.issuedAtText.ifBlank { "-" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 660.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Kop Surat Resmi
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PEMERINTAH KABUPATEN NAGEKEO",
                        style = TextStyle(color = MutedText, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "BLUD SPAM TIRTA NAGEKEO BERSERI",
                        style = TextStyle(color = DarkNavy, fontSize = 14.5.sp, fontWeight = FontWeight.Black),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = meta.bgColor
                    ) {
                        Text(
                            text = "${meta.title.uppercase(Locale.US)} (${meta.code})",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = TextStyle(color = meta.color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nomor: ${warning.id}",
                        style = TextStyle(color = MutedText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    )
                }

                HorizontalDivider(thickness = 1.5.dp, color = DarkNavy.copy(alpha = 0.2f))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DetailInfoLine("Nama Pegawai", warning.staffName.ifBlank { "-" })
                        DetailInfoLine("ID Pegawai", warning.staffId.ifBlank { "-" })
                        DetailInfoLine("Periode Evaluasi", warning.period.ifBlank { "-" })
                        DetailInfoLine("Tanggal Terbit", dateLabel)
                        DetailInfoLine("Diterbitkan Oleh", warning.issuedBy.ifBlank { "Pimpinan BLUD SPAM" })
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Dasar / Alasan Surat Peringatan:",
                        style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, BorderLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warning.reason.ifBlank { "-" },
                            modifier = Modifier.padding(14.dp),
                            style = TextStyle(color = DarkNavy, fontSize = 13.sp, lineHeight = 19.sp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (warning.salaryDelayed) Color(0xFFFEF2F2) else Color(0xFFF0FDF4),
                    border = BorderStroke(
                        1.dp,
                        if (warning.salaryDelayed) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (warning.salaryDelayed) Icons.Rounded.WarningAmber else Icons.Rounded.Info,
                            contentDescription = null,
                            tint = if (warning.salaryDelayed) Color(0xFFDC2626) else EmeraldGreen
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (warning.salaryDelayed) {
                                "Status Penggajian: Penundaan penerimaan gaji sampai pembinaan selesai."
                            } else {
                                "Status Penggajian: Normal dengan pemantauan kedisiplinan oleh pimpinan."
                            },
                            style = TextStyle(
                                color = if (warning.salaryDelayed) Color(0xFF991B1B) else Color(0xFF166534),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                appendLine("SURAT PERINGATAN RESMI (${meta.code})")
                                appendLine("BLUD SPAM TIRTA NAGEKEO BERSERI")
                                appendLine("--------------------------------")
                                appendLine("Nomor   : ${warning.id}")
                                appendLine("Pegawai : ${warning.staffName} (ID: ${warning.staffId})")
                                appendLine("Periode : ${warning.period}")
                                appendLine("Tanggal : $dateLabel")
                                appendLine("Alasan  : ${warning.reason}")
                                appendLine("Tunda Gaji: ${if (warning.salaryDelayed) "Ya" else "Tidak"}")
                                appendLine("Penerbit: ${warning.issuedBy}")
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Surat Peringatan ${meta.code} - ${warning.staffName}")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, "Bagikan Surat Peringatan"))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("share_sp_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan")
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Tutup", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = TextStyle(color = MutedText, fontSize = 12.sp))
        Text(
            text = value,
            style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

private fun shiftSpPeriod(period: String, deltaMonths: Int): String {
    val parts = period.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 12
    var total = year * 12 + (month - 1) + deltaMonths
    if (total < 2020 * 12) total = 2020 * 12
    return String.format(Locale.US, "%04d-%02d", total / 12, (total % 12) + 1)
}
