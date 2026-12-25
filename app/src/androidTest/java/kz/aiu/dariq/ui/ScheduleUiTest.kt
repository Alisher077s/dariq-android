package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kz.aiu.dariq.EditorState
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleInput
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.ui.UiFixtures.medicine
import kz.aiu.dariq.ui.UiFixtures.row
import kz.aiu.dariq.ui.UiFixtures.schedule
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.schedule.ScheduleEditor
import kz.aiu.dariq.ui.schedule.ScheduleScreen
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Scenarios 10–13: schedule screen and editor with in-memory rows. */
class ScheduleUiTest {
    @get:Rule val compose = createComposeRule()
    private val reminders = ReminderStatus(notificationsPermitted = true, notificationsEnabled = true,
        channelEnabled = true, exactAlarms = true)

    private fun screen(rows: List<kz.aiu.dariq.data.ScheduleRow>, onDelete: (Schedule) -> Unit = {}) = compose.setContent {
        DariQTheme(darkTheme = false) {
            ScheduleScreen(rows, next = null, reminders = reminders, permissionDenied = false, onRequestPermission = {},
                onToggle = {}, onEdit = {}, onDelete = onDelete, onOpenLibrary = {})
        }
    }

    @Test fun signedInUserSeesTheirSchedule() {
        screen(listOf(row()))
        compose.onNodeWithTag("schedule-screen").assertExists()
        compose.onNodeWithText(str(R.string.sched_view_all)).performClick()
        compose.onNodeWithTag("schedule-card").assertExists()
        compose.onNodeWithText("Тестовая запись дозировки").assertExists()
    }

    @Test fun emptyScheduleLeadsToLibrary() {
        screen(emptyList())
        compose.onNodeWithTag("schedule-empty").assertExists()
    }

    @Test fun deleteAsksForConfirmation() {
        val deleted = mutableListOf<String>()
        screen(listOf(row())) { deleted += it.id }
        compose.onNodeWithText(str(R.string.sched_view_all)).performClick()
        compose.onNode(hasText(str(R.string.sched_delete)) and hasClickAction() and !hasAnyAncestor(isDialog()))
            .performScrollTo().performClick()
        assertTrue(deleted.isEmpty())
        compose.onNodeWithText(str(R.string.sched_delete_title)).assertIsDisplayed()
        compose.onNode(hasText(str(R.string.sched_delete)) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf("sched-1"), deleted)
    }

    @Test fun cancellingDeleteKeepsSchedule() {
        val deleted = mutableListOf<String>()
        screen(listOf(row())) { deleted += it.id }
        compose.onNodeWithText(str(R.string.sched_view_all)).performClick()
        compose.onNode(hasText(str(R.string.sched_delete)) and hasClickAction() and !hasAnyAncestor(isDialog()))
            .performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.design_cancel)).performClick()
        assertTrue(deleted.isEmpty())
    }

    @Test fun editorValidatesDosage() {
        val saved = mutableListOf<List<ScheduleInput>>()
        compose.setContent {
            DariQTheme(darkTheme = false) {
                ScheduleEditor(medicine(), existing = null, editor = EditorState(), onDismiss = {}) { saved += it }
            }
        }
        compose.onNodeWithTag("schedule-save").performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.sched_err_dosage_empty)).assertExists()
        assertTrue(saved.isEmpty())
    }

    @Test fun editingChangesTheExistingSchedule() {
        val saved = mutableListOf<List<ScheduleInput>>()
        compose.setContent {
            DariQTheme(darkTheme = false) {
                ScheduleEditor(medicine(), existing = schedule(), editor = EditorState(), onDismiss = {}) { saved += it }
            }
        }
        compose.onNodeWithTag("dosage").performTextReplacement("Изменённая тестовая запись")
        compose.onNodeWithTag("schedule-save").performScrollTo().performClick()
        assertEquals(1, saved.size)
        assertEquals("Изменённая тестовая запись", saved.single().single().dosage)
    }
}
