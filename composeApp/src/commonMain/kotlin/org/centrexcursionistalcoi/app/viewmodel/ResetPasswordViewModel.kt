package org.centrexcursionistalcoi.app.viewmodel

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.centrexcursionistalcoi.app.GlobalAsyncErrorHandler
import org.centrexcursionistalcoi.app.auth.AuthBackend
import org.centrexcursionistalcoi.app.di.DispatcherProvider
import org.centrexcursionistalcoi.app.exception.ServerException
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.KoinViewModel

/** Sets a new password from the link in the "can't sign in" email. */
@KoinViewModel
class ResetPasswordViewModel(
    private val authBackend: AuthBackend,
    private val dispatcherProvider: DispatcherProvider,
    @InjectedParam private val requestId: String,
) : ErrorViewModel() {
    val isLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** Whether [password] is acceptable: the same rule as the server, which has the last word. */
    fun isSafe(password: String): Boolean =
        password.length >= 8 && password.any { it.isLowerCase() } && password.any { it.isUpperCase() } && password.any { it.isDigit() }

    fun reset(password: String, onSuccess: () -> Unit) = viewModelScope.launch(GlobalAsyncErrorHandler.coroutineExceptionHandler) {
        if (isLoading.value) return@launch
        try {
            isLoading.value = true
            clearError()

            withContext(dispatcherProvider.io) { authBackend.resetPassword(requestId, password) }

            withContext(dispatcherProvider.main) { onSuccess() }
        } catch (e: ServerException) {
            setError(e)
        } finally {
            isLoading.value = false
        }
    }
}
