package kz.aiu.dariq.data

import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

data class LabelResponse(val results: List<Label>? = emptyList())
data class Label(
    val id: String?,
    val openfda: OpenFdaFields?,
    val active_ingredient: List<String>?,
    val indications_and_usage: List<String>?,
    val warnings: List<String>?,
    val contraindications: List<String>?,
    val effective_time: String? = null,
)
data class OpenFdaFields(
    val brand_name: List<String>?,
    val generic_name: List<String>?,
    val manufacturer_name: List<String>?,
    val route: List<String>? = null,
)
interface LabelApi {
    @GET("drug/label.json")
    suspend fun search(@Query("search") expression: String, @Query("limit") limit: Int = 20): LabelResponse
}

/** Brand, generic name or active substance, as documented for the openfda section of drug labels. */
fun searchExpression(query: String): String {
    val safe = query.trim().replace(Regex("[^\\p{L}\\p{N} .-]"), " ").replace(Regex("\\s+"), " ").trim()
    require(safe.isNotEmpty()) { "Введите название препарата" }
    return "(openfda.brand_name:\"$safe\" OR openfda.generic_name:\"$safe\" OR openfda.substance_name:\"$safe\")"
}

fun Label.toMedicine(): Medicine? {
    val key = id?.takeIf { it.isNotBlank() } ?: return null
    val generic = openfda?.generic_name.orEmpty().joinToString(", ")
    val name = openfda?.brand_name?.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: generic.takeIf { it.isNotBlank() } ?: return null
    return Medicine(key, name, generic, openfda?.manufacturer_name.orEmpty().joinToString(", "),
        active_ingredient.orEmpty().joinToString("\n"), indications_and_usage.orEmpty().joinToString("\n"),
        warnings.orEmpty().joinToString("\n"), contraindications.orEmpty().joinToString("\n"),
        labelDate = effective_time?.takeIf { it.length == 8 && it.all(Char::isDigit) }.orEmpty(),
        route = openfda?.route.orEmpty().joinToString(", "))
}

/** Why OpenFDA could not answer; the screen then shows cached labels with a matching notice. */
enum class SearchFailure { OFFLINE, RATE_LIMITED, SERVER }

class OpenFdaException(val failure: SearchFailure, cause: Throwable) : Exception(failure.name, cause)

fun classify(error: Throwable): SearchFailure? = when (error) {
    is HttpException -> if (error.code() == 429) SearchFailure.RATE_LIMITED else SearchFailure.SERVER
    is IOException -> SearchFailure.OFFLINE
    else -> null
}

class MedicineRepository(private val store: LocalStore, private val api: LabelApi = defaultApi) {
    /**
     * Queries OpenFDA and refreshes the cache. HTTP 404 is OpenFDA's "no matches" answer.
     * Timeouts and missing network surface as [SearchFailure.OFFLINE].
     */
    suspend fun search(query: String): List<Medicine> {
        val expression = searchExpression(query)
        val response = try { api.search(expression) }
        catch (e: HttpException) {
            if (e.code() == 404) return emptyList()
            throw OpenFdaException(classify(e)!!, e)
        } catch (e: IOException) { throw OpenFdaException(SearchFailure.OFFLINE, e) }
        val results = response.results.orEmpty().mapNotNull { it.toMedicine() }.distinctBy { it.id }
        return store.cacheMedicines(results)
    }

    suspend fun localSearch(query: String): List<Medicine> = store.searchLocal(query)

    companion object {
        val defaultApi: LabelApi by lazy {
            Retrofit.Builder().baseUrl("https://api.fda.gov/")
                .client(OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build())
                .addConverterFactory(GsonConverterFactory.create()).build().create(LabelApi::class.java)
        }
    }
}
