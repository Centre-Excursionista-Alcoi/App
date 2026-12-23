package org.centrexcursionistalcoi.app.pdf

import java.awt.Color
import java.io.OutputStream
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDDocumentInformation
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.centrexcursionistalcoi.app.pdf.PdfGeneratorService.MARGIN

/**
 * What an insurance certificate says. Only for insurances the server has checked with whoever issues them: the document
 * is signed by the club, which vouches for it.
 */
data class InsuranceCertificateData(
    val holderName: String,
    val holderNif: String?,
    val memberNumber: String?,
    val company: String,
    /** Blank if not known. */
    val policyNumber: String,
    val licenseCode: String,
    val modality: String?,
    val licenseClub: String,
    val validFrom: LocalDate,
    val validTo: LocalDate,
    val issuedOn: LocalDate,
)

/** A one page certificate that someone is insured between two dates. */
object InsuranceCertificatePdf {
    private val ACCENT = Color(0x1F, 0x4E, 0x3D)
    private val PANEL = Color(0xF1, 0xF5, 0xF2)
    private val MUTED = Color(0x60, 0x6B, 0x66)

    private fun LocalDate.formatted() = "${day.toString().padStart(2, '0')}/${month.number.toString().padStart(2, '0')}/$year"

    fun generate(data: InsuranceCertificateData, verificationCode: String?, outputStream: OutputStream) {
        PDDocument().use { document ->
            document.documentInformation = PDDocumentInformation().apply {
                title = "Certificat d'assegurança"
                author = "Centre Excursionista d'Alcoi"
                creator = "Centre Excursionista Alcoi"
                subject = "Certificat d'assegurança"
                keywords = "PDF, Certificat, Assegurança, FEMECV, CEA"
                creationDate = GregorianCalendar(TimeZone.getTimeZone("Europe/Madrid")).apply {
                    clear()
                    set(data.issuedOn.year, data.issuedOn.month.number - 1, data.issuedOn.day)
                }
            }

            val context = DrawContext(document)
            val fonts = PdfFonts(document)
            val regular = fonts.body.regular
            val bold = fonts.titles.regular

            val logo = checkNotNull(this::class.java.getResourceAsStream("/cea.png")) { "Logo not found" }.use { it.readBytes() }
            val pageWidth = context.page.mediaBox.width
            val pageHeight = context.page.mediaBox.height
            context.drawImageAtCursor(logo, "Logo CEA", height = 70f)

            val stream = context.contentStream
            stream.fill(ACCENT, 0f, pageHeight - 14f, pageWidth, 14f)

            stream.textRight("CENTRE EXCURSIONISTA D'ALCOI", bold, 13f, ACCENT, pageHeight - 80f)
            stream.textRight("Data d'emissió: ${data.issuedOn.formatted()}", regular, 10f, MUTED, pageHeight - 97f)

            var y = pageHeight - 190f
            stream.centered("CERTIFICAT D'ASSEGURANÇA", bold, 24f, ACCENT, y)
            stream.fill(ACCENT, (pageWidth - 60f) / 2, y - 16f, 60f, 2f)

            y -= 60f
            stream.centered("El Centre Excursionista d'Alcoi certifica que", regular, 12f, MUTED, y)
            y -= 34f
            stream.centered(data.holderName, bold, 20f, Color.BLACK, y)
            val identification = listOfNotNull(
                data.holderNif?.takeIf { it.isNotBlank() }?.let { "NIF $it" },
                data.memberNumber?.let { "Soci/a núm. $it" },
            ).joinToString("  ·  ")
            if (identification.isNotEmpty()) {
                y -= 20f
                stream.centered(identification, regular, 11f, MUTED, y)
            }
            y -= 34f
            stream.centered("disposa d'assegurança amb la llicència federativa de la FEMECV, vigent", regular, 12f, MUTED, y)

            // The dates, side by side
            y -= 100f
            val gap = 14f
            val boxWidth = (context.width - gap) / 2
            listOf("DES DEL" to data.validFrom, "FINS AL" to data.validTo).forEachIndexed { index, (label, date) ->
                val x = MARGIN + index * (boxWidth + gap)
                stream.fill(PANEL, x, y, boxWidth, 72f)
                stream.fill(ACCENT, x, y, 4f, 72f)
                stream.text(label, regular, 10f, MUTED, x + 20f, y + 48f)
                stream.text(date.formatted(), bold, 24f, ACCENT, x + 20f, y + 18f)
            }

            y -= 40f
            val details = listOfNotNull(
                "Asseguradora" to data.company,
                data.policyNumber.takeIf { it.isNotBlank() }?.let { "Pòlissa" to it },
                "Número de llicència" to data.licenseCode,
                data.modality?.takeIf { it.isNotBlank() }?.let { "Modalitat" to it },
                "Club de la llicència" to data.licenseClub,
            )
            for ((label, value) in details) {
                stream.text(label, regular, 11f, MUTED, MARGIN, y)
                stream.text(value, bold, 11f, Color.BLACK, MARGIN + 150f, y, maxWidth = context.width - 150f)
                stream.fill(PANEL, MARGIN, y - 10f, context.width, 1f)
                y -= 28f
            }

            y -= 20f
            stream.text("Les dades d'aquesta llicència s'han obtingut i comprovat directament amb la FEMECV", regular, 10f, MUTED, MARGIN, y)
            stream.text("en la data d'emissió d'aquest certificat.", regular, 10f, MUTED, MARGIN, y - 14f)

            stream.fill(PANEL, MARGIN, 80f, context.width, 64f)
            stream.text("Signat digitalment pel Centre Excursionista d'Alcoi", bold, 12f, ACCENT, MARGIN + 16f, 119f)
            stream.text("La signatura electrònica incorporada al fitxer permet comprovar que no s'ha modificat.", regular, 10f, MUTED, MARGIN + 16f, 100f)

            if (verificationCode != null) {
                PdfGeneratorService.drawVerificationFooter(context.page, stream, verificationCode, regular)
            }
            context.close()

            PdfSigner.save(document, outputStream)
        }
    }

    private fun PDPageContentStream.fill(color: Color, x: Float, y: Float, width: Float, height: Float) {
        setNonStrokingColor(color)
        addRect(x, y, width, height)
        fill()
    }

    private fun PDFont.widthOf(text: String, size: Float) = getStringWidth(text) / 1000 * size

    /** Draws [text] on one line, smaller than [size] if it's needed to fit in [maxWidth]. */
    private fun PDPageContentStream.text(
        text: String,
        font: PDFont,
        size: Float,
        color: Color,
        x: Float,
        y: Float,
        maxWidth: Float = Float.MAX_VALUE,
    ) {
        val fittingSize = minOf(size, size * maxWidth / font.widthOf(text, size))
        beginText()
        setFont(font, fittingSize)
        setNonStrokingColor(color)
        newLineAtOffset(x, y)
        showText(text)
        endText()
    }

    private fun PDPageContentStream.centered(text: String, font: PDFont, size: Float, color: Color, y: Float) {
        val pageWidth = PDRectangle.A4.width
        val width = minOf(font.widthOf(text, size), pageWidth - 2 * MARGIN)
        text(text, font, size, color, (pageWidth - width) / 2, y, maxWidth = width)
    }

    private fun PDPageContentStream.textRight(text: String, font: PDFont, size: Float, color: Color, y: Float) {
        val pageWidth = PDRectangle.A4.width
        text(text, font, size, color, pageWidth - MARGIN - font.widthOf(text, size), y)
    }
}
