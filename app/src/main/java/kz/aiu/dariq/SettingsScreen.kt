package kz.aiu.dariq

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(language: String, theme: String, onChange: (String, String) -> Unit, back: () -> Unit) {
    val languages = listOf("system" to stringResource(R.string.language_system),
        "kk" to "Қазақша", "ru" to "Русский", "en" to "English")
    val themes = listOf("system" to tr("Системная"), "light" to tr("Светлая"), "dark" to tr("Тёмная"))
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TextButton(onClick = back) { Text(tr("← Назад")) } }
        item { Text(tr("Настройки"), style = MaterialTheme.typography.headlineMedium) }
        item { Text(tr("Язык"), style = MaterialTheme.typography.titleLarge) }
        languages.forEach { (key, label) ->
            item { SettingChoice(label, language == key) { onChange(key, theme) } }
        }
        item { Spacer(Modifier.height(8.dp)); Text(tr("Тема"), style = MaterialTheme.typography.titleLarge) }
        themes.forEach { (key, label) ->
            item { SettingChoice(label, theme == key) { onChange(language, key) } }
        }
    }
}

@Composable
private fun SettingChoice(label: String, selected: Boolean, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
