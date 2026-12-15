package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FullScreenImageViewerDialog
import com.example.ui.screens.FullScreenVideoPlayerDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SatyamChatingTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.SatyamViewModel

object SatyamRoutes {
    const val AUTH = "auth"
    const val HOME = "home"
    const val CHAT = "chat/{conversationId}"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val ADMIN = "admin"

    fun chat(conversationId: String) = "chat/$conversationId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SatyamChatingRoot()
        }
    }
}

@Composable
fun SatyamChatingRoot(
    viewModel: SatyamViewModel = viewModel()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val sharedImages by viewModel.sharedImages.collectAsStateWithLifecycle()
    val sharedVideos by viewModel.sharedVideos.collectAsStateWithLifecycle()
    val sharedLinks by viewModel.sharedLinks.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val blocks by viewModel.blocks.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()

    var viewingImage by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingVideo by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(homeState.toastMessage) {
        homeState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(homeState.bannerError) {
        homeState.bannerError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerError()
        }
    }

    SatyamChatingTheme(themeMode = settings.themeMode) {
        if (authState.isCheckingSession) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@SatyamChatingTheme
        }

        val isSignedInAndReady = authState.isAuthenticated && !authState.needsProfileSetup

        LaunchedEffect(isSignedInAndReady) {
            val currentRoute = navController.currentDestination?.route
            if (isSignedInAndReady && currentRoute == SatyamRoutes.AUTH) {
                navController.navigate(SatyamRoutes.HOME) {
                    popUpTo(SatyamRoutes.AUTH) { inclusive = true }
                }
            } else if (!isSignedInAndReady && currentRoute != null && currentRoute != SatyamRoutes.AUTH && currentRoute != SatyamRoutes.SETTINGS) {
                navController.navigate(SatyamRoutes.AUTH) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { outerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = outerPadding.calculateBottomPadding() * 0f)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = if (isSignedInAndReady) SatyamRoutes.HOME else SatyamRoutes.AUTH
                ) {
                    composable(SatyamRoutes.AUTH) {
                        AuthScreen(
                            state = authState,
                            themeMode = settings.themeMode,
                            onToggleTheme = {
                                val next = if (settings.themeMode == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
                                viewModel.setThemeMode(next)
                            },
                            onOpenSettings = { navController.navigate(SatyamRoutes.SETTINGS) },
                            onSetStep = viewModel::setAuthStep,
                            onSendOtp = viewModel::sendOtp,
                            onDismissOtpBanner = viewModel::dismissOtpBanner,
                            onVerifyOtpForLogin = viewModel::verifyOtpForLogin,
                            onVerifyOtpForStep = viewModel::verifyOtpForStep,
                            onLoginWithPassword = viewModel::loginWithPassword,
                            onSubmitNewPassword = viewModel::submitNewPassword,
                            onCompleteProfile = viewModel::completeProfile
                        )
                    }

                    composable(SatyamRoutes.HOME) {
                        HomeScreen(
                            currentUser = authState.currentUser,
                            homeState = homeState,
                            conversations = conversations,
                            contacts = contacts,
                            sharedImages = sharedImages,
                            sharedVideos = sharedVideos,
                            sharedLinks = sharedLinks,
                            notifications = notifications,
                            onSearchQueryChange = viewModel::onSearchQueryChanged,
                            onRefresh = viewModel::refreshAllData,
                            onOpenConversation = { convId ->
                                viewModel.openChat(convId)
                                navController.navigate(SatyamRoutes.chat(convId))
                            },
                            onDeleteConversation = viewModel::deleteConversation,
                            onStartChatWithUser = { targetId ->
                                viewModel.startConversationWithUser(targetId) { convId ->
                                    navController.navigate(SatyamRoutes.chat(convId))
                                }
                            },
                            onAddContact = viewModel::addContact,
                            onAddContactByPhone = { name, phone, onSuccess, onError ->
                                viewModel.addContactAndStartChat(
                                    fullName = name,
                                    phone = phone,
                                    onOpened = { convId ->
                                        onSuccess()
                                        navController.navigate(SatyamRoutes.chat(convId))
                                    },
                                    onError = onError
                                )
                            },
                            onVerifyConversationPin = viewModel::verifyConversationPin,
                            onRemoveContact = viewModel::removeContact,
                            onBlockUser = viewModel::blockUser,
                            onReportUser = { uid, reason ->
                                viewModel.submitReport(uid, null, null, reason)
                            },
                            onMarkNotificationRead = viewModel::markNotificationRead,
                            onOpenImageViewer = { url, title -> viewingImage = url to title },
                            onOpenVideoPlayer = { url, title -> viewingVideo = url to title },
                            onOpenProfile = { navController.navigate(SatyamRoutes.PROFILE) },
                            onOpenSettings = { navController.navigate(SatyamRoutes.SETTINGS) },
                            onOpenAdminPanel = { navController.navigate(SatyamRoutes.ADMIN) }
                        )
                    }

                    composable(
                        route = SatyamRoutes.CHAT,
                        arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val convId = backStackEntry.arguments?.getString("conversationId").orEmpty()
                        val messages by remember(convId) { viewModel.observeMessages(convId) }
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        val conv = conversations.firstOrNull { it.id == convId }

                        LaunchedEffect(convId) {
                            viewModel.openChat(convId)
                        }

                        ChatScreen(
                            conversation = conv,
                            currentUserId = authState.currentUser?.id.orEmpty(),
                            messages = messages,
                            allConversations = conversations,
                            uploadProgress = homeState.uploadProgress,
                            onBack = {
                                viewModel.openChat(null)
                                navController.popBackStack()
                            },
                            onSendText = { text, replyTo ->
                                viewModel.sendTextOrLink(convId, text, replyTo)
                            },
                            onForwardMessage = { targetConvId, msg ->
                                val forwardBody = msg.content.ifBlank { msg.linkUrl ?: "[${msg.messageType}]" }
                                viewModel.sendTextOrLink(targetConvId, forwardBody, null, isForwarded = true)
                                viewModel.showToast("Message forwarded.")
                            },
                            onSendMedia = { uri, isVideo ->
                                viewModel.sendMedia(convId, uri, isVideo)
                            },
                            onDeleteMessage = viewModel::deleteMessage,
                            onReportMessage = { msg, reason ->
                                viewModel.submitReport(
                                    userId = msg.senderId,
                                    messageId = msg.id,
                                    snapshot = msg.content.ifBlank { "[${msg.messageType}]" },
                                    reason = reason
                                )
                            },
                            onOpenImageViewer = { url, title -> viewingImage = url to title },
                            onOpenVideoPlayer = { url, title -> viewingVideo = url to title },
                            onLockConversation = { pin, confirmPin, onDone ->
                                viewModel.lockConversation(convId, pin, confirmPin, onDone)
                            },
                            onRemoveConversationLock = { currentPin, onDone ->
                                viewModel.removeConversationLock(convId, currentPin, onDone)
                            },
                            onBlockPeer = viewModel::blockUser,
                            onReportPeer = { uid, reason ->
                                viewModel.submitReport(uid, null, null, reason)
                            },
                            onShowToast = viewModel::showToast
                        )
                    }

                    composable(SatyamRoutes.PROFILE) {
                        ProfileScreen(
                            profile = authState.currentUser,
                            settings = settings,
                            blockedUsers = blocks,
                            onBack = { navController.popBackStack() },
                            onSaveProfile = viewModel::updateProfile,
                            onChangePassword = viewModel::changePasswordInApp,
                            onUpdatePrivacy = viewModel::updatePrivacySettings,
                            onUnblockUser = viewModel::unblockUser,
                            onLogout = {
                                viewModel.logout()
                                navController.navigate(SatyamRoutes.AUTH) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(SatyamRoutes.SETTINGS) {
                        SettingsScreen(
                            isAuthenticated = isSignedInAndReady,
                            currentUser = authState.currentUser,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onSelectTheme = viewModel::setThemeMode,
                            onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                            onOpenProfile = { navController.navigate(SatyamRoutes.PROFILE) },
                            onOpenAdminPanel = { navController.navigate(SatyamRoutes.ADMIN) },
                            onShowToast = viewModel::showToast
                        )
                    }

                    composable(SatyamRoutes.ADMIN) {
                        val adminVm: AdminViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { AdminViewModel(viewModel.adminRepository) }
                            }
                        )
                        val adminState by adminVm.state.collectAsStateWithLifecycle()
                        AdminPanelScreen(
                            currentUser = authState.currentUser,
                            state = adminState,
                            onBack = { navController.popBackStack() },
                            onLoadDashboard = adminVm::loadDashboard,
                            onToggleSuspension = adminVm::toggleUserSuspension,
                            onResolveReport = adminVm::resolveReport
                        )
                    }
                }
            }
        }

        viewingImage?.let { (url, title) ->
            FullScreenImageViewerDialog(
                imageUrl = url,
                title = title,
                onDownload = { viewModel.downloadImage(url, title) },
                onDismiss = { viewingImage = null }
            )
        }

        viewingVideo?.let { (url, title) ->
            FullScreenVideoPlayerDialog(
                videoUrl = url,
                title = title,
                onDismiss = { viewingVideo = null }
            )
        }
    }
}
