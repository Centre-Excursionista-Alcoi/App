package org.centrexcursionistalcoi.app.viewmodel

import androidx.lifecycle.ViewModel
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.Deferred
import kotlinx.datetime.LocalDate
import org.centrexcursionistalcoi.app.data.Department
import org.centrexcursionistalcoi.app.database.DepartmentsRepository
import org.centrexcursionistalcoi.app.database.ProfileRepository
import org.centrexcursionistalcoi.app.error.Error
import org.centrexcursionistalcoi.app.exception.ServerException
import org.centrexcursionistalcoi.app.network.DepartmentsRemoteRepository
import org.centrexcursionistalcoi.app.network.ProfileRemoteRepository
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class ProfilePageModel(
    profileRepository: ProfileRepository,
    departmentsRepository: DepartmentsRepository,
    private val departmentsRemoteRepository: DepartmentsRemoteRepository,
    private val profileRemoteRepository: ProfileRemoteRepository,
) : ViewModel() {
    val profile = profileRepository.profile.stateInViewModel()
    val departments = departmentsRepository.selectAllAsFlow().stateInViewModel()

    /**
     * Creates the insurance, then refreshes the profile in the background.
     *
     * Completes with `true` once the server has stored the insurance, or `null` if that failed (the error is reported
     * through [async]'s global handler). The refresh isn't awaited: failing it doesn't undo the insurance, and treating
     * it as a failure would invite submitting the same insurance again.
     */
    fun createInsurance(
        company: String,
        policyNumber: String,
        validFrom: LocalDate,
        validTo: LocalDate,
        documents: List<PlatformFile>,
    ): Deferred<Boolean?> = async {
        profileRemoteRepository.createInsurance(company, policyNumber, validFrom, validTo, documents)
        this@ProfilePageModel.launch { profileRemoteRepository.synchronize() }
        true
    }

    fun connectFEMECV(username: String, password: CharArray): Deferred<Throwable?> = async {
        try {
            profileRemoteRepository.connectFEMECV(username, password)
            null
        } catch (e: ServerException) {
            e
        }
    }

    fun disconnectFEMECV() = launch {
        profileRemoteRepository.disconnectFEMECV()
    }

    /** Completes with the error to show to the user, if FEMECV couldn't be reached. */
    fun syncFEMECV(): Deferred<Throwable?> = async {
        try {
            profileRemoteRepository.syncFEMECV()
            null
        } catch (e: ServerException) {
            when (e.errorCode) {
                // Not a failure of the app: the profile now says the credentials are wrong, and the card asks for new ones
                Error.ERROR_FEMECV_INVALID_CREDENTIALS -> null
                Error.ERROR_FEMECV_UNAVAILABLE -> e
                else -> throw e
            }
        }
    }

    fun requestJoinDepartment(department: Department) = launch {
        departmentsRemoteRepository.requestJoin(department.id)
    }

    fun leaveDepartment(department: Department) = launch {
        departmentsRemoteRepository.leave(department.id)
    }
}
