package kz.aiu.dariq.journal

import org.junit.Assert.*
import org.junit.Test

class JournalLinksTest {
    @Test fun upgradesOfficialHttpLinks() {
        assertEquals("https://www.fda.gov/drugs/test", trustedLink("http://www.fda.gov/drugs/test"))
        assertEquals("https://www.gov.kz/news/1?lang=ru", trustedLink("https://www.gov.kz/news/1?lang=ru"))
    }
    @Test fun rejectsUntrustedAndAmbiguousLinks() {
        listOf("https://fda.gov.example.org/", "https://fda.gov@evil.org/", "file:///tmp/a",
            "https://www.gov.kz:8080/", "not a url").forEach { assertNull(trustedLink(it)) }
    }
}
