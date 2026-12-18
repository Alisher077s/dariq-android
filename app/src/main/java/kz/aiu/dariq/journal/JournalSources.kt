package kz.aiu.dariq.journal



data class Feed(val url: String, val source: String, val category: String)

object JournalFeeds {
    private const val ROOT = "https://www.fda.gov/about-fda/contact-fda/stay-informed/rss-feeds"
    val all = listOf(
        Feed("https://www.gov.kz/api/v1/public/rss/dsm/news/ru", "Минздрав РК", "Казахстан"),
        Feed("$ROOT/medwatch/rss.xml", "FDA MedWatch", "Безопасность"),
        Feed("$ROOT/drugs/rss.xml", "FDA", "Препараты"),
        Feed("$ROOT/consumers/rss.xml", "FDA", "Здоровье")
    )
}
