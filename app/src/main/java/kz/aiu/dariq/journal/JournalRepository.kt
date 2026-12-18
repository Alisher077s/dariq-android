package kz.aiu.dariq.journal

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class JournalRepository(private val context: Context) {
    private val dao = JournalDatabase.get(context).journal()
    private val client = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false).build()
    private val prefs = context.getSharedPreferences("journal_sync", Context.MODE_PRIVATE)
    val articles = dao.articles()
    val lastUpdated: Long get() = prefs.getLong("last_success", 0)

    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            var success = false
            for (feed in JournalFeeds.all) {
                try {
                    client.newCall(Request.Builder().url(feed.url).build()).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body ?: return@use
                            val articles = JournalParser.parse(body.charStream(), feed)
                            articles.forEach { dao.store(it) }
                            val permits = Semaphore(4)
                            coroutineScope {
                                articles.mapNotNull { it.imageUrl }.distinct().take(20).forEach { url ->
                                    launch { permits.withPermit { JournalImages.cache(context, url) } }
                                }
                            }
                            success = true
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { /* Continue with other sources and retain cached articles. */ }
            }
            if (success) prefs.edit().putLong("last_success", System.currentTimeMillis()).apply()
            success
        }
    }

    suspend fun bookmark(article: Article) = dao.bookmark(article.link, !article.bookmarked)
    companion object { private val lock = Mutex() }
}
