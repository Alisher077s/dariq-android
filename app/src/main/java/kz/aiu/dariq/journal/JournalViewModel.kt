package kz.aiu.dariq.journal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

data class JournalSyncState(val loading: Boolean = false, val failed: Boolean = false, val updatedAt: Long = 0)

class JournalViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = JournalRepository(app)
    val articles = repository.articles
    private val mutableSync = MutableStateFlow(JournalSyncState(updatedAt = repository.lastUpdated))
    val sync = mutableSync.asStateFlow()
    init {
        JournalUpdates.install(app)
        viewModelScope.launch {
            repository.seed()
            if (System.currentTimeMillis() - repository.lastUpdated > TimeUnit.MINUTES.toMillis(30)) refresh()
        }
    }
    fun refresh() {
        if (mutableSync.value.loading) return
        mutableSync.value = JournalSyncState(true, false, repository.lastUpdated)
        viewModelScope.launch {
            val success = repository.refresh()
            mutableSync.value = JournalSyncState(false, !success, repository.lastUpdated)
        }
    }
    fun bookmark(article: Article) {
        viewModelScope.launch { repository.bookmark(article) }
    }
}
