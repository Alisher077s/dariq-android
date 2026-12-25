package kz.aiu.dariq.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kz.aiu.dariq.R
import kz.aiu.dariq.journal.JournalContent
import kz.aiu.dariq.journal.JournalSyncState
import kz.aiu.dariq.ui.UiFixtures.article
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.tr
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Scenarios 1–4: the journal with local articles, independent of RSS availability. */
class JournalUiTest {
    @get:Rule val compose = createComposeRule()

    private fun show(initial: List<kz.aiu.dariq.journal.Article>, sync: JournalSyncState = JournalSyncState(updatedAt = 1)) {
        compose.setContent {
            var articles by remember { mutableStateOf(initial) }
            DariQTheme(darkTheme = false) {
                JournalContent(articles, sync, onRefresh = {}, onBookmark = { a ->
                    articles = articles.map { if (it.link == a.link) it.copy(bookmarked = !it.bookmarked) else it }
                })
            }
        }
    }

    @Test fun guestSeesJournalArticles() {
        show(listOf(article(1), article(2, "Безопасность")))
        compose.onNodeWithText("Тестовый материал 1").assertIsDisplayed()
        compose.onNodeWithText(tr("Медицинский журнал")).assertExists()
    }

    @Test fun categoryChipFiltersArticles() {
        show(listOf(article(1, "Препараты"), article(2, "Безопасность")))
        compose.onNodeWithText(tr("Безопасность")).performClick()
        compose.onNodeWithText("Тестовый материал 2").assertExists()
        compose.onNodeWithText("Тестовый материал 1").assertDoesNotExist()
    }

    @Test fun savingAnArticleChangesItsState() {
        show(listOf(article(1)))
        val toggle = compose.onNodeWithContentDescription(str(R.string.journal_save_desc, "Тестовый материал 1"))
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.journal_not_saved_state)))
        toggle.performClick()
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.journal_saved_state)))
    }

    @Test fun savedArticleOpensInReader() {
        show(listOf(article(1, bookmarked = true), article(2)))
        compose.onNodeWithText(tr("Сохранённое")).performScrollTo().performClick()
        compose.onNodeWithText("Тестовый материал 2").assertDoesNotExist()
        // Tap the title itself: the bookmark toggle sits in the middle of the small card.
        compose.onNodeWithText("Тестовый материал 1", useUnmergedTree = true).performClick()
        compose.onNodeWithText(str(R.string.journal_reader_title)).assertIsDisplayed()
        compose.onNode(hasText("Тестовый материал 1") and isHeading()).assertExists()
    }

    @Test fun partialSourceFailureIsExplained() {
        show(listOf(article(1)), JournalSyncState(updatedAt = 1, failedSources = listOf("Тестовый источник")))
        compose.onNodeWithTag("journal-partial").assertExists()
        assertEquals(1, compose.onAllNodesWithText(str(R.string.journal_partial, "Тестовый источник")).fetchSemanticsNodes().size)
    }
}
