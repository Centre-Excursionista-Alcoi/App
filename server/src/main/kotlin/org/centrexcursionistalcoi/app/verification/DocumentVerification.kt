package org.centrexcursionistalcoi.app.verification

import org.centrexcursionistalcoi.app.security.crypto.toHex
import org.centrexcursionistalcoi.app.security.crypto.RandomValues
import org.centrexcursionistalcoi.app.security.crypto.Hashing
import kotlin.time.Instant
import kotlin.uuid.Uuid
import org.centrexcursionistalcoi.app.AppLinks
import org.centrexcursionistalcoi.app.database.table.DocumentVerifications
import org.centrexcursionistalcoi.app.now
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update

enum class DocumentType { MEMORY, INSURANCE_CERTIFICATE }

/**
 * A document the server generated, as recorded by [DocumentVerification.record].
 * @property code The verification code printed on it, formatted ([DocumentVerification.format]).
 */
data class VerifiedDocument(
    val code: String,
    val sha256: String,
    val type: DocumentType,
    val subject: Uuid?,
    val generatedAt: Instant,
    /** Since when it isn't valid anymore, if it was revoked. It's still authentic. */
    val revokedAt: Instant?,
)

/**
 * Lets anyone check that a document the server generated is authentic, and unchanged: each one gets a random code,
 * printed on it with a link to the `/verify` page, which is recorded with the SHA-256 of the document's file.
 *
 * The code can't be the file's own hash: it's part of the file.
 */
object DocumentVerification {
    /** Crockford's Base32: no I, L, O or U, so codes are hard to misread or mistype. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** 60 random bits: there's no guessing one. */
    private const val LENGTH = 12

    /** A new, random code, unformatted. */
    fun newCode(): String = RandomValues.string(LENGTH, ALPHABET)

    /** [code] in groups of four, as printed: `ABCD-EFGH-JKMN`. */
    fun format(code: String): String = code.chunked(4).joinToString("-")

    /**
     * The code someone typed, as stored: without separators or case, and with the characters Crockford's Base32
     * doesn't use replaced with the ones they're likely mistaken for. `null` if it can't be a code.
     */
    fun normalize(input: String): String? {
        val code = input.uppercase()
            .filterNot { it == '-' || it.isWhitespace() }
            .map { char ->
                when (char) {
                    'O' -> '0'
                    'I', 'L' -> '1'
                    else -> char
                }
            }
            .joinToString("")
        return code.takeIf { it.length == LENGTH && it.all(ALPHABET::contains) }
    }

    /** The page that verifies the document with [code]. */
    fun url(code: String): String = "${AppLinks.baseUrl}/verify?code=${format(code)}"

    fun sha256(bytes: ByteArray): String = Hashing.sha256(bytes).toHex()

    /** Records that the document generated with [code] is [bytes]. */
    context(_: JdbcTransaction)
    fun record(code: String, bytes: ByteArray, type: DocumentType, subject: Uuid?) {
        DocumentVerifications.insert {
            it[id] = code
            it[sha256] = sha256(bytes)
            it[this.type] = type
            it[this.subject] = subject
        }
    }

    /** Revokes every document of [type] about [subject] that isn't already. */
    context(_: JdbcTransaction)
    fun revoke(type: DocumentType, subject: Uuid) {
        DocumentVerifications.update({
            (DocumentVerifications.type eq type) and
                    (DocumentVerifications.subject eq subject) and
                    DocumentVerifications.revokedAt.isNull()
        }) {
            it[revokedAt] = now()
        }
    }

    context(_: JdbcTransaction)
    fun find(code: String): VerifiedDocument? =
        DocumentVerifications.selectAll().where { DocumentVerifications.id eq code }.singleOrNull()?.toDocument()

    /** The documents whose file is the one with [sha256]: usually one, never none if it was generated here. */
    context(_: JdbcTransaction)
    fun findBySha256(sha256: String): List<VerifiedDocument> =
        DocumentVerifications.selectAll().where { DocumentVerifications.sha256 eq sha256 }.map { it.toDocument() }

    private fun org.jetbrains.exposed.v1.core.ResultRow.toDocument() = VerifiedDocument(
        code = format(this[DocumentVerifications.id].value),
        sha256 = this[DocumentVerifications.sha256],
        type = this[DocumentVerifications.type],
        subject = this[DocumentVerifications.subject],
        generatedAt = this[DocumentVerifications.generatedAt],
        revokedAt = this[DocumentVerifications.revokedAt],
    )
}
