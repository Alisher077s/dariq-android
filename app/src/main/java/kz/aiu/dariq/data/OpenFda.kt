package kz.aiu.dariq.data

import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

data class LabelResponse(val results: List<Label> = emptyList())
data class Label(
    val id: String?,
    val openfda: OpenFdaFields?,
    val active_ingredient: List<String>?,
    val indications_and_usage: List<String>?,
    val warnings: List<String>?,
    val contraindications: List<String>?
)
data class OpenFdaFields(
    val brand_name: List<String>?,
    val generic_name: List<String>?,
    val manufacturer_name: List<String>?
)
interface LabelApi {
    @GET("drug/label.json")
    suspend fun search(@Query("search") expression: String, @Query("limit") limit: Int = 20): LabelResponse
}

fun searchExpression(query: String): String {
    val safe = query.trim().replace(Regex("[^\\p{L}\\p{N} .-]"), " ").replace(Regex("\\s+"), " ").trim()
    require(safe.isNotEmpty()) { "Введите название препарата" }
    return "(openfda.brand_name:\"$safe\" OR openfda.generic_name:\"$safe\")"
}

fun Label.toMedicine(): Medicine? {
    val key = id?.takeIf { it.isNotBlank() } ?: return null
    val generic = openfda?.generic_name.orEmpty().joinToString(", ")
    val name = openfda?.brand_name?.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: generic.takeIf { it.isNotBlank() } ?: return null
    return Medicine(key, name, generic, openfda?.manufacturer_name.orEmpty().joinToString(", "),
        active_ingredient.orEmpty().joinToString("\n"), indications_and_usage.orEmpty().joinToString("\n"),
        warnings.orEmpty().joinToString("\n"), contraindications.orEmpty().joinToString("\n"))
}

class MedicineRepository(private val dao: DariqDao) {
    private val api = Retrofit.Builder().baseUrl("https://api.fda.gov/")
        .client(OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build())
        .addConverterFactory(GsonConverterFactory.create()).build().create(LabelApi::class.java)

    suspend fun search(query: String): List<Medicine> {
        val response = try { api.search(searchExpression(query)) }
        catch (e: HttpException) { if (e.code() == 404) return emptyList() else throw e }
        val results = response.results.orEmpty().mapNotNull { it.toMedicine() }.distinctBy { it.id }
        results.forEach { dao.insertMedicine(it) }
        return results.map { dao.medicine(it.id) ?: it }
    }

    suspend fun localSearch(query: String): List<Medicine> = dao.cached().filter {
        it.name.contains(query, ignoreCase = true) || it.generic.contains(query, ignoreCase = true)
    }
}
