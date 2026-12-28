package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kz.aiu.dariq.MainActivity
import kz.aiu.dariq.R
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.tr
import org.junit.Rule
import org.junit.Test

/**
 * Scenarios 9 and 17 through the real activity as a guest. No server is needed: a guest has no
 * session, and the failed sign-in check accepts either answer the debug API can give
 * (unreachable or rejected), so the test does not depend on a running backend.
 */
class AppNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForApp() = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithContentDescription(tr("Профиль")).fetchSemanticsNodes().isNotEmpty()
    }

    // Guests no longer have account-only tabs: their bar is journal, search, favorites and sign in.
    @Test fun guestBarHasNoAccountTabsAndSignInOpensTheForm() {
        waitForApp()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
        compose.onNodeWithTag("tab-schedule").assertDoesNotExist()
        compose.onNodeWithTag("tab-login").performClick()
        compose.onNodeWithText(tr("Вход в DariQ")).assertIsDisplayed()
    }

    @Test fun guestCanOpenFavoritesWithoutAnAccount() {
        waitForApp()
        compose.onNodeWithTag("tab-library").performClick()
        compose.onNodeWithText(tr("Вход в DariQ")).assertDoesNotExist()
    }

    @Test fun failedSignInShowsAnError() {
        waitForApp()
        compose.onNodeWithContentDescription(tr("Профиль")).performClick()
        compose.onNodeWithText("Email").performTextInput("test.user@example.test")
        // Fictional test value; it is not a real account.
        compose.onNodeWithText(tr("Пароль")).performTextInput("not-a-real-password")
        compose.onNode(hasText(tr("Войти")) and hasClickAction() and !hasTestTag("tab-login")).performClick()
        val expected = listOf(tr("Не удалось связаться с сервером."), tr("Проверьте email и пароль или войдите снова."),
            tr("Сервис временно недоступен. Повторите позже."))
        compose.waitUntil(timeoutMillis = 20_000) {
            expected.any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithText(str(R.string.design_close)).assertExists()
    }
}
