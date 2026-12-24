package org.centrexcursionistalcoi.app.integration

import org.centrexcursionistalcoi.app.integration.femecv.LicenseData

/**
 * The accident insurance that comes with a FEMECV license. FEMECV's API doesn't say it (their own app has it written in
 * its code), so it's kept here, per season: **add the new season's when it's known**.
 */
data class FEMECVInsurance(val company: String, val policyNumber: String) {
    companion object {
        private val generali = FEMECVInsurance("GENERALI", "G-L6-427.000.426")

        private val bySeason = mapOf(2025 to generali, 2026 to generali, 2027 to generali)

        /** For a season whose insurance isn't known: no company other than the federation, and no policy. */
        private val unknown = FEMECVInsurance("FEMECV", "")

        fun of(license: LicenseData): FEMECVInsurance = bySeason[license.validFrom.year] ?: unknown
    }
}
