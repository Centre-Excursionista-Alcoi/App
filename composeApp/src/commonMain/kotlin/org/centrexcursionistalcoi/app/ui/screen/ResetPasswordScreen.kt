package org.centrexcursionistalcoi.app.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.confirm_password
import cea_app.composeapp.generated.resources.login_error_unknown
import cea_app.composeapp.generated.resources.password
import cea_app.composeapp.generated.resources.register_error_password_not_safe
import cea_app.composeapp.generated.resources.reset_password_action
import cea_app.composeapp.generated.resources.reset_password_error_expired
import cea_app.composeapp.generated.resources.reset_password_error_invalid
import cea_app.composeapp.generated.resources.reset_password_error_mismatch
import cea_app.composeapp.generated.resources.reset_password_message
import cea_app.composeapp.generated.resources.reset_password_title
import org.centrexcursionistalcoi.app.error.Error
import org.centrexcursionistalcoi.app.exception.ServerException
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppButton
import org.centrexcursionistalcoi.app.ui.reusable.form.AppSecureTextField
import org.centrexcursionistalcoi.app.viewmodel.ResetPasswordViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Sets a new password from the link in the "can't sign in" email.
 * @param requestId The `request_id` of the link.
 * @param onReset Called once the password has been changed.
 */
@Composable
fun ResetPasswordScreen(
    requestId: String,
    onReset: () -> Unit,
) {
    val model = koinViewModel<ResetPasswordViewModel> { parametersOf(requestId) }
    val isLoading by model.isLoading.collectAsState()
    val error by model.error.collectAsState()

    val password = rememberTextFieldState()
    val passwordConfirm = rememberTextFieldState()
    // Checked on submit, not as the user types: a half-typed password is not an error yet
    var localError by remember { mutableStateOf<ResetPasswordLocalError?>(null) }

    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            Text(
                text = stringResource(Res.string.reset_password_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            Text(
                text = stringResource(Res.string.reset_password_message),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )

            val message = localError?.let { it.message() } ?: error?.message()
            if (message != null) {
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }

            AppSecureTextField(
                state = password,
                label = stringResource(Res.string.password),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                enabled = !isLoading,
                semanticsIsNewPassword = true,
                showNextButton = true,
            )
            AppSecureTextField(
                state = passwordConfirm,
                label = stringResource(Res.string.confirm_password),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                enabled = !isLoading,
                semanticsIsNewPassword = true,
                showNextButton = false,
            )
            AppButton(
                enabled = !isLoading,
                onClick = {
                    val new = password.text.toString()
                    localError = when {
                        !model.isSafe(new) -> ResetPasswordLocalError.NotSafe
                        new != passwordConfirm.text.toString() -> ResetPasswordLocalError.Mismatch
                        else -> null
                    }
                    if (localError == null) {
                        model.clearError()
                        model.reset(new, onReset)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text(stringResource(Res.string.reset_password_action)) }
        }
    }
}

private enum class ResetPasswordLocalError { NotSafe, Mismatch }

@Composable
private fun ResetPasswordLocalError.message(): String = when (this) {
    ResetPasswordLocalError.NotSafe -> stringResource(Res.string.register_error_password_not_safe)
    ResetPasswordLocalError.Mismatch -> stringResource(Res.string.reset_password_error_mismatch)
}

@Composable
private fun Throwable.message(): String = when (this) {
    is ServerException -> when (errorCode) {
        Error.ERROR_PASSWORD_RESET_REQUEST_EXPIRED -> stringResource(Res.string.reset_password_error_expired)
        Error.ERROR_INVALID_ARGUMENT -> stringResource(Res.string.reset_password_error_invalid)
        Error.ERROR_PASSWORD_NOT_SAFE_ENOUGH -> stringResource(Res.string.register_error_password_not_safe)
        else -> stringResource(Res.string.login_error_unknown, message ?: toString())
    }
    else -> toString()
}
