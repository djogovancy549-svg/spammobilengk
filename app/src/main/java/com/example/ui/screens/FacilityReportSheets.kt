package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.LocalMediaStore
import com.example.model.FacilityReport
import com.example.model.PendingPhotoAttachment
import com.example.security.SecurityUtils
import com.example.ui.theme.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

private val FACILITY_TYPES = listOf(
    "Pipa Transmisi",
    "Pipa Distribusi",
    "Pompa / Booster",
    "Intake / Sumber Air",
    "Reservoir / Bak",
    "Meteran / Sambungan Rumah",
    "Valve / Aksesoris",
    "Kualitas & Kekeruhan Air"
)

private val SEVERITY_OPTIONS = listOf("Ringan", "Sedang", "Berat", "Darurat")

private val CAUSE_OPTIONS = listOf(
    "Tekanan Berlebih",
    "Usia Pipa / Korosi",
    "Galian Pihak Ketiga",
    "Pergeseran Tanah",
    "Sumbatan / Sedimen",
    "Gangguan Listrik / Pompa",
    "Cuaca / Banjir",
    "Lainnya"
)

private val WATER_QUALITY_OPTIONS = listOf("Jernih", "Agak Keruh", "Keruh", "Berbau")
private val FLOW_OPTIONS = listOf("Lancar", "Kecil / Tersendat", "Mati Total")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateFacilityReportSheet(
    initialLocationPoint: String = "",
    knownLocationPoints: List<String> = emptyList(),
    isOnline: Boolean,
    mediaStore: LocalMediaStore,
    onDismiss: () -> Unit,
    onSubmit: (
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
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    var locationPoint by remember(initialLocationPoint) { mutableStateOf(initialLocationPoint) }
    var facilityType by remember { mutableStateOf(FACILITY_TYPES[1]) }
    var hasDamage by remember { mutableStateOf(true) }
    var severity by remember { mutableStateOf("Sedang") }
    var suspectedCause by remember { mutableStateOf(CAUSE_OPTIONS.first()) }
    var customCause by remember { mutableStateOf("") }
    var waterQuality by remember { mutableStateOf("Jernih") }
    var flowStatus by remember { mutableStateOf("Lancar") }
    var pressureText by remember { mutableStateOf("") }
    var pipeDiameter by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    var gpsStatus by remember { mutableStateOf("Koordinat GPS belum diambil") }
    var loadingGps by remember { mutableStateOf(false) }

    val photos = remember { mutableStateListOf<PendingPhotoAttachment>() }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCamUri by remember { mutableStateOf<Uri?>(null) }

    val acquireGps: () -> Unit = {
        loadingGps = true
        gpsStatus = "Mengambil lokasi GPS..."
        try {
            val cts = CancellationTokenSource()
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    loadingGps = false
                    if (loc == null) {
                        gpsStatus = "GPS tidak tersedia. Coba di ruang terbuka."
                    } else if (SecurityUtils.isMockLocation(loc)) {
                        gpsStatus = "Lokasi palsu (Fake GPS) terdeteksi dan ditolak."
                    } else if (SecurityUtils.isValidCoordinate(loc.latitude, loc.longitude)) {
                        latitude = loc.latitude
                        longitude = loc.longitude
                        gpsStatus = String.format(Locale.US, "%.5f, %.5f (±%.0f m)", loc.latitude, loc.longitude, loc.accuracy)
                    } else {
                        gpsStatus = "Koordinat GPS tidak valid."
                    }
                }
                .addOnFailureListener {
                    loadingGps = false
                    gpsStatus = "Gagal membaca GPS."
                }
        } catch (_: SecurityException) {
            loadingGps = false
            gpsStatus = "Izin lokasi diperlukan."
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) acquireGps() else gpsStatus = "Izin lokasi ditolak."
    }

    val addPhotoUris: (List<Uri>) -> Unit = { uris ->
        coroutineScope.launch {
            photoError = null
            for (uri in uris) {
                if (photos.size >= 2) {
                    photoError = "Maksimal 2 foto lampiran."
                    break
                }
                val bytes = withContext(Dispatchers.IO) {
                    mediaStore.compressImageToJpeg(uri, maxDimension = 1280, quality = 80)
                }
                if (bytes != null) {
                    photos.add(
                        PendingPhotoAttachment(
                            fileName = "sarana_${System.currentTimeMillis()}_${photos.size + 1}.jpg",
                            mimeType = "image/jpeg",
                            bytes = bytes,
                            previewUriString = uri.toString()
                        )
                    )
                } else {
                    photoError = "Sebagian foto gagal diproses."
                }
            }
        }
    }

    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCamUri
        if (ok && uri != null) addPhotoUris(listOf(uri)) else mediaStore.cleanupCameraTempFile(uri)
        pendingCamUri = null
    }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = mediaStore.createCameraTempFile("sarana_cam")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCamUri = uri
            camLauncher.launch(uri)
        } else {
            photoError = "Izin kamera ditolak."
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 2)
    ) { uris ->
        if (uris.isNotEmpty()) addPhotoUris(uris)
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            acquireGps()
        }
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFFFFE4E6), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Plumbing, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(26.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Laporan Sarana & Kerusakan",
                        style = TextStyle(color = DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = if (isOnline) "Langsung tersimpan ke server Admin" else "Mode Offline: tersimpan lokal & terkirim otomatis",
                        style = TextStyle(color = if (isOnline) MutedText else Color(0xFFD97706), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }

            HorizontalDivider(color = BorderLine)

            // Titik Lokasi / Sarana
            OutlinedTextField(
                value = locationPoint,
                onValueChange = { locationPoint = it; formError = null },
                label = { Text("Nama Titik Lokasi / Jaringan Sarana *") },
                placeholder = { Text("Mis. Pipa Utama Aeramo KM 3") },
                leadingIcon = { Icon(Icons.Rounded.PinDrop, contentDescription = null, tint = Color(0xFFE11D48)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("facility_point_input")
            )

            if (knownLocationPoints.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pilih cepat titik yang pernah tercatat:", style = TextStyle(color = MutedText, fontSize = 11.5.sp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        knownLocationPoints.forEach { pt ->
                            SuggestionChip(
                                onClick = { locationPoint = pt; formError = null },
                                label = { Text(pt, fontSize = 11.5.sp) }
                            )
                        }
                    }
                }
            }

            // Jenis Sarana Air Bersih
            Text("Jenis Sarana Air Bersih", style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FACILITY_TYPES.forEach { type ->
                    val style = resolveFacilityStyle(type)
                    val selected = facilityType == type
                    FilterChip(
                        selected = selected,
                        onClick = { facilityType = type },
                        leadingIcon = {
                            Icon(
                                style.icon,
                                contentDescription = null,
                                tint = if (selected) Color.White else style.color,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(type, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = style.color,
                            selectedLabelColor = Color.White,
                            containerColor = SurfaceBg,
                            labelColor = DarkNavy
                        )
                    )
                }
            }

            // Status Kerusakan Toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (hasDamage) Color(0xFFFFF1F2) else Color(0xFFF0FDF4),
                border = BorderStroke(1.dp, if (hasDamage) Color(0xFFFECDD3) else Color(0xFFBBF7D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (hasDamage) Icons.Rounded.ReportProblem else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (hasDamage) Color(0xFFE11D48) else EmeraldGreen
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasDamage) "Ada Kerusakan / Kebocoran" else "Kondisi Normal (Cek Rutin)",
                            style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (hasDamage) "Catat keparahan & perkiraan penyebab" else "Catat tekanan & kualitas air rutin",
                            style = TextStyle(color = MutedText, fontSize = 11.sp)
                        )
                    }
                    Switch(checked = hasDamage, onCheckedChange = { hasDamage = it })
                }
            }

            if (hasDamage) {
                Text("Tingkat Keparahan", style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SEVERITY_OPTIONS.forEach { sev ->
                        val (sevColor, sevBg) = resolveSeverityColor(sev, true)
                        val selected = severity == sev
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) sevColor else sevBg,
                            border = BorderStroke(1.dp, sevColor.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { severity = sev }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                                Text(
                                    text = sev,
                                    style = TextStyle(
                                        color = if (selected) Color.White else sevColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }

                Text("Perkiraan Penyebab Kerusakan", style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CAUSE_OPTIONS.forEach { cause ->
                        val selected = suspectedCause == cause
                        FilterChip(
                            selected = selected,
                            onClick = { suspectedCause = cause },
                            label = { Text(cause, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF7C3AED),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                if (suspectedCause == "Lainnya") {
                    OutlinedTextField(
                        value = customCause,
                        onValueChange = { customCause = it },
                        label = { Text("Sebutkan perkiraan penyebab") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Data Sarana Air Bersih Lainnya
            Text("Data Kondisi Air & Jaringan", style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WATER_QUALITY_OPTIONS.forEach { q ->
                    FilterChip(
                        selected = waterQuality == q,
                        onClick = { waterQuality = q },
                        label = { Text("Air: $q", fontSize = 11.5.sp) }
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FLOW_OPTIONS.forEach { f ->
                    FilterChip(
                        selected = flowStatus == f,
                        onClick = { flowStatus = f },
                        label = { Text("Aliran: $f", fontSize = 11.5.sp) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = pressureText,
                    onValueChange = { pressureText = it },
                    label = { Text("Tekanan (bar)") },
                    placeholder = { Text("2.5") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pipeDiameter,
                    onValueChange = { pipeDiameter = it },
                    label = { Text("Diameter / Bahan") },
                    placeholder = { Text("3\" PVC / HDPE") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Catatan / Tindak Lanjut Lapangan") },
                placeholder = { Text("Uraikan kondisi fisik atau kebutuhan material...") },
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // GPS Row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SurfaceBg,
                border = BorderStroke(1.dp, BorderLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = gpsStatus,
                        style = TextStyle(color = DarkNavy, fontSize = 11.5.sp),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        enabled = !loadingGps,
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                                acquireGps()
                            } else {
                                gpsPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                        }
                    ) {
                        Text(if (loadingGps) "Mencari..." else "Ambil GPS", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Photos Row
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            val file = mediaStore.createCameraTempFile("sarana_cam")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            pendingCamUri = uri
                            camLauncher.launch(uri)
                        } else {
                            camPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    enabled = photos.size < 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kamera (${photos.size}/2)", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = photos.size < 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Galeri", fontSize = 12.sp)
                }
            }

            if (photoError != null) {
                Text(photoError!!, color = MaterialTheme.colorScheme.error, style = TextStyle(fontSize = 12.sp))
            }
            if (photos.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(photos) { idx, item ->
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, BorderLine, RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                model = Uri.parse(item.previewUriString),
                                contentDescription = "Foto sarana ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { photos.removeAt(idx) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            if (formError != null) {
                Text(formError!!, color = MaterialTheme.colorScheme.error, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            }

            Button(
                onClick = {
                    val cleanPoint = locationPoint.trim()
                    if (cleanPoint.length < 3) {
                        formError = "Masukkan nama titik lokasi atau sarana (min. 3 karakter)."
                        return@Button
                    }
                    val finalCause = if (!hasDamage) {
                        "Tidak Ada"
                    } else if (suspectedCause == "Lainnya") {
                        customCause.trim().ifBlank { "Lainnya" }
                    } else {
                        suspectedCause
                    }
                    val parsedPressure = pressureText.trim().replace(",", ".").toDoubleOrNull()
                    onSubmit(
                        cleanPoint,
                        facilityType,
                        hasDamage,
                        if (hasDamage) severity else "Normal",
                        finalCause,
                        waterQuality,
                        parsedPressure,
                        flowStatus,
                        pipeDiameter.trim(),
                        notes.trim(),
                        latitude,
                        longitude,
                        photos.toList()
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (isOnline) PrimaryBlue else Color(0xFFD97706)),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).testTag("submit_facility_report_button")
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Rounded.CloudUpload else Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isOnline) "Kirim Laporan Sarana" else "Simpan Offline (Siap Kirim)",
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FacilityReportDetailSheet(
    report: FacilityReport,
    onDismiss: () -> Unit,
    onReportSamePoint: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val style = remember(report.facilityType) { resolveFacilityStyle(report.facilityType) }
    val (sevColor, sevBg) = remember(report.severity, report.hasDamage) {
        resolveSeverityColor(report.severity, report.hasDamage)
    }
    val fullFmt = remember { SimpleDateFormat("EEEE, dd MMM yyyy • HH:mm", Locale("id", "ID")) }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(style.bg, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.locationPoint.ifBlank { report.facilityType },
                        style = TextStyle(color = DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "${fullFmt.format(report.createdAt)} WITA",
                        style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                    )
                }
                Surface(shape = RoundedCornerShape(12.dp), color = sevBg) {
                    Text(
                        text = if (report.hasDamage) report.severity else "Normal",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = TextStyle(color = sevColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }

            HorizontalDivider(color = BorderLine)

            FacilityDetailBox(title = "Detail Sarana & Kerusakan", icon = style.icon, iconColor = style.color) {
                FacilityInfoRow("Jenis Sarana", report.facilityType)
                FacilityInfoRow("Status Kerusakan", if (report.hasDamage) "Rusak (${report.severity})" else "Normal / Baik")
                if (report.hasDamage) {
                    FacilityInfoRow("Perkiraan Penyebab", report.suspectedCause.ifBlank { "-" })
                }
                FacilityInfoRow("Petugas Pelapor", "${report.staffName} (${report.staffId})")
                if (report.unit.isNotBlank()) FacilityInfoRow("Unit Kerja", report.unit)
            }

            FacilityDetailBox(title = "Parameter Air Bersih", icon = Icons.Rounded.WaterDrop, iconColor = AccentCyan) {
                FacilityInfoRow("Kualitas Air", report.waterQuality.ifBlank { "-" })
                FacilityInfoRow("Status Aliran", report.flowStatus.ifBlank { "-" })
                FacilityInfoRow("Tekanan Air", report.pressureBar?.let { "$it bar" } ?: "-")
                FacilityInfoRow("Diameter / Bahan", report.pipeDiameter.ifBlank { "-" })
            }

            if (report.notes.isNotBlank()) {
                FacilityDetailBox(title = "Catatan Lapangan", icon = Icons.Rounded.Description, iconColor = Color(0xFF7C3AED)) {
                    Text(report.notes, style = TextStyle(color = DarkNavy, fontSize = 13.sp, lineHeight = 19.sp))
                }
            }

            if (report.latitude != null && report.longitude != null) {
                val mapUrl = SecurityUtils.sanitizeHttpsUrl(
                    "https://www.google.com/maps?q=${report.latitude},${report.longitude}"
                )
                if (mapUrl != null) {
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(mapUrl) } },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Titik di Google Maps", color = PrimaryBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (report.photoLinks.isNotEmpty()) {
                FacilityDetailBox(title = "Foto Lampiran (${report.photoLinks.size})", icon = Icons.Rounded.Image, iconColor = EmeraldGreen) {
                    report.photoLinks.forEachIndexed { idx, raw ->
                        val safe = SecurityUtils.sanitizeHttpsUrl(raw)
                        if (safe != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, BorderLine),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { runCatching { uriHandler.openUri(safe) } }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Foto Sarana #${idx + 1}", style = TextStyle(color = DarkNavy, fontSize = 12.5.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onReportSamePoint,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Catat Titik Ini", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Tutup", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun FacilityDetailBox(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceBg,
        border = BorderStroke(1.dp, BorderLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
                Text(title, style = TextStyle(color = DarkNavy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold))
            }
            content()
        }
    }
}

@Composable
private fun FacilityInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = TextStyle(color = MutedText, fontSize = 12.sp), modifier = Modifier.weight(0.42f))
        Text(
            text = value,
            textAlign = TextAlign.End,
            style = TextStyle(color = DarkNavy, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(0.58f)
        )
    }
}
