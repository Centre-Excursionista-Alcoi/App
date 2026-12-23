package org.centrexcursionistalcoi.app.pdf

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper

class TestInsuranceCertificatePdf {
    @Test
    fun `the certificate says who is insured, and when`() {
        val output = ByteArrayOutputStream()
        InsuranceCertificatePdf.generate(
            InsuranceCertificateData(
                holderName = "Maria Àngels Sempere i Vilaplana",
                holderNif = "00000000T",
                memberNumber = "123",
                company = "GENERALI",
                policyNumber = "G-L6-427.000.426",
                licenseCode = "ABC123456",
                modality = "FEMECV 2027",
                licenseClub = "CENTRE EXCURSIONISTA D'ALCOI",
                validFrom = LocalDate(2027, 1, 1),
                validTo = LocalDate(2027, 12, 31),
                issuedOn = LocalDate(2026, 12, 23),
            ),
            verificationCode = "ABCDEFGHJKMN",
            outputStream = output,
        )

        Loader.loadPDF(output.toByteArray()).use { document ->
            assertEquals(1, document.numberOfPages)
            val text = PDFTextStripper().getText(document)
            for (expected in listOf("Maria Àngels", "00000000T", "01/01/2027", "31/12/2027", "23/12/2026", "ABCD-EFGH-JKMN")) {
                assertContains(text, expected)
            }
            System.getenv("CERTIFICATE_PREVIEW")?.let {
                javax.imageio.ImageIO.write(PDFRenderer(document).renderImageWithDPI(0, 80f), "png", File(it))
            }
        }
    }
}
