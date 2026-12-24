package org.centrexcursionistalcoi.app.database.table

import org.centrexcursionistalcoi.app.integration.femecv.LicenseData
import org.centrexcursionistalcoi.app.json
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.UuidTable
import org.jetbrains.exposed.v1.datetime.date
import org.jetbrains.exposed.v1.json.json

object UserInsurances : UuidTable("UserInsurances") {
    /** The Subject Identifier of the user */
    val userSub = reference("sub", UserReferences, ReferenceOption.CASCADE, ReferenceOption.RESTRICT)
    val insuranceCompany = varchar("insuranceCompany", 255)
    val policyNumber = varchar("policyNumber", 255)
    val validFrom = date("validFrom")
    val validTo = date("validTo")

    val femecvLicense = json("femecv_license", json, LicenseData.serializer()).nullable()

    /** Whether its issuer cancelled it: it doesn't cover anything, whatever its dates say. */
    val cancelled = bool("cancelled").default(false)
}
