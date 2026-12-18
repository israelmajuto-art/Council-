package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAuditLog
import com.example.data.AdminRepository
import com.example.data.AdminUserFullDetail
import com.example.data.SystemSettings
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.data.Voucher
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val adminRepository: AdminRepository
) : ViewModel() {

    val usersState: StateFlow<UiState<List<UserAccount>>> = adminRepository.observeAllUsers()
        .map<List<UserAccount>, UiState<List<UserAccount>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Imeshindwa kupakia watumiaji."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val vouchersState: StateFlow<List<Voucher>> = adminRepository.observeAllVouchers()
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogsState: StateFlow<List<AdminAuditLog>> = adminRepository.observeAuditLogs()
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedUserDetail = MutableStateFlow<UiState<AdminUserFullDetail>?>(null)
    val selectedUserDetail: StateFlow<UiState<AdminUserFullDetail>?> = _selectedUserDetail.asStateFlow()

    private val _adminFeedback = MutableStateFlow<String?>(null)
    val adminFeedback: StateFlow<String?> = _adminFeedback.asStateFlow()

    fun clearFeedback() { _adminFeedback.value = null }
    fun closeUserDetail() { _selectedUserDetail.value = null }

    fun openUserDetail(userId: String) {
        viewModelScope.launch {
            _selectedUserDetail.value = UiState.Loading
            adminRepository.loadUserFullDetail(userId)
                .onSuccess { _selectedUserDetail.value = UiState.Success(it) }
                .onFailure { _selectedUserDetail.value = UiState.Error(it.localizedMessage ?: "Imeshindwa kupakia wasifu.") }
        }
    }

    fun adjustCredits(targetUserId: String, delta: Long, reason: String) {
        viewModelScope.launch {
            adminRepository.adjustUserCredits(targetUserId, delta, reason)
                .onSuccess { newBal ->
                    _adminFeedback.value = "Mikopo imesasishwa. Salio jipya: $newBal"
                    openUserDetail(targetUserId)
                }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun setUserStatus(targetUserId: String, newStatus: String, reason: String) {
        viewModelScope.launch {
            adminRepository.setUserAccountStatus(targetUserId, newStatus, reason)
                .onSuccess {
                    _adminFeedback.value = "Hali ya akaunti imebadilishwa kuwa $newStatus."
                    openUserDetail(targetUserId)
                }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun sendPersonalNotification(targetUserId: String, category: String, title: String, body: String) {
        viewModelScope.launch {
            adminRepository.sendUserNotification(targetUserId, category, title, body)
                .onSuccess {
                    _adminFeedback.value = "Taarifa binafsi imetumwa kwa mtumiaji."
                    openUserDetail(targetUserId)
                }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun generateVouchers(
        customCode: String?,
        creditsValue: Long,
        maxRedemptions: Long,
        count: Int,
        expiryDays: Int?,
        batchName: String?
    ) {
        viewModelScope.launch {
            adminRepository.generateVouchers(customCode, creditsValue, maxRedemptions, count, expiryDays, batchName)
                .onSuccess { codes ->
                    _adminFeedback.value = "Vocha ${codes.size} zimetengenezwa: ${codes.firstOrNull().orEmpty()}"
                }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun toggleVoucherActive(code: String, currentActive: Boolean) {
        viewModelScope.launch {
            adminRepository.setVoucherActive(code, !currentActive)
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun sendGlobalAnnouncement(category: String, title: String, body: String) {
        viewModelScope.launch {
            adminRepository.sendGlobalAnnouncement(category, title, body)
                .onSuccess { _adminFeedback.value = "Tangazo limetumwa kwa watumiaji wote!" }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }

    fun saveSystemSettings(settings: SystemSettings) {
        viewModelScope.launch {
            adminRepository.updateSystemSettings(settings)
                .onSuccess { _adminFeedback.value = "Mipangilio ya mfumo imehifadhiwa." }
                .onFailure { _adminFeedback.value = it.localizedMessage }
        }
    }
}
