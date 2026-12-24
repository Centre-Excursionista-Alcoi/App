package org.centrexcursionistalcoi.app.database.migrations

import kotlin.test.Test
import kotlin.test.assertEquals
import org.centrexcursionistalcoi.app.database.Database
import org.centrexcursionistalcoi.app.database.PostgresTestBase
import org.centrexcursionistalcoi.app.database.table.UserInsurances

/**
 * Tests that generated documents can be revoked.
 *
 * Doesn't depend on the current schema: it creates `document_verifications` with only what the migration touches (also `UserInsurances`).
 */
class TestV19Migration : PostgresTestBase() {
    @Test
    fun `existing documents are not revoked, and it can run twice`() {
        Database {
            exec("CREATE TABLE document_verifications (code varchar(12) PRIMARY KEY)")
            exec("INSERT INTO document_verifications VALUES ('ABCDEFGHJKMN')")
            exec("CREATE TABLE ${identity(UserInsurances)} (id integer PRIMARY KEY)")
            exec("INSERT INTO ${identity(UserInsurances)} VALUES (1)")
        }

        Database { V19.migrate() }
        Database { V19.migrate() }

        val rs = Database.execQuery("SELECT revoked_at FROM document_verifications")
        assertEquals(true, rs.next())
        assertEquals(null, rs.getTimestamp("revoked_at"))

        val insurances = Database { identity(UserInsurances) }
        val insurance = Database.execQuery("SELECT cancelled FROM $insurances")
        assertEquals(true, insurance.next())
        assertEquals(false, insurance.getBoolean("cancelled"))
    }
}
