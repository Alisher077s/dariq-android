package kz.aiu.dariq.journal

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class JournalDatesTest {
    @Test fun parsesGovernmentAndFdaDates() {
        assertEquals(Instant.parse("2026-12-18T19:05:56Z").toEpochMilli(),
            publicationTime("Fri, 18 Dec 2026 19:05:56 GMT"))
        assertEquals(Instant.parse("2026-12-17T05:00:00Z").toEpochMilli(),
            publicationTime("Thu, 17 Dec 2026 00:00:00 EST"))
    }
    @Test fun unknownDateSortsAfterDatedArticles() {
        assertEquals(0L, publicationTime("unknown"))
    }
}
