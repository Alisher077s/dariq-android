package kz.aiu.dariq.ui.sync

import com.google.gson.JsonParser
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.sync.SyncPayloads

/** The fields a user can compare in a conflict, in the order they are shown. */
enum class ConflictField { NAME, DOSAGE, TIME, WEEKDAYS, START, END, ENABLED, STATUS, SCHEDULED_AT, TAKEN_AT }

/** A value in one version, kept typed so the screen formats it for the interface language. */
sealed interface FieldValue {
    data class Text(val value: String) : FieldValue
    data class Time(val hour: Int, val minute: Int) : FieldValue
    data class Days(val mask: Int) : FieldValue
    data class Date(val iso: String) : FieldValue
    data class Flag(val on: Boolean) : FieldValue
    data class Moment(val epochMillis: Long) : FieldValue
    data class Status(val wire: String) : FieldValue
    /** Open-ended schedule (no end date). */
    data object Open : FieldValue
    /** No value in this version, e.g. not taken yet. */
    data object None : FieldValue
}

data class ConflictRow(val field: ConflictField, val local: FieldValue, val server: FieldValue) {
    val differs: Boolean get() = local != server
}

/** What the conflict card shows: the kind of record, whether either side deleted it, and the fields. */
data class ConflictView(val entityType: String, val localDeleted: Boolean, val serverDeleted: Boolean,
    val rows: List<ConflictRow>, val readable: Boolean) {
    val changedRows: List<ConflictRow> get() = rows.filter { it.differs }
}

object SyncUi {
    /**
     * Builds a field-by-field comparison from the stored payloads. A deleted side has no fields; a
     * payload that cannot be read is reported as unreadable instead of throwing, so the user can
     * still pick a version.
     */
    fun compare(conflict: SyncConflict): ConflictView {
        val local = if (conflict.localDeleted) null else conflict.localPayload?.let(::parse)
        val server = if (conflict.serverDeleted) null else conflict.serverPayload?.let(::parse)
        val localFields = local?.let { fields(conflict.entityType, it) }
        val serverFields = server?.let { fields(conflict.entityType, it) }
        val readable = (conflict.localDeleted || localFields != null) && (conflict.serverDeleted || serverFields != null)
        val keys = (localFields?.keys.orEmpty() + serverFields?.keys.orEmpty()).sortedBy { it.ordinal }
        val rows = keys.map { key ->
            ConflictRow(key, localFields?.get(key) ?: FieldValue.None, serverFields?.get(key) ?: FieldValue.None)
        }
        return ConflictView(conflict.entityType, conflict.localDeleted, conflict.serverDeleted, rows, readable)
    }

    private fun parse(json: String) = runCatching { JsonParser.parseString(json) }.getOrNull()

    private fun fields(type: String, json: com.google.gson.JsonElement): Map<ConflictField, FieldValue>? = when (type) {
        SyncEntity.SCHEDULE -> SyncPayloads.readSchedule(json)?.let { s ->
            linkedMapOf(
                ConflictField.DOSAGE to FieldValue.Text(s.dosage),
                ConflictField.TIME to FieldValue.Time(s.hour, s.minute),
                ConflictField.WEEKDAYS to FieldValue.Days(s.weekdayMask),
                ConflictField.START to FieldValue.Date(s.startDate),
                ConflictField.END to (s.endDate?.let { FieldValue.Date(it) } ?: FieldValue.Open),
                ConflictField.ENABLED to FieldValue.Flag(s.enabled),
            )
        }
        SyncEntity.DOSE_LOG -> SyncPayloads.readDoseLog(json)?.let { d ->
            linkedMapOf(
                ConflictField.STATUS to FieldValue.Status(d.status),
                ConflictField.SCHEDULED_AT to FieldValue.Moment(d.scheduledAt),
                ConflictField.TAKEN_AT to (d.actualTakenAt?.let { FieldValue.Moment(it) } ?: FieldValue.None),
            )
        }
        SyncEntity.MEDICINE -> SyncPayloads.readMedicine(json)?.let { m -> linkedMapOf(ConflictField.NAME to FieldValue.Text(m.name)) }
        // A library entry has no fields worth comparing: only "kept" versus "deleted" matters.
        SyncEntity.FAVORITE -> SyncPayloads.readFavoriteMedicine(json)?.let { emptyMap() }
        else -> null
    }
}
