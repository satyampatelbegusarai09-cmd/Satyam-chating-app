package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettingsState
import com.example.data.model.ProfileDto
import com.example.ui.theme.AppThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isAuthenticated: Boolean,
    currentUser: ProfileDto?,
    settings: AppSettingsState,
    onBack: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onUpdateNotificationSettings: (enabled: Boolean, messages: Boolean, contacts: Boolean) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onShowToast: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var activePolicyDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onShowToast(
            if (granted) "System notifications enabled."
            else "Notification permission denied. You can enable it later in Android Settings."
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Appearance (Light / Dark / System)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        val modes = listOf(
                            AppThemeMode.LIGHT to "Light",
                            AppThemeMode.DARK to "Dark",
                            AppThemeMode.SYSTEM to "System"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { idx, (mode, label) ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectTheme(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                                    modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}")
                                ) {
                                    Text(label)
                                }
                            }
                        }
                    }
                }

                // Notification Preferences
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Notification Settings", style = MaterialTheme.typography.titleMedium)
                        SettingsToggleRow(
                            title = "Enable Notifications",
                            subtitle = "Receive real-time message and account alerts",
                            checked = settings.notificationsEnabled,
                            onCheckedChange = {
                                onUpdateNotificationSettings(it, settings.messageAlertsEnabled, settings.contactAlertsEnabled)
                            }
                        )
                        HorizontalDivider()
                        SettingsToggleRow(
                            title = "Incoming Message Alerts",
                            subtitle = "Alert when new messages arrive in active conversations",
                            checked = settings.messageAlertsEnabled,
                            onCheckedChange = {
                                onUpdateNotificationSettings(settings.notificationsEnabled, it, settings.contactAlertsEnabled)
                            }
                        )
                        HorizontalDivider()
                        SettingsToggleRow(
                            title = "Contact Requests",
                            subtitle = "Notify when registered users add you as a contact",
                            checked = settings.contactAlertsEnabled,
                            onCheckedChange = {
                                onUpdateNotificationSettings(settings.notificationsEnabled, settings.messageAlertsEnabled, it)
                            }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            FilledTonalButton(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_request_notifications")
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null)
                                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                Text("Allow Android Notification Permission")
                            }
                        }
                    }
                }

                // Account & Admin Shortcuts
                if (isAuthenticated) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            SettingsNavRow(
                                icon = Icons.Default.Person,
                                title = "Account & Privacy Settings",
                                subtitle = "Edit profile, password, privacy toggles, and blocked users",
                                onClick = onOpenProfile
                            )
                            if (currentUser?.role == "admin") {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                SettingsNavRow(
                                    icon = Icons.Default.AdminPanelSettings,
                                    title = "Main Admin Panel",
                                    subtitle = "Authorized backend moderation, user directory & statistics",
                                    onClick = onOpenAdminPanel
                                )
                            }
                        }
                    }
                }

                // Legal, Support & About
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        SettingsNavRow(
                            icon = Icons.Default.Info,
                            title = "About Satyam-Chating",
                            subtitle = "Version 1.0 • Native Android + Supabase PostgreSQL",
                            onClick = {
                                activePolicyDialog = "About Satyam-Chating" to
                                    "Satyam-Chating App v1.0\n\nBuilt with Kotlin, Jetpack Compose, Material Design 3, Room offline caching, and Supabase PostgreSQL + Realtime + Storage.\n\nSecurity Transparency: All network traffic uses HTTPS/TLS and database access is strictly isolated per conversation participant using PostgreSQL Row Level Security. We do not claim end-to-end encryption (E2EE) because messages are stored server-side for multi-device synchronization."
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsNavRow(
                            icon = Icons.Default.Help,
                            title = "Help & Support",
                            subtitle = "Setup instructions, OTP troubleshooting, and reporting abuse",
                            onClick = {
                                activePolicyDialog = "Help & Support" to
                                    "Need help getting started?\n\n1. Ensure your Supabase project URL and public anon key are set in AI Studio Secrets.\n2. Run supabase/schema.sql in your Supabase SQL Editor and enable Phone OTP auth.\n3. Use the in-chat Report button to flag abusive messages or accounts for Main Admin review."
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsNavRow(
                            icon = Icons.Default.Description,
                            title = "Terms & Conditions",
                            subtitle = "Acceptable use, account suspension, and safety standards",
                            onClick = {
                                activePolicyDialog = "Terms & Conditions" to
                                    "By using Satyam-Chating, you agree to communicate respectfully and refrain from spam, harassment, impersonation, or sharing unlawful media.\n\nAccounts violating community safety standards may be suspended by an authorized Main Administrator following review of submitted user reports."
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsNavRow(
                            icon = Icons.Default.Security,
                            title = "Privacy Policy",
                            subtitle = "Phone number masking, participant-only chats, and media access",
                            onClick = {
                                activePolicyDialog = "Privacy Policy" to
                                    "Your Privacy Matters:\n\n• Phone Discovery Protection: Full mobile numbers are masked during user discovery.\n• Participant-Only Access: PostgreSQL Row Level Security restricts private messages and chat-media downloads strictly to conversation participants.\n• Moderation Boundary: Administrators cannot browse private conversations; moderation is limited strictly to content explicitly submitted through user reports."
                            }
                        )
                    }
                }
            }
        }
    }

    activePolicyDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { activePolicyDialog = null },
            title = { Text(title) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { activePolicyDialog = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
