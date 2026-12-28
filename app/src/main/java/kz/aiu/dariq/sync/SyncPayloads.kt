package kz.aiu.dariq.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import kz.aiu.dariq.data.DoseLog
import kz.aiu.dariq.data.Favorite
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.domain.Weekdays
import java.time.Instant
import java.time.LocalDate

/**
 * JSON payloads exactly as the Go validators accept them (field names, ISO weekdays, RFC 3339 UTC
 * times, `YYYY-MM-DD` dates). The server decodes payloads strictly: no extra fields.
 */
object SyncPayloads {
    // Server limits from backend/internal/medicine/medicine.go, counted in code points.
    private const val NAME = 200
    private const val SHORT = 300
    private const val FORM = 300
    private const val REGISTRATION = 200
    private const val COUNTRY = 120
    private const val INGREDIENTS = 4000
    private const val LONG = 8000

    /**
     * The cloud copy of a label. Long OpenFDA texts are cut to the server limits; the phone keeps the
     * full text, and another device can refresh it from OpenFDA by `sourceMedicineId`.
     */
    fun medicine(m: Medicine) = JsonObject().apply {
        addProperty("sourceMedicineId", m.id.take(128))
        addProperty("source", m.source)
        addProperty("name", m.name.trim().limit(NAME))
        addProperty("generic", m.generic.trim().limit(SHORT))
        addProperty("manufacturer", m.manufacturer.trim().limit(SHORT))
        addProperty("form", m.form.trim().limit(FORM))
        addProperty("registrationNumber", m.registrationNumber.trim().limit(REGISTRATION))
        addProperty("country", m.country.trim().limit(COUNTRY))
        addProperty("registrationExpiryDate", m.registrationExpiryDate.trim().limit(40))
        addProperty("registrationStatus", m.registrationStatus.trim().limit(200))
        addProperty("ingredients", m.ingredients.trim().limit(INGREDIENTS))
        addProperty("indications", m.indications.trim().limit(LONG))
        addProperty("warnings", m.warnings.trim().limit(LONG))
        addProperty("contraindications", m.contraindications.trim().limit(LONG))
    }

    fun favorite(medicineSyncId: String) = JsonObject().apply { addProperty("medicineId", medicineSyncId) }

    fun schedule(s: Schedule, medicineSyncId: String) = JsonObject().apply {
        addProperty("medicineId", medicineSyncId)
        addProperty("dosageText", s.dosage.trim())
        addProperty("hour", s.hour)
        addProperty("minute", s.minute)
        add("weekdays", JsonArray().apply { Weekdays.toIso(Weekdays.fromMask(s.weekdays)).forEach { add(it) } })
        addProperty("startDate", s.startDate)
        if (s.endDate == null) add("endDate", JsonNull.INSTANCE) else addProperty("endDate", s.endDate)
        addProperty("enabled", s.enabled)
        addProperty("zoneId", s.zoneId)
    }

    fun doseLog(l: DoseLog) = JsonObject().apply {
        addProperty("scheduleId", l.scheduleId)
        addProperty("scheduledAt", Instant.ofEpochMilli(l.scheduledAt).toString())
        l.actualTakenAt?.let { addProperty("actualTakenAt", Instant.ofEpochMilli(it).toString()) }
        addProperty("status", l.status)
    }

    data class RemoteMedicine(val sourceId: String, val name: String, val generic: String, val manufacturer: String,
        val ingredients: String, val indications: String, val warnings: String, val contraindications: String,
        val source: String, val form: String, val registrationNumber: String, val country: String,
        val registrationExpiryDate: String, val registrationStatus: String)

    data class RemoteSchedule(val medicineSyncId: String, val dosage: String, val hour: Int, val minute: Int,
        val weekdayMask: Int, val startDate: String, val endDate: String?, val enabled: Boolean, val zoneId: String)

    data class RemoteDoseLog(val scheduleId: String, val scheduledAt: Long, val actualTakenAt: Long?, val status: String)

    fun readMedicine(json: JsonElement?): RemoteMedicine? = json.obj()?.let { o ->
        val name = o.str("name") ?: return null
        RemoteMedicine(o.str("sourceMedicineId").orEmpty(), name, o.str("generic").orEmpty(), o.str("manufacturer").orEmpty(),
            o.str("ingredients").orEmpty(), o.str("indications").orEmpty(), o.str("warnings").orEmpty(),
            o.str("contraindications").orEmpty(), o.str("source") ?: "OPEN_FDA", o.str("form").orEmpty(),
            o.str("registrationNumber").orEmpty(), o.str("country").orEmpty(),
            o.str("registrationExpiryDate").orEmpty(), o.str("registrationStatus").orEmpty())
    }

    fun readFavoriteMedicine(json: JsonElement?): String? = json.obj()?.str("medicineId")

    fun readSchedule(json: JsonElement?): RemoteSchedule? = runCatching {
        val o = json.obj() ?: return null
        val days = o.getAsJsonArray("weekdays").map { it.asInt }
        val start = LocalDate.parse(o.str("startDate")).toString()
        val end = o.str("endDate")?.let { LocalDate.parse(it).toString() }
        RemoteSchedule(o.str("medicineId")!!, o.str("dosageText")!!, o.get("hour").asInt, o.get("minute").asInt,
            Weekdays.toMask(Weekdays.fromIso(days)), start, end, o.get("enabled").asBoolean, o.str("zoneId")!!)
    }.getOrNull()

    fun readDoseLog(json: JsonElement?): RemoteDoseLog? = runCatching {
        val o = json.obj() ?: return null
        RemoteDoseLog(o.str("scheduleId")!!, Instant.parse(o.str("scheduledAt")).toEpochMilli(),
            o.str("actualTakenAt")?.let { Instant.parse(it).toEpochMilli() }, o.str("status")!!)
    }.getOrNull()

    private fun JsonElement?.obj(): JsonObject? = if (this != null && isJsonObject) asJsonObject else null
    private fun JsonObject.str(key: String): String? = get(key)?.takeIf { !it.isJsonNull }?.asString

    internal fun String.limit(max: Int): String =
        if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))
}
