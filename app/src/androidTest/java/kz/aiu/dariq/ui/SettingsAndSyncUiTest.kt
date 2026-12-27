package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kz.aiu.dariq.R
import kz.aiu.dariq.SettingsScreen
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.sync.SyncPayloads
import kz.aiu.dariq.sync.SyncUiState
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.tr
import kz.aiu.dariq.ui.sync.SyncStatusCard
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Scenarios 15, 16 and 18: settings and sync states without a server. */
class SettingsAndSyncUiTest {
    @get:Rule val compose = createComposeRule()

    private fun settings(changes: MutableList<Pair<String, String>>) = compose.setContent {
        DariQTheme(darkTheme = false) { SettingsScreen("system", "system", onChange = { l, t -> changes += l to t }, back = {}) }
    }

    @Test fun themeCanBeSwitched() {
        val changes = mutableListOf<Pair<String, String>>()
        settings(changes)
        compose.onNodeWithText(tr("Тёмная")).performScrollTo().performClick()
        assertEquals(listOf("system" to "dark"), changes)
    }

    @Test fun languageCanBeSwitched() {
        val changes = mutableListOf<Pair<String, String>>()
        settings(changes)
        compose.onNodeWithText("Қазақша").performClick()
        assertEquals(listOf("kk" to "system"), changes)
    }

    private fun payload(hour: Int) = SyncPayloads.schedule(Schedule(id = "s1", medicineId = "m1", dosage = "Тестовая запись",
        hour = hour, minute = 0, weekdays = Weekdays.ALL_MASK, startDate = "2026-12-01", endDate = null, zoneId = "Asia/Almaty"),
        "server-m1").toString()

    @Test fun conflictIsShownAndCanBeResolved() {
        val resolved = mutableListOf<Pair<String, Boolean>>()
        val conflict = SyncConflict(entityId = "s1", entityType = SyncEntity.SCHEDULE, operationSeq = 1,
            localPayload = payload(8), localDeleted = false, serverVersion = 2, serverDeleted = false, serverPayload = payload(9))
        compose.setContent {
            DariQTheme(darkTheme = false) {
                SyncStatusCard(SyncUiState(consent = true, conflicts = listOf(conflict)), onEnable = {}, onSyncNow = {},
                    onDisable = {}, onResolve = { id, local -> resolved += id to local }, onSignIn = {})
            }
        }
        compose.onNodeWithText(str(R.string.sync_conflict, 1)).assertIsDisplayed()
        compose.onNodeWithTag("sync-compare").performClick()
        compose.onNodeWithTag("conflict-screen").assertExists()
        // Each changed field is one spoken sentence: label, phone value, server value.
        compose.onNode(hasContentDescription(str(R.string.sync_field_time), substring = true)).assertExists()
        compose.onNode(hasContentDescription(str(R.string.sync_field_dosage), substring = true)).assertDoesNotExist()
        compose.onNodeWithTag("keep-local").performClick()
        assertEquals(listOf("s1" to true), resolved)
    }

    @Test fun syncNeedsConsentBeforeEnabling() {
        var enabled = 0
        compose.setContent {
            DariQTheme(darkTheme = false) {
                SyncStatusCard(SyncUiState(consent = false), onEnable = { enabled++ }, onSyncNow = {}, onDisable = {},
                    onResolve = { _, _ -> }, onSignIn = {})
            }
        }
        compose.onNodeWithText(str(R.string.sync_enable)).assertIsNotEnabled()
        compose.onNodeWithTag("sync-consent").performClick()
        compose.onNodeWithText(str(R.string.sync_enable)).assertIsEnabled().performClick()
        assertEquals(1, enabled)
    }

    @Test fun erasingCloudDataAsksFirst() {
        val calls = mutableListOf<Boolean>()
        compose.setContent {
            DariQTheme(darkTheme = false) {
                SyncStatusCard(SyncUiState(consent = true), onEnable = {}, onSyncNow = {}, onDisable = { calls += it },
                    onResolve = { _, _ -> }, onSignIn = {})
            }
        }
        compose.onNodeWithText(str(R.string.sync_erase)).performClick()
        assertTrue(calls.isEmpty())
        compose.onNodeWithText(str(R.string.sync_erase_confirm)).performClick()
        assertEquals(listOf(true), calls)
    }
}
