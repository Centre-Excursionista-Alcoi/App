package org.centrexcursionistalcoi.app.integration

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.centrexcursionistalcoi.app.PeriodicWorker
import org.centrexcursionistalcoi.app.database.Database
import org.centrexcursionistalcoi.app.database.entity.ConfigEntity
import org.centrexcursionistalcoi.app.database.entity.UserReferenceEntity
import org.centrexcursionistalcoi.app.database.table.UserReferences
import org.centrexcursionistalcoi.app.integration.femecv.FEMECVException
import org.centrexcursionistalcoi.app.integration.femecv.FEMECVInvalidCredentialsException
import org.centrexcursionistalcoi.app.integration.femecv.FEMECVUnavailableException
import org.centrexcursionistalcoi.app.integration.femecv.LicenseData
import org.centrexcursionistalcoi.app.notifications.Push
import org.centrexcursionistalcoi.app.now
import org.centrexcursionistalcoi.app.push.PushNotification
import org.centrexcursionistalcoi.app.tracing.SentryHttpClientTracing
import org.jetbrains.annotations.VisibleForTesting
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.neq
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.days

object FEMECV : PeriodicWorker(
    period = 1.days,
) {
    private val logger = LoggerFactory.getLogger(FEMECV::class.java)

    /**
     * Number of days after which the cached licenses should be refreshed.
     */
    const val REFRESH_EVERY_DAYS = 7L

    /**
     * Number of days between the reminders sent to a user whose saved credentials FEMECV rejects.
     */
    const val CREDENTIALS_REMINDER_EVERY_DAYS = 7L

    private const val API = "/api.php/api/v1.0"

    private val apiJson = Json {
        ignoreUnknownKeys = true
        // Some numbers come as strings and others as numbers
        isLenient = true
    }

    /**
     * FEMECV is behind AWS WAF, which may answer with a challenge only a browser can solve (a `202` with no
     * content) or a `403`, instead of what was asked. That, a rate limit and a server error say nothing about the request.
     * @throws FEMECVUnavailableException if [response] is one of those.
     */
    private fun checkAvailable(response: HttpResponse) {
        val wafAction = response.headers["x-amzn-waf-action"]
        val status = response.status
        val blocked = status == HttpStatusCode.Accepted || status == HttpStatusCode.Forbidden ||
                status == HttpStatusCode.TooManyRequests || status.value >= 500
        if (wafAction == null && !blocked) return

        val reason = "status=${status.value}" + wafAction?.let { ", waf=$it" }.orEmpty()
        logger.warn("FEMECV is not available ($reason)")
        throw FEMECVUnavailableException("FEMECV is not available ($reason)")
    }

    @VisibleForTesting
    var engine: HttpClientEngine = Java.create()

    @VisibleForTesting
    fun resetEngine() {
        engine = Java.create()
    }

    private fun newClient(): HttpClient = HttpClient(engine) {
        followRedirects = false
        install(SentryHttpClientTracing)
        defaultRequest {
            url("https://femecv.playoffinformatica.com")
        }
    }

    /**
     * Reads an answer of the API. The errors of the parser quote what they were reading, which is personal data, so they
     * are not passed on.
     */
    private inline fun <reified T> decode(body: String): T = try {
        apiJson.decodeFromString<T>(body)
    } catch (_: SerializationException) {
        throw FEMECVException("FEMECV's answer is not the expected one (${T::class.simpleName})")
    }

    /**
     * Logs in through the API of FEMECV's app. The website can't be used: its login asks for a reCAPTCHA.
     * @return The access token.
     * @throws FEMECVInvalidCredentialsException if FEMECV doesn't accept the username and password.
     * @throws FEMECVUnavailableException if FEMECV is down, or doesn't let the server in.
     */
    suspend fun login(username: String, password: String, client: HttpClient = newClient()): String {
        logger.debug("Logging in to FEMECV...")
        val response = client.post("$API/login/federat/usuari") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("identificador", username)
                    put("password", password)
                }.toString()
            )
        }
        checkAvailable(response)
        if (response.status.isSuccess()) return decode<FemecvToken>(response.bodyAsText()).access_token

        // A wrong password, or an unknown user, gets an empty 404. A 404 with a page in it would be the API having moved, which is not the
        // user's fault.
        val status = response.status
        if (status == HttpStatusCode.Unauthorized || (status == HttpStatusCode.NotFound && response.bodyAsText().isEmpty())) {
            // Expected when someone changes their password: not an error of ours
            logger.warn("FEMECV rejected the credentials (status=${status.value})")
            throw FEMECVInvalidCredentialsException("FEMECV rejected the username or the password")
        }
        logger.error("Could not log in to FEMECV (status=${status.value})")
        throw FEMECVException("Could not log in to FEMECV (status=${status.value})")
    }

    private suspend fun requestLicenses(client: HttpClient, token: String, path: String): List<FemecvLicense> {
        val response = client.get("$API/$path") { bearerAuth(token) }
        checkAvailable(response)
        // How the API says there are none
        if (response.status == HttpStatusCode.NotFound) return emptyList()
        if (!response.status.isSuccess()) {
            throw FEMECVException("Failed to retrieve licenses, status code: ${response.status.value}")
        }
        return decode(response.bodyAsText())
    }

    /**
     * The licenses of a member.
     * @property active Those not cancelled.
     * @property cancelledIds The ids of those FEMECV says are cancelled. A license missing from both says nothing.
     */
    data class Licenses(val active: List<LicenseData>, val cancelledIds: Set<Int>)

    /**
     * The current and past licenses of a member. They come with no certificate: it can only
     * be downloaded from the website, which the server can't log in to.
     */
    suspend fun getLicenses(username: String, password: String): Licenses = newClient().use { client ->
        val token = login(username, password, client)

        // It's not clear what isTemporals filters, so both are asked for
        val licenses = listOf("false", "true").flatMap { temporary ->
            requestLicenses(client, token, "llicencies/meu?isTemporals=$temporary&estat[]=LLIESTTRA") +
                    requestLicenses(client, token, "llicencies/meu/tancades?isTemporals=$temporary")
        }
        val (cancelled, notCancelled) = licenses.partition { it.dataBaixa != null }
        val cancelledIds = cancelled.mapNotNull { it.idLlicencia.toIntOrNull() }.toSet()
        // The same license can be in several lists: if any says it's cancelled, it is
        val current = notCancelled.distinctBy { it.idLlicencia }.filter { it.idLlicencia.toIntOrNull() !in cancelledIds }

        // One license that can't be read (e.g. a very old one) must not stop the others
        val read = current.mapNotNull { license ->
            try {
                license.toLicenseData()
            } catch (e: IllegalArgumentException) {
                logger.warn("Could not read a FEMECV license: ${e::class.simpleName}")
                null
            }
        }
        if (current.isNotEmpty() && read.isEmpty()) throw FEMECVException("None of the licenses could be read")

        logger.info("Retrieved ${read.size} licenses")
        Licenses(read, cancelledIds)
    }

    /**
     * Tells [user] to enter their FEMECV credentials again, unless they were told in the last
     * [CREDENTIALS_REMINDER_EVERY_DAYS] days.
     * @return `true` if the notification was sent.
     */
    suspend fun remindInvalidCredentialsIfDue(user: UserReferenceEntity): Boolean {
        val due = Database {
            val last = user.femecvCredentialsReminderAt
            (last == null || now() - last >= CREDENTIALS_REMINDER_EVERY_DAYS.days).also {
                // Saved before sending: if sending fails, trying again every day would be worse than missing one
                if (it) user.femecvCredentialsReminderAt = now()
            }
        }
        if (!due) return false
        logger.info("Reminding user ${user.sub.value} that their FEMECV credentials are wrong")
        Push.sendPushNotification(user, PushNotification.FemecvCredentialsInvalid(user.sub.value), includeAdmins = false)
        return true
    }

    override suspend fun run() {
        if (!syncUsers()) return

        logger.info("Updating last synchronization time...")
        Database { ConfigEntity[ConfigEntity.LastFEMECVSync] = now() }
    }

    /**
     * Refreshes the licenses of every user with FEMECV credentials, or reminds those whose credentials are wrong.
     * Once FEMECV turns out to be unavailable, nothing else is asked of it until the next run.
     * @return `false` if FEMECV was unavailable.
     */
    @VisibleForTesting
    internal suspend fun syncUsers(): Boolean {
        logger.info("Starting periodic FEMECV sync...")
        val users = Database {
            UserReferenceEntity.find {
                (UserReferences.femecvUsername neq null) and (UserReferences.femecvPassword neq null)
            }.toList()
        }

        logger.debug("Found ${users.count()} users with FEMECV credentials.")
        var available = true
        for (user in users) {
            try {
                if (Database { user.femecvCredentialsInvalidSince } != null) {
                    // Not tried again until the user changes them: FEMECV could lock the account
                    logger.debug("Skipping user ${user.sub.value}: FEMECV rejected their credentials")
                    remindInvalidCredentialsIfDue(user)
                    continue
                }
                if (available) user.refreshFEMECVData()
            } catch (e: FEMECVInvalidCredentialsException) {
                // Already saved and told to the user by refreshFEMECVData
                logger.warn("FEMECV rejected the credentials of user ${user.sub.value}")
            } catch (e: FEMECVUnavailableException) {
                // Once per run: every other user would get the same, and asking more could make a block last longer
                available = false
                logger.error("Could not sync with FEMECV: ${e.message}")
            } catch (e: FEMECVException) {
                logger.error("Error syncing FEMECV data for user ${user.id.value} (${user.sub}): ${e.message}")
            } catch (e: Exception) {
                logger.error("Unexpected error syncing FEMECV data for user ${user.id.value} (${user.sub}): ${e.message}", e)
            }
        }
        return available
    }
}
