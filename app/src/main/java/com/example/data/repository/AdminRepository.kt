package com.example.data.repository

import com.example.data.local.SatyamDao
import com.example.data.model.AdminDashboardStatsDto
import com.example.data.model.ProfileDto
import com.example.data.model.UserReportDto
import com.example.data.remote.SupabaseApi
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.AuthRepository.Companion.toProfileDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AdminRepository(
    private val api: SupabaseApi,
    private val authRepository: AuthRepository,
    private val dao: SatyamDao
) {
    private suspend fun requireLocalAdmin(userId: String): Boolean {
        val me = dao.getLocalUserById(userId) ?: return false
        return me.role == "admin" && !me.isSuspended
    }

    suspend fun fetchDashboardStats(): Result<AdminDashboardStatsDto> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
        if (!SupabaseConfig.isConfigured) {
            if (!requireLocalAdmin(session.userId)) {
                return@withContext Result.failure(IllegalStateException("Unauthorized: Main Admin role required."))
            }
            val users = dao.getAllLocalUsers()
            val reports = dao.getAllLocalReports()
            return@withContext Result.success(
                AdminDashboardStatsDto(
                    totalUsers = users.size,
                    activeUsers = users.count { it.isOnline && !it.isSuspended },
                    suspendedUsers = users.count { it.isSuspended },
                    totalConversations = dao.countConversations(),
                    totalMessages = dao.countMessages(),
                    openReports = reports.count { it.status == "open" }
                )
            )
        }
        runCatching {
            val resp = api.getAdminDashboardStats(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Unauthorized: Main Admin role required."))
            }
            resp.body() ?: AdminDashboardStatsDto()
        }
    }

    suspend fun fetchRegisteredUsers(): Result<List<ProfileDto>> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
        if (!SupabaseConfig.isConfigured) {
            if (!requireLocalAdmin(session.userId)) {
                return@withContext Result.failure(IllegalStateException("Unauthorized: Main Admin role required."))
            }
            return@withContext Result.success(dao.getAllLocalUsers().map { it.toProfileDto() })
        }
        runCatching {
            val resp = api.getProfiles(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                order = "created_at.desc",
                limit = 100
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Unable to fetch user directory."))
            }
            resp.body().orEmpty()
        }
    }

    suspend fun setUserSuspended(targetUserId: String, suspend: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
        if (!SupabaseConfig.isConfigured) {
            if (!requireLocalAdmin(session.userId)) {
                return@withContext Result.failure(IllegalStateException("Unauthorized: Main Admin role required."))
            }
            dao.setLocalUserSuspended(targetUserId, suspend)
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.updateProfile(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.$targetUserId",
                payload = mapOf("is_suspended" to suspend)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Could not update suspension state."))
            }
            Unit
        }
    }

    suspend fun fetchReports(): Result<List<UserReportDto>> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
        if (!SupabaseConfig.isConfigured) {
            if (!requireLocalAdmin(session.userId)) {
                return@withContext Result.failure(IllegalStateException("Unauthorized: Main Admin role required."))
            }
            return@withContext Result.success(
                dao.getAllLocalReports().map {
                    UserReportDto(
                        id = it.id,
                        reporterId = it.reporterId,
                        reportedUserId = it.reportedUserId,
                        reportedMessageId = it.reportedMessageId,
                        reportedMessageSnapshot = it.reportedMessageSnapshot,
                        reason = it.reason,
                        status = it.status,
                        createdAt = it.createdAt
                    )
                }
            )
        }
        runCatching {
            val resp = api.getReports(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}"
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Unable to fetch moderation reports."))
            }
            resp.body().orEmpty()
        }
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.getValidSession() ?: return@withContext Result.failure(IllegalStateException("Not authenticated."))
        if (!SupabaseConfig.isConfigured) {
            if (!requireLocalAdmin(session.userId)) {
                return@withContext Result.failure(IllegalStateException("Unauthorized: Main Admin role required."))
            }
            dao.updateLocalReportStatus(reportId, status)
            return@withContext Result.success(Unit)
        }
        runCatching {
            val resp = api.updateReport(
                apiKey = SupabaseConfig.anonKey,
                bearer = "Bearer ${session.accessToken}",
                idFilter = "eq.$reportId",
                payload = mapOf("status" to status, "reviewed_by" to session.userId)
            )
            if (!resp.isSuccessful) {
                throw IllegalStateException(AuthRepository.parseSupabaseError(resp, "Unable to update report status."))
            }
            Unit
        }
    }
}
