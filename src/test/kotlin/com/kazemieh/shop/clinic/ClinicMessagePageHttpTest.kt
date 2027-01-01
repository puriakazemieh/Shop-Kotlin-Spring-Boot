package com.kazemieh.shop.clinic

import com.fasterxml.jackson.databind.ObjectMapper
import com.kazemieh.shop.identity.domain.UserRole
import com.kazemieh.shop.identity.persistence.UserRepository
import com.kazemieh.shop.identity.persistence.entity.UserEntity
import com.kazemieh.shop.payment.application.TransactionCleanupService
import com.kazemieh.shop.shared.error.ErrorCodes
import com.kazemieh.shop.shared.security.jwt.JwtService
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javax.sql.DataSource

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class ClinicMessagePageHttpTest {
    companion object {
        @Container
        @ServiceConnection
        val postgresContainer = PostgreSQLContainer("postgres:15-alpine")
    }

    @LocalServerPort var port: Int = 0
    @Autowired lateinit var jdbc: JdbcTemplate
    @Autowired lateinit var users: UserRepository
    @Autowired lateinit var jwt: JwtService
    @MockitoBean lateinit var paymentCleanup: TransactionCleanupService

    private val client = HttpClient.newHttpClient()
    private val json = ObjectMapper()
    private val therapistId = 987L

    private fun request(path: String, token: String? = null, admin: Boolean = false): HttpResponse<String> {
        val scope = if (admin) "admin" else "clinic"
        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/$scope/therapists/$path"))
        if (token != null) request.header("Authorization", "Bearer $token")
        return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun insert(user: Long, therapist: Long, count: Int) {
        jdbc.update(
            """insert into clinic_messages (user_id, therapist_id, sender_type, body, created_at)
               select ?, ?, 'PATIENT', 'Synthetic message', TIMESTAMPTZ '2026-12-01 10:00:00+00'
               from generate_series(1, ?)""",
            user, therapist, count
        )
    }

    @Test
    fun `error JSON carries numeric HTTP status and stable error code`() {
        val patient = users.save(UserEntity(email = "error-contract@example.invalid", passwordHash = "synthetic"))
        val token = jwt.generateAccessToken(patient.id, requireNotNull(patient.email), patient.role.name)
        val protectedPath = "$therapistId/messages/page"
        val adminPath = "$therapistId/patients/${patient.id}/messages/page"

        assertError(request(protectedPath), 401, ErrorCodes.INVALID_CREDENTIALS)
        assertError(request(adminPath, token, admin = true), 403, ErrorCodes.ACCESS_DENIED)
        assertError(request("$protectedPath?cursor=bad", token), 400, ErrorCodes.INVALID_INPUT)
    }

    private fun assertError(response: HttpResponse<String>, status: Int, errorCode: String) {
        assertThat(response.statusCode()).isEqualTo(status)
        val payload = json.readTree(response.body())
        val statusNode = payload.path("status")
        assertThat(statusNode.isIntegralNumber).isTrue()
        assertThat(statusNode.intValue()).isEqualTo(status)
        assertThat(payload.path("code").intValue()).isEqualTo(status)
        assertThat(payload.path("errorCode").asText()).isEqualTo(errorCode)
    }

    @Test
    fun `reads thirty thousand equal-time messages with stable scoped cursors`() {
        val owner = users.save(UserEntity(email = "clinic-page-owner@example.invalid", passwordHash = "synthetic"))
        val other = users.save(UserEntity(email = "clinic-page-other@example.invalid", passwordHash = "synthetic"))
        val ownerToken = jwt.generateAccessToken(owner.id, requireNotNull(owner.email), owner.role.name)
        val otherToken = jwt.generateAccessToken(other.id, requireNotNull(other.email), other.role.name)
        insert(owner.id, therapistId, 30_000)
        insert(other.id, therapistId, 1)
        insert(owner.id, therapistId + 1, 1)
        jdbc.execute("analyze clinic_messages")

        val expected = jdbc.queryForList(
            "select id from clinic_messages where therapist_id = ? and user_id = ? order by id desc",
            Long::class.java, therapistId, owner.id
        )
        val statusPath = "$therapistId/messaging-status"
        assertThat(request(statusPath).statusCode()).isEqualTo(401)
        val status = request(statusPath, ownerToken)
        assertThat(status.statusCode()).isEqualTo(200)
        val statusBody = json.readTree(status.body())
        assertThat(statusBody.path("messagePageSchemaVersion").asInt()).isEqualTo(1)
        assertThat(statusBody.path("active").asBoolean()).isFalse()
        assertThat(statusBody.path("freeMessagesRemaining").asInt()).isZero()

        val path = "$therapistId/messages/page"
        assertThat(request(path).statusCode()).isEqualTo(401)
        assertThat(request("$path?limit=101", ownerToken).statusCode()).isEqualTo(400)
        assertThat(request("$path?limit=abc", ownerToken).statusCode()).isEqualTo(400)
        assertThat(request("$path?cursor=bad", ownerToken).statusCode()).isEqualTo(400)
        assertThat(request("$path?cursor=${expected.first()}", otherToken).statusCode()).isEqualTo(400)
        assertThat(request("${therapistId + 1}/messages/page?cursor=${expected.first()}", ownerToken).statusCode())
            .isEqualTo(400)
        val old = request("${therapistId + 1}/messages", ownerToken)
        assertThat(old.statusCode()).isEqualTo(200)
        assertThat(json.readTree(old.body()).isArray).isTrue()

        var cursor: String? = null
        val actual = mutableListOf<Long>()
        for (page in 1..300) {
            val suffix = cursor?.let { "&cursor=$it" }.orEmpty()
            val response = request("$path?limit=100$suffix", ownerToken)
            assertThat(response.statusCode()).isEqualTo(200)
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store")
            val payload = json.readTree(response.body())
            assertThat(payload.path("schemaVersion").asInt()).isEqualTo(1)
            val ids = payload.path("items").map { it.path("id").asLong() }
            assertThat(ids).hasSize(100).isSorted()
            actual.addAll(ids.asReversed())
            cursor = payload.path("nextCursor").takeUnless { it.isNull }?.asText()
            if (page == 1) {
                val repeated = request("$path?limit=100", ownerToken)
                assertThat(repeated.body()).isEqualTo(response.body())
                insert(owner.id, therapistId, 1)
            }
            assertThat(cursor == null).isEqualTo(page == 300)
        }
        assertThat(actual).isEqualTo(expected)
        println("300 HTTP pages, ${actual.size} unique expected IDs, stable repeat and scoped cursors")
        val plan = jdbc.queryForList(
            """explain (analyze, buffers) select * from clinic_messages
               where therapist_id = ? and user_id = ? and (created_at, id) < (TIMESTAMPTZ '2026-12-01 10:00:00+00', ?)
               order by created_at desc, id desc limit 101""",
            String::class.java, therapistId, owner.id, expected[15_000]
        )
        assertThat(plan.joinToString("\n")).contains("idx_clinic_messages_thread_page")
        plan.forEach(::println)
    }

    @Test
    fun `admin thread traverses thirty thousand messages while customer is denied`() {
        val admin = users.save(UserEntity(email = "clinic-page-admin@example.invalid", passwordHash = "synthetic", role = UserRole.ADMIN))
        val patient = users.save(UserEntity(email = "clinic-admin-patient@example.invalid", passwordHash = "synthetic"))
        val adminToken = jwt.generateAccessToken(admin.id, requireNotNull(admin.email), admin.role.name)
        val patientToken = jwt.generateAccessToken(patient.id, requireNotNull(patient.email), patient.role.name)
        val provider = therapistId + 3
        insert(patient.id, provider, 30_000)
        insert(patient.id, provider + 1, 1)
        jdbc.execute("analyze clinic_messages")
        val path = "$provider/patients/${patient.id}/messages/page"
        val allowed = request("$path?limit=100", adminToken, admin = true)
        assertThat(allowed.statusCode()).isEqualTo(200)
        assertThat(request(path, patientToken, admin = true).statusCode()).isEqualTo(403)
        assertThat(request(path, admin = true).statusCode()).isEqualTo(401)
        val first = json.readTree(allowed.body())
        val scopeChangingCursor = first.path("nextCursor").asText()
        assertThat(request("${provider + 1}/patients/${patient.id}/messages/page?cursor=$scopeChangingCursor", adminToken, admin = true).statusCode())
            .isEqualTo(400)
        assertThat(request("$provider/patients/${admin.id}/messages/page?cursor=$scopeChangingCursor", adminToken, admin = true).statusCode())
            .isEqualTo(400)
        val expected = jdbc.queryForList(
            "select id from clinic_messages where therapist_id = ? and user_id = ? order by id desc",
            Long::class.java, provider, patient.id
        )
        val actual = mutableListOf<Long>()
        var response = allowed
        repeat(300) { index ->
            assertThat(response.statusCode()).isEqualTo(200)
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store")
            val payload = json.readTree(response.body())
            val ids = payload.path("items").map { it.path("id").asLong() }
            assertThat(ids).hasSize(100).isSorted()
            actual.addAll(ids.asReversed())
            val next = payload.path("nextCursor")
            if (index < 299) {
                assertThat(next.isTextual).isTrue()
                response = request("$path?limit=100&cursor=${next.asText()}", adminToken, admin = true)
            } else {
                assertThat(next.isNull).isTrue()
            }
        }
        assertThat(actual).isEqualTo(expected)
        println("300 authenticated administration HTTP pages, 30000 unique expected IDs")
    }

    @Test
    fun `updates an existing Flyway schema without changing message rows`(@Autowired dataSource: DataSource) {
        val schema = "clinic_page_upgrade"
        Flyway.configure().dataSource(dataSource).schemas(schema).target("2").load().migrate()
        jdbc.update(
            """insert into clinic_page_upgrade.clinic_messages
               (user_id, therapist_id, sender_type, body, created_at)
               values (51, 52, 'PATIENT', 'Synthetic upgrade row', now())"""
        )
        val before = jdbc.queryForList("select * from clinic_page_upgrade.clinic_messages")
        val upgraded = Flyway.configure().dataSource(dataSource).schemas(schema).load()
        assertThat(upgraded.migrate().migrationsExecuted).isEqualTo(1)
        assertThat(upgraded.migrate().migrationsExecuted).isZero()
        assertThat(jdbc.queryForList("select * from clinic_page_upgrade.clinic_messages")).isEqualTo(before)
        assertThat(
            jdbc.queryForObject(
                """select count(*) from pg_indexes where schemaname = ? and indexname = 'idx_clinic_messages_thread_page'""",
                Int::class.java, schema
            )
        ).isEqualTo(1)
    }
}
