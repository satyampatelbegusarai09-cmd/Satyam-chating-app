package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NotificationHelper
import com.example.data.local.AppSettingsState
import com.example.data.local.BlockEntity
import com.example.data.local.ContactEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SatyamLocalDatabase
import com.example.data.model.ProfileDto
import com.example.data.model.PublicUserDto
import com.example.data.remote.RealtimeEvent
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.SupabaseServiceFactory
import com.example.data.repository.AdminRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.ChatRepository
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthFlowStep {
    LOGIN,
    REGISTER_PHONE,
    REGISTER_OTP,
    REGISTER_PASSWORD,
    REGISTER_PROFILE,
    FORGOT_PHONE,
    FORGOT_OTP,
    FORGOT_NEW_PASSWORD
}

data class DeliveredOtpBanner(
    val phone: String,
    val code: String,
    val deliveredAtMillis: Long = System.currentTimeMillis()
)

data class AuthUiState(
    val isCheckingSession: Boolean = true,
    val isAuthenticated: Boolean = false,
    val needsProfileSetup: Boolean = false,
    val currentUser: ProfileDto? = null,
    val step: AuthFlowStep = AuthFlowStep.LOGIN,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val otpCooldownSeconds: Int = 0,
    val otpExpirySeconds: Int = 0,
    val pendingPhone: String = "",
    val deliveredOtpBanner: DeliveredOtpBanner? = null,
    val isSupabaseConfigured: Boolean = SupabaseConfig.isConfigured
)

data class HomeUiState(
    val searchQuery: String = "",
    val userSearchResults: List<PublicUserDto> = emptyList(),
    val isSearchingUsers: Boolean = false,
    val isRefreshing: Boolean = false,
    val bannerError: String? = null,
    val toastMessage: String? = null,
    val uploadProgress: Float? = null,
    val activeConversationId: String? = null
)

class SatyamViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = SatyamLocalDatabase.getInstance(context)
    private val prefs = PreferencesRepository(context)
    private val api = SupabaseServiceFactory.create()

    val authRepository = AuthRepository(context, api, prefs, db.dao())
    val chatRepository = ChatRepository(context, api, authRepository, db.dao())
    val adminRepository = AdminRepository(api, authRepository, db.dao())
    private val realtimeClient = SupabaseRealtimeClient(SupabaseServiceFactory.okHttpClient, viewModelScope)

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    val settings: StateFlow<AppSettingsState> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettingsState()
    )

    val conversations: StateFlow<List<ConversationEntity>> = chatRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val contacts: StateFlow<List<ContactEntity>> = chatRepository.observeContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sharedImages: StateFlow<List<MessageEntity>> = chatRepository.observeSharedImages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sharedVideos: StateFlow<List<MessageEntity>> = chatRepository.observeSharedVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sharedLinks: StateFlow<List<MessageEntity>> = chatRepository.observeSharedLinks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationEntity>> = chatRepository.observeNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blocks: StateFlow<List<BlockEntity>> = chatRepository.observeBlocks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var timerJob: Job? = null

    init {
        NotificationHelper.createChannels(context)
        restoreSession()
        observeRealtimeEvents()
    }

    private fun restoreSession() {
        viewModelScope.launch {
            val session = authRepository.getValidSession()
            if (session == null) {
                _authState.update { it.copy(isCheckingSession = false, isAuthenticated = false) }
                return@launch
            }
            val profileResult = authRepository.loadCurrentProfile()
            val profile = profileResult.getOrNull()
            if (profile != null && profile.isSuspended) {
                authRepository.logout()
                _authState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = false,
                        errorMessage = "Your account has been suspended by an administrator."
                    )
                }
                return@launch
            }
            _authState.update {
                it.copy(
                    isCheckingSession = false,
                    isAuthenticated = true,
                    needsProfileSetup = profile == null,
                    step = if (profile == null) AuthFlowStep.REGISTER_PROFILE else AuthFlowStep.LOGIN,
                    currentUser = profile
                )
            }
            if (profile != null) {
                startAuthenticatedServices(session.accessToken)
            }
        }
    }

    private fun startAuthenticatedServices(accessToken: String) {
        realtimeClient.connect(accessToken)
        viewModelScope.launch {
            authRepository.updateOnlinePresence(true)
            refreshAllData()
        }
    }

    private fun observeRealtimeEvents() {
        viewModelScope.launch {
            realtimeClient.events.collect { event ->
                when (event) {
                    is RealtimeEvent.MessageChanged -> {
                        chatRepository.syncConversations()
                        event.conversationId?.let { convId ->
                            chatRepository.syncMessages(convId)
                            if (settings.value.notificationsEnabled &&
                                settings.value.messageAlertsEnabled &&
                                _homeState.value.activeConversationId != convId
                            ) {
                                NotificationHelper.showNotification(
                                    context = context,
                                    notificationId = convId.hashCode(),
                                    title = "New Message on Satyam-Chating",
                                    body = "You have received a new message."
                                )
                            }
                        }
                    }
                    RealtimeEvent.NotificationInserted -> {
                        chatRepository.syncNotifications()
                        if (settings.value.notificationsEnabled) {
                            NotificationHelper.showNotification(
                                context = context,
                                notificationId = (System.currentTimeMillis() % 10000).toInt(),
                                title = "Satyam-Chating Alert",
                                body = "You have a new notification.",
                                isAccountAlert = true
                            )
                        }
                    }
                    RealtimeEvent.ConversationUpdated -> {
                        chatRepository.syncConversations()
                    }
                }
            }
        }
    }

    fun setAuthStep(step: AuthFlowStep) {
        _authState.update { it.copy(step = step, errorMessage = null, infoMessage = null) }
    }

    fun clearAuthMessages() {
        _authState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun dismissOtpBanner() {
        _authState.update { it.copy(deliveredOtpBanner = null) }
    }

    fun sendOtp(phone: String, createUser: Boolean, nextStep: AuthFlowStep) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.sendPhoneOtp(phone, createUser)
                .onSuccess { delivery ->
                    _authState.update {
                        it.copy(
                            isLoading = false,
                            pendingPhone = delivery.normalizedPhone,
                            step = nextStep,
                            infoMessage = if (delivery.isLocalMode) {
                                "OTP delivered to your device notification for ${delivery.normalizedPhone}."
                            } else {
                                "A 6-digit SMS OTP has been sent to ${delivery.normalizedPhone}."
                            },
                            deliveredOtpBanner = delivery.deliveredLocalOtp?.let { code ->
                                DeliveredOtpBanner(phone = delivery.normalizedPhone, code = code)
                            },
                            otpCooldownSeconds = 60,
                            otpExpirySeconds = 300
                        )
                    }
                    startOtpCountdowns()
                }
                .onFailure { err ->
                    _authState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Failed to send OTP.")
                    }
                }
        }
    }

    private fun startOtpCountdowns() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_authState.value.otpCooldownSeconds > 0 || _authState.value.otpExpirySeconds > 0) {
                delay(1000L)
                _authState.update {
                    it.copy(
                        otpCooldownSeconds = (it.otpCooldownSeconds - 1).coerceAtLeast(0),
                        otpExpirySeconds = (it.otpExpirySeconds - 1).coerceAtLeast(0)
                    )
                }
            }
        }
    }

    fun verifyOtpForLogin(phone: String, otp: String) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.verifyPhoneOtp(phone, otp)
                .onSuccess { session ->
                    val profile = authRepository.loadCurrentProfile().getOrNull()
                    if (profile?.isSuspended == true) {
                        authRepository.logout()
                        _authState.update {
                            it.copy(isLoading = false, errorMessage = "This account is currently suspended.")
                        }
                        return@onSuccess
                    }
                    _authState.update {
                        it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            needsProfileSetup = profile == null,
                            step = if (profile == null) AuthFlowStep.REGISTER_PROFILE else AuthFlowStep.LOGIN,
                            currentUser = profile,
                            deliveredOtpBanner = null
                        )
                    }
                    if (profile != null) startAuthenticatedServices(session.accessToken)
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun verifyOtpForStep(phone: String, otp: String, nextStep: AuthFlowStep) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.verifyPhoneOtp(phone, otp)
                .onSuccess {
                    _authState.update {
                        it.copy(
                            isLoading = false,
                            step = nextStep,
                            deliveredOtpBanner = null,
                            infoMessage = "Phone verified! Continue to secure your account."
                        )
                    }
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun loginWithPassword(phone: String, password: String) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.loginWithPassword(phone, password)
                .onSuccess { session ->
                    val profile = authRepository.loadCurrentProfile().getOrNull()
                    if (profile?.isSuspended == true) {
                        authRepository.logout()
                        _authState.update {
                            it.copy(isLoading = false, errorMessage = "This account is currently suspended.")
                        }
                        return@onSuccess
                    }
                    _authState.update {
                        it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            needsProfileSetup = profile == null,
                            step = if (profile == null) AuthFlowStep.REGISTER_PROFILE else AuthFlowStep.LOGIN,
                            currentUser = profile
                        )
                    }
                    if (profile != null) startAuthenticatedServices(session.accessToken)
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun submitNewPassword(password: String, confirmPassword: String, afterSuccessStep: AuthFlowStep?) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.setPassword(password, confirmPassword)
                .onSuccess {
                    if (afterSuccessStep != null) {
                        _authState.update {
                            it.copy(
                                isLoading = false,
                                step = afterSuccessStep,
                                infoMessage = "Password saved securely."
                            )
                        }
                    } else {
                        val profile = authRepository.loadCurrentProfile().getOrNull()
                        val session = authRepository.getValidSession()
                        _authState.update {
                            it.copy(
                                isLoading = false,
                                isAuthenticated = true,
                                needsProfileSetup = profile == null,
                                currentUser = profile,
                                infoMessage = "Password updated."
                            )
                        }
                        if (profile != null && session != null) startAuthenticatedServices(session.accessToken)
                    }
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun completeProfile(fullName: String, username: String, bio: String, avatarUri: Uri?) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.completeProfile(
                fullName = fullName,
                username = username,
                phone = _authState.value.pendingPhone,
                bio = bio,
                avatarUri = avatarUri
            ).onSuccess { profile ->
                val session = authRepository.getValidSession()
                _authState.update {
                    it.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        needsProfileSetup = false,
                        currentUser = profile
                    )
                }
                if (session != null) startAuthenticatedServices(session.accessToken)
            }.onFailure { err ->
                _authState.update { it.copy(isLoading = false, errorMessage = err.message) }
            }
        }
    }

    fun updateProfile(fullName: String?, bio: String?, avatarUri: Uri?) {
        viewModelScope.launch {
            authRepository.updateProfileFields(fullName = fullName, bio = bio, avatarUri = avatarUri)
                .onSuccess { updated ->
                    _authState.update { it.copy(currentUser = updated) }
                    showToast("Profile updated.")
                }
                .onFailure { err -> showBannerError(err.message ?: "Could not update profile.") }
        }
    }

    fun changePasswordInApp(newPassword: String, confirmPassword: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = authRepository.setPassword(newPassword, confirmPassword)
            onDone(res)
        }
    }

    fun logout() {
        viewModelScope.launch {
            realtimeClient.disconnect()
            authRepository.logout()
            _authState.value = AuthUiState(
                isCheckingSession = false,
                isAuthenticated = false,
                isSupabaseConfigured = SupabaseConfig.isConfigured
            )
            _homeState.value = HomeUiState()
        }
    }

    // --- Home, Search, Chat, Media, Contacts, Privacy ---
    fun refreshAllData() {
        viewModelScope.launch {
            _homeState.update { it.copy(isRefreshing = true, bannerError = null) }
            chatRepository.syncConversations()
            chatRepository.syncContacts()
            chatRepository.syncNotifications()
            chatRepository.syncBlocks()
            _homeState.update { it.copy(isRefreshing = false) }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _homeState.update { it.copy(searchQuery = query) }
        if (query.trim().length < 2) {
            _homeState.update { it.copy(userSearchResults = emptyList(), isSearchingUsers = false) }
            return
        }
        viewModelScope.launch {
            _homeState.update { it.copy(isSearchingUsers = true) }
            chatRepository.searchUsers(query)
                .onSuccess { results ->
                    _homeState.update { it.copy(userSearchResults = results, isSearchingUsers = false) }
                }
                .onFailure { err ->
                    _homeState.update {
                        it.copy(isSearchingUsers = false, bannerError = err.message)
                    }
                }
        }
    }

    fun openChat(conversationId: String?) {
        _homeState.update { it.copy(activeConversationId = conversationId) }
        if (conversationId != null) {
            viewModelScope.launch {
                chatRepository.syncMessages(conversationId)
            }
        }
    }

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        chatRepository.observeMessages(conversationId)

    fun startConversationWithUser(targetUserId: String, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            chatRepository.startConversationWithUser(targetUserId)
                .onSuccess { convId ->
                    openChat(convId)
                    onOpened(convId)
                }
                .onFailure { err -> showBannerError(err.message ?: "Unable to start chat.") }
        }
    }

    fun addContactAndStartChat(fullName: String, phone: String, onOpened: (String) -> Unit, onError: (String) -> Unit) {
        val myName = _authState.value.currentUser?.fullName ?: "Someone"
        viewModelScope.launch {
            chatRepository.addContactAndStartChat(fullName, phone, myName)
                .onSuccess { convId ->
                    showToast("Contact saved. Opening chat...")
                    openChat(convId)
                    onOpened(convId)
                }
                .onFailure { err -> onError(err.message ?: "Could not add contact.") }
        }
    }

    fun lockConversation(conversationId: String, pin: String, confirmPin: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = chatRepository.lockConversation(conversationId, pin, confirmPin)
            res.onSuccess { showToast("Chat locked with PIN.") }
            onDone(res)
        }
    }

    fun verifyConversationPin(conversationId: String, pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = chatRepository.verifyConversationPin(conversationId, pin).getOrDefault(false)
            onResult(ok)
        }
    }

    fun removeConversationLock(conversationId: String, currentPin: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = chatRepository.removeConversationLock(conversationId, currentPin)
            res.onSuccess { showToast("Chat lock removed.") }
            onDone(res)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            chatRepository.deleteConversation(conversationId)
                .onSuccess { showToast("Chat deleted from Home.") }
                .onFailure { err -> showBannerError(err.message ?: "Could not delete chat.") }
        }
    }

    fun sendTextOrLink(conversationId: String, text: String, replyTo: MessageEntity?, isForwarded: Boolean = false) {
        viewModelScope.launch {
            chatRepository.sendTextOrLinkMessage(conversationId, text, replyTo, isForwarded)
                .onFailure { err -> showBannerError(err.message ?: "Failed to send message.") }
        }
    }

    fun sendMedia(conversationId: String, uri: Uri, isVideo: Boolean, caption: String = "") {
        viewModelScope.launch {
            _homeState.update { it.copy(uploadProgress = 0.05f) }
            chatRepository.sendMediaMessage(
                conversationId = conversationId,
                uri = uri,
                isVideo = isVideo,
                caption = caption,
                onProgress = { pct -> _homeState.update { it.copy(uploadProgress = pct) } }
            ).onSuccess {
                _homeState.update { it.copy(uploadProgress = null) }
                showToast(if (isVideo) "Video sent." else "Image sent.")
            }.onFailure { err ->
                _homeState.update { it.copy(uploadProgress = null) }
                showBannerError(err.message ?: "Media upload failed.")
            }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            chatRepository.deleteMessage(messageId)
                .onSuccess { showToast("Message deleted.") }
                .onFailure { err -> showBannerError(err.message ?: "Could not delete message.") }
        }
    }

    fun downloadImage(url: String, fileName: String) {
        viewModelScope.launch {
            chatRepository.downloadImageToGallery(url, fileName)
                .onSuccess { showToast("Saved to Pictures/SatyamChating.") }
                .onFailure { err -> showBannerError(err.message ?: "Download failed.") }
        }
    }

    fun addContact(targetUserId: String) {
        val myName = _authState.value.currentUser?.fullName ?: "Someone"
        viewModelScope.launch {
            chatRepository.addContact(targetUserId, myName)
                .onSuccess { showToast("Added to contacts.") }
                .onFailure { err -> showBannerError(err.message ?: "Could not add contact.") }
        }
    }

    fun removeContact(targetUserId: String) {
        viewModelScope.launch {
            chatRepository.removeContact(targetUserId)
                .onSuccess { showToast("Removed from contacts.") }
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            chatRepository.blockUser(targetUserId)
                .onSuccess { showToast("User blocked.") }
                .onFailure { err -> showBannerError(err.message ?: "Could not block user.") }
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            chatRepository.unblockUser(targetUserId)
                .onSuccess { showToast("User unblocked.") }
        }
    }

    fun submitReport(userId: String?, messageId: String?, snapshot: String?, reason: String) {
        viewModelScope.launch {
            chatRepository.reportUserOrMessage(userId, messageId, snapshot, reason)
                .onSuccess { showToast("Report submitted for moderation review.") }
                .onFailure { err -> showBannerError(err.message ?: "Could not submit report.") }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { chatRepository.markNotificationRead(id) }
    }

    // --- Settings ---
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun updateNotificationSettings(enabled: Boolean, messages: Boolean, contacts: Boolean) {
        viewModelScope.launch { prefs.updateNotificationSettings(enabled, messages, contacts) }
    }

    fun updatePrivacySettings(showOnline: Boolean, readReceipts: Boolean, showPhone: Boolean) {
        viewModelScope.launch {
            prefs.updatePrivacySettings(showOnline, readReceipts, showPhone)
            authRepository.updateProfileFields(
                showOnlineStatus = showOnline,
                readReceiptsEnabled = readReceipts,
                showPhoneToContacts = showPhone
            ).onSuccess { updated ->
                _authState.update { it.copy(currentUser = updated) }
            }
        }
    }

    fun showToast(msg: String) {
        _homeState.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _homeState.update { it.copy(toastMessage = null) }
    }

    fun showBannerError(msg: String) {
        _homeState.update { it.copy(bannerError = msg) }
    }

    fun clearBannerError() {
        _homeState.update { it.copy(bannerError = null) }
    }

    override fun onCleared() {
        super.onCleared()
        realtimeClient.disconnect()
    }
}
