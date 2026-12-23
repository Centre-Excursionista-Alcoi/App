package org.centrexcursionistalcoi.app.database.migrations

import org.centrexcursionistalcoi.app.database.table.UserInsurances
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction

/**
 * Migration V19: revocation of generated documents, and cancelled insurances.
 * - `document_verifications.revoked_at`: since when the document isn't valid anymore (`NULL` if it is).
 * - `UserInsurances.cancelled`: whether the insurer cancelled it.
 * - Idempotent, like V12 to V18.
 */
object V19 : DatabaseMigration {
    override val from: Int = 18
    override val to: Int = 19

    context(tr: JdbcTransaction)
    override fun migrate() {
        tr.exec("""ALTER TABLE document_verifications ADD COLUMN IF NOT EXISTS revoked_at timestamp NULL""")
        val insurances = tr.identity(UserInsurances)
        tr.exec("""ALTER TABLE $insurances ADD COLUMN IF NOT EXISTS cancelled boolean NOT NULL DEFAULT FALSE""")
    }
}
