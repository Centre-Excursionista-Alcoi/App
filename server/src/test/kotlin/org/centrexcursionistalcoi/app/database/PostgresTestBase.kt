package org.centrexcursionistalcoi.app.database

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import java.sql.Connection
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach

/**
 * Runs against a real PostgreSQL (embedded binaries, no Docker needed), started fresh for each test.
 * Heavy test, use only when strictly necessary.
 */
abstract class PostgresTestBase {
    private var postgres: EmbeddedPostgres? = null

    @BeforeEach
    fun setup() {
        val postgres = EmbeddedPostgres.builder().start().also { this.postgres = it }

        Database.initializeConnection(
            url = postgres.getJdbcUrl("postgres", "postgres"),
            driver = "org.postgresql.Driver",
            username = "postgres",
            password = "postgres"
        )

        // Optional: ensure Exposed uses transactions automatically
        TransactionManager.manager.defaultIsolationLevel = Connection.TRANSACTION_REPEATABLE_READ
    }

    @AfterEach
    fun teardown() {
        Database.clear()
        postgres?.close()
        postgres = null
    }
}
