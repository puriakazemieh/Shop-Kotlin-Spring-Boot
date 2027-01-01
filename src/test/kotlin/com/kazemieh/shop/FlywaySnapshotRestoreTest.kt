package com.kazemieh.shop

import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.sql.DriverManager

@Testcontainers
class FlywaySnapshotRestoreTest {
    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:15-alpine")
    }

    @Test
    fun `an upgraded deployment can recover its version 2 snapshot`() {
        val sourceDatabase = postgres.databaseName
        val restoredDatabase = "shop_restore_drill"
        val dump = "/tmp/shop-v2.dump"

        val baseline = flyway(sourceDatabase, "2")
        assertThat(baseline.migrate().migrationsExecuted).isEqualTo(2)
        insertMessage(sourceDatabase, "synthetic before upgrade")
        runPostgres("pg_dump", "--format=custom", "--file=$dump", "--username=${postgres.username}", sourceDatabase)

        val upgraded = flyway(sourceDatabase)
        assertThat(upgraded.migrate().migrationsExecuted).isPositive()
        assertThat(upgraded.info().applied().mapNotNull { it.version?.version }).contains("3")
        assertThat(messageBodies(sourceDatabase)).containsExactly("synthetic before upgrade")
        assertThat(upgraded.migrate().migrationsExecuted).isZero()
        insertMessage(sourceDatabase, "synthetic after upgrade")

        runPostgres("createdb", "--username=${postgres.username}", restoredDatabase)
        runPostgres(
            "pg_restore", "--exit-on-error", "--no-owner", "--no-privileges",
            "--username=${postgres.username}", "--dbname=$restoredDatabase", dump,
        )

        val restored = flyway(restoredDatabase, "2")
        restored.validate()
        assertThat(restored.info().current().version.version).isEqualTo("2")
        assertThat(messageBodies(restoredDatabase)).containsExactly("synthetic before upgrade")
        assertThat(flyway(restoredDatabase).migrate().migrationsExecuted).isPositive()
        assertThat(messageBodies(restoredDatabase)).containsExactly("synthetic before upgrade")
    }

    private fun flyway(database: String, target: String? = null): Flyway {
        val config = Flyway.configure().dataSource(jdbcUrl(database), postgres.username, postgres.password)
        if (target != null) config.target(target)
        return config.load()
    }

    private fun jdbcUrl(database: String) =
        "jdbc:postgresql://${postgres.host}:${postgres.getMappedPort(5432)}/$database"

    private fun runPostgres(vararg command: String) {
        val result = postgres.execInContainer(*command)
        assertThat(result.exitCode).withFailMessage("%s failed: %s", command.first(), result.stderr).isZero()
    }

    private fun insertMessage(database: String, body: String) {
        DriverManager.getConnection(jdbcUrl(database), postgres.username, postgres.password).use { connection ->
            connection.prepareStatement(
                """
                insert into clinic_messages (user_id, therapist_id, sender_type, body, created_at)
                values (1, 2, 'PATIENT', ?, now())
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, body)
                assertThat(statement.executeUpdate()).isEqualTo(1)
            }
        }
    }

    private fun messageBodies(database: String): List<String> =
        DriverManager.getConnection(jdbcUrl(database), postgres.username, postgres.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("select body from clinic_messages order by id").use { rows ->
                    buildList { while (rows.next()) add(rows.getString(1)) }
                }
            }
        }
}
