package org.centrexcursionistalcoi.app.database.entity

import org.centrexcursionistalcoi.app.ADMIN_GROUP_NAME
import org.centrexcursionistalcoi.app.data.DepartmentMemberInfo
import org.centrexcursionistalcoi.app.data.LendingUser
import org.centrexcursionistalcoi.app.data.UserData
import org.centrexcursionistalcoi.app.data.UserInsurance
import org.centrexcursionistalcoi.app.database.Database
import org.centrexcursionistalcoi.app.database.entity.base.LastUpdateEntity
import org.centrexcursionistalcoi.app.database.table.DepartmentMembers
import org.centrexcursionistalcoi.app.database.table.LendingUsers
import org.centrexcursionistalcoi.app.database.table.UserInsurances
import org.centrexcursionistalcoi.app.database.table.UserReferences
import org.centrexcursionistalcoi.app.integration.FEMECV
import org.centrexcursionistalcoi.app.integration.FEMECVInsurance
import org.centrexcursionistalcoi.app.integration.femecv.FEMECVInvalidCredentialsException
import org.centrexcursionistalcoi.app.integration.femecv.LicenseData
import org.centrexcursionistalcoi.app.now
import org.centrexcursionistalcoi.app.pdf.InsuranceCertificates
import org.centrexcursionistalcoi.app.routes.helper.notifyUpdateForEntity
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.upperCase
import org.jetbrains.exposed.v1.dao.Entity
import org.jetbrains.exposed.v1.dao.EntityClass
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.slf4j.LoggerFactory

class UserReferenceEntity(id: EntityID<String>) : Entity<String>(id), LastUpdateEntity {
    companion object : EntityClass<String, UserReferenceEntity>(UserReferences) {
        private val logger = LoggerFactory.getLogger(UserReferenceEntity::class.java)

        /**
         * Finds a user by their nif, case-insensitively.
         */
        context(_: JdbcTransaction)
        fun findByNif(nif: String): UserReferenceEntity? =
            find { UserReferences.nif.upperCase() eq nif.uppercase() }.limit(1).firstOrNull()

        /**
         * Finds a user by their email address, case-insensitively.
         */
        context(_: JdbcTransaction)
        fun findByEmail(email: String): UserReferenceEntity? =
            find { UserReferences.email.upperCase() eq email.uppercase() }.limit(1).firstOrNull()

        /**
         * Finds a user by either their email or nif, case-insensitively.
         * Returns null if both [email] and [nif] are null.
         */
        context(_: JdbcTransaction)
        fun findByEmailOrNif(email: String?, nif: String?): UserReferenceEntity? {
            if (email == null && nif == null) return null
            email?.let { findByEmail(it) }?.let { return it }
            nif?.let { findByNif(it) }?.let { return it }
            return null
        }
    }

    var sub by UserReferences.sub

    override var lastUpdate by UserReferences.lastUpdate

    var nif by UserReferences.nif
    var memberNumber by UserReferences.memberNumber
    var fullName by UserReferences.fullName
    var email by UserReferences.email
    var groups by UserReferences.groups

    var isDisabled by UserReferences.isDisabled

    var password by UserReferences.password

    /** Whether the user can sign in with a password: an account can also sign in with passkeys only. */
    val hasPassword: Boolean get() = password.isNotEmpty()

    var femecvUsername by UserReferences.femecvUsername
    var femecvPassword by UserReferences.femecvPassword
    var femecvLastSync by UserReferences.femecvLastSync
    var femecvCredentialsInvalidSince by UserReferences.femecvCredentialsInvalidSince
    var femecvCredentialsReminderAt by UserReferences.femecvCredentialsReminderAt

    fun isAdmin() = groups.contains(ADMIN_GROUP_NAME)

    context(_: JdbcTransaction)
    fun toData(lendingUser: LendingUser?, insurances: List<UserInsurance>?, departments: List<DepartmentMemberInfo>?) = UserData(
        sub = sub.value,
        memberNumber = memberNumber,
        fullName = fullName,
        email = email,
        groups = groups,
        lendingUser = lendingUser,
        insurances = insurances.orEmpty(),
        departments = departments.orEmpty(),
        isDisabled = isDisabled,
    )

    /**
     * Converts this entity to a [UserData] object, including related data.
     * Automatically fetches the related [LendingUserEntity], [UserInsuranceEntity]s, and [DepartmentMemberEntity]s from the database.
     */
    context(_: JdbcTransaction)
    fun toData() = toData(
        lendingUser = LendingUserEntity.find { LendingUsers.userSub eq sub.value }.firstOrNull()?.toData(),
        insurances = UserInsuranceEntity.find { UserInsurances.userSub eq sub.value }.map { it.toData() },
        departments = DepartmentMemberEntity.find { DepartmentMembers.userSub eq sub.value }.map { it.toData() }
    )

    /**
     * Saves that FEMECV rejects the credentials, so they aren't tried again until the user enters them again, and tells
     * the user (see [FEMECV.remindInvalidCredentialsIfDue]). The profile is updated to show it in the app.
     */
    suspend fun markFEMECVCredentialsInvalid() {
        Database { if (femecvCredentialsInvalidSince == null) femecvCredentialsInvalidSince = now() }
        updated()
        FEMECV.remindInvalidCredentialsIfDue(this)
    }

    /** Forgets that the credentials were rejected: they were entered again, or removed. */
    context(_: JdbcTransaction)
    fun clearFEMECVCredentialsInvalid() {
        femecvCredentialsInvalidSince = null
        femecvCredentialsReminderAt = null
    }

    /**
     * Downloads the user's FEMECV licenses. Does nothing if they have no credentials saved, or FEMECV rejected them
     * (see [markFEMECVCredentialsInvalid]).
     * @param force Try even if FEMECV rejected the credentials before. Only for when the user asks for it: each attempt
     * with a wrong password could get their FEMECV account locked.
     * @throws org.centrexcursionistalcoi.app.integration.femecv.FEMECVInvalidCredentialsException if FEMECV rejects the credentials now.
     */
    suspend fun refreshFEMECVData(force: Boolean = false) {
        val username = femecvUsername
        val password = femecvPassword
        if (username == null || password == null) return
        if (!force && Database { femecvCredentialsInvalidSince } != null) return
        val (licenses, cancelledIds) = try {
            FEMECV.getLicenses(username, password)
        } catch (e: FEMECVInvalidCredentialsException) {
            markFEMECVCredentialsInvalid()
            throw e
        }
        // FEMECV accepted them: if they were rejected before, they're not anymore
        Database { clearFEMECVCredentialsInvalid() }
        val existingLicenseEntities = Database { UserInsuranceEntity.find { (UserInsurances.userSub eq sub.value) and (UserInsurances.femecvLicense neq null) }.toList() }
        for (license in licenses) {
            val insurance = FEMECVInsurance.of(license)
            val existing = existingLicenseEntities.find { it.femecvLicense?.id == license.id }
            Database {
                if (existing != null) {
                    // Synced before the insurer of its season was known, or when the license code was shown as the policy
                    existing.insuranceCompany = insurance.company
                    existing.policyNumber = insurance.policyNumber
                    // FEMECV answers it as current: it's not cancelled, even if it was before
                    existing.cancelled = false
                } else {
                    UserInsuranceEntity.new {
                        userSub = this@UserReferenceEntity
                        insuranceCompany = insurance.company
                        policyNumber = insurance.policyNumber
                        validFrom = license.validFrom
                        validTo = license.validTo
                        femecvLicense = license
                    }
                }
            }
        }
        cancelInsurances(cancelledIds)
        certifyInsurances(licenses)
        Database { femecvLastSync = now() }
        updated()
    }

    /**
     * Marks the insurances of the licenses FEMECV says are cancelled, and revokes their certificates. A certificate
     * that can't be revoked doesn't fail the sync: it's tried again in the next one.
     */
    private fun cancelInsurances(cancelledIds: Set<Int>) {
        for (insurance in femecvInsurances(cancelledIds)) {
            Database { insurance.cancelled = true }
            try {
                InsuranceCertificates.revoke(insurance)
            } catch (e: Exception) {
                logger.error("Could not revoke the certificate of insurance ${insurance.id.value}", e)
            }
        }
    }

    private fun femecvInsurances(licenseIds: Set<Int>) = Database {
        UserInsuranceEntity.find { (UserInsurances.userSub eq sub.value) and (UserInsurances.femecvLicense neq null) }
            .filter { it.femecvLicense?.id in licenseIds }
    }

    /**
     * Gives the insurances of [licenses], which FEMECV has just confirmed, the club's certificate. One that can't be
     * generated doesn't fail the sync: it's tried again in the next one.
     */
    private fun certifyInsurances(licenses: List<LicenseData>) {
        for (insurance in femecvInsurances(licenses.map { it.id }.toSet())) {
            try {
                InsuranceCertificates.ensure(insurance)
            } catch (e: Exception) {
                logger.error("Could not generate the certificate of insurance ${insurance.id.value}", e)
            }
        }
    }

    context(_: JdbcTransaction)
    fun addFCMRegistrationToken(token: String, deviceId: String? = null) = FCMRegistrationTokenEntity.new(token) {
        this.user = this@UserReferenceEntity
        this.deviceId = deviceId
    }

    /**
     * Notifies that this entity has been updated by storing the current timestamp in Redis, and updating the lastUpdate field.
     */
    override suspend fun updated() {
        val now = now()
        notifyUpdateForEntity(Companion, id)
        Database { lastUpdate = now }
        logger.debug("Updating lastUpdate for UserReferenceEntity#{}: {}", id, now)
    }
}
