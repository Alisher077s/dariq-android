package kz.aiu.dariq.data.catalog

import java.time.LocalDate

/**
 * A national medicine register, kept apart from OpenFDA so Kazakhstan and US data never mix.
 * Fields are what the integration must supply; a missing value stays null and is shown as missing.
 */
interface MedicineCatalog {
    /** Page where the user can check the register by hand. */
    val officialUrl: String

    suspend fun search(query: String): CatalogResult
}

data class CatalogEntry(
    val tradeName: String,
    val inn: String?,
    val form: String?,
    val dosage: String?,
    val manufacturer: String?,
    val registrationStatus: String?,
    /** The date of the data as the source states it. */
    val dataDate: LocalDate?,
    val maximumPrice: MaximumPrice? = null,
)

/** A regulated ceiling, never the price of a particular pharmacy. */
data class MaximumPrice(val amountKzt: Long, val region: String, val date: LocalDate, val source: String)

sealed interface CatalogResult {
    data class Found(val entries: List<CatalogEntry>) : CatalogResult
    /** No lawful automatic access is configured yet. */
    data object NotConnected : CatalogResult
}

/**
 * The NDDA register has no documented public API. The open-data copy on data.egov.kz needs a
 * personal API key and acceptance of its terms (checked 2026-12-28), so nothing is fetched and the
 * site is not scraped. A keyed adapter belongs on the Go backend, never in the APK.
 */
object NddaCatalog : MedicineCatalog {
    override val officialUrl = "https://register.ndda.kz/"
    override suspend fun search(query: String): CatalogResult = CatalogResult.NotConnected
}
