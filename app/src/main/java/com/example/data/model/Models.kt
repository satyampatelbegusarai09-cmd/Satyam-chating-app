package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthSessionDto(
    @Json(name = "access_token") val accessToken: String = "",
    @Json(name = "refresh_token") val refreshToken: String = "",
    @Json(name = "expires_in") val expiresIn: Long = 3600L,
    @Json(name = "token_type") val tokenType: String = "bearer",
    @Json(name = "user") val user: AuthUserDto? = null
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "phone") val phone: String? = null,
    @Json(name = "email") val email: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SendOtpRequest(
    @Json(name = "phone") val phone: String,
    @Json(name = "create_user") val createUser: Boolean = true
)

@JsonClass(generateAdapter = true)
data class VerifyOtpRequest(
    @Json(name = "phone") val phone: String,
    @Json(name = "token") val token: String,
    @Json(name = "type") val type: String = "sms"
)

@JsonClass(generateAdapter = true)
data class PasswordLoginRequest(
    @Json(name = "phone") val phone: String,
    @Json(name = "password") val password: String
)

@JsonClass(generateAdapter = true)
data class UpdateAuthUserRequest(
    @Json(name = "password") val password: String
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequest(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class ProfileDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "username") val username: String = "",
    @Json(name = "phone_number") val phoneNumber: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "bio") val bio: String = "Hey there! I am using Satyam-Chating.",
    @Json(name = "role") val role: String = "user",
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "last_seen_at") val lastSeenAt: String = "",
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    @Json(name = "show_phone_to_contacts") val showPhoneToContacts: Boolean = false,
    @Json(name = "show_online_status") val showOnlineStatus: Boolean = true,
    @Json(name = "read_receipts_enabled") val readReceiptsEnabled: Boolean = true,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class PublicUserDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "username") val username: String = "",
    @Json(name = "masked_phone") val maskedPhone: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "bio") val bio: String = "",
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "last_seen_at") val lastSeenAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ConversationDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "is_group") val isGroup: Boolean = false,
    @Json(name = "title") val title: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "created_by") val createdBy: String = "",
    @Json(name = "last_message_preview") val lastMessagePreview: String? = null,
    @Json(name = "last_message_type") val lastMessageType: String = "text",
    @Json(name = "last_message_at") val lastMessageAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ConversationMemberDto(
    @Json(name = "conversation_id") val conversationId: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "unread_count") val unreadCount: Int = 0,
    @Json(name = "is_muted") val isMuted: Boolean = false,
    @Json(name = "profiles") val profile: ProfileDto? = null,
    @Json(name = "conversations") val conversation: ConversationDto? = null
)

@JsonClass(generateAdapter = true)
data class MessageDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "conversation_id") val conversationId: String = "",
    @Json(name = "sender_id") val senderId: String = "",
    @Json(name = "message_type") val messageType: String = "text",
    @Json(name = "content") val content: String = "",
    @Json(name = "reply_to_message_id") val replyToMessageId: String? = null,
    @Json(name = "reply_preview") val replyPreview: String? = null,
    @Json(name = "is_forwarded") val isForwarded: Boolean = false,
    @Json(name = "link_url") val linkUrl: String? = null,
    @Json(name = "link_title") val linkTitle: String? = null,
    @Json(name = "link_description") val linkDescription: String? = null,
    @Json(name = "link_thumbnail_url") val linkThumbnailUrl: String? = null,
    @Json(name = "status") val status: String = "sent",
    @Json(name = "is_deleted") val isDeleted: Boolean = false,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "message_attachments") val attachments: List<AttachmentDto>? = null
)

@JsonClass(generateAdapter = true)
data class AttachmentDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "message_id") val messageId: String = "",
    @Json(name = "conversation_id") val conversationId: String = "",
    @Json(name = "uploader_id") val uploaderId: String = "",
    @Json(name = "media_type") val mediaType: String = "image",
    @Json(name = "storage_path") val storagePath: String = "",
    @Json(name = "file_name") val fileName: String = "",
    @Json(name = "mime_type") val mimeType: String = "",
    @Json(name = "file_size_bytes") val fileSizeBytes: Long = 0L,
    @Json(name = "thumbnail_path") val thumbnailPath: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ContactDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "owner_id") val ownerId: String = "",
    @Json(name = "contact_user_id") val contactUserId: String = "",
    @Json(name = "nickname") val nickname: String? = null,
    @Json(name = "status") val status: String = "accepted",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "profiles") val profile: ProfileDto? = null
)

@JsonClass(generateAdapter = true)
data class UserBlockDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "blocker_id") val blockerId: String = "",
    @Json(name = "blocked_id") val blockedId: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "profiles") val profile: ProfileDto? = null
)

@JsonClass(generateAdapter = true)
data class NotificationDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "actor_id") val actorId: String? = null,
    @Json(name = "type") val type: String = "new_message",
    @Json(name = "title") val title: String = "",
    @Json(name = "body") val body: String = "",
    @Json(name = "reference_id") val referenceId: String? = null,
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class UserReportDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "reporter_id") val reporterId: String = "",
    @Json(name = "reported_user_id") val reportedUserId: String? = null,
    @Json(name = "reported_message_id") val reportedMessageId: String? = null,
    @Json(name = "reported_message_snapshot") val reportedMessageSnapshot: String? = null,
    @Json(name = "reason") val reason: String = "",
    @Json(name = "status") val status: String = "open",
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AdminDashboardStatsDto(
    @Json(name = "total_users") val totalUsers: Int = 0,
    @Json(name = "active_users") val activeUsers: Int = 0,
    @Json(name = "suspended_users") val suspendedUsers: Int = 0,
    @Json(name = "total_conversations") val totalConversations: Int = 0,
    @Json(name = "total_messages") val totalMessages: Int = 0,
    @Json(name = "open_reports") val openReports: Int = 0
)

@JsonClass(generateAdapter = true)
data class SignedUrlRequest(
    @Json(name = "expiresIn") val expiresIn: Int = 3600
)

@JsonClass(generateAdapter = true)
data class SignedUrlResponse(
    @Json(name = "signedURL") val signedUrl: String = ""
)

data class LinkPreviewData(
    val url: String,
    val title: String,
    val description: String?,
    val thumbnailUrl: String?
)
