package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccessDecision
import com.example.data.IspRepository
import com.example.data.friendlyFirestoreMessage
import com.example.data.isAdminEmail
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.coroutines.cancellation.CancellationException

class AccessGateViewModel(
    repository: IspRepository,
    private val currentUserId: String,
    userEmail: String?,
    isEmailVerified: Boolean
) : ViewModel() {

    private val normalizedEmail = userEmail?.trim()?.lowercase() ?: ""
    private val adminVerified = isAdminEmail(normalizedEmail) && isEmailVerified

    private val _passcodeUnlocked = MutableStateFlow(adminVerified)
    val passcodeUnlocked: StateFlow<Boolean> = _passcodeUnlocked.asStateFlow()

    private val _passcodeError = MutableStateFlow<String?>(null)
    val passcodeError: StateFlow<String?> = _passcodeError.asStateFlow()

    val accessDecision: StateFlow<AccessDecision> = (if (adminVerified) {
        flowOf(AccessDecision.Authorized(account = null, isAdmin = true))
    } else if (normalizedEmail.isBlank() || !isEmailVerified) {
        flowOf(AccessDecision.Denied(normalizedEmail.ifBlank { "No verified email" }))
    } else {
        repository.observeMyAuthorization(normalizedEmail)
            .map { account ->
                if (account != null && account.active) {
                    if (account.accessCode.isBlank()) {
                        _passcodeUnlocked.value = true
                    }
                    AccessDecision.Authorized(account = account, isAdmin = false)
                } else {
                    _passcodeUnlocked.value = false
                    AccessDecision.Denied(normalizedEmail)
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Failed verifying account access", rootError)
                emit(AccessDecision.Error(friendlyFirestoreMessage(rootError, "Could not verify access")))
            }
    }).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = if (adminVerified) AccessDecision.Authorized(null, isAdmin = true) else AccessDecision.Checking
    )

    fun verifyPasscode(enteredCode: String, expectedCode: String) {
        if (enteredCode.trim() == expectedCode.trim()) {
            _passcodeError.value = null
            _passcodeUnlocked.value = true
        } else {
            _passcodeError.value = "Incorrect passcode. Please check with the administrator."
        }
    }

    private companion object {
        const val TAG = "AccessGateVM"
    }
}
