package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminDashboardStatsDto
import com.example.data.model.ProfileDto
import com.example.data.model.UserReportDto
import com.example.data.repository.AdminRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val isLoading: Boolean = false,
    val stats: AdminDashboardStatsDto = AdminDashboardStatsDto(),
    val users: List<ProfileDto> = emptyList(),
    val reports: List<UserReportDto> = emptyList(),
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class AdminViewModel(private val adminRepository: AdminRepository) : ViewModel() {
    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    fun loadDashboard() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val statsRes = adminRepository.fetchDashboardStats()
            val usersRes = adminRepository.fetchRegisteredUsers()
            val reportsRes = adminRepository.fetchReports()

            val firstError = statsRes.exceptionOrNull()?.message
                ?: usersRes.exceptionOrNull()?.message
                ?: reportsRes.exceptionOrNull()?.message

            _state.update {
                it.copy(
                    isLoading = false,
                    stats = statsRes.getOrDefault(it.stats),
                    users = usersRes.getOrDefault(it.users),
                    reports = reportsRes.getOrDefault(it.reports),
                    errorMessage = firstError
                )
            }
        }
    }

    fun toggleUserSuspension(userId: String, currentlySuspended: Boolean) {
        viewModelScope.launch {
            adminRepository.setUserSuspended(userId, !currentlySuspended)
                .onSuccess {
                    _state.update {
                        it.copy(
                            statusMessage = if (currentlySuspended) "User reactivated." else "User account suspended."
                        )
                    }
                    loadDashboard()
                }
                .onFailure { err ->
                    _state.update { it.copy(errorMessage = err.message ?: "Action failed.") }
                }
        }
    }

    fun resolveReport(reportId: String, newStatus: String) {
        viewModelScope.launch {
            adminRepository.updateReportStatus(reportId, newStatus)
                .onSuccess {
                    _state.update { it.copy(statusMessage = "Report marked as $newStatus.") }
                    loadDashboard()
                }
                .onFailure { err ->
                    _state.update { it.copy(errorMessage = err.message ?: "Unable to update report.") }
                }
        }
    }

    fun clearStatus() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
