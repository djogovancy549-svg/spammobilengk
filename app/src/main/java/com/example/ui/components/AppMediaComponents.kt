package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.BannerSlide
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun StaffAvatar(
    photoPath: String?,
    size: Dp,
    iconSize: Dp,
    backgroundColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    val file = remember(photoPath) {
        photoPath?.let { File(it) }?.takeIf { it.exists() }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = "Foto profil pegawai",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = "Foto profil pegawai",
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun DecorativeBannerSlider(
    banners: List<BannerSlide>,
    onManageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBanners = remember(banners) {
        banners.filter { it.isActive }.take(5)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Galeri & Info SPAM",
                style = TextStyle(color = DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
            TextButton(
                onClick = onManageClick,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("manage_banners_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Collections,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Atur Banner (${activeBanners.size}/5)",
                    style = TextStyle(color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        if (activeBanners.isEmpty()) {
            Card(
                onClick = onManageClick,
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .testTag("empty_banner_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Belum ada banner aktif. Ketuk untuk mengatur hingga 5 gambar.",
                        style = TextStyle(color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }
            return
        }

        val pagerState = rememberPagerState(pageCount = { activeBanners.size })

        // Auto-slide every 4 seconds when user is not swiping
        LaunchedEffect(activeBanners.size, pagerState.isScrollInProgress) {
            if (activeBanners.size > 1 && !pagerState.isScrollInProgress) {
                while (true) {
                    delay(4000L)
                    val nextPage = (pagerState.currentPage + 1) % activeBanners.size
                    pagerState.animateScrollToPage(nextPage)
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(174.dp)
                .testTag("banner_horizontal_pager")
        ) { page ->
            val slide = activeBanners[page]
            BannerSlideCard(
                slide = slide,
                pageNumber = page + 1,
                totalCount = activeBanners.size,
                onClick = onManageClick
            )
        }

        if (activeBanners.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(activeBanners.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 7.dp,
                        label = "dotWidth"
                    )
                    val color by animateColorAsState(
                        targetValue = if (isSelected) PrimaryBlue else BorderLine,
                        label = "dotColor"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerSlideCard(
    slide: BannerSlide,
    pageNumber: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    val customFile = remember(slide.customImagePath) {
        slide.customImagePath?.let { File(it) }?.takeIf { it.exists() }
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (customFile != null) {
                AsyncImage(
                    model = customFile,
                    contentDescription = slide.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = slide.defaultResId),
                    contentDescription = slide.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Bottom gradient scrim for readable caption
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.12f),
                                Color(0xFF0A192F).copy(alpha = 0.78f)
                            )
                        )
                    )
            )

            // Slide index badge
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.42f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = "$pageNumber / $totalCount",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }

            // Title & subtitle
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (slide.title.isNotBlank()) {
                    Text(
                        text = slide.title,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (slide.subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = slide.subtitle,
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BannerManagerBottomSheet(
    banners: List<BannerSlide>,
    onDismiss: () -> Unit,
    onPickSingleImage: (slotIndex: Int, uri: Uri) -> Unit,
    onPickMultipleImages: (uris: List<Uri>) -> Unit,
    onUpdateMeta: (slotIndex: Int, title: String, subtitle: String, isActive: Boolean) -> Unit,
    onResetSlot: (slotIndex: Int) -> Unit
) {
    var pendingSlotIndex by remember { mutableIntStateOf(0) }
    var editingSlide by remember { mutableStateOf<BannerSlide?>(null) }

    val singlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickSingleImage(pendingSlotIndex, uri)
        }
    }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMultipleImages(uris)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Atur Banner Penghias",
                        style = TextStyle(color = DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "Kelola hingga 5 gambar slide di beranda",
                        style = TextStyle(color = MutedText, fontSize = 12.sp)
                    )
                }
                FilledTonalButton(
                    onClick = {
                        multiPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("pick_multiple_banners_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pilih Sekaligus", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(max = 440.dp)
            ) {
                items(banners, key = { it.slotIndex }) { slide ->
                    BannerSlotEditorCard(
                        slide = slide,
                        onPickImage = {
                            pendingSlotIndex = slide.slotIndex
                            singlePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onEditText = { editingSlide = slide },
                        onToggleActive = { active ->
                            onUpdateMeta(slide.slotIndex, slide.title, slide.subtitle, active)
                        },
                        onReset = { onResetSlot(slide.slotIndex) }
                    )
                }
            }
        }
    }

    editingSlide?.let { target ->
        var title by remember(target) { mutableStateOf(target.title) }
        var subtitle by remember(target) { mutableStateOf(target.subtitle) }

        AlertDialog(
            onDismissRequest = { editingSlide = null },
            title = { Text("Ubah Keterangan Slide ${target.slotIndex + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul Banner") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Subjudul / Keterangan") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateMeta(target.slotIndex, title.trim(), subtitle.trim(), target.isActive)
                        editingSlide = null
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSlide = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun BannerSlotEditorCard(
    slide: BannerSlide,
    onPickImage: () -> Unit,
    onEditText: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    val customFile = remember(slide.customImagePath) {
        slide.customImagePath?.let { File(it) }?.takeIf { it.exists() }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 88.dp, height = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceBg)
                        .clickable(onClick = onPickImage)
                ) {
                    if (customFile != null) {
                        AsyncImage(
                            model = customFile,
                            contentDescription = "Banner ${slide.slotIndex + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = slide.defaultResId),
                            contentDescription = "Banner ${slide.slotIndex + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Slide ${slide.slotIndex + 1}${if (customFile != null) " • Kustom" else ""}",
                        style = TextStyle(color = PrimaryBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = slide.title.ifBlank { "Tanpa Judul" },
                        style = TextStyle(color = DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = slide.subtitle.ifBlank { "Ketuk untuk ubah teks" },
                        style = TextStyle(color = MutedText, fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = slide.isActive,
                    onCheckedChange = onToggleActive
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickImage,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ganti Gambar", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onEditText,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Ubah teks", modifier = Modifier.size(16.dp))
                }
                if (customFile != null) {
                    OutlinedButton(
                        onClick = onReset,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                        modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset gambar", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
