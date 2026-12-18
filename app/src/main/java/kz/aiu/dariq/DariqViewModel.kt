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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class SearchState(val query: String = "", val results: List<Medicine> = emptyList(),
    val loading: Boolean = false, val message: String? = null)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DariqViewModel(app: Application) : AndroidViewModel(app) {
    private val owner = MutableStateFlow<String?>(null)
    private val dao get() = DariqDatabase.forOwner(getApplication(), owner.value).dao()
    val medicines = owner.flatMapLatest { DariqDatabase.forOwner(app, it).dao().allMedicines() }
    val saved = owner.flatMapLatest { DariqDatabase.forOwner(app, it).dao().saved() }
    val schedules = owner.flatMapLatest { DariqDatabase.forOwner(app, it).dao().schedules() }
    val logs = owner.flatMapLatest { DariqDatabase.forOwner(app, it).dao().logs() }

    fun switchOwner(id: String?) {
        val app = getApplication<Application>()
        if (owner.value == id && DariqDatabase.activeOwner(app) == id) return
        val previous = DariqDatabase.activeOwner(app)
        owner.value = id
        mutableSearch.value = SearchState()
        DariqDatabase.activate(app, id)
        Reminders.clearVisible(app)
        if (previous != null && previous != id) Reminders.cancelOwner(app, previous)
        if (id != null) viewModelScope.launch(Dispatchers.IO) {
            val schedules = DariqDatabase.forOwner(app, id).dao().enabledSchedules()
            if (DariqDatabase.activeOwner(app) == id) schedules.forEach { Reminders.enqueue(app, it, id) }
        }
    }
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
                val result = MedicineRepository(dao).search(query)
                mutableSearch.value = SearchState(query, result, message = if (result.isEmpty()) "Ничего не найдено" else null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val local = MedicineRepository(dao).localSearch(query)
                mutableSearch.value = SearchState(query, local, message =
                    if (e is IOException) "Нет связи с OpenFDA. Показаны доступные данные из кэша."
                    else "Ошибка запроса OpenFDA. Показаны доступные данные из кэша.")
            }
        }
    }

    fun saveMedicine(medicine: Medicine, saved: Boolean) = change { dao, _ ->
        dao.insertMedicine(medicine)
        dao.setSaved(medicine.id, saved)
    }

    fun saveSchedule(medicine: Medicine, dosage: String, hour: Int, minute: Int, existing: Schedule? = null) = change { dao, account ->
        require(dosage.isNotBlank() && hour in 0..23 && minute in 0..59)
        dao.insertMedicine(medicine)
        dao.setSaved(medicine.id, true)
        val schedule = if (existing == null) {
            val id = dao.insertSchedule(Schedule(medicineId = medicine.id, dosage = dosage.trim(), hour = hour, minute = minute))
            dao.schedule(id)!!
        } else {
            Reminders.cancel(getApplication(), existing.id, account)
            existing.copy(medicineId = medicine.id, dosage = dosage.trim(), hour = hour, minute = minute)
                .also { dao.updateSchedule(it) }
        }
        Reminders.enqueue(getApplication(), schedule, account)
        mutableFeedback.value = "Расписание сохранено"
    }

    fun toggle(schedule: Schedule) = change { dao, account ->
        Reminders.cancel(getApplication(), schedule.id, account)
        val updated = schedule.copy(enabled = !schedule.enabled)
        dao.updateSchedule(updated)
        Reminders.enqueue(getApplication(), updated, account)
    }
    fun delete(schedule: Schedule) = change { dao, account ->
        Reminders.cancel(getApplication(), schedule.id, account)
        dao.deleteSchedule(schedule.id)
        mutableFeedback.value = "Расписание удалено"
    }

    private fun change(block: suspend (DariqDao, String?) -> Unit) {
        val account = owner.value
        val selectedDao = dao
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { block(selectedDao, account) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableFeedback.value = "Не удалось сохранить изменения" }
        }
    }
}
