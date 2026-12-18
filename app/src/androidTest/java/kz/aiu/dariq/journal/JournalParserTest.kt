package kz.aiu.dariq.journal

import org.junit.Assert.*
import org.junit.Test

class JournalParserTest {
    @Test fun parsesGovFeedAndDeduplicatesLinks() {
        val xml = """<rss><channel>
            <item><title>Новости</title><link>https://www.gov.kz/news/1</link>
            <description>&lt;p&gt;Описание&lt;/p&gt;</description>
            <pubDate>Fri, 18 Dec 2026 19:05:56 GMT</pubDate>
            <enclosure url="/uploads/cover.jpg" type="image/jpeg"/></item>
            <item><title>Повтор</title><link>https://www.gov.kz/news/1</link></item>
            <item><title>Unsafe</title><link>https://evil.example/</link></item>
            </channel></rss>"""
        val feed = Feed("https://www.gov.kz/api/rss", "Минздрав РК", "Казахстан")
        val articles = JournalParser.parse(xml.reader(), feed)
        assertEquals(1, articles.size)
        assertEquals("Описание", articles.single().summary)
        assertEquals("https://www.gov.kz/uploads/cover.jpg", articles.single().imageUrl)
        assertTrue(articles.single().publishedAt > 0)
    }
}
