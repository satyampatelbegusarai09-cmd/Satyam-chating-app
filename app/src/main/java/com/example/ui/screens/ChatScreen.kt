package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.ui.components.RemoveChatLockDialog
import com.example.ui.components.ReportDialog
import com.example.ui.components.SetChatLockPinDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDateSeparator
import com.example.ui.components.formatShortTime
import com.example.ui.components.openUrlSafely
import com.example.ui.theme.ReadReceiptBlue
import kotlinx.coroutines.launch

private val QuickEmojis = listOf(
    "😀", "😂", "❤️", "🔥", "👍", "🙏", "🎉", "😍",
    "😎", "🤔", "👏", "💯", "✨", "🚀", "🙌", "🥳"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversation: ConversationEntity?,
    currentUserId: String,
    messages: List<MessageEntity>,
    allConversations: List<ConversationEntity>,
    uploadProgress: Float?,
    onBack: () -> Unit,
    onSendText: (text: String, replyTo: MessageEntity?) -> Unit,
    onForwardMessage: (targetConversationId: String, message: MessageEntity) -> Unit,
    onSendMedia: (uri: Uri, isVideo: Boolean) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onReportMessage: (message: MessageEntity, reason: String) -> Unit,
    onOpenImageViewer: (url: String, title: String) -> Unit,
    onOpenVideoPlayer: (url: String, title: String) -> Unit,
    onLockConversation: (pin: String, confirmPin: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onRemoveConversationLock: (currentPin: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onBlockPeer: (String) -> Unit,
    onReportPeer: (userId: String, reason: String) -> Unit,
    onShowToast: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var composerText by rememberSaveable { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var forwardTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var reportTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showEmojiTray by rememberSaveable { mutableStateOf(false) }
    var showContactInfoSheet by remember { mutableStateOf(false) }
    var showSetLockDialog by remember { mutableStateOf(false) }
    var showRemoveLockDialog by remember { mutableStateOf(false) }
    var showReportPeerDialog by remember { mutableStateOf(false) }
    val isChatLocked = conversation?.isLocked == true

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendMedia(uri, false) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendMedia(uri, true) }

    val filteredMessages = remember(messages, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) messages
        else messages.filter {
            it.content.contains(q, ignoreCase = true) ||
                it.linkTitle.orEmpty().contains(q, ignoreCase = true)
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible < total - 2
        }
    }

    LaunchedEffect(filteredMessages.size) {
        if (filteredMessages.isNotEmpty()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showContactInfoSheet = true }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                                .testTag("chat_contact_header")
                        ) {
                            UserAvatar(
                                name = conversation?.title ?: "Chat",
                                avatarUrl = conversation?.avatarUrl,
                                isOnline = conversation?.isOnline == true,
                                size = 38.dp
                            )
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = conversation?.title ?: "Conversation",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isChatLocked) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Chat locked",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (conversation?.isOnline == true) "Online • Tap for info"
                                    else "@${conversation?.username.orEmpty()} • Tap for info",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (isChatLocked) showRemoveLockDialog = true
                                else showSetLockDialog = true
                            },
                            modifier = Modifier.testTag("chat_lock_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isChatLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (isChatLocked) "Manage or unlock chat lock" else "Lock this chat",
                                tint = if (isChatLocked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) searchQuery = ""
                            },
                            modifier = Modifier.testTag("chat_search_toggle")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search in conversation")
                        }
                    }
                )
                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search messages in this chat...") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; showSearchBar = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close search")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("chat_search_input")
                    )
                }
                if (uploadProgress != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Uploading media (${(uploadProgress * 100).toInt()}%)...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { uploadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Reply Preview Bar
                    replyTarget?.let { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to message",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = target.content.ifBlank { "[${target.messageType}]" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel reply")
                            }
                        }
                    }

                    // Quick Emoji Tray
                    AnimatedVisibility(visible = showEmojiTray) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            QuickEmojis.take(8).forEach { emoji ->
                                Text(
                                    text = emoji,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { composerText += emoji }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { showEmojiTray = !showEmojiTray },
                            modifier = Modifier.testTag("chat_emoji_button")
                        ) {
                            Icon(
                                Icons.Default.EmojiEmotions,
                                contentDescription = "Toggle emoji picker",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("chat_attach_image")
                        ) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "Share image from gallery",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                videoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier.testTag("chat_attach_video")
                        ) {
                            Icon(
                                Icons.Default.Videocam,
                                contentDescription = "Share video from gallery",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            placeholder = { Text("Message or link...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_composer_input")
                        )
                        IconButton(
                            onClick = {
                                val text = composerText.trim()
                                if (text.isNotEmpty()) {
                                    onSendText(text, replyTarget)
                                    composerText = ""
                                    replyTarget = null
                                    showEmojiTray = false
                                }
                            },
                            enabled = composerText.isNotBlank(),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (composerText.isNotBlank()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = if (composerText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val wallpaperTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.045f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .drawBehind {
                    val step = 76.dp.toPx()
                    val radius = 14.dp.toPx()
                    val stroke = Stroke(width = 1.5.dp.toPx())
                    var row = 0
                    var y = step / 2f
                    while (y < size.height + step) {
                        var x = if (row % 2 == 0) step / 2f else step
                        while (x < size.width + step) {
                            drawCircle(
                                color = wallpaperTint,
                                radius = radius,
                                center = Offset(x, y),
                                style = stroke
                            )
                            drawCircle(
                                color = wallpaperTint,
                                radius = 3.dp.toPx(),
                                center = Offset(x + step * 0.42f, y + step * 0.35f)
                            )
                            x += step
                        }
                        y += step
                        row++
                    }
                }
        ) {
            if (filteredMessages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No messages match \"$searchQuery\""
                        else "Send a message, photo, video, or link to start the conversation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filteredMessages, key = { _, m -> m.id }) { index, msg ->
                        val prevDate = filteredMessages.getOrNull(index - 1)?.createdAt?.take(10)
                        val currDate = msg.createdAt.take(10)
                        if (prevDate != currDate) {
                            DateSeparatorPill(formatDateSeparator(msg.createdAt))
                        }

                        MessageBubbleItem(
                            message = msg,
                            isMine = msg.senderId == currentUserId,
                            onReply = { replyTarget = msg },
                            onForward = { forwardTarget = msg },
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Message", msg.content))
                                onShowToast("Copied to clipboard.")
                            },
                            onDelete = { onDeleteMessage(msg.id) },
                            onReport = { reportTarget = msg },
                            onOpenImage = { url -> onOpenImageViewer(url, msg.attachmentName ?: "Photo") },
                            onOpenVideo = { url -> onOpenVideoPlayer(url, msg.attachmentName ?: "Video") },
                            onOpenLink = { url -> openUrlSafely(context, url) }
                        )
                    }
                }
            }

            if (showScrollToBottom) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (filteredMessages.isNotEmpty()) {
                                listState.animateScrollToItem(filteredMessages.lastIndex)
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Scroll to latest message")
                }
            }
        }
    }

    // Forward Message Conversation Picker
    forwardTarget?.let { msg ->
        ModalBottomSheet(onDismissRequest = { forwardTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Forward Message To", style = MaterialTheme.typography.titleLarge)
                allConversations.forEach { conv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onForwardMessage(conv.id, msg)
                                forwardTarget = null
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(conv.title, conv.avatarUrl, conv.isOnline, size = 40.dp)
                        Text(conv.title, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    reportTarget?.let { msg ->
        ReportDialog(
            title = "Report Message",
            onDismiss = { reportTarget = null },
            onSubmit = { reason ->
                onReportMessage(msg, reason)
                reportTarget = null
            }
        )
    }

    // WhatsApp-style Contact Info & Chat Lock Bottom Sheet
    if (showContactInfoSheet && conversation != null) {
        val mediaCount = remember(messages) {
            messages.count { !it.isDeleted && (it.messageType == "image" || it.messageType == "video") }
        }
        val linkCount = remember(messages) {
            messages.count { !it.isDeleted && !it.linkUrl.isNullOrBlank() }
        }
        ModalBottomSheet(onDismissRequest = { showContactInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserAvatar(
                    name = conversation.title,
                    avatarUrl = conversation.avatarUrl,
                    isOnline = conversation.isOnline,
                    size = 76.dp
                )
                Text(
                    text = conversation.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (conversation.isOnline) "@${conversation.username} • Online"
                    else "@${conversation.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                // Quick Chat Stats
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = messages.count { !it.isDeleted }.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Messages",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = mediaCount.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Media",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = linkCount.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Links",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // WhatsApp-style Chat Lock Card
                Surface(
                    color = if (isChatLocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            showContactInfoSheet = false
                            if (isChatLocked) showRemoveLockDialog = true else showSetLockDialog = true
                        }
                        .testTag("contact_info_chat_lock_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isChatLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Chat lock",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chat Lock",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isChatLocked) "Locked with PIN • Message preview hidden"
                                else "Lock and hide this chat with a PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isChatLocked,
                            onCheckedChange = { wantLocked ->
                                showContactInfoSheet = false
                                if (wantLocked) showSetLockDialog = true else showRemoveLockDialog = true
                            },
                            modifier = Modifier.testTag("contact_info_chat_lock_switch")
                        )
                    }
                }

                conversation.peerUserId?.let { peerId ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showContactInfoSheet = false
                                onBlockPeer(peerId)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_info_block_button")
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Block")
                        }
                        OutlinedButton(
                            onClick = {
                                showContactInfoSheet = false
                                showReportPeerDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_info_report_button")
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Report")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showSetLockDialog) {
        SetChatLockPinDialog(
            chatTitle = conversation?.title ?: "this chat",
            onSavePin = { pin, confirmPin, onDone ->
                onLockConversation(pin, confirmPin, onDone)
            },
            onDismiss = { showSetLockDialog = false }
        )
    }

    if (showRemoveLockDialog) {
        RemoveChatLockDialog(
            chatTitle = conversation?.title ?: "this chat",
            onRemoveLock = { currentPin, onDone ->
                onRemoveConversationLock(currentPin, onDone)
            },
            onDismiss = { showRemoveLockDialog = false }
        )
    }

    if (showReportPeerDialog) {
        val peerId = conversation?.peerUserId
        if (peerId != null) {
            ReportDialog(
                title = "Report ${conversation.title}",
                onDismiss = { showReportPeerDialog = false },
                onSubmit = { reason ->
                    onReportPeer(peerId, reason)
                    showReportPeerDialog = false
                }
            )
        }
    }
}

@Composable
private fun DateSeparatorPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: MessageEntity,
    isMine: Boolean,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onOpenImage: (String) -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenLink: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleColor = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val textColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val metaColor = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
    else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Box {
            Surface(
                color = bubbleColor,
                tonalElevation = if (isMine) 0.dp else 2.dp,
                shadowElevation = 1.dp,
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (isMine) 20.dp else 6.dp,
                    bottomEnd = if (isMine) 6.dp else 20.dp
                ),
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .combinedClickable(
                        onClick = { menuExpanded = true },
                        onLongClick = { menuExpanded = true }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (message.isForwarded) {
                        Text(
                            text = "Forwarded",
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = metaColor
                        )
                    }

                    message.replyPreview?.let { preview ->
                        Surface(
                            color = textColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (message.isDeleted) {
                        Text(
                            text = "This message was deleted",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = metaColor
                        )
                    } else {
                        // Image Preview inside chat
                        if (message.messageType == "image" && !message.attachmentUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = message.attachmentUrl,
                                contentDescription = message.attachmentName ?: "Chat photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenImage(message.attachmentUrl) }
                            )
                        }

                        // Video Card inside chat
                        if (message.messageType == "video" && !message.attachmentUrl.isNullOrBlank()) {
                            Surface(
                                color = textColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenVideo(message.attachmentUrl) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PlayCircleFilled,
                                        contentDescription = "Play video",
                                        tint = textColor,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.attachmentName ?: "Shared Video",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatBytes(message.attachmentSizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = metaColor
                                        )
                                    }
                                }
                            }
                        }

                        // Rich OpenGraph Link Preview Card
                        if (!message.linkUrl.isNullOrBlank()) {
                            Surface(
                                color = textColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenLink(message.linkUrl) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!message.linkThumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = message.linkThumbnailUrl,
                                            contentDescription = "Link preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.linkTitle ?: message.linkUrl,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        message.linkDescription?.let {
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = metaColor,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = metaColor, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        if (message.content.isNotBlank()) {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor
                            )
                        }
                    }

                    // Timestamp + Sent/Delivered/Read Checkmarks
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = formatShortTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor
                        )
                        if (isMine && !message.isDeleted) {
                            when (message.status) {
                                "read" -> Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Read",
                                    tint = ReadReceiptBlue,
                                    modifier = Modifier.size(15.dp)
                                )
                                "delivered" -> Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = metaColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                else -> Icon(
                                    Icons.Default.Done,
                                    contentDescription = "Sent",
                                    tint = metaColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!message.isDeleted) {
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Reply") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                        onClick = { menuExpanded = false; onReply() }
                    )
                    DropdownMenuItem(
                        text = { Text("Forward") },
                        leadingIcon = { Icon(Icons.Default.Forward, contentDescription = null) },
                        onClick = { menuExpanded = false; onForward() }
                    )
                    if (message.content.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("Copy") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = { menuExpanded = false; onCopy() }
                        )
                    }
                    if (isMine) {
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Report Message") },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null) },
                            onClick = { menuExpanded = false; onReport() }
                        )
                    }
                }
            }
        }
    }
}
