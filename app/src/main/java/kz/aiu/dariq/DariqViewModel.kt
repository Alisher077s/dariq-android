package kz.aiu.dariq

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kz.aiu.dariq.data.*
import kz.aiu.dariq.reminders.Reminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class SearchState(val query: String = "", val results: List<Medicine> = emptyList(),
    val loading: Boolean = false, val message: String? = null)

class DariqViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = DariqDatabase.get(app).dao()
    private val repository = MedicineRepository(dao)
    val medicines = dao.allMedicines()
    val saved = dao.saved()
    val schedules = dao.schedules()
    val logs = dao.logs()
    private val mutableSearch = MutableStateFlow(SearchState())
    val search = mutableSearch.asStateFlow()
    private val mutableFeedback = MutableStateFlow<String?>(null)
    val feedback = mutableFeedback.asStateFlow()
    fun clearFeedback() { mutableFeedback.value = null }

    fun search(query: String) {
        if (mutableSearch.value.loading || query.isBlank()) return
        mutableSearch.value = SearchState(query = query, loading = true)
        viewModelScope.launch {
            try {
                val result = repository.search(query)
                mutableSearch.value = SearchState(query, result, message = if (result.isEmpty()) "Ничего не найдено" else null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val local = repository.localSearch(query)
                mutableSearch.value = SearchState(query, local, message =
                    if (e is IOException) "Нет связи с OpenFDA. Показаны доступные данные из кэша."
                    else "Ошибка запроса OpenFDA. Показаны доступные данные из кэша.")
            }
        }
    }

    fun saveMedicine(medicine: Medicine, saved: Boolean) = change {
        dao.insertMedicine(medicine)
        dao.setSaved(medicine.id, saved)
    }

    fun saveSchedule(medicine: Medicine, dosage: String, hour: Int, minute: Int, existing: Schedule? = null) = change {
        require(dosage.isNotBlank() && hour in 0..23 && minute in 0..59)
        dao.insertMedicine(medicine)
        dao.setSaved(medicine.id, true)
        val schedule = if (existing == null) {
            val id = dao.insertSchedule(Schedule(medicineId = medicine.id, dosage = dosage.trim(), hour = hour, minute = minute))
            dao.schedule(id)!!
        } else {
            Reminders.cancel(getApplication(), existing.id)
            existing.copy(medicineId = medicine.id, dosage = dosage.trim(), hour = hour, minute = minute)
                .also { dao.updateSchedule(it) }
        }
        Reminders.enqueue(getApplication(), schedule)
        mutableFeedback.value = "Расписание сохранено"
    }

    fun toggle(schedule: Schedule) = change {
        Reminders.cancel(getApplication(), schedule.id)
        val updated = schedule.copy(enabled = !schedule.enabled)
        dao.updateSchedule(updated)
        Reminders.enqueue(getApplication(), updated)
    }
    fun delete(schedule: Schedule) = change {
        Reminders.cancel(getApplication(), schedule.id)
        dao.deleteSchedule(schedule.id)
        mutableFeedback.value = "Расписание удалено"
    }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { block() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableFeedback.value = "Не удалось сохранить изменения" }
        }
    }
}
