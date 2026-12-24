package kz.aiu.dariq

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
fun SettingsScreen(language: String, theme: String, onChange: (String, String) -> Unit, back: () -> Unit) {
    val languages = listOf("system" to stringResource(R.string.language_system),
        "kk" to "Қазақша", "ru" to "Русский", "en" to "English")
    val themes = listOf("system" to tr("Системная"), "light" to tr("Светлая"), "dark" to tr("Тёмная"))
    Column(Modifier.fillMaxSize()) {
        DariqTopBar(tr("Настройки"), back)
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ChoiceGroup(tr("Язык"), languages, language) { onChange(it, theme) } }
            item { ChoiceGroup(tr("Тема"), themes, theme) { onChange(language, it) } }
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
