package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.local.BlockEntity
import com.example.data.local.ContactEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.LocalReportEntity
import com.example.data.local.LocalSecurity
import com.example.data.local.MessageEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.SatyamDao
import com.example.data.model.PublicUserDto
import com.example.data.model.Validators
import com.example.data.remote.LinkPreviewFetcher
import com.example.data.remote.ProgressRequestBody
import com.example.data.remote.SupabaseApi
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseServiceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import java.io.File
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val api: SupabaseApi,
    private val authRepository: AuthRepository,
    private val dao: SatyamDao
) {
    fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> = dao.observeMessages(conversationId)
    fun observeSharedImages(): Flow<List<MessageEntity>> = dao.observeMediaMessages("image")
    fun observeSharedVideos(): Flow<List<MessageEntity>> = dao.observeMediaMessages("video")
    fun observeSharedLinks(): Flow<List<MessageEntity>> = dao.observeMediaMessages("link")
    fun observeContacts(): Flow<List<ContactEntity>> = dao.observeContacts()
    fun observeNotifications(): Flow<List<NotificationEntity>> = dao.observeNotifications()
    fun observeBlocks(): Flow<List<BlockEntity>> = dao.observeBlocks()

    suspend fun ensurePersonalSavedChat(userId: String, fullName: String, username: String, avatarUrl: String?) = withContext(Dispatchers.IO) {
        if (SupabaseConfig.isConfigured) return@withContext
        val existing = dao.getConversationByPeer(userId)
        if (existing == null) {
            dao.upsertConversation(
                ConversationEntity(
                    id = "saved_$userId",
                    peerUserId = userId,
                    title = "Saved Messages ($fullName)",
                    username = username,
                    avatarUrl = avatarUrl,
                    lastMessagePreview = "Send messages, photos, videos, or links here",
                    lastMessageType = "text",
                    lastMessageAt = AuthRepository.utcNowIso(),
                    unreadCount = 0,
                    isOnline = true,
                    isMuted = false
                )
            )
        }
    }

    suspend fun syncConversations(): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
        if (!SupabaseConfig.isConfigured) {
            dao.getLocalUserById(session.userId)?.let { me ->
                ensurePersonalSavedChat(me.id, me.fullName, me.username, me.avatarUrl)
            }
            return@withContext Result.success(Unit)
        }
        runCatching {
            val myMembershipsResp = api.getConversationMembers(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                userIdFilter = "eq.${session.userId}"
            )
            if (!myMembershipsResp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(myMembershipsResp, "Could not load conversations."))
            }
            val memberships = myMembershipsResp.body().orEmpty()
            val entities = memberships.mapNotNull { member ->
                val conv = member.conversation ?: return@mapNotNull null
                val allMembersResp = api.getConversationMembers(
                    apiKey = SupabaseConfig.anonKey,
                    bearer = "Bearer ${session.accessToken}",
                    conversationIdFilter = "eq.${conv.id}"
                )
                val peer = allMembersResp.body().orEmpty().firstOrNull { it.userId != session.userId }?.profile
                val existingLocal = dao.getConversationById(conv.id)
                ConversationEntity(
                    id = conv.id,
                    peerUserId = peer?.id ?: "",
                    title = conv.title?.ifBlank { null } ?: peer?.fullName ?: "Conversation",
                    username = peer?.username ?: "",
                    avatarUrl = conv.avatarUrl ?: peer?.avatarUrl,
                    lastMessagePreview = conv.lastMessagePreview ?: "Start chatting",
                    lastMessageType = conv.lastMessageType,
                    lastMessageAt = conv.lastMessageAt,
                    unreadCount = member.unreadCount,
                    isOnline = peer?.let { it.showOnlineStatus && it.isOnline } ?: false,
                    isMuted = member.isMuted,
                    isLocked = existingLocal?.isLocked ?: false,
                    lockPinHash = existingLocal?.lockPinHash
                )
            }
            dao.upsertConversations(entities)
            Unit
        }
    }

    suspend fun syncMessages(conversationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
        if (!SupabaseConfig.isConfigured) {
            dao.clearUnreadCount(conversationId)
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.getMessages(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                convIdFilter = "eq.$conversationId"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not load messages."))
            }
            val entities = resp.body().orEmpty().map { dto ->
                val attachment = dto.attachments?.firstOrNull()
                val signedUrl = attachment?.storagePath?.let { resolveSignedMediaUrl(session.accessToken, it) }
                MessageEntity(
                    id = dto.id,
                    conversationId = dto.conversationId,
                    senderId = dto.senderId,
                    messageType = dto.messageType,
                    content = dto.content,
                    replyToMessageId = dto.replyToMessageId,
                    replyPreview = dto.replyPreview,
                    isForwarded = dto.isForwarded,
                    linkUrl = dto.linkUrl,
                    linkTitle = dto.linkTitle,
                    linkDescription = dto.linkDescription,
                    linkThumbnailUrl = dto.linkThumbnailUrl,
                    attachmentUrl = signedUrl,
                    attachmentStoragePath = attachment?.storagePath,
                    attachmentName = attachment?.fileName,
                    attachmentSizeBytes = attachment?.fileSizeBytes ?: 0L,
                    attachmentMimeType = attachment?.mimeType,
                    status = dto.status,
                    isDeleted = dto.isDeleted,
                    createdAt = dto.createdAt
                )
            }
            dao.upsertMessages(entities)
            markConversationRead(conversationId)
            Unit
        }
    }

    suspend fun markConversationRead(conversationId: String) = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext
        dao.clearUnreadCount(conversationId)
        if (!SupabaseConfig.isConfigured) return@withContext
        runCatching {
            api.updateConversationMember(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                convIdFilter = "eq.$conversationId",
                userIdFilter = "eq.${session.userId}",
                payload = mapOf("unread_count" to 0)
            )
        }
    }

    suspend fun sendTextOrLinkMessage(
        conversationId: String,
        rawText: String,
        replyTo: MessageEntity? = null,
        isForwarded: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val text = rawText.trim()
        if (text.isEmpty() || text.length > 4000) {
            return@withContext Result.failure(IllegalArgumentException("Message must be 1–4000 characters."))
        }
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        val detectedUrl = Validators.extractFirstValidUrl(text)
        val linkPreview = detectedUrl?.let { LinkPreviewFetcher.fetchPreview(it) }
        val messageType = if (detectedUrl != null) "link" else "text"

        if (!SupabaseConfig.isConfigured) {
            val now = AuthRepository.utcNowIso()
            val msg = MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                senderId = session.userId,
                messageType = messageType,
                content = text,
                replyToMessageId = replyTo?.id,
                replyPreview = replyTo?.let { it.content.ifBlank { "[${it.messageType}]" }.take(180) },
                isForwarded = isForwarded,
                linkUrl = linkPreview?.url,
                linkTitle = linkPreview?.title,
                linkDescription = linkPreview?.description,
                linkThumbnailUrl = linkPreview?.thumbnailUrl,
                attachmentUrl = null,
                attachmentStoragePath = null,
                attachmentName = null,
                attachmentSizeBytes = 0L,
                attachmentMimeType = null,
                status = "delivered",
                isDeleted = false,
                createdAt = now
            )
            dao.upsertMessage(msg)
            dao.updateConversationPreview(
                conversationId = conversationId,
                preview = linkPreview?.title ?: text.take(120),
                type = messageType,
                time = now
            )
            return@withContext Result.success(Unit)
        }

        runCatching {
            val payload = mutableMapOf<String, Any?>(
                "conversation_id" to conversationId,
                "sender_id" to session.userId,
                "message_type" to messageType,
                "content" to text,
                "is_forwarded" to isForwarded,
                "status" to "sent"
            )
            if (replyTo != null) {
                payload["reply_to_message_id"] = replyTo.id
                payload["reply_preview"] = replyTo.content.ifBlank { "[${replyTo.messageType}]" }.take(180)
            }
            if (linkPreview != null) {
                payload["link_url"] = linkPreview.url
                payload["link_title"] = linkPreview.title
                payload["link_description"] = linkPreview.description
                payload["link_thumbnail_url"] = linkPreview.thumbnailUrl
            }

            val resp = api.insertMessage(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = payload
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Failed to send message."))
            }
            val inserted = resp.body()?.firstOrNull()
            if (inserted != null) {
                dao.upsertMessage(
                    MessageEntity(
                        id = inserted.id,
                        conversationId = inserted.conversationId,
                        senderId = inserted.senderId,
                        messageType = inserted.messageType,
                        content = inserted.content,
                        replyToMessageId = inserted.replyToMessageId,
                        replyPreview = inserted.replyPreview,
                        isForwarded = inserted.isForwarded,
                        linkUrl = inserted.linkUrl,
                        linkTitle = inserted.linkTitle,
                        linkDescription = inserted.linkDescription,
                        linkThumbnailUrl = inserted.linkThumbnailUrl,
                        attachmentUrl = null,
                        attachmentStoragePath = null,
                        attachmentName = null,
                        attachmentSizeBytes = 0L,
                        attachmentMimeType = null,
                        status = inserted.status,
                        isDeleted = inserted.isDeleted,
                        createdAt = inserted.createdAt
                    )
                )
            }
            syncConversations()
            Unit
        }
    }

    suspend fun sendMediaMessage(
        conversationId: String,
        uri: Uri,
        isVideo: Boolean,
        caption: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        runCatching {
            val mime = context.contentResolver.getType(uri) ?: if (isVideo) "video/mp4" else "image/jpeg"
            val allowed = if (isVideo) mime.startsWith("video/") else mime.startsWith("image/")
            if (!allowed) {
                throw IllegalArgumentException(if (isVideo) "Select a valid video file." else "Select a valid image file.")
            }
            val (fileName, fileSize) = queryFileMeta(uri, isVideo)
            val maxSize = if (isVideo) Validators.MAX_VIDEO_BYTES else Validators.MAX_IMAGE_BYTES
            if (fileSize > maxSize) {
                val limitMb = maxSize / (1024L * 1024L)
                throw IllegalArgumentException("File exceeds the ${limitMb} MB size limit.")
            }
            val mediaType = if (isVideo) "video" else "image"
            val ext = fileName.substringAfterLast('.', if (isVideo) "mp4" else "jpg").lowercase()

            if (!SupabaseConfig.isConfigured) {
                val dir = File(context.filesDir, "chat_media/$conversationId").apply { mkdirs() }
                val dest = File(dir, "${UUID.randomUUID()}.$ext")
                var copied = 0L
                val buf = ByteArray(16 * 1024)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out ->
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            out.write(buf, 0, n)
                            copied += n
                            if (fileSize > 0) {
                                onProgress((copied.toFloat() / fileSize.toFloat()).coerceIn(0.05f, 1f))
                            }
                        }
                    }
                } ?: throw IllegalStateException("Unable to read selected file.")
                onProgress(1f)
                val now = AuthRepository.utcNowIso()
                val localUrl = Uri.fromFile(dest).toString()
                dao.upsertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conversationId,
                        senderId = session.userId,
                        messageType = mediaType,
                        content = caption.trim().take(1000),
                        replyToMessageId = null,
                        replyPreview = null,
                        isForwarded = false,
                        linkUrl = null,
                        linkTitle = null,
                        linkDescription = null,
                        linkThumbnailUrl = null,
                        attachmentUrl = localUrl,
                        attachmentStoragePath = dest.absolutePath,
                        attachmentName = fileName.take(200),
                        attachmentSizeBytes = copied,
                        attachmentMimeType = mime,
                        status = "delivered",
                        isDeleted = false,
                        createdAt = now
                    )
                )
                dao.updateConversationPreview(
                    conversationId = conversationId,
                    preview = if (isVideo) "🎬 Video" else "📷 Photo",
                    type = mediaType,
                    time = now
                )
                return@runCatching
            }

            if (fileSize <= 0L) throw IllegalArgumentException("Could not determine file size.")
            val storagePath = "$conversationId/${UUID.randomUUID()}.$ext"
            val progressBody = ProgressRequestBody(
                contentType = mime.toMediaTypeOrNull(),
                contentLengthBytes = fileSize,
                inputStreamProvider = { context.contentResolver.openInputStream(uri) },
                onProgress = onProgress
            )
            val uploadResp = api.uploadStorageObject(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                bucket = "chat-media",
                path = storagePath,
                body = progressBody
            )
            if (!uploadResp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(uploadResp, "Media upload failed."))
            }

            val msgResp = api.insertMessage(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf(
                    "conversation_id" to conversationId,
                    "sender_id" to session.userId,
                    "message_type" to mediaType,
                    "content" to caption.trim().take(1000),
                    "status" to "sent"
                )
            )
            if (!msgResp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(msgResp, "Could not save media message."))
            }
            val insertedMsg = msgResp.body()?.firstOrNull()
                ?: throw IllegalStateException("Inserted message missing.")

            val attResp = api.insertAttachment(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf(
                    "message_id" to insertedMsg.id,
                    "conversation_id" to conversationId,
                    "uploader_id" to session.userId,
                    "media_type" to mediaType,
                    "storage_path" to storagePath,
                    "file_name" to fileName.take(200),
                    "mime_type" to mime,
                    "file_size_bytes" to fileSize
                )
            )
            if (!attResp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(attResp, "Could not register media metadata."))
            }
            syncMessages(conversationId)
            syncConversations()
            Unit
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            dao.markMessageDeleted(messageId)
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.updateMessage(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.$messageId",
                payload = mapOf("is_deleted" to true, "content" to "")
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not delete message."))
            }
            dao.markMessageDeleted(messageId)
            Unit
        }
    }

    suspend fun searchUsers(query: String): Result<List<PublicUserDto>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext Result.success(emptyList())
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            val matches = dao.searchLocalUsers(excludeId = session.userId, query = clean).map { u ->
                PublicUserDto(
                    id = u.id,
                    fullName = u.fullName,
                    username = u.username,
                    maskedPhone = Validators.maskPhone(u.phoneNumber),
                    avatarUrl = u.avatarUrl,
                    bio = u.bio,
                    isOnline = u.showOnlineStatus && u.isOnline,
                    lastSeenAt = u.createdAt
                )
            }
            return@withContext Result.success(matches)
        }
        runCatching {
            val resp = api.searchUsersSafe(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf("search_query" to clean)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "User search failed."))
            }
            resp.body().orEmpty()
        }
    }

    suspend fun startConversationWithUser(targetUserId: String): Result<String> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            if (dao.isUserBlocked(targetUserId)) {
                return@withContext Result.failure(IllegalStateException("Unblock this user first to start a conversation."))
            }
            val existing = dao.getConversationByPeer(targetUserId)
            if (existing != null) return@withContext Result.success(existing.id)
            val peer = dao.getLocalUserById(targetUserId)
            val savedContact = dao.getContactByUserId(targetUserId)
            val displayName = peer?.fullName ?: savedContact?.fullName ?: targetUserId
            val displayUsername = peer?.username ?: savedContact?.username ?: "contact"
            val displayAvatar = peer?.avatarUrl ?: savedContact?.avatarUrl
            val displayOnline = peer?.let { it.showOnlineStatus && it.isOnline } ?: (savedContact?.isOnline ?: false)
            val ids = listOf(session.userId, targetUserId).sorted()
            val convId = "direct_${ids[0]}_${ids[1]}"
            dao.upsertConversation(
                ConversationEntity(
                    id = convId,
                    peerUserId = targetUserId,
                    title = displayName,
                    username = displayUsername,
                    avatarUrl = displayAvatar,
                    lastMessagePreview = "Tap to start chatting",
                    lastMessageType = "text",
                    lastMessageAt = AuthRepository.utcNowIso(),
                    unreadCount = 0,
                    isOnline = displayOnline,
                    isMuted = false
                )
            )
            return@withContext Result.success(convId)
        }
        runCatching {
            val resp = api.getOrCreateDirectConversation(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf("target_user_id" to targetUserId)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not open conversation."))
            }
            val convId = resp.body()?.trim('"').orEmpty()
            if (convId.isBlank()) throw IllegalStateException("Conversation ID missing.")
            syncConversations()
            convId
        }
    }

    suspend fun addContactAndStartChat(fullName: String, rawPhone: String, myDisplayName: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = fullName.trim()
        val normalized = Validators.normalizePhone(rawPhone)
        if (cleanName.length !in 2..80) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid contact name (2–80 characters)."))
        }
        if (!Validators.isValidPhone(normalized)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid mobile number with country code (e.g. +919876543210)."))
        }
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))

        if (!SupabaseConfig.isConfigured) {
            val registeredPeer = dao.getLocalUserByPhone(normalized)
            val peerId = registeredPeer?.id ?: "contact_${normalized.filter { it.isDigit() }}"
            val peerName = registeredPeer?.fullName ?: cleanName
            val peerUsername = registeredPeer?.username ?: cleanName.lowercase().filter { it.isLetterOrDigit() }.take(18).ifBlank { "user" }
            val now = AuthRepository.utcNowIso()

            dao.upsertContact(
                ContactEntity(
                    id = "contact_${session.userId}_$peerId",
                    contactUserId = peerId,
                    fullName = peerName,
                    username = peerUsername,
                    maskedPhone = Validators.maskPhone(normalized),
                    avatarUrl = registeredPeer?.avatarUrl,
                    bio = registeredPeer?.bio ?: "Available on Satyam-Chating",
                    isOnline = registeredPeer?.let { it.showOnlineStatus && it.isOnline } ?: true,
                    status = "accepted",
                    createdAt = now
                )
            )

            val existingConv = dao.getConversationByPeer(peerId)
            val convId = existingConv?.id ?: "direct_${listOf(session.userId, peerId).sorted().joinToString("_")}"
            if (existingConv == null) {
                dao.upsertConversation(
                    ConversationEntity(
                        id = convId,
                        peerUserId = peerId,
                        title = peerName,
                        username = peerUsername,
                        avatarUrl = registeredPeer?.avatarUrl,
                        lastMessagePreview = "Tap to start chatting",
                        lastMessageType = "text",
                        lastMessageAt = now,
                        unreadCount = 0,
                        isOnline = registeredPeer?.let { it.showOnlineStatus && it.isOnline } ?: true,
                        isMuted = false
                    )
                )
            }
            return@withContext Result.success(convId)
        }

        val matches = searchUsers(normalized).getOrElse { return@withContext Result.failure(it) }
        val user = matches.firstOrNull()
            ?: return@withContext Result.failure(IllegalStateException("No registered Satyam-Chating account found for $normalized."))
        addContact(user.id, myDisplayName)
        startConversationWithUser(user.id)
    }

    suspend fun lockConversation(conversationId: String, pin: String, confirmPin: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanPin = pin.trim()
        if (cleanPin.length !in 4..6 || !cleanPin.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("Chat Lock PIN must be 4 to 6 digits."))
        }
        if (cleanPin != confirmPin.trim()) {
            return@withContext Result.failure(IllegalArgumentException("PIN and Confirm PIN do not match."))
        }
        val hashed = LocalSecurity.hashPassword(cleanPin)
        dao.setConversationLock(conversationId, isLocked = true, lockPinHash = hashed)
        Result.success(Unit)
    }

    suspend fun verifyConversationPin(conversationId: String, pin: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val conv = dao.getConversationById(conversationId)
            ?: return@withContext Result.failure(IllegalStateException("Conversation not found."))
        val storedHash = conv.lockPinHash
        if (!conv.isLocked || storedHash.isNullOrBlank()) {
            return@withContext Result.success(true)
        }
        Result.success(LocalSecurity.verifyPassword(pin.trim(), storedHash))
    }

    suspend fun removeConversationLock(conversationId: String, currentPin: String): Result<Unit> = withContext(Dispatchers.IO) {
        val valid = verifyConversationPin(conversationId, currentPin).getOrElse {
            return@withContext Result.failure(it)
        }
        if (!valid) {
            return@withContext Result.failure(IllegalArgumentException("Incorrect Chat Lock PIN."))
        }
        dao.setConversationLock(conversationId, isLocked = false, lockPinHash = null)
        Result.success(Unit)
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteMessagesForConversation(conversationId)
            dao.deleteConversationById(conversationId)
            Unit
        }
    }

    suspend fun syncContacts(): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) return@withContext Result.success(Unit)
        runCatching {
            val resp = api.getContacts(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                ownerIdFilter = "eq.${session.userId}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not load contacts."))
            }
            val list = resp.body().orEmpty().map { dto ->
                val p = dto.profile
                ContactEntity(
                    id = dto.id,
                    contactUserId = dto.contactUserId,
                    fullName = p?.fullName ?: dto.nickname ?: "Contact",
                    username = p?.username ?: "",
                    maskedPhone = Validators.maskPhone(p?.phoneNumber),
                    avatarUrl = p?.avatarUrl,
                    bio = p?.bio ?: "",
                    isOnline = p?.let { it.showOnlineStatus && it.isOnline } ?: false,
                    status = dto.status,
                    createdAt = dto.createdAt
                )
            }
            dao.upsertContacts(list)
            Unit
        }
    }

    suspend fun addContact(targetUserId: String, senderName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            val peer = dao.getLocalUserById(targetUserId)
                ?: return@withContext Result.failure(IllegalStateException("User not found."))
            val now = AuthRepository.utcNowIso()
            dao.upsertContact(
                ContactEntity(
                    id = "contact_${session.userId}_$targetUserId",
                    contactUserId = peer.id,
                    fullName = peer.fullName,
                    username = peer.username,
                    maskedPhone = Validators.maskPhone(peer.phoneNumber),
                    avatarUrl = peer.avatarUrl,
                    bio = peer.bio,
                    isOnline = peer.showOnlineStatus && peer.isOnline,
                    status = "accepted",
                    createdAt = now
                )
            )
            dao.upsertNotification(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = "contact_request",
                    title = "Contact Added",
                    body = "${peer.fullName} (@${peer.username}) has been added to your contacts.",
                    referenceId = peer.id,
                    isRead = false,
                    createdAt = now
                )
            )
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.insertContact(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf(
                    "owner_id" to session.userId,
                    "contact_user_id" to targetUserId,
                    "status" to "accepted"
                )
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not add contact."))
            }
            runCatching {
                api.insertNotification(
                    apiKey = SupabaseConfig.anonKey,
                    bearer = "Bearer ${session.accessToken}",
                    payload = mapOf(
                        "user_id" to targetUserId,
                        "actor_id" to session.userId,
                        "type" to "contact_request",
                        "title" to "New Contact Added",
                        "body" to "$senderName added you to their contacts on Satyam-Chating.",
                        "reference_id" to session.userId
                    )
                )
            }
            syncContacts()
            Unit
        }
    }

    suspend fun removeContact(targetUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            dao.deleteContactByUserId(targetUserId)
            return@withContext Result.success(Unit)
        }
        runCatching {
            api.deleteContact(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                ownerIdFilter = "eq.${session.userId}",
                contactUserIdFilter = "eq.$targetUserId"
            )
            dao.deleteContactByUserId(targetUserId)
            Unit
        }
    }

    suspend fun syncBlocks(): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) return@withContext Result.success(Unit)
        runCatching {
            val resp = api.getBlocks(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                blockerIdFilter = "eq.${session.userId}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not load blocked users."))
            }
            val list = resp.body().orEmpty().map { dto ->
                BlockEntity(
                    id = dto.id,
                    blockedUserId = dto.blockedId,
                    fullName = dto.profile?.fullName ?: "Blocked User",
                    username = dto.profile?.username ?: "",
                    avatarUrl = dto.profile?.avatarUrl,
                    createdAt = dto.createdAt
                )
            }
            dao.upsertBlocks(list)
            Unit
        }
    }

    suspend fun blockUser(targetUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            val peer = dao.getLocalUserById(targetUserId)
            dao.upsertBlock(
                BlockEntity(
                    id = "block_${session.userId}_$targetUserId",
                    blockedUserId = targetUserId,
                    fullName = peer?.fullName ?: "Blocked User",
                    username = peer?.username ?: "",
                    avatarUrl = peer?.avatarUrl,
                    createdAt = AuthRepository.utcNowIso()
                )
            )
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.insertBlock(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = mapOf("blocker_id" to session.userId, "blocked_id" to targetUserId)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not block user."))
            }
            syncBlocks()
            Unit
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            dao.deleteBlockByUserId(targetUserId)
            return@withContext Result.success(Unit)
        }
        runCatching {
            api.deleteBlock(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                blockerIdFilter = "eq.${session.userId}",
                blockedIdFilter = "eq.$targetUserId"
            )
            dao.deleteBlockByUserId(targetUserId)
            Unit
        }
    }

    suspend fun reportUserOrMessage(
        reportedUserId: String?,
        reportedMessageId: String?,
        messageSnapshot: String?,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return@withContext Result.failure(IllegalArgumentException("Please provide a short reason for your report."))
        }
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) {
            dao.insertLocalReport(
                LocalReportEntity(
                    id = UUID.randomUUID().toString(),
                    reporterId = session.userId,
                    reportedUserId = reportedUserId,
                    reportedMessageId = reportedMessageId,
                    reportedMessageSnapshot = messageSnapshot?.take(1000),
                    reason = cleanReason.take(500),
                    status = "open",
                    createdAt = AuthRepository.utcNowIso()
                )
            )
            return@withContext Result.success(Unit)
        }
        runCatching {
            val payload = mutableMapOf<String, Any?>(
                "reporter_id" to session.userId,
                "reason" to cleanReason.take(500)
            )
            reportedUserId?.let { payload["reported_user_id"] = it }
            reportedMessageId?.let { payload["reported_message_id"] = it }
            messageSnapshot?.let { payload["reported_message_snapshot"] = it.take(1000) }
            val resp = api.insertReport(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = payload
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not submit report."))
            }
            Unit
        }
    }

    suspend fun syncNotifications(): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
        if (!SupabaseConfig.isConfigured) return@withContext Result.success(Unit)
        runCatching {
            val resp = api.getNotifications(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                userIdFilter = "eq.${session.userId}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not load notifications."))
            }
            val list = resp.body().orEmpty().map {
                NotificationEntity(
                    id = it.id,
                    type = it.type,
                    title = it.title,
                    body = it.body,
                    referenceId = it.referenceId,
                    isRead = it.isRead,
                    createdAt = it.createdAt
                )
            }
            dao.upsertNotifications(list)
            Unit
        }
    }

    suspend fun markNotificationRead(id: String) = withContext(Dispatchers.IO) {
        dao.markNotificationRead(id)
        if (!SupabaseConfig.isConfigured) return@withContext
        val session = authRepository.getValidSession() ?: return@withContext
        runCatching {
            api.updateNotification(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.$id",
                payload = mapOf("is_read" to true)
            )
        }
    }

    suspend fun downloadImageToGallery(imageUrl: String, fileName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes: ByteArray = if (imageUrl.startsWith("file://")) {
                val path = Uri.parse(imageUrl).path ?: throw IllegalArgumentException("Invalid local image path.")
                File(path).readBytes()
            } else {
                if (!Validators.isSafeHttpUrl(imageUrl)) {
                    throw IllegalArgumentException("Invalid image URL.")
                }
                val request = Request.Builder().url(imageUrl).get().build()
                SupabaseServiceFactory.okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Download failed (HTTP ${resp.code}).")
                    resp.body?.bytes() ?: throw IllegalStateException("Empty image body.")
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName.ifBlank { "SatyamChating_${System.currentTimeMillis()}.jpg" })
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SatyamChating")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore gallery entry.")
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not write image file.")
            Unit
        }
    }

    private suspend fun resolveSignedMediaUrl(accessToken: String, storagePath: String): String? {
        return runCatching {
            val resp = api.createSignedUrl(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer $accessToken",
                bucket = "chat-media",
                path = storagePath
            )
            val signed = resp.body()?.signedUrl.orEmpty()
            if (signed.startsWith("http")) signed
            else if (signed.isNotBlank()) "${SupabaseConfig.baseUrl}/storage/v1$signed"
            else null
        }.getOrNull()
    }

    private fun queryFileMeta(uri: Uri, isVideo: Boolean): Pair<String, Long> {
        var name = if (isVideo) "video_${System.currentTimeMillis()}.mp4" else "image_${System.currentTimeMillis()}.jpg"
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        return name to size
    }
}
