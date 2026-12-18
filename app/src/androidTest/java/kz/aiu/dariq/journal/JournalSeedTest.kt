package kz.aiu.dariq.journal

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

class JournalSeedTest {
    @Test fun bundledArticlesHaveOfficialLinksAndCovers() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val seed = assets.open("journal_seed.json").bufferedReader().use { JSONArray(it.readText()) }
        assertTrue(seed.length() > 0)
        for (i in 0 until seed.length()) {
            val article = seed.getJSONObject(i)
            assertNotNull(trustedLink(article.getString("link")))
            if (!article.isNull("imageUrl")) {
                val key = MessageDigest.getInstance("SHA-256").digest(article.getString("imageUrl").toByteArray())
                    .joinToString("") { "%02x".format(it) }
                assets.open("journal_covers/$key.jpg").use { assertTrue(it.read() >= 0) }
            }
        }
    }
}
