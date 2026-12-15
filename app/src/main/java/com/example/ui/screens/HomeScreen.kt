package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ContactEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NotificationEntity
import com.example.data.model.ProfileDto
import com.example.data.model.PublicUserDto
import com.example.ui.components.AddContactChatDialog
import com.example.ui.components.ReportDialog
import com.example.ui.components.UnlockChatPinDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.openUrlSafely
import com.example.ui.viewmodel.HomeUiState

enum class MainBottomTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    CHATS("Chats", Icons.AutoMirrored.Filled.Chat)
}

enum class HomeFeedFilter(val label: String) {
    RECENT_CHATS("Recent Chats"),
    NOT_CHATTED("Not Chatted"),
    LOCKED("Locked")
}

enum class ChatsSubSection(val label: String, val icon: ImageVector) {
    CONTACTS("Contacts", Icons.Default.Contacts),
    VIDEOS("Videos", Icons.Default.Videocam),
    IMAGES("Images", Icons.Default.Image),
    LINKS("Links", Icons.Default.Link)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentUser: ProfileDto?,
    homeState: HomeUiState,
    conversations: List<ConversationEntity>,
    contacts: List<ContactEntity>,
    sharedImages: List<MessageEntity>,
    sharedVideos: List<MessageEntity>,
    sharedLinks: List<MessageEntity>,
    notifications: List<NotificationEntity>,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onStartChatWithUser: (String) -> Unit,
    onAddContact: (String) -> Unit,
    onAddContactByPhone: (fullName: String, phone: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onVerifyConversationPin: (conversationId: String, pin: String, onResult: (Boolean) -> Unit) -> Unit,
    onRemoveContact: (String) -> Unit,
    onBlockUser: (String) -> Unit,
    onReportUser: (userId: String, reason: String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onOpenImageViewer: (url: String, title: String) -> Unit,
    onOpenVideoPlayer: (url: String, title: String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdminPanel: () -> Unit
) {
    var selectedBottomTab by rememberSaveable { mutableStateOf(MainBottomTab.HOME) }
    var homeFilter by rememberSaveable { mutableStateOf(HomeFeedFilter.RECENT_CHATS) }
    var chatsSubSection by rememberSaveable { mutableStateOf(ChatsSubSection.CONTACTS) }

    var inspectedUser by remember { mutableStateOf<PublicUserDto?>(null) }
    var reportTargetUserId by remember { mutableStateOf<String?>(null) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var pendingUnlockConversation by remember { mutableStateOf<ConversationEntity?>(null) }
    var pendingDeleteConversation by remember { mutableStateOf<ConversationEntity?>(null) }

    val unreadNotificationsCount = remember(notifications) { notifications.count { !it.isRead } }
    val lockedCount = remember(conversations) { conversations.count { it.isLocked } }
    val conversationsByPeer = remember(conversations) {
        conversations.mapNotNull { conv -> conv.peerUserId.takeIf { it.isNotBlank() }?.let { it to conv } }.toMap()
    }
    val notChattedContacts = remember(contacts, conversationsByPeer) {
        contacts.filter { it.contactUserId !in conversationsByPeer }
    }
    val context = LocalContext.current

    fun openConversationWithLockCheck(conv: ConversationEntity) {
        if (conv.isLocked) {
            pendingUnlockConversation = conv
        } else {
            onOpenConversation(conv.id)
        }
    }

    fun openPeerChatWithLockCheck(targetUserId: String) {
        val existing = conversationsByPeer[targetUserId]
        if (existing != null && existing.isLocked) {
            pendingUnlockConversation = existing
        } else {
            onStartChatWithUser(targetUserId)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.satyam_chating_icon_1797289105916),
                                contentDescription = "Satyam-Chating logo",
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                currentUser?.let {
                                    Text(
                                        text = "@${it.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showNotificationsSheet = true },
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            if (unreadNotificationsCount > 0) {
                                BadgedBox(badge = { Badge { Text(unreadNotificationsCount.coerceAtMost(99).toString()) } }) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                }
                            } else {
                                Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                            }
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("home_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh conversations")
                        }
                        if (currentUser?.role == "admin") {
                            IconButton(
                                onClick = onOpenAdminPanel,
                                modifier = Modifier.testTag("home_admin_button")
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = "Open Admin Panel",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier.testTag("home_profile_button")
                        ) {
                            if (currentUser != null) {
                                UserAvatar(
                                    name = currentUser.fullName,
                                    avatarUrl = currentUser.avatarUrl,
                                    size = 30.dp
                                )
                            } else {
                                Icon(Icons.Default.Person, contentDescription = "Profile")
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        MainBottomTab.entries.forEach { tab ->
                            val selected = selectedBottomTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedBottomTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                modifier = Modifier.testTag("bottom_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showAddContactDialog = true },
                    icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                    text = {
                        Text(if (selectedBottomTab == MainBottomTab.CHATS) "Add Contact" else "New Chat")
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("home_new_contact_fab")
                )
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MainBottomTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedBottomTab == tab,
                                onClick = { selectedBottomTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    // Global Search Bar
                    OutlinedTextField(
                        value = homeState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                if (selectedBottomTab == MainBottomTab.HOME) {
                                    "Search recent chats, username, or mobile..."
                                } else {
                                    "Search contacts, videos, images, or links..."
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (homeState.searchQuery.isNotBlank()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            focusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("home_search_input")
                    )

                    if (homeState.searchQuery.trim().length >= 2) {
                        SearchDiscoveryBlock(
                            isLoading = homeState.isSearchingUsers,
                            results = homeState.userSearchResults,
                            onSelectUser = { inspectedUser = it }
                        )
                    }

                    val query = homeState.searchQuery.trim()

                    when (selectedBottomTab) {
                        MainBottomTab.HOME -> {
                            // Home filter strip: Recent Chats | Not Chatted | Locked
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = homeFilter == HomeFeedFilter.RECENT_CHATS,
                                    onClick = { homeFilter = HomeFeedFilter.RECENT_CHATS },
                                    label = { Text("Recent Chats (${conversations.size})") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Chat,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("home_filter_recent")
                                )
                                FilterChip(
                                    selected = homeFilter == HomeFeedFilter.NOT_CHATTED,
                                    onClick = { homeFilter = HomeFeedFilter.NOT_CHATTED },
                                    label = { Text("Not Chatted (${notChattedContacts.size})") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Contacts,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("home_filter_not_chatted")
                                )
                                if (lockedCount > 0) {
                                    FilterChip(
                                        selected = homeFilter == HomeFeedFilter.LOCKED,
                                        onClick = { homeFilter = HomeFeedFilter.LOCKED },
                                        label = { Text("Locked ($lockedCount)") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("home_filter_locked")
                                    )
                                }
                            }

                            val effectiveFilter = if (homeFilter == HomeFeedFilter.LOCKED && lockedCount == 0) {
                                HomeFeedFilter.RECENT_CHATS
                            } else {
                                homeFilter
                            }

                            when (effectiveFilter) {
                                HomeFeedFilter.RECENT_CHATS -> {
                                    val filtered = conversations.filter {
                                        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
                                            it.username.contains(query, ignoreCase = true) ||
                                            (!it.isLocked && it.lastMessagePreview.contains(query, ignoreCase = true))
                                    }
                                    HomeRecentChatsList(
                                        conversations = filtered,
                                        emptyTitle = "No Recent Chats on Home",
                                        emptySubtitle = "Go to the Chats tab to pick a contact and start chatting, or add a new contact below.",
                                        onOpenConversation = { openConversationWithLockCheck(it) },
                                        onRequestDeleteConversation = { pendingDeleteConversation = it },
                                        onNewContactChat = { showAddContactDialog = true }
                                    )
                                }
                                HomeFeedFilter.NOT_CHATTED -> {
                                    val filtered = notChattedContacts.filter {
                                        query.isBlank() || it.fullName.contains(query, ignoreCase = true) ||
                                            it.username.contains(query, ignoreCase = true)
                                    }
                                    ContactsSection(
                                        contacts = filtered,
                                        conversationsByPeer = conversationsByPeer,
                                        emptyTitle = "Everyone Caught Up",
                                        emptySubtitle = "You have already chatted with all your saved contacts, or add a new contact to start a fresh chat.",
                                        onStartChat = { openPeerChatWithLockCheck(it) },
                                        onRemoveContact = onRemoveContact,
                                        onAddNewContact = { showAddContactDialog = true }
                                    )
                                }
                                HomeFeedFilter.LOCKED -> {
                                    val filtered = conversations.filter { conv ->
                                        conv.isLocked && (query.isBlank() || conv.title.contains(query, ignoreCase = true))
                                    }
                                    HomeRecentChatsList(
                                        conversations = filtered,
                                        emptyTitle = "No Locked Chats",
                                        emptySubtitle = "Lock any private conversation from inside the chat screen with a PIN.",
                                        onOpenConversation = { openConversationWithLockCheck(it) },
                                        onRequestDeleteConversation = { pendingDeleteConversation = it },
                                        onNewContactChat = { showAddContactDialog = true }
                                    )
                                }
                            }
                        }

                        MainBottomTab.CHATS -> {
                            // Chats Tab Sub-sections: Contacts + 3 Shared Files (Videos, Images, Links)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChatsSubSection.entries.forEach { section ->
                                    val selected = chatsSubSection == section
                                    FilterChip(
                                        selected = selected,
                                        onClick = { chatsSubSection = section },
                                        label = { Text(section.label) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = section.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("chats_subtab_${section.name.lowercase()}")
                                    )
                                }
                            }

                            when (chatsSubSection) {
                                ChatsSubSection.CONTACTS -> {
                                    val filteredContacts = contacts.filter {
                                        query.isBlank() || it.fullName.contains(query, ignoreCase = true) ||
                                            it.username.contains(query, ignoreCase = true) ||
                                            it.maskedPhone.orEmpty().contains(query, ignoreCase = true)
                                    }
                                    ContactsSection(
                                        contacts = filteredContacts,
                                        conversationsByPeer = conversationsByPeer,
                                        emptyTitle = "Choose or Add a Contact",
                                        emptySubtitle = "Add a contact by mobile number, then tap to open chat, send videos, images, or links, and lock the chat anytime.",
                                        onStartChat = { openPeerChatWithLockCheck(it) },
                                        onRemoveContact = onRemoveContact,
                                        onAddNewContact = { showAddContactDialog = true }
                                    )
                                }
                                ChatsSubSection.VIDEOS -> VideosSection(
                                    videos = sharedVideos.filter {
                                        query.isBlank() || it.attachmentName.orEmpty().contains(query, ignoreCase = true)
                                    },
                                    onOpenVideo = onOpenVideoPlayer
                                )
                                ChatsSubSection.IMAGES -> ImagesSection(
                                    images = sharedImages.filter {
                                        query.isBlank() || it.attachmentName.orEmpty().contains(query, ignoreCase = true)
                                    },
                                    onOpenImage = onOpenImageViewer
                                )
                                ChatsSubSection.LINKS -> LinksSection(
                                    links = sharedLinks.filter {
                                        query.isBlank() || it.linkTitle.orEmpty().contains(query, ignoreCase = true) ||
                                            it.linkUrl.orEmpty().contains(query, ignoreCase = true)
                                    },
                                    onOpenLink = { url -> openUrlSafely(context, url) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Notifications Modal Bottom Sheet
    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                NotificationsListContent(
                    notifications = notifications,
                    onMarkRead = onMarkNotificationRead
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Confirm Delete Chat from Home Dialog
    pendingDeleteConversation?.let { conv ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConversation = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = "Delete chat",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Delete Chat from Home?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "This removes your chat history with ${conv.title} from the Home screen to keep your app private. Your contact stays saved in Chats.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = conv.id
                        pendingDeleteConversation = null
                        onDeleteConversation(id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_chat_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConversation = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Inspected User Profile Bottom Sheet
    inspectedUser?.let { user ->
        ModalBottomSheet(onDismissRequest = { inspectedUser = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UserAvatar(
                    name = user.fullName,
                    avatarUrl = user.avatarUrl,
                    isOnline = user.isOnline,
                    size = 76.dp
                )
                Text(user.fullName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "@${user.username} • ${user.maskedPhone ?: "Phone Private"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (user.bio.isNotBlank()) {
                    Text(
                        user.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            inspectedUser = null
                            openPeerChatWithLockCheck(user.id)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("user_sheet_start_chat")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Message")
                    }
                    FilledTonalButton(
                        onClick = {
                            onAddContact(user.id)
                            inspectedUser = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("user_sheet_add_contact")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Contact")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onBlockUser(user.id)
                            inspectedUser = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Block")
                    }
                    OutlinedButton(
                        onClick = {
                            reportTargetUserId = user.id
                            inspectedUser = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Report")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    reportTargetUserId?.let { uid ->
        ReportDialog(
            title = "Report User",
            onDismiss = { reportTargetUserId = null },
            onSubmit = { reason ->
                onReportUser(uid, reason)
                reportTargetUserId = null
            }
        )
    }

    if (showAddContactDialog) {
        AddContactChatDialog(
            onSaveAndChat = { name, phone, onError ->
                onAddContactByPhone(
                    name,
                    phone,
                    { showAddContactDialog = false },
                    onError
                )
            },
            onDismiss = { showAddContactDialog = false }
        )
    }

    pendingUnlockConversation?.let { lockedConv ->
        UnlockChatPinDialog(
            chatTitle = lockedConv.title,
            onVerifyPin = { pin, onResult ->
                onVerifyConversationPin(lockedConv.id, pin, onResult)
            },
            onUnlocked = {
                val targetId = lockedConv.id
                pendingUnlockConversation = null
                onOpenConversation(targetId)
            },
            onDismiss = { pendingUnlockConversation = null }
        )
    }
}
