package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.NotificationHelper
import com.example.data.local.LocalSecurity
import com.example.data.local.LocalUserEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SatyamDao
import com.example.data.local.StoredSession
import com.example.data.model.AuthSessionDto
import com.example.data.model.AuthUserDto
import com.example.data.model.PasswordLoginRequest
import com.example.data.model.ProfileDto
import com.example.data.model.RefreshTokenRequest
import com.example.data.model.SendOtpRequest
import com.example.data.model.UpdateAuthUserRequest
import com.example.data.model.Validators
import com.example.data.model.VerifyOtpRequest
import com.example.data.remote.ProgressRequestBody
import com.example.data.remote.SupabaseApi
import com.example.data.remote.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.json.JSONObject
import retrofit2.Response
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class OtpDeliveryResult(
    val normalizedPhone: String,
    val deliveredLocalOtp: String? = null,
    val isLocalMode: Boolean = false
)

private data class PendingOtpChallenge(
    val phone: String,
    val otpHash: String,
    val expiresAtMillis: Long,
    var failedAttempts: Int = 0
)

class AuthRepository(
    private val context: Context,
    private val api: SupabaseApi,
    private val prefs: PreferencesRepository,
    private val dao: SatyamDao
) {
    private var lastOtpSentMillis: Long = 0L
    private var failedLoginAttempts: Int = 0
    private var loginBlockedUntilMillis: Long = 0L
    private var activeOtpChallenge: PendingOtpChallenge? = null
    private var pendingLocalPasswordHash: String? = null

    fun remainingOtpCooldownSec(): Int {
        val elapsed = (System.currentTimeMillis() - lastOtpSentMillis) / 1000L
        return (60L - elapsed).coerceAtLeast(0L).toInt()
    }

    suspend fun getValidSession(): StoredSession? {
        val current = prefs.getSession() ?: return null
        if (!SupabaseConfig.isConfigured) {
            return current
        }
        val nowSec = System.currentTimeMillis() / 1000L
        if (current.expiresAtEpochSec > nowSec + 60L) {
            return current
        }
        if (current.refreshToken.isBlank()) {
            return current
        }
        return runCatching {
            val resp = api.refreshSession(
                apiKey = SupabaseConfig.anonKey,
                body = RefreshTokenRequest(current.refreshToken)
            )
            if (resp.isSuccessful) {
                val dto = resp.body()
                if (dto != null && dto.accessToken.isNotBlank()) {
                    val uid = dto.user?.id?.ifBlank { current.userId } ?: current.userId
                    prefs.saveSession(dto.accessToken, dto.refreshToken, uid, dto.expiresIn)
                    return prefs.getSession()
                }
            }
            current
        }.getOrDefault(current)
    }

    suspend fun sendPhoneOtp(rawPhone: String, createUser: Boolean): Result<OtpDeliveryResult> = withContext(Dispatchers.IO) {
        val normalized = Validators.normalizePhone(rawPhone)
        if (!Validators.isValidPhone(normalized)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid mobile number with country code (e.g. +919876543210)."))
        }
        val cooldown = remainingOtpCooldownSec()
        if (cooldown > 0) {
            return@withContext Result.failure(IllegalStateException("Please wait ${cooldown}s before requesting another OTP."))
        }

        if (!SupabaseConfig.isConfigured) {
            val existing = dao.getLocalUserByPhone(normalized)
            if (!createUser && existing == null) {
                return@withContext Result.failure(IllegalStateException("No account found for $normalized. Tap Create Account first."))
            }
            if (createUser && existing != null) {
                return@withContext Result.failure(IllegalStateException("This mobile number is already registered. Please sign in instead."))
            }
            val generatedOtp = LocalSecurity.generateSixDigitOtp()
            activeOtpChallenge = PendingOtpChallenge(
                phone = normalized,
                otpHash = LocalSecurity.hashOtp(normalized, generatedOtp),
                expiresAtMillis = System.currentTimeMillis() + 5L * 60L * 1000L
            )
            lastOtpSentMillis = System.currentTimeMillis()
            NotificationHelper.showOtpNotification(context, normalized, generatedOtp)
            return@withContext Result.success(
                OtpDeliveryResult(
                    normalizedPhone = normalized,
                    deliveredLocalOtp = generatedOtp,
                    isLocalMode = true
                )
            )
        }

        runCatching {
            val resp = api.sendPhoneOtp(
                apiKey = SupabaseConfig.anonKey,
                body = SendOtpRequest(phone = normalized, createUser = createUser)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Could not send OTP. Verify Supabase Phone Auth is enabled."))
            }
            lastOtpSentMillis = System.currentTimeMillis()
            OtpDeliveryResult(normalizedPhone = normalized, deliveredLocalOtp = null, isLocalMode = false)
        }
    }

    suspend fun verifyPhoneOtp(rawPhone: String, otpCode: String): Result<AuthSessionDto> = withContext(Dispatchers.IO) {
        val normalized = Validators.normalizePhone(rawPhone)
        val cleanOtp = otpCode.trim()
        if (cleanOtp.length != 6 || !cleanOtp.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit OTP code."))
        }

        if (!SupabaseConfig.isConfigured) {
            val challenge = activeOtpChallenge
                ?: return@withContext Result.failure(IllegalStateException("No active OTP found. Request a new OTP first."))
            if (challenge.phone != normalized) {
                return@withContext Result.failure(IllegalArgumentException("OTP was requested for a different mobile number."))
            }
            if (System.currentTimeMillis() > challenge.expiresAtMillis) {
                activeOtpChallenge = null
                return@withContext Result.failure(IllegalStateException("OTP has expired. Please request a new code."))
            }
            if (challenge.failedAttempts >= 5) {
                activeOtpChallenge = null
                return@withContext Result.failure(IllegalStateException("Too many incorrect OTP attempts. Request a fresh OTP."))
            }
            if (!LocalSecurity.verifyOtpHash(normalized, cleanOtp, challenge.otpHash)) {
                challenge.failedAttempts++
                return@withContext Result.failure(IllegalArgumentException("Incorrect OTP code. Please check the notification and try again."))
            }
            activeOtpChallenge = null
            val existing = dao.getLocalUserByPhone(normalized)
            val userId = existing?.id ?: UUID.randomUUID().toString()
            val token = "local_session_${UUID.randomUUID()}"
            prefs.saveSession(token, "local_refresh_$userId", userId, 86_400L * 30L)
            failedLoginAttempts = 0
            return@withContext Result.success(
                AuthSessionDto(
                    accessToken = token,
                    refreshToken = "local_refresh_$userId",
                    expiresIn = 86_400L * 30L,
                    user = AuthUserDto(id = userId, phone = normalized)
                )
            )
        }

        runCatching {
            val resp = api.verifyPhoneOtp(
                apiKey = SupabaseConfig.anonKey,
                body = VerifyOtpRequest(phone = normalized, token = cleanOtp, type = "sms")
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Invalid or expired OTP code."))
            }
            val session = resp.body() ?: throw IllegalStateException("Empty authentication session returned.")
            val uid = session.user?.id.orEmpty()
            if (session.accessToken.isBlank() || uid.isBlank()) {
                throw IllegalStateException("Session token missing from auth response.")
            }
            prefs.saveSession(session.accessToken, session.refreshToken, uid, session.expiresIn)
            failedLoginAttempts = 0
            session
        }
    }

    suspend fun loginWithPassword(rawPhone: String, password: String): Result<AuthSessionDto> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now < loginBlockedUntilMillis) {
            val waitSec = ((loginBlockedUntilMillis - now) / 1000L).coerceAtLeast(1L)
            return@withContext Result.failure(IllegalStateException("Too many failed login attempts. Try again in ${waitSec}s."))
        }
        val normalized = Validators.normalizePhone(rawPhone)
        if (!Validators.isValidPhone(normalized)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid mobile number with country code."))
        }
        if (password.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Password is required."))
        }

        if (!SupabaseConfig.isConfigured) {
            val user = dao.getLocalUserByPhone(normalized)
            if (user == null || !LocalSecurity.verifyPassword(password, user.passwordHash)) {
                failedLoginAttempts++
                if (failedLoginAttempts >= 5) {
                    loginBlockedUntilMillis = System.currentTimeMillis() + 30_000L
                    failedLoginAttempts = 0
                }
                return@withContext Result.failure(IllegalStateException("Invalid mobile number or password."))
            }
            if (user.isSuspended) {
                return@withContext Result.failure(IllegalStateException("This account has been suspended by an administrator."))
            }
            val token = "local_session_${UUID.randomUUID()}"
            prefs.saveSession(token, "local_refresh_${user.id}", user.id, 86_400L * 30L)
            failedLoginAttempts = 0
            return@withContext Result.success(
                AuthSessionDto(
                    accessToken = token,
                    refreshToken = "local_refresh_${user.id}",
                    expiresIn = 86_400L * 30L,
                    user = AuthUserDto(id = user.id, phone = user.phoneNumber)
                )
            )
        }

        runCatching {
            val resp = api.loginWithPassword(
                apiKey = SupabaseConfig.anonKey,
                body = PasswordLoginRequest(phone = normalized, password = password)
            )
            if (!resp.isSuccessful) {
                failedLoginAttempts++
                if (failedLoginAttempts >= 5) {
                    loginBlockedUntilMillis = System.currentTimeMillis() + 30_000L
                    failedLoginAttempts = 0
                }
                throw IllegalStateException(parseSupabaseError(resp, "Invalid mobile number or password."))
            }
            val session = resp.body() ?: throw IllegalStateException("Empty session response.")
            val uid = session.user?.id.orEmpty()
            prefs.saveSession(session.accessToken, session.refreshToken, uid, session.expiresIn)
            failedLoginAttempts = 0
            session
        }
    }

    suspend fun setPassword(newPassword: String, confirmPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        Validators.validatePassword(newPassword)?.let {
            return@withContext Result.failure(IllegalArgumentException(it))
        }
        if (newPassword != confirmPassword) {
            return@withContext Result.failure(IllegalArgumentException("Passwords do not match."))
        }
        val session = getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))

        if (!SupabaseConfig.isConfigured) {
            val hashed = LocalSecurity.hashPassword(newPassword)
            val existing = dao.getLocalUserById(session.userId)
            if (existing != null) {
                dao.upsertLocalUser(existing.copy(passwordHash = hashed))
            } else {
                pendingLocalPasswordHash = hashed
            }
            return@withContext Result.success(Unit)
        }

        runCatching {
            val resp = api.updateAuthPassword(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                body = UpdateAuthUserRequest(password = newPassword)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Unable to update password."))
            }
        }
    }

    suspend fun completeProfile(
        fullName: String,
        username: String,
        phone: String,
        bio: String,
        avatarUri: Uri?
    ): Result<ProfileDto> = withContext(Dispatchers.IO) {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim().lowercase()
        if (cleanName.length !in 2..80) {
            return@withContext Result.failure(IllegalArgumentException("Full name must be between 2 and 80 characters."))
        }
        if (!Validators.isValidUsername(cleanUsername)) {
            return@withContext Result.failure(IllegalArgumentException("Username must be 3–30 lowercase letters, numbers, or underscores."))
        }
        val session = getValidSession() ?: return@withContext Result.failure(IllegalStateException("Session expired. Please sign in again."))

        if (!SupabaseConfig.isConfigured) {
            val existingUsername = dao.getLocalUserByUsername(cleanUsername)
            if (existingUsername != null && existingUsername.id != session.userId) {
                return@withContext Result.failure(IllegalStateException("Username @$cleanUsername is already taken."))
            }
            val savedAvatarPath = avatarUri?.let { saveAvatarLocally(session.userId, it).getOrNull() }
            val isFirstAccount = dao.countLocalUsers() == 0
            val nowIso = utcNowIso()
            val entity = LocalUserEntity(
                id = session.userId,
                fullName = cleanName,
                username = cleanUsername,
                phoneNumber = Validators.normalizePhone(phone),
                passwordHash = pendingLocalPasswordHash ?: LocalSecurity.hashPassword(UUID.randomUUID().toString()),
                avatarUrl = savedAvatarPath,
                bio = bio.trim().ifBlank { "Hey there! I am using Satyam-Chating." }.take(200),
                role = if (isFirstAccount) "admin" else "user",
                isOnline = true,
                isSuspended = false,
                showPhoneToContacts = false,
                showOnlineStatus = true,
                readReceiptsEnabled = true,
                createdAt = nowIso
            )
            pendingLocalPasswordHash = null
            dao.upsertLocalUser(entity)
            dao.upsertNotification(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = "account_alert",
                    title = "Welcome to Satyam-Chating!",
                    body = if (isFirstAccount) {
                        "Your account @$cleanUsername is verified and active. As the first device owner, you also have access to the protected Admin Panel."
                    } else {
                        "Your account @$cleanUsername is verified and ready for messaging."
                    },
                    referenceId = session.userId,
                    isRead = false,
                    createdAt = nowIso
                )
            )
            return@withContext Result.success(entity.toProfileDto())
        }

        runCatching {
            val uploadedAvatarUrl = avatarUri?.let { uploadAvatar(session, it).getOrThrow() }
            val payload = mutableMapOf<String, Any?>(
                "id" to session.userId,
                "full_name" to cleanName,
                "username" to cleanUsername,
                "phone_number" to Validators.normalizePhone(phone),
                "bio" to bio.trim().ifBlank { "Hey there! I am using Satyam-Chating." }.take(200),
                "is_online" to true
            )
            if (uploadedAvatarUrl != null) {
                payload["avatar_url"] = uploadedAvatarUrl
            }
            val resp = api.upsertProfile(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                payload = payload
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Could not save profile. Username may already be taken."))
            }
            resp.body()?.firstOrNull() ?: throw IllegalStateException("Profile not returned.")
        }
    }

    suspend fun loadCurrentProfile(): Result<ProfileDto?> = withContext(Dispatchers.IO) {
        val session = getValidSession() ?: return@withContext Result.success(null)
        if (!SupabaseConfig.isConfigured) {
            return@withContext Result.success(dao.getLocalUserById(session.userId)?.toProfileDto())
        }
        runCatching {
            val resp = api.getProfiles(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.${session.userId}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Unable to load profile."))
            }
            resp.body()?.firstOrNull()
        }
    }

    suspend fun updateProfileFields(
        fullName: String? = null,
        bio: String? = null,
        avatarUri: Uri? = null,
        showOnlineStatus: Boolean? = null,
        readReceiptsEnabled: Boolean? = null,
        showPhoneToContacts: Boolean? = null
    ): Result<ProfileDto> = withContext(Dispatchers.IO) {
        val session = getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))

        if (!SupabaseConfig.isConfigured) {
            val existing = dao.getLocalUserById(session.userId)
                ?: return@withContext Result.failure(IllegalStateException("Profile not found."))
            val newName = fullName?.trim()?.also {
                if (it.length !in 2..80) return@withContext Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
            } ?: existing.fullName
            val savedAvatar = avatarUri?.let { saveAvatarLocally(session.userId, it).getOrNull() } ?: existing.avatarUrl
            val updated = existing.copy(
                fullName = newName,
                bio = bio?.trim()?.take(200) ?: existing.bio,
                avatarUrl = savedAvatar,
                showOnlineStatus = showOnlineStatus ?: existing.showOnlineStatus,
                readReceiptsEnabled = readReceiptsEnabled ?: existing.readReceiptsEnabled,
                showPhoneToContacts = showPhoneToContacts ?: existing.showPhoneToContacts
            )
            dao.upsertLocalUser(updated)
            return@withContext Result.success(updated.toProfileDto())
        }

        runCatching {
            val payload = mutableMapOf<String, Any?>()
            fullName?.trim()?.let {
                if (it.length !in 2..80) throw IllegalArgumentException("Full name must be 2–80 characters.")
                payload["full_name"] = it
            }
            bio?.trim()?.let { payload["bio"] = it.take(200) }
            showOnlineStatus?.let { payload["show_online_status"] = it }
            readReceiptsEnabled?.let { payload["read_receipts_enabled"] = it }
            showPhoneToContacts?.let { payload["show_phone_to_contacts"] = it }
            if (avatarUri != null) {
                payload["avatar_url"] = uploadAvatar(session, avatarUri).getOrThrow()
            }
            val resp = api.updateProfile(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.${session.userId}",
                payload = payload
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(resp, "Could not update profile."))
            }
            resp.body()?.firstOrNull() ?: throw IllegalStateException("Updated profile missing.")
        }
    }

    suspend fun updateOnlinePresence(isOnline: Boolean) = withContext(Dispatchers.IO) {
        val session = getValidSession() ?: return@withContext
        if (!SupabaseConfig.isConfigured) {
            dao.setLocalUserOnline(session.userId, isOnline)
            return@withContext
        }
        runCatching {
            api.updateProfile(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.${session.userId}",
                payload = mapOf("is_online" to isOnline)
            )
        }
    }

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val session = prefs.getSession()
            if (session != null) {
                runCatching { updateOnlinePresence(false) }
                if (SupabaseConfig.isConfigured) {
                    runCatching {
                        api.logout(SupabaseConfig.anonKey, "Bearer ${session.accessToken}")
                    }
                    dao.clearConversations()
                    dao.clearMessages()
                    dao.clearContacts()
                    dao.clearNotifications()
                    dao.clearBlocks()
                }
            }
            prefs.clearSession()
            Unit
        }
    }

    private fun saveAvatarLocally(userId: String, uri: Uri): Result<String> = runCatching {
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val file = File(dir, "${userId}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Unable to read selected photo.")
        Uri.fromFile(file).toString()
    }

    private suspend fun uploadAvatar(session: StoredSession, uri: Uri): Result<String> = runCatching {
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        if (!mime.startsWith("image/")) throw IllegalArgumentException("Only image files are allowed for profile photos.")
        val size = queryFileSize(uri)
        if (size > 5L * 1024L * 1024L) throw IllegalArgumentException("Profile photo must be under 5 MB.")
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
        val objectPath = "${session.userId}/avatar_${System.currentTimeMillis()}.$ext"
        val body = ProgressRequestBody(
            contentType = mime.toMediaTypeOrNull(),
            contentLengthBytes = size,
            inputStreamProvider = { context.contentResolver.openInputStream(uri) },
            onProgress = {}
        )
        val resp = api.uploadStorageObject(
            apiKey = SupabaseConfig.anonKey,
            bearer = "Bearer ${session.accessToken}",
            bucket = "avatars",
            path = objectPath,
            body = body
        )
        if (!resp.isSuccessful) {
            throw IllegalStateException(parseSupabaseError(resp, "Avatar upload failed."))
        }
        SupabaseConfig.publicStorageUrl("avatars", objectPath)
    }

    private fun queryFileSize(uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) return cursor.getLong(idx)
            }
        }
        return -1L
    }

    companion object {
        fun utcNowIso(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date())
        }

        fun LocalUserEntity.toProfileDto() = ProfileDto(
            id = id,
            fullName = fullName,
            username = username,
            phoneNumber = phoneNumber,
            avatarUrl = avatarUrl,
            bio = bio,
            role = role,
            isOnline = isOnline,
            lastSeenAt = createdAt,
            isSuspended = isSuspended,
            showPhoneToContacts = showPhoneToContacts,
            showOnlineStatus = showOnlineStatus,
            readReceiptsEnabled = readReceiptsEnabled,
            createdAt = createdAt
        )

        fun <T> parseSupabaseError(response: Response<T>, fallback: String): String {
            val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
            if (raw.isBlank()) return "$fallback (HTTP ${response.code()})"
            return runCatching {
                val json = JSONObject(raw)
                json.optString("msg")
                    .ifBlank { json.optString("message") }
                    .ifBlank { json.optString("error_description") }
                    .ifBlank { json.optString("error") }
                    .ifBlank { fallback }
            }.getOrDefault(fallback)
        }
    }
}
