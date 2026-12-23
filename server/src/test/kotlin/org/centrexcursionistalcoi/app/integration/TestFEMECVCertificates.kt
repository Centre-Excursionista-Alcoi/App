package org.centrexcursionistalcoi.app.integration

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import org.centrexcursionistalcoi.app.ResourcesUtils
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.centrexcursionistalcoi.app.ApplicationTestBase
import org.centrexcursionistalcoi.app.database.Database
import org.centrexcursionistalcoi.app.database.entity.FileEntity
import org.centrexcursionistalcoi.app.database.entity.UserInsuranceEntity
import org.centrexcursionistalcoi.app.database.entity.UserReferenceEntity
import org.centrexcursionistalcoi.app.test.FakeUser
import org.centrexcursionistalcoi.app.verification.DocumentType
import org.centrexcursionistalcoi.app.verification.DocumentVerification

class TestFEMECVCertificates : ApplicationTestBase() {
    @AfterTest
    fun resetEngine() = FEMECV.resetEngine()

    @Test
    fun `syncing gives each license one verifiable certificate`() = runApplicationTest(
        databaseInitBlock = {
            FakeUser.provideEntity().apply {
                femecvUsername = "user"
                femecvPassword = "password"
            }
        },
    ) {
        FEMECV.engine = femecvApi()

        repeat(2) { Database { UserReferenceEntity[FakeUser.SUB] }.refreshFEMECVData() }

        Database {
            val insurance = UserInsuranceEntity.all().single()
            val file = FileEntity[insurance.documentIds().single()]
            val bytes = file.readBytes()

            assertEquals(listOf(FakeUser.SUB), file.rules?.readUsers)
            val verified = DocumentVerification.findBySha256(DocumentVerification.sha256(bytes)).single()
            assertEquals(DocumentType.INSURANCE_CERTIFICATE, verified.type)
            assertEquals(insurance.id.value, verified.subject)
            Loader.loadPDF(bytes).use { assertContains(PDFTextStripper().getText(it), "ABC123456") }
        }
    }

    @Test
    fun `a cancelled license has its certificate revoked`() = runApplicationTest(
        databaseInitBlock = {
            FakeUser.provideEntity().apply {
                femecvUsername = "user"
                femecvPassword = "password"
            }
        },
    ) {
        FEMECV.engine = femecvApi()
        Database { UserReferenceEntity[FakeUser.SUB] }.refreshFEMECVData()
        val sha256 = Database {
            DocumentVerification.sha256(FileEntity[UserInsuranceEntity.all().single().documentIds().single()].readBytes())
        }

        val cancelled = ResourcesUtils.bytesFromResource("/femecv/licenses.json").decodeToString()
            .replace("\"dataBaixa\": null", "\"dataBaixa\": \"2025-02-01\"")
        FEMECV.engine = femecvApi(current = cancelled)
        Database { UserReferenceEntity[FakeUser.SUB] }.refreshFEMECVData()

        val verified = Database {
            val insurance = UserInsuranceEntity.all().single()
            assertTrue(insurance.toData().cancelled)
            assertEquals(emptyList(), insurance.documentIds())
            DocumentVerification.findBySha256(sha256).single()
        }
        assertNotNull(verified.revokedAt)
        client.get("/verify?code=${verified.code}").let {
            assertContains(it.bodyAsText(), "has been revoked")
        }

        // FEMECV answering it as current again restores it, with a new certificate
        FEMECV.engine = femecvApi()
        Database { UserReferenceEntity[FakeUser.SUB] }.refreshFEMECVData()
        Database {
            val insurance = UserInsuranceEntity.all().single()
            assertFalse(insurance.cancelled)
            assertEquals(1, insurance.documentIds().size)
        }
    }
}
