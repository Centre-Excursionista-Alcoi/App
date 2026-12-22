package org.centrexcursionistalcoi.app.network

import com.diamondedge.logging.logging
import io.github.vinceglb.filekit.PlatformFile
import io.ktor.client.plugins.resources.delete
import io.ktor.client.plugins.resources.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.datetime.LocalDate
import org.centrexcursionistalcoi.app.data.Sports
import org.centrexcursionistalcoi.app.data.fileWithContext
import org.centrexcursionistalcoi.app.database.ProfileRepository
import org.centrexcursionistalcoi.app.error.Error
import org.centrexcursionistalcoi.app.exception.InternetAccessNotAvailable
import org.centrexcursionistalcoi.app.exception.ResourceNotModifiedException
import org.centrexcursionistalcoi.app.exception.ServerException
import org.centrexcursionistalcoi.app.json
import org.centrexcursionistalcoi.app.process.Progress.Companion.monitorDownloadProgress
import org.centrexcursionistalcoi.app.process.Progress.Companion.monitorUploadProgress
import org.centrexcursionistalcoi.app.process.ProgressNotifier
import org.centrexcursionistalcoi.app.request.CreateInsuranceRequest
import org.centrexcursionistalcoi.app.request.LendingSignUpRequest
import org.centrexcursionistalcoi.app.request.LinkFEMECVRequest
import org.centrexcursionistalcoi.app.response.ProfileResponse
import org.centrexcursionistalcoi.app.routes.Api
import org.centrexcursionistalcoi.app.settings.SettingsStore
import org.centrexcursionistalcoi.app.storage.SETTINGS_LAST_PROFILE_SYNC
import org.koin.core.annotation.Singleton
import org.koin.core.component.KoinComponent
import kotlin.time.Clock

@Singleton
class ProfileRemoteRepository(
    private val profileRepository: ProfileRepository,
    private val settings: SettingsStore
) : KoinComponent {
    private val log = logging()

    private val httpClient by lazy { getHttpClient() }

    /**
     * Gets the user's profile from the server.
     * @param progressNotifier Optional notifier to monitor download progress.
     * @param ignoreIfModifiedSince If true, ignores the "If-Modified-Since" header.
     * @return The user's profile if logged in, null if not logged in.
     * @throws ResourceNotModifiedException if the profile has not changed since the last fetch.
     */
    suspend fun getProfile(progressNotifier: ProgressNotifier? = null, ignoreIfModifiedSince: Boolean = false): ProfileResponse? {
        val response = httpClient.getTraced(Api.Profile()) {
            progressNotifier?.let { monitorDownloadProgress(it) }
            if (!ignoreIfModifiedSince) ifModifiedSince(SETTINGS_LAST_PROFILE_SYNC)
        }
        val status = response.status
        if (status == HttpStatusCode.NotModified) {
            throw ResourceNotModifiedException()
        } else if (status.isSuccess()) {
            val currentTime = Clock.System.now()
            settings.set(SETTINGS_LAST_PROFILE_SYNC, currentTime.toEpochMilliseconds())

            val body = response.bodyAsText()
            return json.decodeFromString(ProfileResponse.serializer(), body)
        } else {
            return null
        }
    }

    suspend fun signUpForLending(
        phoneNumber: String,
        sports: List<Sports>,
        progressNotifier: ProgressNotifier? = null,
    ) {
        val response = httpClient.post(Api.Profile.LendingSignUp()) {
            setBody(requestBody(LendingSignUpRequest(phoneNumber, sports), LendingSignUpRequest.serializer()))
            progressNotifier?.let { monitorUploadProgress(it) }
        }
        if (!response.status.isSuccess()) {
            throw ServerException(
                "Failed to sign up for lending",
                response.status.value,
                response.bodyAsText(),
                errorCode = response.headers["CEA-Error-Code"]?.toIntOrNull(),
            )
        }
    }

    suspend fun createInsurance(
        company: String,
        policyNumber: String,
        validFrom: LocalDate,
        validTo: LocalDate,
        documents: List<PlatformFile>,
        progressNotifier: ProgressNotifier? = null,
    ) {
        val request = CreateInsuranceRequest(
            insuranceCompany = company,
            policyNumber = policyNumber,
            validFrom = validFrom,
            validTo = validTo,
            documents = documents.map { it.fileWithContext() },
        )
        val response = httpClient.post(Api.Profile.Insurances()) {
            setBody(requestBody(request, CreateInsuranceRequest.serializer()))
            monitorUploadProgress(progressNotifier)
        }
        if (!response.status.isSuccess()) throw ServerException.fromResponse(response)
    }

    /**
     * Synchronizes the user's profile with the server.
     * @param progressNotifier Optional notifier to monitor download progress.
     * @param ignoreIfModifiedSince If true, ignores the "If-Modified-Since" header.
     * @return `true` if the user is logged in and the profile was updated, `false` if not logged in.
     * @throws InternetAccessNotAvailable if there is no internet connection.
     * @throws Exception for other errors.
     */
    suspend fun synchronize(
        progressNotifier: ProgressNotifier? = null,
        ignoreIfModifiedSince: Boolean = false,
        maxAttempts: Int = 10
    ): Boolean {
        var exception: Throwable? = null
        for (attempt in 0 until maxAttempts) {
            try {
                val profile = getProfile(progressNotifier, ignoreIfModifiedSince)
                if (profile != null) {
                    log.d { "User is logged in, updating cached profile data..." }
                    profileRepository.update(profile)
                    return true
                } else {
                    log.i { "User is not logged in" }
                    profileRepository.clear()
                    return false
                }
            } catch (_: ResourceNotModifiedException) {
                log.d { "Profile not modified, no update needed." }
                return true
            } catch (e: Exception) {
                if (isNoConnectionError(e)) {
                    log.w { "Attempt=$attempt. No internet connection, cannot synchronize profile." }
                    exception = InternetAccessNotAvailable()
                } else {
                    log.e(e) { "Attempt=$attempt. Error synchronizing profile" }
                    exception = e
                }
            }
        }
        throw exception ?: IllegalStateException("Failed to synchronize profile after $maxAttempts attempts")
    }

    suspend fun connectFEMECV(username: String, password: CharArray, progressNotifier: ProgressNotifier? = null) {
        val response = httpClient.post(Api.Profile.FEMECVSync()) {
            setBody(requestBody(LinkFEMECVRequest(username, password.concatToString()), LinkFEMECVRequest.serializer()))
            progressNotifier?.let { monitorUploadProgress(it) }
        }
        if (!response.status.isSuccess()) throw ServerException.fromResponse(response)

        // After connecting, synchronize the profile to update local data
        synchronize()
    }

    suspend fun disconnectFEMECV(progressNotifier: ProgressNotifier? = null) {
        val response = httpClient.delete(Api.Profile.FEMECVSync()) {
            progressNotifier?.let { monitorDownloadProgress(it) }
        }
        if (!response.status.isSuccess()) throw ServerException.fromResponse(response)
    }

    suspend fun syncFEMECV(progressNotifier: ProgressNotifier? = null) {
        val response = httpClient.post(Api.Profile.FEMECVSync.Sync()) {
            progressNotifier?.let { monitorDownloadProgress(it) }
        }
        if (!response.status.isSuccess()) {
            val exception = ServerException.fromResponse(response)
            // The server has flagged the credentials: get that into the profile, so it can be shown
            if (exception.errorCode == Error.ERROR_FEMECV_INVALID_CREDENTIALS) synchronize()
            throw exception
        }

        // After refreshing, synchronize the profile to update local data
        synchronize()
    }
}
