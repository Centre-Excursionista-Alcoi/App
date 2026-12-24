package org.centrexcursionistalcoi.app.integration

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.serialization.Serializable
import org.centrexcursionistalcoi.app.integration.femecv.LicenseData

// The answers of the API of FEMECV's own app. Only what's needed is declared, and the rest is ignored: the licenses
// come with the member's ID and health card numbers, addresses and more, which must not be kept or logged.

@Serializable
internal data class FemecvToken(val access_token: String)

@Serializable
internal data class FemecvLicense(
    val idLlicencia: String,
    val codiLlicencia: String,
    /** When it was cancelled, if it was. */
    val dataBaixa: String? = null,
    val club: Club,
    val modalitatLlicencia: Modality,
) {
    @Serializable
    data class Club(val nom: String)

    @Serializable
    data class Modality(
        val idModalitat: String,
        val nom: String? = null,
        val categoriaLlicencia: Category,
        val temporadaLlicencia: Season,
    )

    @Serializable
    data class Category(val idCategoria: String, val subCategoriaLlicencia: SubCategory)

    @Serializable
    data class SubCategory(val idSubCategoria: String)

    @Serializable
    data class Season(val dataInici: String, val dataFi: String)

    /** @throws IllegalArgumentException if a number or a date of it can't be read. */
    fun toLicenseData(): LicenseData {
        val validFrom = parseFemecvDate(modalitatLlicencia.temporadaLlicencia.dataInici)
        val validTo = parseFemecvDate(modalitatLlicencia.temporadaLlicencia.dataFi)
        val isFullYear = validFrom == LocalDate(validFrom.year, Month.JANUARY, 1) &&
                validTo == LocalDate(validFrom.year, Month.DECEMBER, 31)
        return LicenseData(
            code = codiLlicencia,
            id = idLlicencia.toInt(),
            club = club.nom,
            modalityId = modalitatLlicencia.idModalitat.toInt(),
            modalityName = modalitatLlicencia.nom,
            categoryId = modalitatLlicencia.categoriaLlicencia.idCategoria.toInt(),
            subCategoryId = modalitatLlicencia.categoriaLlicencia.subCategoriaLlicencia.idSubCategoria.toInt(),
            validFrom = validFrom,
            validTo = validTo,
            imageUrl = if (isFullYear) "/profile/femecvSync/image/${validFrom.year}" else null,
        )
    }
}

private val yearFirstDate = Regex("""(\d{4})[-/](\d{2})[-/](\d{2})""")
private val dayFirstDate = Regex("""(\d{2})[-/](\d{2})[-/](\d{4})""")

/** Reads a date of the API, with the year or the day first, ignoring the time if it has one. */
internal fun parseFemecvDate(value: String): LocalDate {
    val date = value.trim().substringBefore(' ').substringBefore('T')
    yearFirstDate.matchEntire(date)?.destructured?.let { (year, month, day) ->
        return LocalDate(year.toInt(), month.toInt(), day.toInt())
    }
    val (day, month, year) = requireNotNull(dayFirstDate.matchEntire(date)) { "Unknown date format" }.destructured
    return LocalDate(year.toInt(), month.toInt(), day.toInt())
}
