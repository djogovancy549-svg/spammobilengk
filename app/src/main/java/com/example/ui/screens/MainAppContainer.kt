package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import com.example.data.LocalMediaStore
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
    val isRootedWarning = remember { SecurityUtils.isDevicePotentiallyRooted() }
    var pausedAtMs by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    var loadingAttendance by remember { mutableStateOf(false) }
    var loadingTasks by remember { mutableStateOf(false) }
    var uploadingProfilePhoto by remember { mutableStateOf(false) }

    var submittingAttendance by remember { mutableStateOf(false) }
    var attendanceSubmitStatus by remember { mutableStateOf<String?>(null) }
    var attendanceSubmitError by remember { mutableStateOf<String?>(null) }

    var banners by remember { mutableStateOf(mediaStore.loadBanners()) }
    var showBannerManager by remember { mutableStateOf(false) }

    val records = remember { mutableStateListOf<AttendanceRecord>() }
    val tasks = remember { mutableStateListOf<StaffTask>() }
    val assignees = remember { mutableStateListOf<TaskAssignee>() }

    var tabIndex by remember { mutableIntStateOf(0) }
    var attendanceTargetType by remember { mutableStateOf<AttendanceType?>(null) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val handleSessionExpired: (String) -> Unit = { msg ->
        token = null
        staff = null
        officeConfig = null
        records.clear()
        tasks.clear()
        assignees.clear()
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
        loadingAttendance = true
        try {
            val attRows = sheetsApi.getAttendance(activeToken)
            records.clear()
            records.addAll(attRows)
        } catch (e: SessionExpiredException) {
            handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
        } catch (e: Exception) {
            showToast(e.message ?: "Gagal memuat riwayat absensi.")
        } finally {
            loadingAttendance = false
        }
    }

    val refreshTasks: suspend (String, Boolean) -> Unit = { activeToken, isLeader ->
        loadingTasks = true
        try {
            val dir = sheetsApi.listTasks(activeToken, isLeader)
            tasks.clear()
            tasks.addAll(dir.tasks)
            assignees.clear()
            assignees.addAll(dir.staff)
        } catch (e: SessionExpiredException) {
            handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
        } catch (e: Exception) {
            showToast(e.message ?: "Gagal memuat daftar tugas.")
        } finally {
            loadingTasks = false
        }
    }

    val refreshPerformance: suspend (String, String) -> Unit = { activeToken, period ->
        loadingPerformance = true
        performanceError = null
        try {
            performance = sheetsApi.getMyPerformance(activeToken, period)
        } catch (e: SessionExpiredException) {
            handleSessionExpired(e.message ?: "Sesi berakhir. Silakan masuk kembali.")
        } catch (e: Exception) {
            performance = null
            performanceError = e.message ?: "Gagal memuat kinerja."
        } finally {
            loadingPerformance = false
        }
    }

    val performLogout: () -> Unit = {
        val currentToken = token
        coroutineScope.launch {
            if (currentToken != null) {
                sheetsApi.logout(currentToken)
            }
            token = null
            staff = null
            officeConfig = null
            records.clear()
            tasks.clear()
            assignees.clear()
            performance = null
            performanceError = null
            attendanceTargetType = null
            tabIndex = 0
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
                    if (token != null && pausedAt > 0L) {
                        val elapsed = System.currentTimeMillis() - pausedAt
                        if (elapsed >= 15 * 60 * 1000L) {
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

    val loginAction: (String, String) -> Unit = { staffId, pin ->
        if (cooldownSeconds <= 0) {
            loggingIn = true
            loginError = null
            coroutineScope.launch {
                try {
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
                    launch { refreshPerformance(session.token, performancePeriod) }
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
            submitStatusText = attendanceSubmitStatus,
            submitError = attendanceSubmitError,
            onBack = {
                attendanceSubmitError = null
                attendanceTargetType = null
            },
            onSubmit = { submission ->
                val activeToken = token ?: return@AttendanceScreen
                submittingAttendance = true
                attendanceSubmitError = null
                coroutineScope.launch {
                    try {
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

    val drawerItems = remember {
        listOf(
            DrawerNavItem(0, "Beranda", "Ringkasan & presensi cepat", Icons.Rounded.Home, PrimaryBlue, "drawer_home"),
            DrawerNavItem(1, "Tugas", "Penugasan operasional", Icons.Rounded.Assignment, Color(0xFFD97706), "drawer_tasks"),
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
            when (tabIndex) {
                0 -> HomeScreen(
                    records = records,
                    staff = currentStaff,
                    officeConfig = officeConfig,
                    canFieldAttendance = hasFieldTask,
                    tasksLoading = loadingTasks,
                    banners = banners,
                    performance = performance,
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
                            refreshAttendance(activeToken)
                            refreshTasks(activeToken, isLeader)
                            refreshPerformance(activeToken, performancePeriod)
                            showToast("Data disinkronkan dengan Google Sheets.")
                        }
                    },
                    onInfoTap = { showInfoDialog = true }
                )
                1 -> TasksScreen(
                    staff = staff!!,
                    tasks = tasks,
                    assignees = assignees,
                    isLoading = loadingTasks,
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
                            loadingTasks = true
                            try {
                                sheetsApi.completeTask(activeToken, task.id, report)
                                refreshTasks(activeToken, isLeader)
                                showToast("Laporan pelaksanaan tugas terkirim.")
                            } catch (e: SessionExpiredException) {
                                handleSessionExpired(e.message ?: "Sesi berakhir.")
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
                        val currentStaff = staff ?: return@ProfileScreen
                        uploadingProfilePhoto = true
                        coroutineScope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    mediaStore.saveProfilePhotoFromUri(currentStaff, uri)
                                }
                                if (result == null) {
                                    showToast("Gagal memproses foto.")
                                } else {
                                    val (updatedStaff, compressedBytes) = result
                                    staff = updatedStaff
                                    val newPhotoId = sheetsApi.updateProfilePhoto(
                                        token = activeToken,
                                        name = "profil_${currentStaff.id}.jpg",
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
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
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
