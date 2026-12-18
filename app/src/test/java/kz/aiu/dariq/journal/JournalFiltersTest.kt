package kz.aiu.dariq.journal

import org.junit.Assert.*
import org.junit.Test

class JournalFiltersTest {
    private val articles = listOf(
        Article("a", "Health update", "Research", "FDA", "Здоровье", 20),
        Article("b", "Medicine notice", "Safety", "Минздрав РК", "Казахстан", 10, bookmarked = true)
    )
    @Test fun filtersByBookmarkSourceAndQuery() {
        val filter = JournalFilter(category = "Сохранённое", source = "Минздрав РК", query = " MEDICINE ")
        assertEquals(listOf("b"), filterArticles(articles, filter).map { it.link })
        assertTrue(filterArticles(articles, filter.copy(query = "missing")).isEmpty())
    }
    @Test fun supportsBothSortOrders() {
        assertEquals(listOf("a", "b"), filterArticles(articles, JournalFilter()).map { it.link })
        assertEquals(listOf("b", "a"), filterArticles(articles, JournalFilter(newestFirst = false)).map { it.link })
    }
}
