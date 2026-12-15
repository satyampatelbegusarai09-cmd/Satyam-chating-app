package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "local_users",
    indices = [Index(value = ["phoneNumber"], unique = true), Index(value = ["username"], unique = true)]
)
data class LocalUserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val username: String,
    val phoneNumber: String,
    val passwordHash: String,
    val avatarUrl: String?,
    val bio: String,
    val role: String,
    val isOnline: Boolean,
    val isSuspended: Boolean,
    val showPhoneToContacts: Boolean,
    val showOnlineStatus: Boolean,
    val readReceiptsEnabled: Boolean,
    val createdAt: String
)

@Entity(tableName = "local_reports")
data class LocalReportEntity(
    @PrimaryKey val id: String,
    val reporterId: String,
    val reportedUserId: String?,
    val reportedMessageId: String?,
    val reportedMessageSnapshot: String?,
    val reason: String,
    val status: String,
    val createdAt: String
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val peerUserId: String,
    val title: String,
    val username: String,
    val avatarUrl: String?,
    val lastMessagePreview: String,
    val lastMessageType: String,
    val lastMessageAt: String,
    val unreadCount: Int,
    val isOnline: Boolean,
    val isMuted: Boolean,
    val isLocked: Boolean = false,
    val lockPinHash: String? = null
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val messageType: String,
    val content: String,
    val replyToMessageId: String?,
    val replyPreview: String?,
    val isForwarded: Boolean,
    val linkUrl: String?,
    val linkTitle: String?,
    val linkDescription: String?,
    val linkThumbnailUrl: String?,
    val attachmentUrl: String?,
    val attachmentStoragePath: String?,
    val attachmentName: String?,
    val attachmentSizeBytes: Long,
    val attachmentMimeType: String?,
    val status: String,
    val isDeleted: Boolean,
    val createdAt: String
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val id: String,
    val contactUserId: String,
    val fullName: String,
    val username: String,
    val maskedPhone: String?,
    val avatarUrl: String?,
    val bio: String,
    val isOnline: Boolean,
    val status: String,
    val createdAt: String
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val body: String,
    val referenceId: String?,
    val isRead: Boolean,
    val createdAt: String
)

@Entity(tableName = "user_blocks")
data class BlockEntity(
    @PrimaryKey val id: String,
    val blockedUserId: String,
    val fullName: String,
    val username: String,
    val avatarUrl: String?,
    val createdAt: String
)

@Dao
interface SatyamDao {
    // --- Local Users (for on-device OTP mode) ---
    @Query("SELECT * FROM local_users WHERE id = :id LIMIT 1")
    suspend fun getLocalUserById(id: String): LocalUserEntity?

    @Query("SELECT * FROM local_users WHERE phoneNumber = :phone LIMIT 1")
    suspend fun getLocalUserByPhone(phone: String): LocalUserEntity?

    @Query("SELECT * FROM local_users WHERE lower(username) = lower(:username) LIMIT 1")
    suspend fun getLocalUserByUsername(username: String): LocalUserEntity?

    @Query("SELECT COUNT(*) FROM local_users")
    suspend fun countLocalUsers(): Int

    @Query("SELECT * FROM local_users ORDER BY createdAt DESC")
    suspend fun getAllLocalUsers(): List<LocalUserEntity>

    @Query(
        "SELECT * FROM local_users WHERE id != :excludeId AND isSuspended = 0 AND " +
            "(lower(username) LIKE '%' || lower(:query) || '%' OR lower(fullName) LIKE '%' || lower(:query) || '%' OR phoneNumber = :query) " +
            "ORDER BY isOnline DESC, fullName ASC LIMIT 25"
    )
    suspend fun searchLocalUsers(excludeId: String, query: String): List<LocalUserEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalUser(user: LocalUserEntity)

    @Query("UPDATE local_users SET isSuspended = :suspended WHERE id = :userId")
    suspend fun setLocalUserSuspended(userId: String, suspended: Boolean)

    @Query("UPDATE local_users SET isOnline = :online WHERE id = :userId")
    suspend fun setLocalUserOnline(userId: String, online: Boolean)

    // --- Local Reports ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocalReport(report: LocalReportEntity)

    @Query("SELECT * FROM local_reports ORDER BY createdAt DESC")
    suspend fun getAllLocalReports(): List<LocalReportEntity>

    @Query("UPDATE local_reports SET status = :status WHERE id = :reportId")
    suspend fun updateLocalReportStatus(reportId: String, status: String)

    // --- Conversations & Messages ---
    @Query("SELECT * FROM conversations ORDER BY lastMessageAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE peerUserId = :peerUserId LIMIT 1")
    suspend fun getConversationByPeer(peerUserId: String): ConversationEntity?

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun countConversations(): Int

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun countMessages(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(items: List<ConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(item: ConversationEntity)

    @Query("UPDATE conversations SET lastMessagePreview = :preview, lastMessageType = :type, lastMessageAt = :time WHERE id = :conversationId")
    suspend fun updateConversationPreview(conversationId: String, preview: String, type: String, time: String)

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversationById(conversationId: String): ConversationEntity?

    @Query("UPDATE conversations SET isLocked = :isLocked, lockPinHash = :lockPinHash WHERE id = :conversationId")
    suspend fun setConversationLock(conversationId: String, isLocked: Boolean, lockPinHash: String?)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :conversationId")
    suspend fun clearUnreadCount(conversationId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversationById(conversationId: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE messageType = :type AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeMediaMessages(type: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(items: List<MessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(item: MessageEntity)

    @Query("UPDATE messages SET isDeleted = 1, content = '' WHERE id = :messageId")
    suspend fun markMessageDeleted(messageId: String)

    @Query("SELECT * FROM contacts ORDER BY isOnline DESC, fullName ASC")
    fun observeContacts(): Flow<List<ContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContacts(items: List<ContactEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(item: ContactEntity)

    @Query("SELECT * FROM contacts WHERE contactUserId = :contactUserId LIMIT 1")
    suspend fun getContactByUserId(contactUserId: String): ContactEntity?

    @Query("DELETE FROM contacts WHERE contactUserId = :contactUserId")
    suspend fun deleteContactByUserId(contactUserId: String)

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotifications(items: List<NotificationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotification(item: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :notificationId")
    suspend fun markNotificationRead(notificationId: String)

    @Query("SELECT * FROM user_blocks ORDER BY createdAt DESC")
    fun observeBlocks(): Flow<List<BlockEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM user_blocks WHERE blockedUserId = :userId)")
    suspend fun isUserBlocked(userId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlocks(items: List<BlockEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlock(item: BlockEntity)

    @Query("DELETE FROM user_blocks WHERE blockedUserId = :blockedUserId")
    suspend fun deleteBlockByUserId(blockedUserId: String)

    @Query("DELETE FROM conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM messages")
    suspend fun clearMessages()

    @Query("DELETE FROM contacts")
    suspend fun clearContacts()

    @Query("DELETE FROM notifications")
    suspend fun clearNotifications()

    @Query("DELETE FROM user_blocks")
    suspend fun clearBlocks()
}

@Database(
    entities = [
        LocalUserEntity::class,
        LocalReportEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ContactEntity::class,
        NotificationEntity::class,
        BlockEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SatyamLocalDatabase : RoomDatabase() {
    abstract fun dao(): SatyamDao

    companion object {
        @Volatile
        private var INSTANCE: SatyamLocalDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN lockPinHash TEXT")
            }
        }

        fun getInstance(context: Context): SatyamLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SatyamLocalDatabase::class.java,
                    "satyam_chating_cache.db"
                ).addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
