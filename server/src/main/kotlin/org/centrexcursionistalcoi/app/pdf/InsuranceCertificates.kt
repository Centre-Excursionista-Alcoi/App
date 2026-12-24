package org.centrexcursionistalcoi.app.pdf

import io.ktor.http.ContentType
import java.io.ByteArrayOutputStream
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.centrexcursionistalcoi.app.ADMIN_GROUP_NAME
import org.centrexcursionistalcoi.app.database.Database
import org.centrexcursionistalcoi.app.database.entity.FileEntity
import org.centrexcursionistalcoi.app.database.entity.UserInsuranceDocumentEntity
import org.centrexcursionistalcoi.app.database.entity.UserInsuranceEntity
import org.centrexcursionistalcoi.app.database.table.UserInsuranceDocuments
import org.centrexcursionistalcoi.app.now
import org.centrexcursionistalcoi.app.security.FileReadWriteRules
import org.centrexcursionistalcoi.app.verification.DocumentType
import org.centrexcursionistalcoi.app.verification.DocumentVerification
import org.jetbrains.exposed.v1.core.eq

/** The certificates the club issues for the insurances it has checked, kept as their document. */
object InsuranceCertificates {
    private const val FILE_PREFIX = "certificat_asseguranca_"

    /**
     * Generates the certificate of [insurance] and attaches it, unless it has a document already. Only call this for
     * an insurance that has just been confirmed by its issuer.
     */
    fun ensure(insurance: UserInsuranceEntity) = Database {
        val license = insurance.femecvLicense ?: return@Database
        if (insurance.documentIds().isNotEmpty()) return@Database

        val user = insurance.userSub
        val code = DocumentVerification.newCode()
        val bytes = ByteArrayOutputStream().also { output ->
            InsuranceCertificatePdf.generate(
                InsuranceCertificateData(
                    holderName = user.fullName,
                    holderNif = user.nif,
                    memberNumber = user.memberNumber?.toString(),
                    company = insurance.insuranceCompany,
                    policyNumber = insurance.policyNumber,
                    licenseCode = license.code,
                    modality = license.modalityName,
                    licenseClub = license.club,
                    validFrom = insurance.validFrom,
                    validTo = insurance.validTo,
                    issuedOn = now().toLocalDateTime(TimeZone.of("Europe/Madrid")).date,
                ),
                verificationCode = code,
                outputStream = output,
            )
        }.toByteArray()

        DocumentVerification.record(code, bytes, DocumentType.INSURANCE_CERTIFICATE, insurance.id.value)
        insurance.addDocuments(
            listOf(
                FileEntity.create(
                    bytes = bytes,
                    name = "$FILE_PREFIX${license.validFrom.year}.pdf",
                    contentType = ContentType.Application.Pdf,
                    rules = FileReadWriteRules(readUsers = listOf(user.sub.value), readGroups = listOf(ADMIN_GROUP_NAME)),
                )
            )
        )
    }

    /**
     * Revokes the certificates of [insurance], which its issuer has cancelled: verifying a copy says so, and it's no
     * longer one of the insurance's documents.
     */
    fun revoke(insurance: UserInsuranceEntity) = Database {
        DocumentVerification.revoke(DocumentType.INSURANCE_CERTIFICATE, insurance.id.value)
        UserInsuranceDocumentEntity.find { UserInsuranceDocuments.insurance eq insurance.id }
            .filter { it.file.name?.startsWith(FILE_PREFIX) == true }
            .forEach { document ->
                val file = document.file
                document.delete()
                FileEntity.deleteIfUnreferenced(file)
            }
    }
}
