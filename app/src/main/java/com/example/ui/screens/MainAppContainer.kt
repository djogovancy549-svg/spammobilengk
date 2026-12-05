package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LocalMediaStore
import com.example.data.NetworkMonitor
import com.example.data.NetworkUnavailableException
import com.example.data.OfflineSyncStore
import com.example.data.SessionExpiredException
import com.example.data.SheetsApi
import com.example.model.*
import com.example.security.SecurityUtils
import com.example.ui.components.BannerManagerBottomSheet
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DrawerNavItem(
    val index: Int,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val testTag: String
)

@Composable
fun MainAppContainer() {
    val context = LocalContext.current
    val mediaStore = remember(context) { LocalMediaStore(context) }
    val offlineStore = remember(context) { OfflineSyncStore(context) }
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    DisposableEffect(networkMonitor) {
        onDispose { networkMonitor.unregister() }
    }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()

    val sheetsApi = remember { SheetsApi() }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var lastStaffId by remember { mutableStateOf(mediaStore.getLastStaffId()) }

    var token by remember { mutableStateOf<String?>(null) }
    var staff by remember { mutableStateOf<StaffProfile?>(null) }
    var officeConfig by remember { mutableStateOf<OfficeAttendanceConfig?>(null) }

    val currentMonth = remember {
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }
    var performancePeriod by remember { mutableStateOf(currentMonth) }
    var performance by remember { mutableStateOf<StaffPerformance?>(null) }
    var performanceError by remember { mutableStateOf<String?>(null) }
    var loadingPerformance by remember { mutableStateOf(false) }

    var loggingIn by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var failedLoginAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMs by remember { mutableLongStateOf(0L) }
    var cooldownSeconds by remember { mutableIntStateOf(0) }
    val securityStatus = remember { SecurityUtils.inspectDeviceSecurity() }
    val isRootedWarning = securityStatus.isRooted
    var pausedAtMs by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    var loadingAttendance by remember { mutableStateOf(false) }
    var loadingTasks by remember { mutableStateOf(false) }
    var loadingFacilityReports by remember { mutableStateOf(false) }
    var uploadingProfilePhoto by remember { mutableStateOf(false) }
    var syncingOfflineQueue by remember { mutableStateOf(false) }
    var offlineQueueRevision by remember { mutableIntStateOf(0) }

    var submittingAttendance by remember { mutableStateOf(false) }
    var attendanceSubmitStatus by remember { mutableStateOf<String?>(null) }
    var attendanceSubmitError by remember { mutableStateOf<String?>(null) }

    var banners by remember { mutableStateOf(mediaStore.loadBanners()) }
    var showBannerManager by remember { mutableStateOf(false) }

    var serverRecords by remember { mutableStateOf<List<AttendanceRecord>>(emptyList()) }
    var serverTasks by remember { mutableStateOf<List<StaffTask>>(emptyList()) }
    var serverFacilityReports by remember { mutableStateOf<List<FacilityReport>>(emptyList()) }
    var leaderAttendanceSummary by remember { mutableStateOf<LeaderAttendanceSummary?>(null) }
    var loadingLeaderAttendance by remember { mutableStateOf(false) }
    var loadingWarnings by remember { mutableStateOf(false) }
    var submittingWarning by remember { mutableStateOf(false) }
    var listSpSupported by remember { mutableStateOf(true) }

    val records = remember { mutableStateListOf<AttendanceRecord>() }
    val tasks = remember { mutableStateListOf<StaffTask>() }
    val assignees = remember { mutableStateListOf<TaskAssignee>() }
    val facilityReports = remember { mutableStateListOf<FacilityReport>() }
    val warningLetters = remember { mutableStateListOf<WarningLetter>() }

    var tabIndex by remember { mutableIntStateOf(0) }
    var attendanceTargetType by remember { mutableStateOf<AttendanceType?>(null) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val currentStaffId = staff?.id.orEmpty()
    val pendingSyncCount = remember(offlineQueueRevision, currentStaffId) {
        if (currentStaffId.isBlank()) 0 else offlineStore.totalPendingCount(currentStaffId)
    }

    val rebuildMergedLists: (String) -> Unit = { activeStaffId ->
        val cleanId = activeStaffId.trim().lowercase(Locale.US)
        val pendingAtt = offlineStore.getAttendanceQueue()
            .filter { cleanId.isBlank() || it.staffId.trim().lowercase(Locale.US) == cleanId }
            .map { item ->
                AttendanceRecord(
                    id = item.localId,
                    type = item.type,
                    time = Date(item.recordedAtMs),
                    staffId = item.staffId,
                    staffName = item.staffName,
                    unit = item.unit,
                    latitude = item.latitude,
                    longitude = item.longitude,
                    accuracy = item.accuracy,
                    photoLinks = emptyList(),
                    session = item.session.label,
                    locationName = "Tersimpan di perangkat",
                    locationStatus = "Menunggu Sinyal (Offline)",
                    distanceMeters = null,
                    isOfflinePending = true
                )
            }
        records.clear()
        records.addAll((pendingAtt + serverRecords).sortedByDescending { it.time.time })

        val pendingTaskMap = offlineStore.getTaskQueue()
            .filter { cleanId.isBlank() || it.staffId.trim().lowercase(Locale.US) == cleanId }
            .associateBy { it.taskId }
        tasks.clear()
        tasks.addAll(
            serverTasks.map { t ->
                val pending = pendingTaskMap[t.id]
                if (pending != null) {
                    t.copy(
                        status = "Dilaksanakan",
                        completedAt = Date(pending.recordedAtMs),
                        report = "[Antrean Offline] ${pending.reportText}"
                    )
                } else {
                    t
                }
            }
        )

        val pendingFac = offlineStore.getFacilityQueue()
            .filter { cleanId.isBlank() || it.staffId.trim().lowercase(Locale.US) == cleanId }
            .map { item ->
                FacilityReport(
                    id = item.localId,
                    createdAt = Date(item.recordedAtMs),
                    staffId = item.staffId,
                    staffName = item.staffName,
                    unit = item.unit,
                    taskId = item.taskId,
                    locationPoint = item.locationPoint,
                    facilityType = item.facilityType,
                    hasDamage = item.hasDamage,
                    severity = item.severity,
                    suspectedCause = item.suspectedCause,
                    waterQuality = item.waterQuality,
                    pressureBar = item.pressureBar,
                    flowStatus = item.flowStatus,
                    pipeDiameter = item.pipeDiameter,
                    notes = item.notes,
                    latitude = item.latitude,
                    longitude = item.longitude,
                    photoLinks = emptyList(),
                    isOfflinePending = true
                )
            }
        facilityReports.clear()
        facilityReports.addAll((pendingFac + serverFacilityReports).sortedByDescending { it.createdAt.time })
    }

    val handleSessionExpired: (String) -> Unit = { msg ->
        token = null
        staff = null
        officeConfig = null
        serverRecords = emptyList()
        serverTasks = emptyList()
        serverFacilityReports = emptyList()
        leaderAttendanceSummary = null
        records.clear()
        tasks.clear()
        assignees.clear()
        facilityReports.clear()
        warningLetters.clear()
        performance = null
        attendanceTargetType = null
        tabIndex = 0
        loginError = msg
    }

    val showToast: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    val refreshAttendance: suspend (String) -> Unit = { activeToken ->
        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
            serverRecords = offlineStore.loadAttendanceCache()
            rebuildMergedLists(staff?.id.orEmpty())
        } else {
            loadingAttendance = true
            try {
                val attRows = sheetsApi.getAttendance(activeToken)
                serverRecords = attRows
                offlineStore.saveAttendanceCache(attRows)
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
                serverRecords = offlineStore.loadAttendanceCache()
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: Exception) {
                showToast(e.message ?: "Gagal memuat riwayat absensi.")
            } finally {
                loadingAttendance = false
            }
        }
    }

    val refreshTasks: suspend (String, Boolean) -> Unit = { activeToken, isLeader ->
        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
            serverTasks = offlineStore.loadTasksCache()
            rebuildMergedLists(staff?.id.orEmpty())
        } else {
            loadingTasks = true
            try {
                val dir = sheetsApi.listTasks(activeToken, isLeader)
                serverTasks = dir.tasks
                offlineStore.saveTasksCache(dir.tasks)
                assignees.clear()
                assignees.addAll(dir.staff)
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
                serverTasks = offlineStore.loadTasksCache()
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: Exception) {
                showToast(e.message ?: "Gagal memuat daftar tugas.")
            } finally {
                loadingTasks = false
            }
        }
    }

    val refreshFacilityReports: suspend (String) -> Unit = { activeToken ->
        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
            serverFacilityReports = offlineStore.loadFacilityReportsCache()
            rebuildMergedLists(staff?.id.orEmpty())
        } else {
            loadingFacilityReports = true
            try {
                val rows = sheetsApi.listFacilityReports(activeToken)
                serverFacilityReports = rows
                offlineStore.saveFacilityReportsCache(rows)
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
                serverFacilityReports = offlineStore.loadFacilityReportsCache()
                rebuildMergedLists(staff?.id.orEmpty())
            } catch (e: Exception) {
                showToast(e.message ?: "Gagal memuat laporan sarana.")
            } finally {
                loadingFacilityReports = false
            }
        }
    }

    val refreshPerformance: suspend (String, String) -> Unit = { activeToken, period ->
        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
            performanceError = "Mode offline aktif. Ringkasan kinerja dimuat saat terhubung internet."
        } else {
            loadingPerformance = true
            performanceError = null
            try {
                performance = sheetsApi.getMyPerformance(activeToken, period)
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
                performanceError = "Koneksi terputus saat memuat kinerja."
            } catch (e: Exception) {
                performance = null
                performanceError = e.message ?: "Gagal memuat kinerja."
            } finally {
                loadingPerformance = false
            }
        }
    }

    val refreshWarningLetters: suspend (String) -> Unit = { activeToken ->
        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
            warningLetters.clear()
            warningLetters.addAll(offlineStore.loadWarningLettersCache())
        } else {
            loadingWarnings = true
            try {
                val remote = sheetsApi.listWarningLetters(activeToken)
                if (remote != null) {
                    listSpSupported = true
                    warningLetters.clear()
                    warningLetters.addAll(remote)
                    offlineStore.saveWarningLettersCache(remote)
                } else {
                    listSpSupported = false
                    warningLetters.clear()
                    warningLetters.addAll(offlineStore.loadWarningLettersCache())
                }
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
                warningLetters.clear()
                warningLetters.addAll(offlineStore.loadWarningLettersCache())
            } catch (_: Exception) {
                warningLetters.clear()
                warningLetters.addAll(offlineStore.loadWarningLettersCache())
            } finally {
                loadingWarnings = false
            }
        }
    }

    val refreshLeaderAttendance: suspend (String) -> Unit = { activeToken ->
        if (activeToken != OfflineSyncStore.OFFLINE_TOKEN && networkMonitor.refresh()) {
            loadingLeaderAttendance = true
            try {
                leaderAttendanceSummary = sheetsApi.listAllAttendanceForLeader(activeToken)
            } catch (e: SessionExpiredException) {
                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
            } catch (_: NetworkUnavailableException) {
            } catch (e: Exception) {
                showToast(e.message ?: "Gagal memuat pantauan absensi pimpinan.")
            } finally {
                loadingLeaderAttendance = false
            }
        }
    }

    val syncOfflineQueue: suspend (String, Boolean) -> Unit = { activeToken, notifyIfIdle ->
        val activeStaffId = staff?.id.orEmpty()
        if (activeStaffId.isNotBlank() && !syncingOfflineQueue) {
            if (activeToken == OfflineSyncStore.OFFLINE_TOKEN) {
                if (networkMonitor.refresh()) {
                    handleSessionExpired("Internet terhubung! Masukkan PIN Anda untuk mengirim $pendingSyncCount data offline ke server.")
                } else if (notifyIfIdle) {
                    showToast("Belum ada sinyal internet. $pendingSyncCount data aman di antrean offline.")
                }
            } else if (!networkMonitor.refresh()) {
                if (notifyIfIdle) {
                    showToast("Belum ada sinyal internet. Data tetap tersimpan di perangkat.")
                }
            } else {
                val cleanId = activeStaffId.trim().lowercase(Locale.US)
                val attItems = offlineStore.getAttendanceQueue().filter { it.staffId.trim().lowercase(Locale.US) == cleanId }
                val taskItems = offlineStore.getTaskQueue().filter { it.staffId.trim().lowercase(Locale.US) == cleanId }
                val facItems = offlineStore.getFacilityQueue().filter { it.staffId.trim().lowercase(Locale.US) == cleanId }
                val total = attItems.size + taskItems.size + facItems.size

                if (total == 0) {
                    if (notifyIfIdle) showToast("Semua data sudah tersinkron dengan server.")
                } else {
                    syncingOfflineQueue = true
                    var synced = 0
                    var abortedByAuthOrNetwork = false
                    try {
                        for (item in attItems) {
                            if (abortedByAuthOrNetwork) break
                            try {
                                val photos = withContext(Dispatchers.IO) {
                                    offlineStore.loadPhotoAttachments(item.photoFilePaths, "att_${item.staffId}")
                                }
                                sheetsApi.saveAttendanceWithOptionalPhotos(
                                    token = activeToken,
                                    submission = PendingAttendanceSubmission(
                                        type = item.type,
                                        session = item.session,
                                        latitude = item.latitude,
                                        longitude = item.longitude,
                                        accuracy = item.accuracy,
                                        photos = photos
                                    ),
                                    recordedAtMs = item.recordedAtMs,
                                    onStatus = {}
                                )
                                offlineStore.removeAttendance(item.localId)
                                offlineQueueRevision++
                                synced++
                            } catch (e: SessionExpiredException) {
                                abortedByAuthOrNetwork = true
                                handleSessionExpired(e.message ?: "Sesi berakhir. Masuk ulang untuk melanjutkan sinkronisasi.")
                            } catch (e: NetworkUnavailableException) {
                                abortedByAuthOrNetwork = true
                                offlineStore.updateAttendanceError(item.localId, e.message)
                            } catch (e: Exception) {
                                offlineStore.updateAttendanceError(item.localId, e.message)
                            }
                        }

                        for (item in taskItems) {
                            if (abortedByAuthOrNetwork) break
                            try {
                                sheetsApi.completeTask(activeToken, item.taskId, item.reportText)
                                offlineStore.removeTaskCompletion(item.localId)
                                offlineQueueRevision++
                                synced++
                            } catch (e: SessionExpiredException) {
                                abortedByAuthOrNetwork = true
                                handleSessionExpired(e.message ?: "Sesi berakhir. Masuk ulang untuk melanjutkan sinkronisasi.")
                            } catch (e: NetworkUnavailableException) {
                                abortedByAuthOrNetwork = true
                                offlineStore.updateTaskCompletionError(item.localId, e.message)
                            } catch (e: Exception) {
                                offlineStore.updateTaskCompletionError(item.localId, e.message)
                            }
                        }

                        for (item in facItems) {
                            if (abortedByAuthOrNetwork) break
                            try {
                                val photos = withContext(Dispatchers.IO) {
                                    offlineStore.loadPhotoAttachments(item.photoFilePaths, "fac_${item.staffId}")
                                }
                                sheetsApi.saveFacilityReport(
                                    token = activeToken,
                                    taskId = item.taskId,
                                    locationPoint = item.locationPoint,
                                    facilityType = item.facilityType,
                                    hasDamage = item.hasDamage,
                                    severity = item.severity,
                                    suspectedCause = item.suspectedCause,
                                    waterQuality = item.waterQuality,
                                    pressureBar = item.pressureBar,
                                    flowStatus = item.flowStatus,
                                    pipeDiameter = item.pipeDiameter,
                                    notes = item.notes,
                                    latitude = item.latitude,
                                    longitude = item.longitude,
                                    photos = photos,
                                    recordedAtMs = item.recordedAtMs
                                )
                                offlineStore.removeFacilityReport(item.localId)
                                offlineQueueRevision++
                                synced++
                            } catch (e: SessionExpiredException) {
                                abortedByAuthOrNetwork = true
                                handleSessionExpired(e.message ?: "Sesi berakhir. Masuk ulang untuk melanjutkan sinkronisasi.")
                            } catch (e: NetworkUnavailableException) {
                                abortedByAuthOrNetwork = true
                                offlineStore.updateFacilityReportError(item.localId, e.message)
                            } catch (e: Exception) {
                                offlineStore.updateFacilityReportError(item.localId, e.message)
                            }
                        }

                        if (!abortedByAuthOrNetwork && synced > 0) {
                            refreshAttendance(activeToken)
                            refreshTasks(activeToken, staff?.isLeader == true)
                            refreshFacilityReports(activeToken)
                            showToast("$synced data offline berhasil dikirim ke server.")
                        } else if (!abortedByAuthOrNetwork && notifyIfIdle && synced == 0) {
                            showToast("Sebagian antrean gagal dikirim. Periksa detail atau coba lagi nanti.")
                        }
                    } finally {
                        syncingOfflineQueue = false
                    }
                }
            }
        }
    }

    LaunchedEffect(isOnline, token, pendingSyncCount) {
        val activeToken = token
        if (isOnline && activeToken != null && activeToken != OfflineSyncStore.OFFLINE_TOKEN && pendingSyncCount > 0) {
            syncOfflineQueue(activeToken, false)
        }
    }

    val performLogout: () -> Unit = {
        val currentToken = token
        coroutineScope.launch {
            if (currentToken != null && currentToken != OfflineSyncStore.OFFLINE_TOKEN) {
                sheetsApi.logout(currentToken)
            }
            token = null
            staff = null
            officeConfig = null
            serverRecords = emptyList()
            serverTasks = emptyList()
            serverFacilityReports = emptyList()
            leaderAttendanceSummary = null
            records.clear()
            tasks.clear()
            assignees.clear()
            facilityReports.clear()
            warningLetters.clear()
            performance = null
            performanceError = null
            attendanceTargetType = null
            showInfoDialog = false
            showBannerManager = false
            tabIndex = 0
            offlineStore.clearCachedSession()
        }
    }

    LaunchedEffect(lockoutUntilMs) {
        if (lockoutUntilMs > 0L) {
            while (true) {
                val remainingMs = lockoutUntilMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    cooldownSeconds = 0
                    lockoutUntilMs = 0L
                    failedLoginAttempts = 0
                    break
                }
                cooldownSeconds = ((remainingMs + 999L) / 1000L).toInt()
                delay(500L)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (token != null) {
                        pausedAtMs = System.currentTimeMillis()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    val pausedAt = pausedAtMs
                    if (token != null && token != OfflineSyncStore.OFFLINE_TOKEN && pausedAt > 0L) {
                        val elapsed = System.currentTimeMillis() - pausedAt
                        if (elapsed >= 15 * 60 * 1000L && networkMonitor.refresh()) {
                            handleSessionExpired("Sesi dikunci otomatis setelah 15 menit tidak aktif demi keamanan.")
                        }
                    }
                    pausedAtMs = 0L
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val enterOfflineSession: (String, String) -> Boolean = { staffId, pin ->
        val offlineSession = offlineStore.verifyOfflineLogin(staffId, pin)
        if (offlineSession != null) {
            failedLoginAttempts = 0
            lockoutUntilMs = 0L
            cooldownSeconds = 0
            mediaStore.saveLastStaffId(staffId)
            lastStaffId = staffId

            token = offlineSession.token
            officeConfig = offlineSession.officeConfig
            staff = mediaStore.loadStaffWithOverrides(offlineSession.staff)
            banners = mediaStore.loadBanners()

            serverRecords = offlineStore.loadAttendanceCache()
            serverTasks = offlineStore.loadTasksCache()
            serverFacilityReports = offlineStore.loadFacilityReportsCache()
            warningLetters.clear()
            warningLetters.addAll(offlineStore.loadWarningLettersCache())
            rebuildMergedLists(offlineSession.staff.id)
            showToast("Masuk Mode Offline. Absensi & laporan tersimpan aman hingga sinyal tersedia.")
            true
        } else {
            false
        }
    }

    val loginAction: (String, String) -> Unit = { staffId, pin ->
        if (cooldownSeconds <= 0) {
            loggingIn = true
            loginError = null
            coroutineScope.launch {
                try {
                    if (!networkMonitor.refresh()) {
                        if (!enterOfflineSession(staffId, pin)) {
                            failedLoginAttempts += 1
                            if (failedLoginAttempts >= 5) {
                                lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                cooldownSeconds = 30
                                loginError = "Terlalu banyak percobaan masuk gagal. Tunggu 30 detik sebelum mencoba lagi."
                            } else {
                                loginError = "Tidak ada koneksi internet dan kombinasi ID/PIN offline tidak cocok atau belum tersimpan."
                            }
                        }
                        return@launch
                    }

                    val session = sheetsApi.login(staffId, pin)
                    failedLoginAttempts = 0
                    lockoutUntilMs = 0L
                    cooldownSeconds = 0
                    mediaStore.saveLastStaffId(staffId)
                    lastStaffId = staffId

                    token = session.token
                    officeConfig = session.officeConfig
                    var loadedStaff = mediaStore.loadStaffWithOverrides(session.staff)
                    staff = loadedStaff
                    banners = mediaStore.loadBanners()
                    offlineStore.saveVerifiedOfflineSession(loadedStaff, session.officeConfig, pin)

                    if (!loadedStaff.profilePhotoId.isNullOrBlank()) {
                        launch {
                            runCatching {
                                val bytes = sheetsApi.getProfilePhoto(session.token)
                                if (bytes != null && bytes.isNotEmpty()) {
                                    val updated = mediaStore.saveProfilePhotoBytes(loadedStaff, bytes)
                                    if (updated != null) {
                                        loadedStaff = updated
                                        staff = updated
                                    }
                                }
                            }
                        }
                    }

                    launch { refreshAttendance(session.token) }
                    launch { refreshTasks(session.token, loadedStaff.isLeader) }
                    launch { refreshFacilityReports(session.token) }
                    launch { refreshPerformance(session.token, performancePeriod) }
                    launch { refreshWarningLetters(session.token) }
                    if (loadedStaff.isLeader) {
                        launch { refreshLeaderAttendance(session.token) }
                    }
                } catch (_: NetworkUnavailableException) {
                    if (!enterOfflineSession(staffId, pin)) {
                        failedLoginAttempts += 1
                        if (failedLoginAttempts >= 5) {
                            lockoutUntilMs = System.currentTimeMillis() + 30_000L
                            cooldownSeconds = 30
                            loginError = "Terlalu banyak percobaan masuk gagal. Tunggu 30 detik sebelum mencoba lagi."
                        } else {
                            loginError = "Server tidak terjangkau (offline) dan kombinasi ID/PIN offline tidak cocok atau belum tersimpan."
                        }
                    }
                } catch (e: Exception) {
                    failedLoginAttempts += 1
                    if (failedLoginAttempts >= 5) {
                        lockoutUntilMs = System.currentTimeMillis() + 30_000L
                        cooldownSeconds = 30
                        loginError = "Terlalu banyak percobaan masuk gagal. Tunggu 30 detik sebelum mencoba lagi."
                    } else {
                        loginError = e.message ?: "Gagal masuk ke server."
                    }
                } finally {
                    loggingIn = false
                }
            }
        }
    }

    if (staff == null) {
        StaffLoginScreen(
            initialStaffId = lastStaffId,
            loading = loggingIn,
            cooldownSeconds = cooldownSeconds,
            isRootedWarning = isRootedWarning,
            securityWarningMessage = securityStatus.summaryMessage(),
            serverError = loginError,
            onClearError = { loginError = null },
            onLogin = loginAction
        )
        return
    }

    if (attendanceTargetType != null) {
        BackHandler(enabled = !submittingAttendance) {
            attendanceSubmitError = null
            attendanceTargetType = null
        }
        AttendanceScreen(
            type = attendanceTargetType!!,
            officeConfig = officeConfig,
            mediaStore = mediaStore,
            isSubmitting = submittingAttendance,
            isOnline = isOnline,
            submitStatusText = attendanceSubmitStatus,
            submitError = attendanceSubmitError,
            onBack = {
                attendanceSubmitError = null
                attendanceTargetType = null
            },
            onSubmit = { submission ->
                val activeToken = token ?: return@AttendanceScreen
                val currentStaff = staff ?: return@AttendanceScreen
                submittingAttendance = true
                attendanceSubmitError = null
                coroutineScope.launch {
                    try {
                        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
                            withContext(Dispatchers.IO) {
                                offlineStore.enqueueAttendance(currentStaff, submission)
                            }
                            offlineQueueRevision++
                            rebuildMergedLists(currentStaff.id)
                            attendanceTargetType = null
                            attendanceSubmitStatus = null
                            showToast("Mode Offline: presensi disimpan di perangkat & siap dikirim saat sinyal kembali.")
                            return@launch
                        }

                        sheetsApi.saveAttendanceWithOptionalPhotos(
                            token = activeToken,
                            submission = submission,
                            onStatus = { status -> attendanceSubmitStatus = status }
                        )
                        attendanceTargetType = null
                        attendanceSubmitStatus = null
                        refreshAttendance(activeToken)
                        showToast("Presensi berhasil tercatat di Google Sheets.")
                    } catch (e: SessionExpiredException) {
                        handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
                    } catch (e: NetworkUnavailableException) {
                        withContext(Dispatchers.IO) {
                            offlineStore.enqueueAttendance(currentStaff, submission, lastError = e.message)
                        }
                        offlineQueueRevision++
                        rebuildMergedLists(currentStaff.id)
                        attendanceTargetType = null
                        attendanceSubmitStatus = null
                        showToast("Sinyal terputus: presensi diamankan di antrean offline.")
                    } catch (e: Exception) {
                        attendanceSubmitError = e.message ?: "Gagal menyimpan presensi."
                    } finally {
                        submittingAttendance = false
                        attendanceSubmitStatus = null
                    }
                }
            }
        )
        return
    }

    val isCurrentLeader = staff?.isLeader == true
    val drawerItems = remember(isCurrentLeader) {
        listOf(
            DrawerNavItem(0, "Beranda", "Ringkasan & presensi cepat", Icons.Rounded.Home, PrimaryBlue, "drawer_home"),
            DrawerNavItem(1, "Tugas", "Penugasan operasional", Icons.Rounded.Assignment, Color(0xFFD97706), "drawer_tasks"),
            DrawerNavItem(6, "Laporan Sarana", "Kerusakan & air bersih", Icons.Rounded.Plumbing, Color(0xFFE11D48), "drawer_facility_reports"),
            DrawerNavItem(
                7,
                if (isCurrentLeader) "Pimpinan & SP" else "Surat Peringatan",
                if (isCurrentLeader) "Pantauan absensi & terbitkan SP" else "Catatan pembinaan & SP",
                if (isCurrentLeader) Icons.Rounded.Gavel else Icons.Rounded.WarningAmber,
                Color(0xFFB91C1C),
                "drawer_warning_letters"
            ),
            DrawerNavItem(2, "Kinerja", "Skor & pencapaian", Icons.Rounded.Insights, Color(0xFF7C3AED), "drawer_performance"),
            DrawerNavItem(3, "Riwayat", "Catatan absensi harian", Icons.Rounded.History, AccentCyan, "drawer_history"),
            DrawerNavItem(4, "Profil", "Data & foto pegawai", Icons.Rounded.Person, EmeraldGreen, "drawer_profile"),
            DrawerNavItem(5, "Pengaturan", "Banner, profil & akun", Icons.Rounded.Settings, Color(0xFF3B82F6), "drawer_settings")
        )
    }

    val openDrawer: () -> Unit = {
        coroutineScope.launch { drawerState.open() }
    }

    BackHandler(enabled = drawerState.isOpen || tabIndex != 0) {
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        } else {
            tabIndex = 0
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.White,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(HeaderGradientStart, HeaderGradientMid, HeaderGradientEnd)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    tabIndex = 4
                                    coroutineScope.launch { drawerState.close() }
                                }
                        ) {
                            StaffAvatar(
                                photoPath = staff!!.profilePhotoPath,
                                size = 56.dp,
                                iconSize = 32.dp,
                                backgroundColor = Color.White.copy(alpha = 0.22f),
                                iconTint = Color.White,
                                modifier = Modifier.border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = staff!!.name,
                                    style = TextStyle(
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    maxLines = 2
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = staff!!.unit,
                                    style = TextStyle(
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 12.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "ID: ${staff!!.id}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldGreen
                            ) {
                                Text(
                                    text = staff!!.role,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MENU UTAMA",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = TextStyle(
                            color = MutedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    )

                    drawerItems.forEach { item ->
                        val selected = tabIndex == item.index
                        val bgColor = if (selected) item.color.copy(alpha = 0.14f) else Color.Transparent
                        val borderColor = if (selected) item.color.copy(alpha = 0.35f) else Color.Transparent

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(bgColor)
                                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                                .clickable {
                                    tabIndex = item.index
                                    coroutineScope.launch { drawerState.close() }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag(item.testTag),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(
                                        color = item.color.copy(alpha = if (selected) 0.22f else 0.12f),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = item.color,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = TextStyle(
                                        color = if (selected) item.color else DarkNavy,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = item.subtitle,
                                    style = TextStyle(
                                        color = MutedText,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(item.color, CircleShape)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderLine, modifier = Modifier.padding(horizontal = 16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFFEF2F2))
                        .clickable {
                            coroutineScope.launch {
                                drawerState.close()
                                performLogout()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("drawer_logout"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Logout,
                        contentDescription = "Keluar dari Akun",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Keluar dari Akun",
                        style = TextStyle(
                            color = Color(0xFFDC2626),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val currentStaff = staff!!
            val hasFieldTask = remember(tasks.toList(), currentStaff.id, currentStaff.name) {
                currentStaff.hasActiveTaskIn(tasks)
            }
            val knownPoints = remember(facilityReports.toList()) {
                facilityReports.map { it.locationPoint.trim() }.filter { it.isNotBlank() }.distinct().take(12)
            }
            val myWarningCount = remember(warningLetters.toList(), currentStaff.id, currentStaff.name, currentStaff.isLeader) {
                if (currentStaff.isLeader) {
                    warningLetters.size
                } else {
                    warningLetters.count { w ->
                        (currentStaff.id.isNotBlank() && w.staffId.equals(currentStaff.id, ignoreCase = true)) ||
                            (currentStaff.name.isNotBlank() && w.staffName.equals(currentStaff.name, ignoreCase = true))
                    }
                }
            }
            when (tabIndex) {
                0 -> HomeScreen(
                    records = records,
                    staff = currentStaff,
                    officeConfig = officeConfig,
                    canFieldAttendance = hasFieldTask,
                    tasksLoading = loadingTasks,
                    banners = banners,
                    performance = performance,
                    warningLettersCount = myWarningCount,
                    leaderAttendance = leaderAttendanceSummary,
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = syncingOfflineQueue,
                    onOfficeTap = {
                        attendanceSubmitError = null
                        attendanceTargetType = AttendanceType.office
                    },
                    onFieldTap = {
                        if (hasFieldTask) {
                            attendanceSubmitError = null
                            attendanceTargetType = AttendanceType.field
                        } else {
                            showToast("Absen Lapangan hanya aktif bagi staf yang tercantum pada sheet Tugas.")
                        }
                    },
                    onNavigateTab = { targetIndex -> tabIndex = targetIndex },
                    onOpenMenu = openDrawer,
                    onManageBanners = { showBannerManager = true },
                    onRefresh = {
                        val activeToken = token ?: return@HomeScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            syncOfflineQueue(activeToken, false)
                            refreshAttendance(activeToken)
                            refreshTasks(activeToken, isLeader)
                            refreshFacilityReports(activeToken)
                            refreshPerformance(activeToken, performancePeriod)
                            refreshWarningLetters(activeToken)
                            if (isLeader) {
                                refreshLeaderAttendance(activeToken)
                            }
                            if (networkMonitor.refresh() && activeToken != OfflineSyncStore.OFFLINE_TOKEN) {
                                showToast("Data disinkronkan dengan Google Sheets.")
                            }
                        }
                    },
                    onSyncClick = {
                        val activeToken = token ?: return@HomeScreen
                        coroutineScope.launch {
                            syncOfflineQueue(activeToken, true)
                        }
                    },
                    onInfoTap = { showInfoDialog = true }
                )
                1 -> TasksScreen(
                    staff = staff!!,
                    tasks = tasks,
                    assignees = assignees,
                    isLoading = loadingTasks,
                    isOnline = isOnline,
                    knownLocationPoints = knownPoints,
                    onOpenMenu = openDrawer,
                    onRefresh = {
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch { refreshTasks(activeToken, isLeader) }
                    },
                    onCreateTask = { sId, title, desc, due ->
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            loadingTasks = true
                            try {
                                sheetsApi.createTask(activeToken, sId, title, desc, due)
                                refreshTasks(activeToken, isLeader)
                                showToast("Tugas baru berhasil didelegasikan.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal membuat tugas.")
                            } finally {
                                loadingTasks = false
                            }
                        }
                    },
                    onAcceptTask = { task ->
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            loadingTasks = true
                            try {
                                sheetsApi.acceptTask(activeToken, task.id)
                                refreshTasks(activeToken, isLeader)
                                showToast("Tugas diterima.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal menerima tugas.")
                            } finally {
                                loadingTasks = false
                            }
                        }
                    },
                    onCompleteTask = { task, report ->
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueTaskCompletion(currentStaff.id, task.id, task.title, report)
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Mode Offline: laporan tugas disimpan di perangkat.")
                                return@launch
                            }
                            loadingTasks = true
                            try {
                                sheetsApi.completeTask(activeToken, task.id, report)
                                refreshTasks(activeToken, isLeader)
                                showToast("Laporan pelaksanaan tugas terkirim.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: NetworkUnavailableException) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueTaskCompletion(currentStaff.id, task.id, task.title, report, e.message)
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Sinyal terputus: laporan tugas masuk antrean offline.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal mengirim laporan.")
                            } finally {
                                loadingTasks = false
                            }
                        }
                    },
                    onCompleteWithFacilityDamage = { task, report, locPoint, facType, hasDmg, sev, cause, quality, press, flow, pipe ->
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueTaskCompletion(currentStaff.id, task.id, task.title, report)
                                    offlineStore.enqueueFacilityReport(
                                        staff = currentStaff,
                                        taskId = task.id,
                                        locationPoint = locPoint,
                                        facilityType = facType,
                                        hasDamage = hasDmg,
                                        severity = sev,
                                        suspectedCause = cause,
                                        waterQuality = quality,
                                        pressureBar = press,
                                        flowStatus = flow,
                                        pipeDiameter = pipe,
                                        notes = report,
                                        latitude = null,
                                        longitude = null,
                                        photos = emptyList()
                                    )
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Mode Offline: laporan tugas & sarana disimpan di perangkat.")
                                return@launch
                            }
                            loadingTasks = true
                            try {
                                sheetsApi.completeTask(activeToken, task.id, report)
                                try {
                                    sheetsApi.saveFacilityReport(
                                        token = activeToken,
                                        taskId = task.id,
                                        locationPoint = locPoint,
                                        facilityType = facType,
                                        hasDamage = hasDmg,
                                        severity = sev,
                                        suspectedCause = cause,
                                        waterQuality = quality,
                                        pressureBar = press,
                                        flowStatus = flow,
                                        pipeDiameter = pipe,
                                        notes = report,
                                        latitude = null,
                                        longitude = null,
                                        photos = emptyList()
                                    )
                                } catch (facErr: Exception) {
                                    withContext(Dispatchers.IO) {
                                        offlineStore.enqueueFacilityReport(
                                            staff = currentStaff,
                                            taskId = task.id,
                                            locationPoint = locPoint,
                                            facilityType = facType,
                                            hasDamage = hasDmg,
                                            severity = sev,
                                            suspectedCause = cause,
                                            waterQuality = quality,
                                            pressureBar = press,
                                            flowStatus = flow,
                                            pipeDiameter = pipe,
                                            notes = report,
                                            latitude = null,
                                            longitude = null,
                                            photos = emptyList(),
                                            lastError = facErr.message
                                        )
                                    }
                                    offlineQueueRevision++
                                }
                                refreshTasks(activeToken, isLeader)
                                refreshFacilityReports(activeToken)
                                showToast("Laporan tugas & data sarana berhasil dikirim.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: NetworkUnavailableException) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueTaskCompletion(currentStaff.id, task.id, task.title, report, e.message)
                                    offlineStore.enqueueFacilityReport(
                                        staff = currentStaff,
                                        taskId = task.id,
                                        locationPoint = locPoint,
                                        facilityType = facType,
                                        hasDamage = hasDmg,
                                        severity = sev,
                                        suspectedCause = cause,
                                        waterQuality = quality,
                                        pressureBar = press,
                                        flowStatus = flow,
                                        pipeDiameter = pipe,
                                        notes = report,
                                        latitude = null,
                                        longitude = null,
                                        photos = emptyList(),
                                        lastError = e.message
                                    )
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Sinyal terputus: laporan tugas & sarana masuk antrean offline.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal mengirim laporan.")
                            } finally {
                                loadingTasks = false
                            }
                        }
                    },
                    onVerifyTask = { task, note ->
                        val activeToken = token ?: return@TasksScreen
                        val isLeader = staff?.isLeader ?: false
                        coroutineScope.launch {
                            loadingTasks = true
                            try {
                                sheetsApi.verifyTask(activeToken, task.id, note)
                                refreshTasks(activeToken, isLeader)
                                showToast("Tugas berhasil diverifikasi.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal memverifikasi tugas.")
                            } finally {
                                loadingTasks = false
                            }
                        }
                    }
                )
                2 -> PerformanceScreen(
                    period = performancePeriod,
                    performance = performance,
                    error = performanceError,
                    isLoading = loadingPerformance,
                    warningCount = myWarningCount,
                    onOpenWarnings = { tabIndex = 7 },
                    onOpenMenu = openDrawer,
                    onChangePeriod = { nextPeriod ->
                        performancePeriod = nextPeriod
                        val activeToken = token ?: return@PerformanceScreen
                        coroutineScope.launch { refreshPerformance(activeToken, nextPeriod) }
                    },
                    onRefresh = {
                        val activeToken = token ?: return@PerformanceScreen
                        coroutineScope.launch { refreshPerformance(activeToken, performancePeriod) }
                    }
                )
                3 -> HistoryScreen(
                    records = records,
                    officeConfig = officeConfig,
                    isLoading = loadingAttendance,
                    onOpenMenu = openDrawer,
                    onRefresh = {
                        val activeToken = token ?: return@HistoryScreen
                        coroutineScope.launch { refreshAttendance(activeToken) }
                    }
                )
                4 -> ProfileScreen(
                    staff = staff!!,
                    isUploadingPhoto = uploadingProfilePhoto,
                    onOpenMenu = openDrawer,
                    onUpdateProfile = { name, unit, role ->
                        val updated = staff!!.copy(name = name, unit = unit, role = role)
                        staff = mediaStore.saveStaffProfile(updated)
                        showToast("Tampilan profil diperbarui.")
                    },
                    onPickPhoto = { uri ->
                        val activeToken = token ?: return@ProfileScreen
                        val currentStaffItem = staff ?: return@ProfileScreen
                        uploadingProfilePhoto = true
                        coroutineScope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    mediaStore.saveProfilePhotoFromUri(currentStaffItem, uri)
                                }
                                if (result == null) {
                                    showToast("Gagal memproses foto.")
                                } else {
                                    val (updatedStaff, compressedBytes) = result
                                    staff = updatedStaff
                                    val newPhotoId = sheetsApi.updateProfilePhoto(
                                        token = activeToken,
                                        name = "profil_${currentStaffItem.id}.jpg",
                                        mimeType = "image/jpeg",
                                        bytes = compressedBytes
                                    )
                                    if (newPhotoId != null) {
                                        staff = updatedStaff.copy(profilePhotoId = newPhotoId)
                                        showToast("Foto profil tersinkron ke Google Drive.")
                                    } else {
                                        showToast("Foto profil diperbarui di perangkat.")
                                    }
                                }
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Foto lokal tersimpan, gagal unggah ke Drive.")
                            } finally {
                                uploadingProfilePhoto = false
                            }
                        }
                    },
                    onRemovePhoto = {
                        staff = mediaStore.clearProfilePhoto(staff!!)
                    }
                )
                5 -> SettingsScreen(
                    onOpenMenu = openDrawer,
                    onEditProfile = { tabIndex = 4 },
                    onManageBanners = { showBannerManager = true },
                    onLogout = performLogout
                )
                6 -> FacilityReportScreen(
                    reports = facilityReports,
                    isOnline = isOnline,
                    isLoading = loadingFacilityReports,
                    mediaStore = mediaStore,
                    onOpenMenu = openDrawer,
                    onRefresh = {
                        val activeToken = token ?: return@FacilityReportScreen
                        coroutineScope.launch {
                            syncOfflineQueue(activeToken, false)
                            refreshFacilityReports(activeToken)
                        }
                    },
                    onSubmitReport = { tId, locPoint, facType, hasDmg, sev, cause, quality, press, flow, pipe, notes, lat, lng, photos ->
                        val activeToken = token ?: return@FacilityReportScreen
                        coroutineScope.launch {
                            if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueFacilityReport(
                                        staff = currentStaff,
                                        taskId = tId,
                                        locationPoint = locPoint,
                                        facilityType = facType,
                                        hasDamage = hasDmg,
                                        severity = sev,
                                        suspectedCause = cause,
                                        waterQuality = quality,
                                        pressureBar = press,
                                        flowStatus = flow,
                                        pipeDiameter = pipe,
                                        notes = notes,
                                        latitude = lat,
                                        longitude = lng,
                                        photos = photos
                                    )
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Mode Offline: laporan sarana disimpan di perangkat & siap kirim otomatis.")
                                return@launch
                            }
                            loadingFacilityReports = true
                            try {
                                sheetsApi.saveFacilityReport(
                                    token = activeToken,
                                    taskId = tId,
                                    locationPoint = locPoint,
                                    facilityType = facType,
                                    hasDamage = hasDmg,
                                    severity = sev,
                                    suspectedCause = cause,
                                    waterQuality = quality,
                                    pressureBar = press,
                                    flowStatus = flow,
                                    pipeDiameter = pipe,
                                    notes = notes,
                                    latitude = lat,
                                    longitude = lng,
                                    photos = photos
                                )
                                refreshFacilityReports(activeToken)
                                showToast("Laporan sarana berhasil dikirim ke server Admin.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
                            } catch (e: NetworkUnavailableException) {
                                withContext(Dispatchers.IO) {
                                    offlineStore.enqueueFacilityReport(
                                        staff = currentStaff,
                                        taskId = tId,
                                        locationPoint = locPoint,
                                        facilityType = facType,
                                        hasDamage = hasDmg,
                                        severity = sev,
                                        suspectedCause = cause,
                                        waterQuality = quality,
                                        pressureBar = press,
                                        flowStatus = flow,
                                        pipeDiameter = pipe,
                                        notes = notes,
                                        latitude = lat,
                                        longitude = lng,
                                        photos = photos,
                                        lastError = e.message
                                    )
                                }
                                offlineQueueRevision++
                                rebuildMergedLists(currentStaff.id)
                                showToast("Sinyal terputus: laporan sarana diamankan di antrean offline.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal mengirim laporan sarana.")
                            } finally {
                                loadingFacilityReports = false
                            }
                        }
                    }
                )
                7 -> WarningLetterScreen(
                    staff = currentStaff,
                    warnings = warningLetters,
                    assignees = assignees,
                    leaderAttendance = leaderAttendanceSummary,
                    performance = performance,
                    defaultPeriod = performancePeriod,
                    isLoadingWarnings = loadingWarnings,
                    isLoadingAttendance = loadingLeaderAttendance,
                    isSubmittingWarning = submittingWarning,
                    listSpSupported = listSpSupported,
                    onOpenMenu = openDrawer,
                    onRefresh = {
                        val activeToken = token ?: return@WarningLetterScreen
                        coroutineScope.launch {
                            refreshWarningLetters(activeToken)
                            if (currentStaff.isLeader) {
                                refreshTasks(activeToken, true)
                                refreshLeaderAttendance(activeToken)
                            }
                        }
                    },
                    onIssueWarning = { warning, onSuccess ->
                        val activeToken = token ?: return@WarningLetterScreen
                        if (activeToken == OfflineSyncStore.OFFLINE_TOKEN || !networkMonitor.refresh()) {
                            showToast("Penerbitan Surat Peringatan (SP) memerlukan koneksi internet.")
                            return@WarningLetterScreen
                        }
                        submittingWarning = true
                        coroutineScope.launch {
                            try {
                                val statusMsg = sheetsApi.sendWarningLetter(activeToken, warning)
                                val updatedCache = offlineStore.prependWarningLetterCache(warning)
                                warningLetters.clear()
                                warningLetters.addAll(updatedCache)
                                onSuccess()
                                showToast(statusMsg)
                                refreshWarningLetters(activeToken)
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
                            } catch (e: Exception) {
                                showToast(e.message ?: "Gagal menerbitkan Surat Peringatan.")
                            } finally {
                                submittingWarning = false
                            }
                        }
                    }
                )
            }

            if (!isOnline || pendingSyncCount > 0 || syncingOfflineQueue) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        syncingOfflineQueue -> Color(0xFFE0F2FE)
                        !isOnline -> Color(0xFFFEF3C7)
                        else -> Color(0xFFDCFCE7)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            syncingOfflineQueue -> PrimaryBlue.copy(alpha = 0.4f)
                            !isOnline -> Color(0xFFF59E0B)
                            else -> EmeraldGreen.copy(alpha = 0.5f)
                        }
                    ),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .testTag("offline_sync_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                syncingOfflineQueue -> Icons.Rounded.CloudSync
                                !isOnline -> Icons.Rounded.CloudOff
                                else -> Icons.Rounded.CloudUpload
                            },
                            contentDescription = null,
                            tint = when {
                                syncingOfflineQueue -> PrimaryBlue
                                !isOnline -> Color(0xFFB45309)
                                else -> Color(0xFF047857)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when {
                                syncingOfflineQueue -> "Mengirim data antrean offline ke server..."
                                !isOnline -> if (pendingSyncCount > 0) {
                                    "Mode Offline • $pendingSyncCount data menunggu sinyal"
                                } else {
                                    "Mode Offline • Data akan disimpan lokal dulu"
                                }
                                token == OfflineSyncStore.OFFLINE_TOKEN ->
                                    "Internet kembali • Ketuk Kirim untuk masuk & sinkron ($pendingSyncCount)"
                                else -> "$pendingSyncCount data offline siap dikirim ke server"
                            },
                            style = TextStyle(
                                color = DarkNavy,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (isOnline && pendingSyncCount > 0 && !syncingOfflineQueue) {
                            TextButton(
                                onClick = {
                                    val activeToken = token ?: return@TextButton
                                    coroutineScope.launch { syncOfflineQueue(activeToken, true) }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                            ) {
                                Text("Kirim", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            val showOfflineBanner = !isOnline || pendingSyncCount > 0 || syncingOfflineQueue
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = if (showOfflineBanner) 76.dp else 16.dp
                    )
            )
        }
    }

    if (showBannerManager) {
        BannerManagerBottomSheet(
            banners = banners,
            onDismiss = { showBannerManager = false },
            onPickSingleImage = { slotIndex, uri ->
                mediaStore.saveBannerImage(slotIndex, uri)
                banners = mediaStore.loadBanners()
            },
            onPickMultipleImages = { uris ->
                uris.take(LocalMediaStore.MAX_BANNERS).forEachIndexed { idx, uri ->
                    mediaStore.saveBannerImage(idx, uri)
                }
                banners = mediaStore.loadBanners()
            },
            onUpdateMeta = { slotIndex, title, subtitle, isActive ->
                banners = mediaStore.updateBannerMeta(slotIndex, title, subtitle, isActive)
            },
            onResetSlot = { slotIndex ->
                banners = mediaStore.resetBannerSlot(slotIndex)
            }
        )
    }

    if (showInfoDialog) {
        staff?.let { currentStaff ->
            val canField = remember(tasks.toList(), currentStaff.id, currentStaff.name) {
                currentStaff.hasActiveTaskIn(tasks)
            }
            val activeTasksCount = remember(tasks.toList()) {
                tasks.count { it.isActiveForFieldAttendance() }
            }
            SystemInfoGuideSheet(
                staff = currentStaff,
                officeConfig = officeConfig,
                canFieldAttendance = canField,
                activeTaskCount = activeTasksCount,
                performance = performance,
                onRefreshData = {
                    val activeToken = token ?: return@SystemInfoGuideSheet
                    val isLeader = currentStaff.isLeader
                    coroutineScope.launch {
                        refreshAttendance(activeToken)
                        refreshTasks(activeToken, isLeader)
                        refreshPerformance(activeToken, performancePeriod)
                        showToast("Data disinkronkan dengan Google Sheets.")
                    }
                },
                onDismiss = { showInfoDialog = false }
            )
        }
    }
}
