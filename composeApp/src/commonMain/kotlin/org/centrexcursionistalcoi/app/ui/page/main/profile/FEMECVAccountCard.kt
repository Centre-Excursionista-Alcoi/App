package org.centrexcursionistalcoi.app.ui.page.main.profile

import org.centrexcursionistalcoi.app.ui.reusable.form.AppTextField
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppOutlinedButton
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.*
import io.ktor.util.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.error.Error
import org.centrexcursionistalcoi.app.exception.ServerException
import org.centrexcursionistalcoi.app.response.ProfileResponse
import org.centrexcursionistalcoi.app.ui.dialog.MessageDialog
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.CloudOff
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.CloudSync
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.reusable.InformationCard
import org.centrexcursionistalcoi.app.ui.reusable.form.AppSecureTextField
import org.centrexcursionistalcoi.app.ui.theme.AppTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun FEMECVAccountCard(
    profile: ProfileResponse,
    onConnectRequested: (username: String, password: CharArray) -> Deferred<Throwable?>,
    onDisconnectRequested: () -> Job,
    onSyncRequested: () -> Deferred<Throwable?>,
) {
    var showUnavailableDialog by remember { mutableStateOf(false) }
    if (showUnavailableDialog) MessageDialog(
        title = stringResource(Res.string.femecv_unavailable_title),
        message = stringResource(Res.string.femecv_unavailable_message),
        confirmText = stringResource(Res.string.close),
        onConfirm = { showUnavailableDialog = false },
        onDismiss = { showUnavailableDialog = false },
    )

    var showLoginDialog by remember { mutableStateOf(false) }
    if (showLoginDialog) {
        var username by remember { mutableStateOf("") }
        val password = rememberTextFieldState()
        var error by remember { mutableStateOf<String?>(null) }
        var isLoading by remember { mutableStateOf(false) }
        val unavailableMessage = stringResource(Res.string.femecv_unavailable_message)

        AlertDialog(
            onDismissRequest = { if (!isLoading) showLoginDialog = false },
            title = { Text(stringResource(Res.string.femecv_sync_enable)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painterResource(Res.drawable.logo_femecv),
                        contentDescription = stringResource(Res.string.femecv_logo),
                    )

                    AppTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(Res.string.femecv_username)) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !isLoading,
                    )
                    AppSecureTextField(
                        state = password,
                        label = stringResource(Res.string.femecv_password),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                    )

                    if (error != null) {
                        Spacer(modifier = Modifier.padding(top = 8.dp))
                        Text(
                            text = error!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Text(
                        text = stringResource(Res.string.femecv_notice),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                    )
                }
            },
            dismissButton = {
                AppTextButton(
                    enabled = !isLoading,
                    onClick = { showLoginDialog = false }
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
            confirmButton = {
                AppTextButton(
                    enabled = !isLoading && username.isNotBlank() && password.text.isNotBlank(),
                    onClick = {
                        isLoading = true
                        error = null
                        val job = onConnectRequested(username, password.text.toString().toCharArray())
                        job.invokeOnCompletion {
                            val err = job.getCompleted()
                            if (err == null) showLoginDialog = false
                            else error = if ((err as? ServerException)?.errorCode == Error.ERROR_FEMECV_UNAVAILABLE) {
                                unavailableMessage
                            } else {
                                err.message
                            }
                            isLoading = false
                        }
                    }
                ) {
                    Text(stringResource(Res.string.femecv_sync_login))
                }
            }
        )
    }

    var isDisconnecting by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }

    InformationCard(
        title = stringResource(Res.string.femecv_sync_title),
        modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
        if (profile.femecvSyncEnabled) {
            if (profile.femecvCredentialsInvalid) {
                // FEMECV rejects the saved credentials: nothing is synced until they are entered again
                Text(
                    text = stringResource(Res.string.femecv_credentials_invalid_title),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(Res.string.femecv_credentials_invalid_message),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                AppButton(
                    onClick = { showLoginDialog = true },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    AppIcon(imageVector = MaterialSymbols.CloudSync, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.femecv_credentials_invalid_action))
                }
            } else {
                Text(
                    text = stringResource(Res.string.femecv_sync_connected),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Row {
                AppOutlinedButton(
                    enabled = !isSyncing && !isDisconnecting,
                    onClick = {
                        isSyncing = true
                        val job = onSyncRequested()
                        job.invokeOnCompletion {
                            if (job.getCompleted() != null) showUnavailableDialog = true
                            isSyncing = false
                        }
                    },
                ) {
                    AppIcon(imageVector = MaterialSymbols.CloudSync, contentDescription = stringResource(Res.string.femecv_sync))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.femecv_sync))
                }
                Spacer(Modifier.width(8.dp))
                AppOutlinedButton(
                    enabled = !isSyncing && !isDisconnecting,
                    onClick = {
                        isDisconnecting = true
                        onDisconnectRequested().invokeOnCompletion {
                            isDisconnecting = false
                        }
                    },
                ) {
                    AppIcon(imageVector = MaterialSymbols.CloudOff, contentDescription = stringResource(Res.string.femecv_sync_disable))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.femecv_sync_disable))
                }
            }
        } else {
            AppButton(
                onClick = { showLoginDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppIcon(imageVector = MaterialSymbols.CloudSync, contentDescription = stringResource(Res.string.femecv_sync_enable))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.femecv_sync_enable))
            }
        }
    }
}

@Preview
@Composable
fun FEMECVAccountCard_Preview() {
    AppTheme {
        FEMECVAccountCard(
            profile = ProfileResponse(
                sub = "",
                fullName = "",
                memberNumber = 0U,
                email = "",
                groups = emptyList(),
                departments = emptyList(),
                lendingUser = null,
                insurances = emptyList(),
                femecvSyncEnabled = true,
                femecvLastSync = null
            ),
            onConnectRequested = { _, _ -> CompletableDeferred() },
            onDisconnectRequested = { CompletableDeferred<Unit>() },
            onSyncRequested = { CompletableDeferred() }
        )
    }
}
