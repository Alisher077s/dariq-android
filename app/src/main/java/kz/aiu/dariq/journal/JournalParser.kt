package kz.aiu.dariq.journal

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.Reader
import java.net.URI

object JournalParser {
    fun parse(reader: Reader, feed: Feed): List<Article> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(reader)
        val articles = mutableListOf<Article>()
        var fields: MutableMap<String, String>? = null
        var image: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "item") { fields = mutableMapOf(); image = null }
                    else if (fields != null && name == "enclosure") {
                        if (parser.getAttributeValue(null, "type")?.startsWith("image/") == true)
                            image = try {
                                val url = URI(feed.url).resolve(parser.getAttributeValue(null, "url").orEmpty()).toString()
                                trustedLink(url)?.takeIf { URI(it).host == "www.gov.kz" }
                            } catch (_: Exception) { null }
                    } else if (fields != null && name in setOf("title", "link", "description", "pubdate")) {
                        fields[name] = parser.nextText()
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name.equals("item", true)) {
                    val f = fields.orEmpty()
                    val link = trustedLink(f["link"])
                    val title = f["title"]?.trim().orEmpty()
                    if (link != null && title.isNotEmpty()) {
                        fun plain(text: String) = Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString().trim()
                        articles += Article(link, plain(title), plain(f["description"].orEmpty()),
                            feed.source, feed.category, publicationTime(f["pubdate"].orEmpty()), image)
                    }
                    fields = null
                }
            }
            event = parser.next()
        }
        return articles.distinctBy { it.link }
    }
}
