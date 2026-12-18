package kz.aiu.dariq.journal

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {
    @Query("SELECT * FROM articles ORDER BY publishedAt DESC, title")
    fun articles(): Flow<List<Article>>
    @Query("SELECT * FROM articles WHERE link = :link")
    suspend fun article(link: String): Article?
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(article: Article)
    @Query("UPDATE articles SET title = :title, summary = :summary, source = :source, category = :category, publishedAt = :publishedAt, imageUrl = :imageUrl WHERE link = :link")
    suspend fun refreshFields(link: String, title: String, summary: String, source: String, category: String, publishedAt: Long, imageUrl: String?)
    @Query("UPDATE articles SET bookmarked = :value WHERE link = :link")
    suspend fun bookmark(link: String, value: Boolean)
    @Transaction
    suspend fun store(article: Article) {
        insert(article)
        refreshFields(article.link, article.title, article.summary, article.source, article.category, article.publishedAt, article.imageUrl)
    }
}
