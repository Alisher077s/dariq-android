package kz.aiu.dariq.journal

import org.junit.Assert.assertEquals
import org.junit.Test

class JournalHeadlineTest {
    @Test fun formatsAllCapsForCardsWithoutChangingMixedCase() {
        assertEquals("Медицина в Казахстане", displayHeadline("МЕДИЦИНА В КАЗАХСТАНЕ"))
        assertEquals("FDA updates", displayHeadline("FDA updates"))
    }
}
