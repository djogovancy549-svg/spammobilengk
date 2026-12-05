package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun StaffLoginScreen(
    initialStaffId: String,
    loading: Boolean,
    cooldownSeconds: Int = 0,
    isRootedWarning: Boolean = false,
    securityWarningMessage: String? = null,
    serverError: String?,
    onClearError: () -> Unit,
    onLogin: (String, String) -> Unit
) {
    var staffId by remember(initialStaffId) { mutableStateOf(initialStaffId) }
    var pin by remember { mutableStateOf("") }
    var obscurePin by remember { mutableStateOf(true) }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayError = localError ?: serverError

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = SurfaceBg
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(HeaderGradientStart, HeaderGradientMid, HeaderGradientEnd)
                        ),
                        shape = RoundedCornerShape(bottomStart = 38.dp, bottomEnd = 38.dp)
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(36.dp))
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(26.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(26.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = "Logo BLUD SPAM Nagekeo",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "BLUD SPAM NAGEKEO",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Sistem Absensi & Penugasan Lapangan",
                    style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(26.dp)
                    ) {
                        Text(
                            text = "Masuk ke Akun",
                            style = TextStyle(
                                color = DarkNavy,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Masukkan ID Pegawai dan PIN terdaftar",
                            style = TextStyle(color = MutedText, fontSize = 13.sp)
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        val inputColors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = DarkNavy,
                            unfocusedTextColor = DarkNavy,
                            focusedLabelColor = PrimaryBlue,
                            unfocusedLabelColor = MutedText,
                            focusedBorderColor = PrimaryBlue,
                            unfocusedBorderColor = BorderLine,
                            focusedLeadingIconColor = PrimaryBlue,
                            unfocusedLeadingIconColor = MutedText,
                            focusedTrailingIconColor = PrimaryBlue,
                            unfocusedTrailingIconColor = MutedText,
                            cursorColor = PrimaryBlue,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )

                        OutlinedTextField(
                            value = staffId,
                            onValueChange = {
                                staffId = it
                                localError = null
                                onClearError()
                            },
                            label = { Text("ID Pegawai / NIP") },
                            leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
                            colors = inputColors,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_staff_id_input"),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = pin,
                            onValueChange = {
                                pin = it.filter { ch -> ch.isDigit() }
                                localError = null
                                onClearError()
                            },
                            label = { Text("PIN Keamanan (min 6 digit)") },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { obscurePin = !obscurePin }) {
                                    Icon(
                                        imageVector = if (obscurePin) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = "Tampilkan atau sembunyikan PIN"
                                    )
                                }
                            },
                            colors = inputColors,
                            visualTransformation = if (obscurePin) PasswordVisualTransformation() else VisualTransformation.None,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_pin_input"),
                            singleLine = true
                        )

                        val effectiveSecurityWarning = securityWarningMessage ?: if (isRootedWarning) {
                            "Peringatan keamanan: perangkat terdeteksi memiliki akses root. Pastikan hanya menginstal aplikasi resmi."
                        } else {
                            null
                        }
                        if (effectiveSecurityWarning != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFFFBEB),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = effectiveSecurityWarning,
                                    color = Color(0xFF92400E),
                                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (displayError != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF2F2),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = displayError,
                                    color = Color(0xFFB91C1C),
                                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = {
                                if (staffId.isBlank() || pin.length < 6) {
                                    localError = "ID Pegawai wajib diisi dan PIN minimal 6 digit angka."
                                } else {
                                    onLogin(staffId.trim(), pin.trim())
                                }
                            },
                            enabled = !loading && cooldownSeconds <= 0,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryBlue,
                                contentColor = Color.White,
                                disabledContainerColor = PrimaryBlue.copy(alpha = 0.6f),
                                disabledContentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("login_submit_button")
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Menghubungkan...",
                                    style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                )
                            } else if (cooldownSeconds > 0) {
                                Text(
                                    text = "Tunggu $cooldownSeconds detik",
                                    style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                )
                            } else {
                                Text(
                                    text = "Masuk Sekarang",
                                    style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = EmeraldGreen,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Terenkripsi AES-256 & HTTPS • Anti-Overlay Aktif",
                                style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            }
        }
    }
}
