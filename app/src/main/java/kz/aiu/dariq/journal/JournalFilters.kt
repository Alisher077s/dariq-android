package kz.aiu.dariq.journal

import java.util.Locale

data class JournalFilter(
    val category: String = "Все",
    val source: String? = null,
    val query: String = "",
    val newestFirst: Boolean = true
)

fun filterArticles(articles: List<Article>, filter: JournalFilter): List<Article> {
    val query = filter.query.trim().lowercase(Locale.ROOT)
    val result = articles.asSequence().filter { article ->
        (filter.category == "Все" ||
            (filter.category == "Сохранённое" && article.bookmarked) ||
            (filter.category != "Сохранённое" && article.category == filter.category)) &&
            (filter.source == null || article.source == filter.source) &&
            (query.isEmpty() || listOf(article.title, article.summary, article.source)
                .any { it.lowercase(Locale.ROOT).contains(query) })
    }
    return if (filter.newestFirst) result.sortedByDescending { it.publishedAt }.toList()
        else result.sortedBy { it.publishedAt }.toList()
}
