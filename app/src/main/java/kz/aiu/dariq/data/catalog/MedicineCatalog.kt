package kz.aiu.dariq.data.catalog

import kz.aiu.dariq.BuildConfig
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.MedicineSource
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.net.Proxy
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Fields returned by the Go proxy for the Kazakhstan state register. */
data class CatalogEntry(
    val registrationNumber: String = "",
    val tradeName: String = "",
    val inn: String = "",
    val form: String = "",
    val manufacturer: String = "",
    val country: String = "",
    val registrationDate: String = "",
    val expiryDate: String = "",
    val status: String = "",
)

data class CatalogResponse(val entries: List<CatalogEntry>? = emptyList())

interface CatalogService {
    @GET("api/v1/catalog/kz")
    suspend fun search(@Query("q") query: String): CatalogResponse
}

sealed interface CatalogResult {
    data class Found(val entries: List<CatalogEntry>) : CatalogResult
    data object NotConfigured : CatalogResult
    data object Unavailable : CatalogResult
}

interface MedicineCatalog {
    suspend fun search(query: String): CatalogResult
}

class RemoteMedicineCatalog(private val service: CatalogService?) : MedicineCatalog {
    override suspend fun search(query: String): CatalogResult {
        if (service == null) return CatalogResult.NotConfigured
        return try {
            CatalogResult.Found(service.search(query).entries.orEmpty().filter { it.tradeName.isNotBlank() })
        } catch (e: HttpException) {
            if (e.code() == 503 && e.response()?.errorBody()?.string()?.contains("CATALOG_NOT_CONFIGURED") == true)
                CatalogResult.NotConfigured else CatalogResult.Unavailable
        } catch (e: IOException) {
            CatalogResult.Unavailable
        }
    }
}

/** A register entry is a reference record; it has no US label text or inferred clinical advice. */
fun CatalogEntry.toMedicine(): Medicine? {
    val name = tradeName.trim().takeIf { it.isNotEmpty() } ?: return null
    val registration = registrationNumber.trim().ifEmpty { "$name|${manufacturer.trim()}|${registrationDate.trim()}" }
    val stableKey = MessageDigest.getInstance("SHA-256").digest(registration.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
    return Medicine(
        id = "kz:$stableKey",
        name = name,
        generic = inn.trim(),
        manufacturer = manufacturer.trim(),
        ingredients = "",
        indications = "",
        warnings = "",
        contraindications = "",
        labelDate = registrationDate.toRegisterDate(),
        source = MedicineSource.KAZAKHSTAN_REGISTER,
        form = form.trim(),
        registrationNumber = registrationNumber.trim(),
        country = country.trim(),
        registrationExpiryDate = expiryDate.toRegisterDate(),
        registrationStatus = status.trim(),
    )
}

private fun String.toRegisterDate(): String {
    val text = trim()
    val patterns = listOf(
        DateTimeFormatter.ofPattern("d.M.uuuu", Locale.ROOT),
        DateTimeFormatter.ISO_LOCAL_DATE,
    )
    val date = patterns.firstNotNullOfOrNull { pattern -> runCatching { LocalDate.parse(text, pattern) }.getOrNull() }
    return date?.format(DateTimeFormatter.BASIC_ISO_DATE).orEmpty()
}

object NddaCatalog {
    const val officialUrl = "https://register.ndda.kz/register.php/"

    fun create(): MedicineCatalog {
        val base = BuildConfig.API_BASE_URL.trim()
        if (base.isEmpty()) return RemoteMedicineCatalog(null)
        val url = if (base.endsWith('/')) base else "$base/"
        val client = OkHttpClient.Builder().callTimeout(18, TimeUnit.SECONDS).followRedirects(false)
            .apply { if (BuildConfig.DEBUG) proxy(Proxy.NO_PROXY) }.build()
        val service = Retrofit.Builder().baseUrl(url).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(CatalogService::class.java)
        return RemoteMedicineCatalog(service)
    }
}
