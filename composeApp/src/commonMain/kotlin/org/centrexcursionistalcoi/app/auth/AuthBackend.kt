package org.centrexcursionistalcoi.app.auth

import com.diamondedge.logging.logging
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.plugins.sse.sse
import io.ktor.client.request.header
import io.ktor.client.plugins.resources.post
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import org.centrexcursionistalcoi.app.BuildKonfig
import org.centrexcursionistalcoi.app.data.BROWSER_LOGIN_APPROVED_EVENT
import org.centrexcursionistalcoi.app.data.BROWSER_LOGIN_EXPIRED_EVENT
import org.centrexcursionistalcoi.app.data.BROWSER_LOGIN_SECRET_HEADER
import org.centrexcursionistalcoi.app.data.BrowserLoginRequest
import org.centrexcursionistalcoi.app.data.BrowserLoginStartRequest
import org.centrexcursionistalcoi.app.data.PasskeyRegistrationOptionsRequest
import org.centrexcursionistalcoi.app.data.PasskeyRegistrationRequest
import org.centrexcursionistalcoi.app.data.RefreshTokenRequest
import org.centrexcursionistalcoi.app.data.RegistrationCodeRequest
import org.centrexcursionistalcoi.app.data.RestoreKeyVerificationRequest
import org.centrexcursionistalcoi.app.data.TokenResponse
import org.centrexcursionistalcoi.app.database.AppDatabase
import org.centrexcursionistalcoi.app.error.bodyAsError
import org.centrexcursionistalcoi.app.network.configureLogging
import org.centrexcursionistalcoi.app.network.getHttpClient
import org.centrexcursionistalcoi.app.network.resource
import org.centrexcursionistalcoi.app.push.FCMTokenManager
import org.centrexcursionistalcoi.app.routes.Api
import org.centrexcursionistalcoi.app.settings.SettingsStore
import org.centrexcursionistalcoi.app.storage.fs.FileSystem
import org.koin.core.annotation.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@Singleton
class AuthBackend(
    private val db: AppDatabase,
    private val credentialsStore: CredentialsStore,
    private val sessionTokens: SessionTokens,
    private val restoreKeys: RestoreKeys,
    private val settings: SettingsStore,
    private val fcmTokenManager: FCMTokenManager,
) {

    private val log = logging()
    
    /** Emails [email] the code that proves it's theirs, needed to register. */
    suspend fun requestRegistrationCode(email: String) {
        val response = getHttpClient().post(Api.Register.Verification()) {
            contentType(ContentType.Application.Json)
            setBody(RegistrationCodeRequest(email))
        }
        if (!response.status.isSuccess()) throw response.bodyAsError().toThrowable()
    }

    /**
     * Registers an account that signs in with [password].
     * @param code The code emailed with [requestRegistrationCode].
     */
    suspend fun register(email: String, password: String, code: String) {
        val response = getHttpClient().let { client ->
            client.submitForm(
                formParameters = parameters {
                    append("email", email)
                    append("password", password)
                    append("code", code)
                }
            ) { resource(client, Api.Register()) }
        }
        if (response.status.isSuccess()) {
            log.d { "Registration successful." }
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    suspend fun login(email: String, password: String) {
        // Clear storage before logging in, so nothing from a previous account is left behind
        settings.clear()

        authenticate(email, password)
    }

    /** Starts a session with [email] and [password], saving its tokens. */
    internal suspend fun authenticate(email: String, password: String) {
        val response = getHttpClient().let { client ->
            client.submitForm(
                formParameters = parameters {
                    append("email", email)
                    append("password", password)
                }
            ) {
                resource(client, Api.Auth.Login())
                skipSessionAuth()
            }
        }
        if (response.status.isSuccess()) {
            log.d { "Login successful." }
            onLoggedIn(response.body<TokenResponse>())
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    /** Saves the session of a new login. */
    private suspend fun onLoggedIn(tokens: TokenResponse) {
        sessionTokens.onLoggedIn(tokens)
        // So that this account can be logged in on a new device without signing in again.
        restoreKeys.create()
    }

    /**
     * The WebAuthn request options to sign in with a passkey, for [Passkeys.signIn]: any of the user's passkeys,
     * since the server doesn't know who is signing in yet.
     */
    suspend fun passkeySignInOptions(): String {
        val response = getHttpClient().post(Api.GenerateAuthChallenge()) { skipSessionAuth() }
        if (!response.status.isSuccess()) throw response.bodyAsError().toThrowable()
        return response.bodyAsText()
    }

    /** The WebAuthn creation options for the passkey of a new account, see [registerWithPasskey]. */
    suspend fun passkeyRegistrationOptions(email: String, code: String): String {
        val response = getHttpClient().post(Api.Register.Passkey.Options()) {
            contentType(ContentType.Application.Json)
            setBody(PasskeyRegistrationOptionsRequest(email, code))
        }
        if (!response.status.isSuccess()) throw response.bodyAsError().toThrowable()
        return response.bodyAsText()
    }

    /**
     * Registers an account that signs in with the passkey of [registrationResponseJson] (created for the options of
     * [passkeyRegistrationOptions]), and logs it in.
     */
    suspend fun registerWithPasskey(email: String, code: String, registrationResponseJson: String, name: String) {
        // Clear storage before logging in, so nothing from a previous account is left behind
        settings.clear()

        val response = getHttpClient().post(Api.Register.Passkey()) {
            skipSessionAuth()
            contentType(ContentType.Application.Json)
            setBody(PasskeyRegistrationRequest(email, code, registrationResponseJson, name))
        }
        if (response.status.isSuccess()) {
            log.d { "Registered with a passkey." }
            onLoggedIn(response.body<TokenResponse>())
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    /** Logs in with a passkey's [authenticationResponseJson], see [Passkeys.signIn]. */
    suspend fun loginWithPasskey(authenticationResponseJson: String) {
        // Clear storage before logging in, so nothing from a previous account is left behind
        settings.clear()

        val response = getHttpClient().post(Api.Auth.WebAuthnVerify()) {
            skipSessionAuth()
            contentType(ContentType.Application.Json)
            setBody(RestoreKeyVerificationRequest(authenticationResponseJson))
        }
        if (response.status.isSuccess()) {
            log.d { "Passkey login successful." }
            onLoggedIn(response.body<TokenResponse>())
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    /**
     * Starts signing in with a passkey in the user's browser (see [PlatformBrowserLogin]): the caller opens
     * [BrowserLoginRequest.url], and then [awaitBrowserLogin]s the result.
     */
    suspend fun startBrowserLogin(deviceName: String): BrowserLoginRequest {
        val response = getHttpClient().post(Api.Auth.Browser()) {
            skipSessionAuth()
            contentType(ContentType.Application.Json)
            setBody(BrowserLoginStartRequest(deviceName))
        }
        if (!response.status.isSuccess()) throw response.bodyAsError().toThrowable()
        return response.body<BrowserLoginRequest>()
    }

    // Own client: only this one listens for server events (SSE), and it doesn't use the session.
    private val browserLoginClient by lazy {
        HttpClient {
            defaultRequest { url(BuildKonfig.SERVER_URL) }
            install(SSE)
            configureLogging()
        }
    }

    /**
     * Waits, without polling, for the server to tell the user signed in in their browser: it sends an event through
     * SSE as soon as they do. Reconnects if the connection drops, until the request expires.
     * @return `true` if the user signed in; `false` if the request expired first.
     * @throws io.ktor.client.plugins.sse.SSEClientException if the server can't be reached or refuses the request.
     */
    suspend fun awaitBrowserLogin(request: BrowserLoginRequest): Boolean {
        val deadline = TimeSource.Monotonic.markNow() + request.expiresIn.seconds
        while (deadline.hasNotPassedNow()) {
            var approved: Boolean? = null
            browserLoginClient.sse(
                "/auth/browser/${request.id}/events",
                request = { header(BROWSER_LOGIN_SECRET_HEADER, request.secret) },
            ) {
                approved = incoming
                    .firstOrNull { it.event == BROWSER_LOGIN_APPROVED_EVENT || it.event == BROWSER_LOGIN_EXPIRED_EVENT }
                    ?.let { it.event == BROWSER_LOGIN_APPROVED_EVENT }
            }
            approved?.let { return it }
            log.w { "The browser login events stream ended before the login did. Reconnecting..." }
            delay(1.seconds)
        }
        return false
    }

    /** Gets the tokens of a browser login the user approved (see [awaitBrowserLogin]), and logs in with them. */
    suspend fun finishBrowserLogin(request: BrowserLoginRequest) {
        // Clear storage before logging in, so nothing from a previous account is left behind
        settings.clear()

        val response = getHttpClient().post(Api.Auth.Browser.Redeem(request.id)) {
            skipSessionAuth()
            header(BROWSER_LOGIN_SECRET_HEADER, request.secret)
        }
        if (response.status.isSuccess()) {
            log.d { "Browser login successful." }
            onLoggedIn(response.body<TokenResponse>())
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    /**
     * Tries to silently get a fresh session: from the one saved on this device (see [CredentialsStore]), or else
     * with the device's restore key (see [RestoreKeys]), e.g. on a new device restored from a backup. Used when the
     * server rejects the session, so the user isn't bounced back to the login screen when the session can still be
     * recovered.
     * @return `true` if there's a valid session now; `false` otherwise -- in which case the saved session has
     * already been forgotten if it's no longer valid, and the caller should fall back to a normal [logout].
     */
    /** Whether there's a saved session: without one, requests are made without logging in. */
    suspend fun hasSession(): Boolean = credentialsStore.getSession() != null

    suspend fun tryAutoRelogin(): Boolean {
        if (credentialsStore.getSession() != null) {
            try {
                if (sessionTokens.refresh(getHttpClient())) {
                    log.d { "Session refreshed." }
                    return true
                }
                log.d { "The saved session is no longer valid." }
            } catch (e: Exception) {
                // No connectivity, a timeout, a server error... say nothing about whether the session is still
                // valid: keep it, so the next attempt can still use it.
                log.w(e) { "Could not refresh the session; keeping it for the next attempt." }
                return false
            }
        }
        val tokens = restoreKeys.redeem() ?: return false
        sessionTokens.onLoggedIn(tokens)
        return true
    }

    suspend fun logout() {
        // While still logged in: the server only revokes tokens for a session
        fcmTokenManager.revoke()
        endSession()
        log.d { "Logged out. Removing all data..." }
        clearLocalData()
    }

    /**
     * Revokes the session on the server.
     * @throws Exception if the server couldn't be reached, so that the session isn't forgotten locally while it's
     * still valid.
     */
    private suspend fun endSession() {
        val session = credentialsStore.getSession()
        val response = getHttpClient().post(Api.Auth.Logout()) {
            skipSessionAuth()
            if (session != null) {
                contentType(ContentType.Application.Json)
                setBody(RefreshTokenRequest(session.refreshToken))
            }
        }
        if (!response.status.isSuccess()) {
            val error = response.bodyAsError()
            log.d { "Logout failed (${response.status}): $error" }
            throw error.toThrowable()
        }
    }

    /**
     * Wipes the account saved for [AuthBackend.tryAutoRelogin] (see [CredentialsStore]) and all local data, the
     * same as [logout], but without requiring the server to be reachable -- used when the user chooses to forget
     * a previously-saved account straight from the Login screen (e.g. after reaching it with one still saved,
     * see [LoginViewModel]) rather than through a normal in-app logout.
     */
    suspend fun forgetLocalAccount() {
        log.d { "Forgetting locally saved account..." }
        // Best-effort: the session may already be over (that's exactly how the user could end up back on the
        // Login screen with a saved account in the first place).
        try {
            endSession()
        } catch (e: Exception) {
            log.d { "Could not end the session on the server; ignoring: $e" }
        }
        clearLocalData()
    }

    internal suspend fun clearLocalData() {
        // Room handles the foreign-key-safe order itself, unlike deleting through each repository one by one
        // (see DatabaseIntegrityVerifier.clearDatabaseAndResync for the same approach).
        db.clearAllTables()
        log.d { "Removing all files..." }
        // Best-effort: a leftover file (e.g. one FileSystem.deleteRecursively couldn't remove) is stale garbage,
        // not worth failing the rest of this cleanup over -- FCM/settings/credentials must still be cleared, or
        // this whole (suspend, uncaught) call would blow up logout/forgetLocalAccount entirely.
        try {
            FileSystem.deleteAll().also { log.v { "$it files were deleted." } }
        } catch (e: Exception) {
            log.w(e) { "Failed to fully remove local files; continuing with the rest of the local cleanup." }
        }
        log.d { "Revoking FCM token..." }
        fcmTokenManager.revoke()
        log.d { "Removing all settings..." }
        settings.clear()
        credentialsStore.clear()
        sessionTokens.onLoggedOut()
        restoreKeys.clear()
    }

    suspend fun forgotPassword(email: String) {
        val response = getHttpClient().let { client ->
            client.submitForm(
                formParameters = parameters {
                    append("email", email)
                }
            ) { resource(client, Api.LostPassword()) }
        }
        if (response.status.isSuccess()) {
            log.d { "Forgot password request successful." }
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    /**
     * Sets a new password with the request id from the email [forgotPassword] sent.
     * @throws org.centrexcursionistalcoi.app.exception.ServerException if the server refuses it (the request expired
     * or doesn't exist, or the password isn't safe enough).
     */
    suspend fun resetPassword(requestId: String, password: String) {
        val response = getHttpClient().let { client ->
            client.submitForm(
                formParameters = parameters {
                    append("request_id", requestId)
                    append("password", password)
                }
            ) { resource(client, Api.ResetPassword()) }
        }
        if (response.status.isSuccess()) {
            log.d { "Password reset successfully." }
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }

    suspend fun deleteAccount() {
        val response = getHttpClient().post(Api.DeleteAccount())
        if (response.status.isSuccess()) {
            log.w { "Account delete request successful. Removing all data..." }
            clearLocalData()
        } else {
            throw response.bodyAsError().toThrowable()
        }
    }
}
