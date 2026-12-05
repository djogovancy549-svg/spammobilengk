package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.example.security.SecurityUtils
import com.example.ui.theme.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_ATTENDANCE_PHOTOS = 2

@Composable
fun AttendanceScreen(
    type: AttendanceType,
    officeConfig: OfficeAttendanceConfig?,
    mediaStore: LocalMediaStore,
    isSubmitting: Boolean,
    isOnline: Boolean = true,
    submitStatusText: String?,
    submitError: String?,
    onBack: () -> Unit,
    onSubmit: (PendingAttendanceSubmission) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val effectiveOfficeConfig = remember(officeConfig) {
        val def = OfficeAttendanceConfig()
        if (officeConfig == null || !officeConfig.isConfigured) def else officeConfig
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val currentCal = remember(nowMillis) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val currentHour = currentCal.get(Calendar.HOUR_OF_DAY)
    val currentMinute = currentCal.get(Calendar.MINUTE)
    val currentTimeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(nowMillis))
    }

    var selectedSession by remember {
        val recommended = AttendanceSession.recommendedFor(
            currentHour,
            currentMinute,
            effectiveOfficeConfig
        )
        mutableStateOf(recommended)
    }

    var location by remember { mutableStateOf<Location?>(null) }
    var loadingLocation by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    val attachedPhotos = remember { mutableStateListOf<PendingPhotoAttachment>() }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    val applyVerifiedLocation: (Location?) -> Boolean = { candidate ->
        when {
            candidate == null -> false
            SecurityUtils.isMockLocation(candidate) -> {
                location = null
                locationError = "Lokasi palsu (Fake GPS) terdeteksi. Nonaktifkan aplikasi lokasi tiruan untuk absensi."
                true
            }
            !SecurityUtils.isValidCoordinate(candidate.latitude, candidate.longitude) -> {
                location = null
                locationError = "Koordinat GPS tidak valid. Silakan segarkan GPS."
                true
            }
            else -> {
                location = candidate
                locationError = null
                true
            }
        }
    }

    val acquireGps: () -> Unit = {
        loadingLocation = true
        locationError = null
        try {
            val tokenSource = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                .addOnSuccessListener { currentLoc ->
                    if (applyVerifiedLocation(currentLoc)) {
                        loadingLocation = false
                    } else {
                        fusedLocationClient.lastLocation
                            .addOnSuccessListener { lastLoc ->
                                if (!applyVerifiedLocation(lastLoc)) {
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
        } catch (_: SecurityException) {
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
                if (attachedPhotos.size >= MAX_ATTENDANCE_PHOTOS) {
                    photoError = "Maksimal $MAX_ATTENDANCE_PHOTOS foto per sesi absensi."
                    break
                }
                val bytes = withContext(Dispatchers.IO) {
                    mediaStore.compressImageToJpeg(uri, maxDimension = 1280, quality = 80)
                }
                if (bytes == null) {
                    photoError = "Sebagian foto gagal diproses."
                } else if (bytes.size > 4 * 1024 * 1024) {
                    photoError = "Ukuran foto melebihi batas 4 MB."
                } else {
                    attachedPhotos.add(
                        PendingPhotoAttachment(
                            fileName = "${type.name}_${selectedSession.name}_${System.currentTimeMillis()}_${attachedPhotos.size + 1}.jpg",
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
        } else {
            mediaStore.cleanupCameraTempFile(uri)
        }
        pendingCameraUri = null
    }

    val launchCamera: () -> Unit = {
        if (attachedPhotos.size >= MAX_ATTENDANCE_PHOTOS) {
            photoError = "Maksimal $MAX_ATTENDANCE_PHOTOS foto untuk setiap absensi."
        } else {
            val file = mediaStore.createCameraTempFile("absen_cam")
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
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_ATTENDANCE_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            addPhotoUris(uris)
        }
    }

    LaunchedEffect(Unit) {
        fetchLocation()
    }

    val accent = if (type == AttendanceType.office) PrimaryBlue else EmeraldGreen

    val officeDistanceMeters = remember(location, effectiveOfficeConfig) {
        val loc = location
        val cfgLat = effectiveOfficeConfig.latitude
        val cfgLng = effectiveOfficeConfig.longitude
        if (loc != null && cfgLat != null && cfgLng != null) {
            val results = FloatArray(1)
            Location.distanceBetween(loc.latitude, loc.longitude, cfgLat, cfgLng, results)
            results[0].toDouble()
        } else {
            null
        }
    }

    val isOffice = type == AttendanceType.office
    val fieldSesi1Info = remember(effectiveOfficeConfig, officeDistanceMeters) {
        effectiveOfficeConfig.fieldSesi1DeadlineInfo(officeDistanceMeters)
    }
    val waitingGpsForDynamicSesi1 = !isOffice &&
        selectedSession == AttendanceSession.first &&
        officeDistanceMeters == null

    val activeSessionNow = AttendanceSession.at(
        currentHour,
        currentMinute,
        effectiveOfficeConfig,
        type,
        officeDistanceMeters
    )
    val isWithinSelectedSession = selectedSession.isWithinWindow(
        currentHour,
        currentMinute,
        effectiveOfficeConfig,
        type,
        officeDistanceMeters
    )

    val withinOfficeRadius = officeDistanceMeters != null &&
        officeDistanceMeters <= effectiveOfficeConfig.radiusMeters
    val isOutsideOfficeRadius = isOffice &&
        location != null &&
        officeDistanceMeters != null &&
        !withinOfficeRadius

    val canSubmit = !isSubmitting &&
        location != null &&
        !SecurityUtils.isMockLocation(location!!) &&
        isWithinSelectedSession &&
        (!isOffice || withinOfficeRadius) &&
        (isOffice || attachedPhotos.isNotEmpty())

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
                            text = "${selectedSession.label} • Maks. $MAX_ATTENDANCE_PHOTOS foto",
                            style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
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
                if (!isOnline) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color(0xFFD97706).copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = Color(0xFFB45309)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mode Offline Aktif",
                                    style = TextStyle(color = Color(0xFF92400E), fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                                )
                                Text(
                                    text = "Tidak ada sinyal internet. Data absensi, GPS & foto tetap disimpan di perangkat dan otomatis dikirim saat jaringan kembali.",
                                    style = TextStyle(color = Color(0xFFB45309), fontSize = 11.5.sp, lineHeight = 16.sp)
                                )
                            }
                        }
                    }
                }

                // 3-Session Selector Card
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sesi Absensi (3 Sesi Harian)",
                                style = TextStyle(color = DarkNavy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Jam: $currentTimeText WITA",
                                style = TextStyle(color = MutedText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            )
                        }
                        AttendanceSession.values().forEach { session ->
                            val isSelected = selectedSession == session
                            val isSessionOpen = session.isWithinWindow(
                                currentHour,
                                currentMinute,
                                effectiveOfficeConfig,
                                type,
                                officeDistanceMeters
                            )
                            val waitingThisSession = !isOffice &&
                                session == AttendanceSession.first &&
                                officeDistanceMeters == null
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) accent.copy(alpha = 0.12f) else SurfaceBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) accent else BorderLine
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isSubmitting) {
                                        selectedSession = session
                                    }
                                    .testTag("session_option_${session.name}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = session.label,
                                                style = TextStyle(
                                                    color = if (isSelected) accent else DarkNavy,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = when {
                                                    waitingThisSession -> PrimaryBlue.copy(alpha = 0.12f)
                                                    isSessionOpen -> EmeraldGreen.copy(alpha = 0.14f)
                                                    else -> Color(0xFFFEE2E2)
                                                }
                                            ) {
                                                Text(
                                                    text = when {
                                                        waitingThisSession -> "Cek GPS..."
                                                        isSessionOpen -> "Aktif"
                                                        else -> "Di Luar Jam"
                                                    },
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    style = TextStyle(
                                                        color = when {
                                                            waitingThisSession -> PrimaryBlue
                                                            isSessionOpen -> EmeraldGreen
                                                            else -> Color(0xFFB91C1C)
                                                        },
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                )
                                            }
                                        }
                                        val rangeText = if (!isOffice && session == AttendanceSession.first) {
                                            if (officeDistanceMeters == null) {
                                                "${session.startTime} – ${effectiveOfficeConfig.session1Deadline} s/d ${effectiveOfficeConfig.fieldSesi1MaxDeadline} WITA (sesuai jarak)"
                                            } else {
                                                session.displayRange(effectiveOfficeConfig, type, officeDistanceMeters)
                                            }
                                        } else {
                                            session.displayRange(effectiveOfficeConfig, type, officeDistanceMeters)
                                        }
                                        Text(
                                            text = rangeText,
                                            style = TextStyle(color = MutedText, fontSize = 11.5.sp)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = session.label,
                                        tint = if (isSelected) accent else MutedText
                                    )
                                }
                            }
                        }
                    }
                }

                // GPS Card
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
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
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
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
                                text = "GPS Anda: ${location!!.latitude.format(5)}, ${location!!.longitude.format(5)}",
                                style = TextStyle(color = MutedText, fontSize = 13.sp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Akurasi: ${location!!.accuracy.format(1)} meter",
                                style = TextStyle(color = accent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            )
                        } else {
                            Text(
                                text = locationError ?: "Lokasi belum diambil",
                                style = TextStyle(color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                            )
                        }

                        if (effectiveOfficeConfig.latitude != null && effectiveOfficeConfig.longitude != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    officeDistanceMeters == null || !isOffice -> SurfaceBg
                                    withinOfficeRadius -> EmeraldGreen.copy(alpha = 0.12f)
                                    else -> Color(0xFFFEF2F2)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "${effectiveOfficeConfig.officeName}: ${effectiveOfficeConfig.latitude.format(5)}, ${effectiveOfficeConfig.longitude.format(5)}",
                                        style = TextStyle(color = DarkNavy, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    if (officeDistanceMeters != null) {
                                        Text(
                                            text = if (withinOfficeRadius) {
                                                "Di dalam radius kantor (${officeDistanceMeters.roundToInt()} m / maks ${effectiveOfficeConfig.radiusMeters.roundToInt()} m)"
                                            } else if (isOffice) {
                                                "Absen kantor ditolak: jarak Anda ${officeDistanceMeters.roundToInt()} m (di luar radius ${effectiveOfficeConfig.radiusMeters.roundToInt()} m)"
                                            } else {
                                                "Jarak ke titik acuan: ${officeDistanceMeters.roundToInt()} m"
                                            },
                                            style = TextStyle(
                                                color = when {
                                                    withinOfficeRadius -> EmeraldGreen
                                                    isOffice -> Color(0xFFB91C1C)
                                                    else -> DarkNavy
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                    if (!isOffice && selectedSession == AttendanceSession.first) {
                                        val areaLabel = if (effectiveOfficeConfig.isBranchOffice) {
                                            "radius acuan cabang (${fieldSesi1Info.referenceRadiusMeters.roundToInt()} m)"
                                        } else {
                                            "radius Kota Mbay (${fieldSesi1Info.referenceRadiusMeters.roundToInt()} m)"
                                        }
                                        val detailText = when {
                                            officeDistanceMeters == null -> "Menunggu GPS untuk menghitung batas akhir Sesi 1..."
                                            fieldSesi1Info.withinReferenceRadius ->
                                                "Dalam $areaLabel → batas Sesi 1 tetap ${fieldSesi1Info.deadline} WITA"
                                            fieldSesi1Info.bonusHours > 0 ->
                                                "Di luar $areaLabel (+${(fieldSesi1Info.excessMeters / 1000.0).format(2)} km) → +${fieldSesi1Info.bonusHours} jam, batas Sesi 1 menjadi ${fieldSesi1Info.deadline} WITA (maks ${fieldSesi1Info.maxDeadline})"
                                            else ->
                                                "Di luar $areaLabel (+${fieldSesi1Info.excessMeters.roundToInt()} m, < 1 km) → batas Sesi 1 ${fieldSesi1Info.deadline} WITA"
                                        }
                                        Text(
                                            text = detailText,
                                            style = TextStyle(
                                                color = if (fieldSesi1Info.bonusHours > 0) EmeraldGreen else MutedText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        )
                                    } else {
                                        Text(
                                            text = "Batas ${selectedSession.label}: ${selectedSession.effectiveDeadline(effectiveOfficeConfig, type, officeDistanceMeters)} WITA",
                                            style = TextStyle(color = MutedText, fontSize = 11.sp)
                                        )
                                    }
                                }
                            }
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

                // Photo Upload Card (Max 2 photos for all attendance types)
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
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
                                    text = "Unggah Foto Absensi",
                                    style = TextStyle(color = DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (type == AttendanceType.field) {
                                        "Wajib 1 hingga maksimal $MAX_ATTENDANCE_PHOTOS foto bukti"
                                    } else {
                                        "Opsional hingga maksimal $MAX_ATTENDANCE_PHOTOS foto"
                                    },
                                    style = TextStyle(color = MutedText, fontSize = 12.sp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${attachedPhotos.size} / $MAX_ATTENDANCE_PHOTOS",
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
                                enabled = !isSubmitting && attachedPhotos.size < MAX_ATTENDANCE_PHOTOS,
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
                                enabled = !isSubmitting && attachedPhotos.size < MAX_ATTENDANCE_PHOTOS,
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

                        if (attachedPhotos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(attachedPhotos) { index, item ->
                                    Box(
                                        modifier = Modifier
                                            .size(92.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, BorderLine, RoundedCornerShape(14.dp))
                                    ) {
                                        AsyncImage(
                                            model = Uri.parse(item.previewUriString),
                                            contentDescription = "Foto absensi ${index + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (!isSubmitting) {
                                            IconButton(
                                                onClick = { attachedPhotos.removeAt(index) },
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

                if (!isWithinSelectedSession && !waitingGpsForDynamicSesi1) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color(0xFFDC2626))
                            Spacer(modifier = Modifier.width(10.dp))
                            val sessionMsg = if (activeSessionNow != null) {
                                "Absen ditolak untuk ${selectedSession.label}: jam sesi ini adalah ${selectedSession.displayRange(effectiveOfficeConfig, type, officeDistanceMeters)}. Pilih ${activeSessionNow.label} yang sedang aktif."
                            } else {
                                "Absen ditolak: pukul $currentTimeText WITA berada di luar jam ketentuan sesi (${selectedSession.displayRange(effectiveOfficeConfig, type, officeDistanceMeters)})."
                            }
                            Text(
                                text = sessionMsg,
                                style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }

                if (isOutsideOfficeRadius) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.GpsOff, contentDescription = null, tint = Color(0xFFDC2626))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Absen kantor ditolak karena lokasi Anda (${officeDistanceMeters!!.roundToInt()} m) berada di luar radius kantor (${effectiveOfficeConfig.radiusMeters.roundToInt()} m).",
                                style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }

                if (submitError != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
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

            val rejected = (!isWithinSelectedSession && !waitingGpsForDynamicSesi1) || isOutsideOfficeRadius

            Button(
                onClick = {
                    val liveCal = Calendar.getInstance()
                    if (!selectedSession.isWithinWindow(
                            liveCal.get(Calendar.HOUR_OF_DAY),
                            liveCal.get(Calendar.MINUTE),
                            effectiveOfficeConfig,
                            type,
                            officeDistanceMeters
                        )
                    ) {
                        nowMillis = liveCal.timeInMillis
                        return@Button
                    }
                    val currentLoc = location ?: return@Button
                    if (SecurityUtils.isMockLocation(currentLoc)) {
                        location = null
                        locationError = "Lokasi palsu (Fake GPS) terdeteksi. Nonaktifkan aplikasi lokasi tiruan untuk absensi."
                        return@Button
                    }
                    if (isOffice && !withinOfficeRadius) {
                        locationError = "Absen kantor ditolak: Anda berada di luar radius kantor (maks ${effectiveOfficeConfig.radiusMeters.roundToInt()} m)."
                        return@Button
                    }
                    onSubmit(
                        PendingAttendanceSubmission(
                            type = type,
                            session = selectedSession,
                            latitude = currentLoc.latitude,
                            longitude = currentLoc.longitude,
                            accuracy = if (currentLoc.hasAccuracy()) currentLoc.accuracy else null,
                            photos = attachedPhotos.take(MAX_ATTENDANCE_PHOTOS)
                        )
                    )
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isOnline) accent else Color(0xFFD97706),
                    contentColor = Color.White,
                    disabledContainerColor = if (rejected) Color(0xFFDC2626).copy(alpha = 0.55f) else accent.copy(alpha = 0.5f),
                    disabledContentColor = Color.White
                ),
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
                        style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    )
                } else {
                    Icon(
                        imageVector = when {
                            rejected -> Icons.Rounded.Block
                            !isOnline -> Icons.Rounded.Save
                            else -> Icons.Rounded.CheckCircle
                        },
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            waitingGpsForDynamicSesi1 -> "Menunggu Koordinat GPS..."
                            !isWithinSelectedSession -> "Ditolak — Di Luar Jam Sesi"
                            isOutsideOfficeRadius -> "Ditolak — Di Luar Radius Kantor"
                            !isOnline -> "Simpan Offline (${selectedSession.label})"
                            else -> "Kirim Presensi (${selectedSession.label})"
                        },
                        style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    )
                }
            }
        }
    }
}

fun Double.format(digits: Int) = java.lang.String.format(java.util.Locale.US, "%.${digits}f", this)
fun Float.format(digits: Int) = java.lang.String.format(java.util.Locale.US, "%.${digits}f", this)
