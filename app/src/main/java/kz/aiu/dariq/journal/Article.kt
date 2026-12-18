package kz.aiu.dariq.journal

import androidx.room.*

@Entity(tableName = "articles", indices = [Index("publishedAt")])
data class Article(
    @PrimaryKey val link: String,
    val title: String,
    val summary: String,
    val source: String,
    val category: String,
    val publishedAt: Long,
    val imageUrl: String? = null,
    val bookmarked: Boolean = false
)
