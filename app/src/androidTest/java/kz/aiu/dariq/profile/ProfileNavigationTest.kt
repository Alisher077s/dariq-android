package kz.aiu.dariq.profile

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import kz.aiu.dariq.MainActivity
import kz.aiu.dariq.R
import org.junit.Rule
import org.junit.Test

class ProfileNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun guestCanOpenSignIn() {
        val context = compose.activity
        compose.waitUntil(timeoutMillis = 10000) {
            compose.onAllNodesWithContentDescription("DariQ").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription(context.getString(R.string.profile_000)).performClick()
        compose.onNodeWithText(context.getString(R.string.profile_020)).assertExists()
    }
}
