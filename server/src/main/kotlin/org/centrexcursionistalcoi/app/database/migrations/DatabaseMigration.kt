package org.centrexcursionistalcoi.app.database.migrations

import org.jetbrains.exposed.v1.jdbc.JdbcTransaction

interface DatabaseMigration {
    val from: Int
    val to: Int

    context(tr: JdbcTransaction)
    fun migrate()

    companion object {
        // When adding new migrations, also increase the VERSION constant below
        val migrations = listOf<DatabaseMigration>(
            V1, V2, V3, V4, V5, V6, V7, V8, V9, V10, V11, V12, V13, V14, V15, V16, V17, V18, V19,
        )

        const val VERSION = 19

        /**
         * Finds the next migration starting from the given version.
         * @param from The current database version.
         * @return The next [DatabaseMigration] if available, otherwise null.
         */
        fun next(from: Int): DatabaseMigration? {
            return migrations.find { it.from == from }
        }
    }
}
