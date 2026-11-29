package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.LocalMediaStore
import com.example.model.*
import com.example.ui.theme.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun AttendanceScreen(
    type: AttendanceType,
    officeConfig: OfficeAttendanceConfig?,
    mediaStore: LocalMediaStore,
    isSubmitting: Boolean,
    submitStatusText: String?,
    submitError: String?,
    onBack: () -> Unit,
    onSubmit: (PendingAttendanceSubmission) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var location by remember { mutableStateOf<Location?>(null) }
    var loadingLocation by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    val fieldPhotos = remember { mutableStateListOf<PendingPhotoAttachment>() }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    val acquireGps: () -> Unit = {
        loadingLocation = true
        locationError = null
        try {
            val tokenSource = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                .addOnSuccessListener { currentLoc ->
                    if (currentLoc != null) {
                        location = currentLoc
                        loadingLocation = false
                    } else {
                        fusedLocationClient.lastLocation
                            .addOnSuccessListener { lastLoc ->
                                if (lastLoc != null) {
                                    location = lastLoc
                                } else {
                                    locationError = "Koordinat GPS belum tersedia. Aktifkan GPS dan coba lagi."
                                }
                                loadingLocation = false
                            }
                            .addOnFailureListener {
                                locationError = "Gagal mengambil lokasi GPS."
                                loadingLocation = false
                            }
                    }
                }
                .addOnFailureListener {
                    locationError = "Gagal mengambil lokasi GPS."
                    loadingLocation = false
                }
        } catch (e: SecurityException) {
            locationError = "Izin lokasi diperlukan untuk absensi."
            loadingLocation = false
        } catch (e: Exception) {
            locationError = e.message ?: "Gagal membaca GPS."
            loadingLocation = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            acquireGps()
        } else {
            locationError = "Izin lokasi ditolak. Aktifkan izin lokasi untuk absensi."
        }
    }

    val fetchLocation: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            acquireGps()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    val addPhotoUris: (List<Uri>) -> Unit = { uris ->
        coroutineScope.launch {
            photoError = null
            for (uri in uris) {
                if (fieldPhotos.size >= 5) break
                val bytes = withContext(Dispatchers.IO) {
                    mediaStore.compressImageToJpeg(uri, maxDimension = 1280, quality = 80)
                }
                if (bytes == null) {
                    photoError = "Sebagian foto gagal diproses."
                } else if (bytes.size > 4 * 1024 * 1024) {
                    photoError = "Ukuran foto melebihi batas 4 MB."
                } else {
                    fieldPhotos.add(
                        PendingPhotoAttachment(
                            fileName = "lapangan_${System.currentTimeMillis()}_${fieldPhotos.size + 1}.jpg",
                            mimeType = "image/jpeg",
                            bytes = bytes,
                            previewUriString = uri.toString()
                        )
                    )
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            addPhotoUris(listOf(uri))
        }
    }

    val launchCamera: () -> Unit = {
        if (fieldPhotos.size >= 5) {
            photoError = "Maksimal 5 foto untuk absensi lapangan."
        } else {
            val file = File(context.cacheDir, "field_cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            photoError = "Izin kamera ditolak."
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            addPhotoUris(uris)
        }
    }

    LaunchedEffect(Unit) {
        fetchLocation()
    }

    val accent = if (type == AttendanceType.office) PrimaryBlue else EmeraldGreen

    val officeDistanceMeters = remember(location, officeConfig) {
        val loc = location
        val cfgLat = officeConfig?.latitude
        val cfgLng = officeConfig?.longitude
        if (loc != null && cfgLat != null && cfgLng != null) {
            val results = FloatArray(1)
            Location.distanceBetween(loc.latitude, loc.longitude, cfgLat, cfgLng, results)
            results[0].toDouble()
        } else {
            null
        }
    }

    val canSubmit = !isSubmitting &&
        location != null &&
        (type == AttendanceType.office || fieldPhotos.isNotEmpty())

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("attendance_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = type.title,
                            style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (type == AttendanceType.office) "Validasi GPS radius kantor" else "GPS & 1–5 foto bukti lapangan",
                            style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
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
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // GPS Card
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (loadingLocation) {
                            CircularProgressIndicator(color = accent)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Mengambil koordinat GPS presisi tinggi...", style = TextStyle(color = MutedText, fontSize = 13.sp))
                        } else if (location != null) {
                            Text(
                                text = "Titik Koordinat GPS Siap",
                                style = TextStyle(fontWeight = FontWeight.Bold, color = DarkNavy, fontSize = 16.sp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Lat: ${location!!.latitude.format(5)}, Lng: ${location!!.longitude.format(5)}",
                                style = TextStyle(color = MutedText, fontSize = 13.sp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Akurasi: ${location!!.accuracy.format(1)} meter",
                                style = TextStyle(color = accent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            )

                            if (type == AttendanceType.office && officeConfig != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                if (!officeConfig.isConfigured) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFEF3C7)
                                    ) {
                                        Text(
                                            text = "Koordinat kantor belum diatur pada tab Pengaturan Google Sheet.",
                                            style = TextStyle(color = Color(0xFF92400E), fontSize = 12.sp),
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else if (officeDistanceMeters != null) {
                                    val withinRadius = officeDistanceMeters <= officeConfig.radiusMeters
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (withinRadius) EmeraldGreen.copy(alpha = 0.12f) else Color(0xFFFEF2F2)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                            Text(
                                                text = if (withinRadius) {
                                                    "Dalam radius kantor (${officeDistanceMeters.roundToInt()} m / maks ${officeConfig.radiusMeters.roundToInt()} m)"
                                                } else {
                                                    "Di luar radius kantor (${officeDistanceMeters.roundToInt()} m / batas ${officeConfig.radiusMeters.roundToInt()} m)"
                                                },
                                                style = TextStyle(
                                                    color = if (withinRadius) EmeraldGreen else Color(0xFFB91C1C),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "Batas waktu absen kantor: ${officeConfig.deadline}",
                                                style = TextStyle(color = MutedText, fontSize = 11.sp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = locationError ?: "Lokasi belum diambil",
                                style = TextStyle(color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = fetchLocation,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Segarkan GPS")
                        }
                    }
                }

                // Field Attendance Photos (1-5 required by Code.gs)
                if (type == AttendanceType.field) {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Foto Bukti Lapangan",
                                        style = TextStyle(color = DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Wajib melampirkan 1 hingga 5 foto untuk diunggah ke Drive",
                                        style = TextStyle(color = MutedText, fontSize = 12.sp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = accent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${fieldPhotos.size} / 5",
                                        style = TextStyle(color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                            launchCamera()
                                        } else {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    enabled = !isSubmitting && fieldPhotos.size < 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("field_camera_button")
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Kamera", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isSubmitting && fieldPhotos.size < 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("field_gallery_button")
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Galeri", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            if (photoError != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = photoError!!,
                                    color = MaterialTheme.colorScheme.error,
                                    style = TextStyle(fontSize = 12.sp)
                                )
                            }

                            if (fieldPhotos.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    itemsIndexed(fieldPhotos) { index, item ->
                                        Box(
                                            modifier = Modifier
                                                .size(92.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .border(1.dp, BorderLine, RoundedCornerShape(14.dp))
                                        ) {
                                            AsyncImage(
                                                model = Uri.parse(item.previewUriString),
                                                contentDescription = "Foto lapangan ${index + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (!isSubmitting) {
                                                IconButton(
                                                    onClick = { fieldPhotos.removeAt(index) },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Hapus foto",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (submitError != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFDC2626))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = submitError,
                                style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    val currentLoc = location ?: return@Button
                    onSubmit(
                        PendingAttendanceSubmission(
                            type = type,
                            latitude = currentLoc.latitude,
                            longitude = currentLoc.longitude,
                            accuracy = if (currentLoc.hasAccuracy()) currentLoc.accuracy else null,
                            photos = if (type == AttendanceType.field) fieldPhotos.toList() else emptyList()
                        )
                    )
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_attendance_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = submitStatusText ?: "Mengirim ke Google Sheets...",
                        style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    )
                } else {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kirim Presensi",
                        style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    )
                }
            }
        }
    }
}

fun Double.format(digits: Int) = java.lang.String.format(java.util.Locale.US, "%.${digits}f", this)
fun Float.format(digits: Int) = java.lang.String.format(java.util.Locale.US, "%.${digits}f", this)
