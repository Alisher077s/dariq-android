package kz.aiu.dariq

import kz.aiu.dariq.design.SecondaryActionButton
import kz.aiu.dariq.reminders.ReminderStatus
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.design.DariqTopBar
import kz.aiu.dariq.design.contentWidth

/** Language and theme. Each group is a radio group, so TalkBack announces "1 of 4, selected". */
@Composable
fun SettingsScreen(language: String, theme: String, onChange: (String, String) -> Unit, back: () -> Unit,
    reminders: ReminderStatus? = null) {
    val languages = listOf("system" to stringResource(R.string.language_system),
        "kk" to "Қазақша", "ru" to "Русский", "en" to "English")
    val themes = listOf("system" to tr("Системная"), "light" to tr("Светлая"), "dark" to tr("Тёмная"))
    Column(Modifier.fillMaxSize()) {
        DariqTopBar(tr("Настройки"), back)
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ChoiceGroup(tr("Язык"), languages, language) { onChange(it, theme) } }
            item { ChoiceGroup(tr("Тема"), themes, theme) { onChange(language, it) } }
            if (reminders != null) item { ReminderSettings(reminders) }
        }
    }
}

@Composable
private fun ChoiceGroup(title: String, options: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) {
    Column(Modifier.contentWidth().padding(bottom = 8.dp)) {
        Text(title, Modifier.padding(vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        Column(Modifier.selectableGroup()) {
            options.forEach { (key, label) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected == key, role = Role.RadioButton, onClick = { pick(key) }).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected == key, onClick = null)
                    Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun ReminderSettings(status: ReminderStatus) {
    val context = LocalContext.current
    val allowed = status.notificationsPermitted && status.notificationsEnabled && status.channelEnabled
    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_reminders), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        Text(stringResource(if (allowed) R.string.settings_notifications_on else R.string.settings_notifications_off),
            style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(if (status.exactAlarms) R.string.settings_exact_on else R.string.settings_exact_off),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SecondaryActionButton(stringResource(R.string.settings_open), {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        })
    }
}
