package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.ReliableOutlinedTextField
import com.example.ui.components.ReliablePasswordField
import com.example.ui.components.isPhoneInputChar
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.AuthFlowStep
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.DeliveredOtpBanner

@Composable
fun AuthScreen(
    state: AuthUiState,
    themeMode: AppThemeMode,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetStep: (AuthFlowStep) -> Unit,
    onSendOtp: (phone: String, createUser: Boolean, nextStep: AuthFlowStep) -> Unit,
    onDismissOtpBanner: () -> Unit,
    onVerifyOtpForLogin: (phone: String, otp: String) -> Unit,
    onVerifyOtpForStep: (phone: String, otp: String, nextStep: AuthFlowStep) -> Unit,
    onLoginWithPassword: (phone: String, password: String) -> Unit,
    onSubmitNewPassword: (password: String, confirm: String, nextStep: AuthFlowStep?) -> Unit,
    onCompleteProfile: (fullName: String, username: String, bio: String, avatarUri: Uri?) -> Unit
) {
    val phoneState = rememberTextFieldState(initialText = state.pendingPhone.ifBlank { "+91" })
    val otpState = rememberTextFieldState()
    val passwordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()
    var fullName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf("Hey there! I am using Satyam-Chating.") }
    var selectedAvatarUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var loginTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Password, 1 = OTP
    var otpSentForLogin by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var pendingOtpAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val context = LocalContext.current

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedAvatarUri = uri }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingOtpAction?.invoke()
        pendingOtpAction = null
    }

    fun requestNotificationAndSend(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingOtpAction = action
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero Brand Banner with Theme & Settings Actions
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_auth_hero_1797289106679),
                        contentDescription = "Satyam-Chating decorative banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.step != AuthFlowStep.LOGIN && !state.needsProfileSetup) {
                            IconButton(
                                onClick = { onSetStep(AuthFlowStep.LOGIN) },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .testTag("auth_back_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to sign in",
                                    tint = Color.White
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .testTag("auth_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Switch light or dark theme",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .testTag("auth_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "App settings and privacy policy",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.satyam_chating_icon_1797289105916),
                            contentDescription = "Satyam-Chating logo",
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(22.dp))
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Transparent Mode Status Chip
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.isSupabaseConfigured) Icons.Default.VerifiedUser else Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (state.isSupabaseConfigured) {
                                    "Live Supabase Cloud SMS OTP & Sync Active"
                                } else {
                                    "On-Device OTP Mode: OTP drops right into your notification bar! Add Supabase Secrets anytime for live carrier SMS."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    state.errorMessage?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    state.infoMessage?.let { info ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = info,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    AnimatedContent(targetState = state.step, label = "auth_step_transition") { step ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                when (step) {
                                    AuthFlowStep.LOGIN -> {
                                        Text(
                                            text = "Welcome Back",
                                            style = MaterialTheme.typography.headlineSmall
                                        )
                                        TabRow(
                                            selectedTabIndex = loginTab,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                        ) {
                                            Tab(
                                                selected = loginTab == 0,
                                                onClick = { loginTab = 0 },
                                                text = { Text("Password") },
                                                modifier = Modifier.testTag("login_tab_password")
                                            )
                                            Tab(
                                                selected = loginTab == 1,
                                                onClick = { loginTab = 1 },
                                                text = { Text("Mobile OTP") },
                                                modifier = Modifier.testTag("login_tab_otp")
                                            )
                                        }

                                        ReliableOutlinedTextField(
                                            state = phoneState,
                                            label = { Text("Mobile Number (with country code)") },
                                            placeholder = { Text("+919876543210") },
                                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                            keyboardType = KeyboardType.Phone,
                                            allowedChar = ::isPhoneInputChar,
                                            maxLength = 18,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("login_phone_input")
                                        )

                                        if (loginTab == 0) {
                                            ReliablePasswordField(
                                                state = passwordState,
                                                visible = passwordVisible,
                                                label = { Text("Password") },
                                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                                trailingIcon = {
                                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                        Icon(
                                                            if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                            contentDescription = "Toggle password visibility"
                                                        )
                                                    }
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("login_password_input")
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(
                                                    onClick = { onSetStep(AuthFlowStep.FORGOT_PHONE) },
                                                    modifier = Modifier.testTag("forgot_password_button")
                                                ) {
                                                    Text("Forgot Password?")
                                                }
                                            }

                                            Button(
                                                onClick = {
                                                    onLoginWithPassword(
                                                        phoneState.text.toString(),
                                                        passwordState.text.toString()
                                                    )
                                                },
                                                enabled = !state.isLoading,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(52.dp)
                                                    .testTag("login_submit_button")
                                            ) {
                                                if (state.isLoading) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(20.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                } else {
                                                    Text("Sign In")
                                                }
                                            }
                                        } else {
                                            if (otpSentForLogin) {
                                                ReliableOutlinedTextField(
                                                    state = otpState,
                                                    label = { Text("6-Digit OTP") },
                                                    leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                                                    keyboardType = KeyboardType.Number,
                                                    allowedChar = Char::isDigit,
                                                    maxLength = 6,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("login_otp_input")
                                                )
                                                OtpTimerRow(state)
                                                Button(
                                                    onClick = {
                                                        onVerifyOtpForLogin(
                                                            phoneState.text.toString(),
                                                            otpState.text.toString()
                                                        )
                                                    },
                                                    enabled = !state.isLoading,
                                                    shape = RoundedCornerShape(16.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(52.dp)
                                                        .testTag("verify_login_otp_button")
                                                ) {
                                                    Text("Verify & Sign In")
                                                }
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    requestNotificationAndSend {
                                                        otpSentForLogin = true
                                                        otpState.clearText()
                                                        onSendOtp(phoneState.text.toString(), false, AuthFlowStep.LOGIN)
                                                    }
                                                },
                                                enabled = !state.isLoading && state.otpCooldownSeconds == 0,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("send_login_otp_button")
                                            ) {
                                                Text(
                                                    if (state.otpCooldownSeconds > 0) "Resend OTP in ${state.otpCooldownSeconds}s"
                                                    else if (otpSentForLogin) "Resend OTP"
                                                    else "Send Login OTP"
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                otpState.clearText()
                                                onSetStep(AuthFlowStep.REGISTER_PHONE)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("go_to_register_button")
                                        ) {
                                            Text("New to Satyam-Chating? Create Account")
                                        }
                                    }

                                    AuthFlowStep.REGISTER_PHONE -> {
                                        StepProgressBadge(stepIndex = 1, total = 4, title = "Step 1 of 4 • Verify Mobile")
                                        ReliableOutlinedTextField(
                                            state = phoneState,
                                            label = { Text("Mobile Number") },
                                            placeholder = { Text("+919876543210") },
                                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                            keyboardType = KeyboardType.Phone,
                                            allowedChar = ::isPhoneInputChar,
                                            maxLength = 18,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_phone_input")
                                        )
                                        Button(
                                            onClick = {
                                                requestNotificationAndSend {
                                                    otpState.clearText()
                                                    onSendOtp(phoneState.text.toString(), true, AuthFlowStep.REGISTER_OTP)
                                                }
                                            },
                                            enabled = !state.isLoading && state.otpCooldownSeconds == 0,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("register_send_otp_button")
                                        ) {
                                            Text("Send Verification OTP")
                                        }
                                    }

                                    AuthFlowStep.REGISTER_OTP -> {
                                        StepProgressBadge(stepIndex = 2, total = 4, title = "Step 2 of 4 • Enter OTP")
                                        Text(
                                            text = "Enter the 6-digit code delivered for ${state.pendingPhone}.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        ReliableOutlinedTextField(
                                            state = otpState,
                                            label = { Text("6-Digit OTP") },
                                            leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                                            keyboardType = KeyboardType.Number,
                                            allowedChar = Char::isDigit,
                                            maxLength = 6,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_otp_input")
                                        )
                                        OtpTimerRow(state)
                                        Button(
                                            onClick = {
                                                onVerifyOtpForStep(
                                                    state.pendingPhone,
                                                    otpState.text.toString(),
                                                    AuthFlowStep.REGISTER_PASSWORD
                                                )
                                            },
                                            enabled = !state.isLoading,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("register_verify_otp_button")
                                        ) {
                                            Text("Verify OTP")
                                        }
                                        TextButton(
                                            onClick = {
                                                requestNotificationAndSend {
                                                    otpState.clearText()
                                                    onSendOtp(state.pendingPhone, true, AuthFlowStep.REGISTER_OTP)
                                                }
                                            },
                                            enabled = state.otpCooldownSeconds == 0 && !state.isLoading,
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text(
                                                if (state.otpCooldownSeconds > 0) "Resend available in ${state.otpCooldownSeconds}s"
                                                else "Resend OTP"
                                            )
                                        }
                                    }

                                    AuthFlowStep.REGISTER_PASSWORD -> {
                                        StepProgressBadge(stepIndex = 3, total = 4, title = "Step 3 of 4 • Create Password")
                                        ReliablePasswordField(
                                            state = passwordState,
                                            visible = passwordVisible,
                                            label = { Text("Password (8–15 characters)") },
                                            maxLength = 15,
                                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { passwordVisible = !passwordVisible },
                                                    modifier = Modifier.testTag("register_password_visibility_toggle")
                                                ) {
                                                    Icon(
                                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_password_input")
                                        )
                                        ReliablePasswordField(
                                            state = confirmPasswordState,
                                            visible = confirmPasswordVisible,
                                            label = { Text("Confirm Password") },
                                            maxLength = 15,
                                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                                                    modifier = Modifier.testTag("register_confirm_password_visibility_toggle")
                                                ) {
                                                    Icon(
                                                        imageVector = if (confirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password"
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_confirm_password_input")
                                        )
                                        Button(
                                            onClick = {
                                                onSubmitNewPassword(
                                                    passwordState.text.toString(),
                                                    confirmPasswordState.text.toString(),
                                                    AuthFlowStep.REGISTER_PROFILE
                                                )
                                            },
                                            enabled = !state.isLoading,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("register_save_password_button")
                                        ) {
                                            Text("Continue to Profile")
                                        }
                                    }

                                    AuthFlowStep.REGISTER_PROFILE -> {
                                        StepProgressBadge(stepIndex = 4, total = 4, title = "Step 4 of 4 • Complete Profile")
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterHorizontally)
                                                .size(92.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer)
                                                .clickable {
                                                    avatarPicker.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                }
                                                .testTag("register_pick_avatar"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selectedAvatarUri != null) {
                                                AsyncImage(
                                                    model = selectedAvatarUri,
                                                    contentDescription = "Selected profile photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Icon(
                                                        Icons.Default.AddAPhoto,
                                                        contentDescription = "Add profile photo",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        "Optional",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = fullName,
                                            onValueChange = { fullName = it },
                                            label = { Text("Full Name") },
                                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_fullname_input")
                                        )
                                        OutlinedTextField(
                                            value = username,
                                            onValueChange = { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' } },
                                            label = { Text("Username (e.g. satyam_dev)") },
                                            prefix = { Text("@") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_username_input")
                                        )
                                        OutlinedTextField(
                                            value = bio,
                                            onValueChange = { if (it.length <= 200) bio = it },
                                            label = { Text("About / Bio") },
                                            maxLines = 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_bio_input")
                                        )
                                        Button(
                                            onClick = { onCompleteProfile(fullName, username, bio, selectedAvatarUri) },
                                            enabled = !state.isLoading,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("register_complete_button")
                                        ) {
                                            Text("Finish & Open Satyam-Chating")
                                        }
                                    }

                                    AuthFlowStep.FORGOT_PHONE -> {
                                        Text("Reset Password", style = MaterialTheme.typography.headlineSmall)
                                        Text(
                                            "Enter your registered mobile number to receive a recovery OTP.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        ReliableOutlinedTextField(
                                            state = phoneState,
                                            label = { Text("Registered Mobile Number") },
                                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                            keyboardType = KeyboardType.Phone,
                                            allowedChar = ::isPhoneInputChar,
                                            maxLength = 18,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                requestNotificationAndSend {
                                                    otpState.clearText()
                                                    onSendOtp(phoneState.text.toString(), false, AuthFlowStep.FORGOT_OTP)
                                                }
                                            },
                                            enabled = !state.isLoading && state.otpCooldownSeconds == 0,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                        ) {
                                            Text("Send Recovery OTP")
                                        }
                                    }

                                    AuthFlowStep.FORGOT_OTP -> {
                                        Text("Verify Recovery OTP", style = MaterialTheme.typography.headlineSmall)
                                        ReliableOutlinedTextField(
                                            state = otpState,
                                            label = { Text("6-Digit OTP") },
                                            leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                                            keyboardType = KeyboardType.Number,
                                            allowedChar = Char::isDigit,
                                            maxLength = 6,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OtpTimerRow(state)
                                        Button(
                                            onClick = {
                                                onVerifyOtpForStep(
                                                    state.pendingPhone,
                                                    otpState.text.toString(),
                                                    AuthFlowStep.FORGOT_NEW_PASSWORD
                                                )
                                            },
                                            enabled = !state.isLoading,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                        ) {
                                            Text("Verify Code")
                                        }
                                    }

                                    AuthFlowStep.FORGOT_NEW_PASSWORD -> {
                                        Text("Set New Password", style = MaterialTheme.typography.headlineSmall)
                                        ReliablePasswordField(
                                            state = passwordState,
                                            visible = passwordVisible,
                                            label = { Text("New Password (8–15 characters)") },
                                            maxLength = 15,
                                            trailingIcon = {
                                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                    Icon(
                                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (passwordVisible) "Hide new password" else "Show new password"
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        ReliablePasswordField(
                                            state = confirmPasswordState,
                                            visible = confirmPasswordVisible,
                                            label = { Text("Confirm New Password") },
                                            maxLength = 15,
                                            trailingIcon = {
                                                IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                                    Icon(
                                                        imageVector = if (confirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password"
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                onSubmitNewPassword(
                                                    passwordState.text.toString(),
                                                    confirmPasswordState.text.toString(),
                                                    null
                                                )
                                            },
                                            enabled = !state.isLoading,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                        ) {
                                            Text("Update Password & Sign In")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Passwords are cryptographically salted & hashed (PBKDF2 / Supabase Auth) and never stored in plain text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Animated Heads-Up SMS OTP Drop Banner at top of screen
            AnimatedVisibility(
                visible = state.deliveredOtpBanner != null,
                enter = slideInVertically(animationSpec = spring(dampingRatio = 0.72f)) { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .widthIn(max = 520.dp)
            ) {
                state.deliveredOtpBanner?.let { banner ->
                    HeadsUpOtpNotificationCard(
                        banner = banner,
                        onAutoFill = {
                            otpState.setTextAndPlaceCursorAtEnd(banner.code)
                            onDismissOtpBanner()
                        },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("OTP", banner.code))
                        },
                        onDismiss = onDismissOtpBanner
                    )
                }
            }
        }
    }
}

@Composable
private fun HeadsUpOtpNotificationCard(
    banner: DeliveredOtpBanner,
    onAutoFill: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.inverseSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heads_up_otp_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.satyam_chating_icon_1797289105916),
                        contentDescription = null,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column {
                        Text(
                            text = "Satyam-Chating OTP • Now",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.inverseOnSurface
                        )
                        Text(
                            text = "Verification code for ${banner.phone}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.78f)
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Dismiss OTP notification",
                        tint = MaterialTheme.colorScheme.inverseOnSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = banner.code.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 3.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy OTP",
                            tint = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    }
                    Button(
                        onClick = onAutoFill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("otp_autofill_button")
                    ) {
                        Text("Auto-Fill")
                    }
                }
            }
        }
    }
}

@Composable
private fun StepProgressBadge(stepIndex: Int, total: Int, title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(total) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (idx < stepIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
            }
        }
    }
}

@Composable
private fun OtpTimerRow(state: AuthUiState) {
    val mins = state.otpExpirySeconds / 60
    val secs = state.otpExpirySeconds % 60
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (state.otpExpirySeconds > 0) "Expires in %d:%02d".format(mins, secs) else "OTP may have expired",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.otpCooldownSeconds > 0) {
            Text(
                text = "Resend in ${state.otpCooldownSeconds}s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
