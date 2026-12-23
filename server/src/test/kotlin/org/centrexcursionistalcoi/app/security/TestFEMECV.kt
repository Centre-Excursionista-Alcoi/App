package org.centrexcursionistalcoi.app.security

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.centrexcursionistalcoi.app.ResourcesUtils
import org.centrexcursionistalcoi.app.integration.FEMECV
import org.centrexcursionistalcoi.app.integration.FEMECVInsurance
import org.centrexcursionistalcoi.app.integration.femecv.FEMECVException
import org.centrexcursionistalcoi.app.integration.femecvApi
import org.centrexcursionistalcoi.app.integration.parseFemecvDate

class TestFEMECV {
    @AfterTest
    fun resetEngine() = FEMECV.resetEngine()

    private val licenses = ResourcesUtils.bytesFromResource("/femecv/licenses.json").decodeToString()

    @Test
    fun test_getLicenses() = runTest {
        val engine = femecvApi()
        FEMECV.engine = engine

        val license = FEMECV.getLicenses("mail@example.com", "password123").active.single()

        assertEquals("ABC123456", license.code)
        assertEquals(123456, license.id)
        assertEquals("CENTRE EXCURSIONISTA D'ALCOI", license.club)
        assertEquals(5, license.modalityId)
        assertEquals("FEMECV 2025", license.modalityName)
        assertEquals(LocalDate(2025, 1, 1), license.validFrom)
        assertEquals(LocalDate(2025, 12, 31), license.validTo)
        assertEquals(11, license.categoryId)
        assertEquals(69, license.subCategoryId)
        assertEquals("/profile/femecvSync/image/2025", license.imageUrl)
        // Everything after logging in is asked with the token
        engine.requestHistory.drop(1).forEach { assertEquals("Bearer token", it.headers[HttpHeaders.Authorization]) }
    }

    @Test
    fun `cancelled and unreadable licenses are left out`() = runTest {
        val valid = licenses.trim().removePrefix("[").removeSuffix("]")
        val cancelled = valid.replace("123456\"", "2\"").replace("\"dataBaixa\": null", "\"dataBaixa\": \"2025-02-01\"")
        val unreadable = valid.replace("123456\"", "3\"").replace("2025-12-31", "someday")
        FEMECV.engine = femecvApi(current = "[$valid,$cancelled,$unreadable]")

        val result = FEMECV.getLicenses("user", "password")

        assertEquals(listOf(123456), result.active.map { it.id })
        assertEquals(setOf(2), result.cancelledIds)
    }

    @Test
    fun `an unexpected answer doesn't carry personal data in the error`() = runTest {
        FEMECV.engine = femecvApi(current = """[{"persona":{"nif":"00000000T"}}]""")

        val error = assertFailsWith<FEMECVException> { FEMECV.getLicenses("user", "password") }

        assertFalse("00000000T" in error.stackTraceToString())
    }

    @Test
    fun `dates are read with the year or the day first`() {
        for (value in listOf("2026-03-09", "09-03-2026", "09/03/2026", "2026-03-09 10:11:12")) {
            assertEquals(LocalDate(2026, 3, 9), parseFemecvDate(value), value)
        }
        assertFailsWith<IllegalArgumentException> { parseFemecvDate("March 2026") }
    }

    @Test
    fun `the insurance depends on the season`() = runTest {
        FEMECV.engine = femecvApi()
        val license = FEMECV.getLicenses("user", "password").active.single()

        assertEquals("G-L6-427.000.426", FEMECVInsurance.of(license).policyNumber)
        assertEquals(FEMECVInsurance("FEMECV", ""), FEMECVInsurance.of(license.copy(validFrom = LocalDate(2020, 1, 1))))
    }

    @Test
    fun `a missing page is not taken as wrong credentials`() = runTest {
        FEMECV.engine = MockEngine { respond("<html>Not Found</html>", HttpStatusCode.NotFound) }

        val error = assertFailsWith<FEMECVException> { FEMECV.login("user", "password") }

        assertEquals(FEMECVException::class, error::class)
    }
}
