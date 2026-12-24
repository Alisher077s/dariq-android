package kz.aiu.dariq.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kz.aiu.dariq.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr

@Composable
internal fun JournalReader(current: Article, updatedAt: Long, back: () -> Unit, bookmark: () -> Unit) {
    val uri = LocalUriHandler.current
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { TextButton(onClick = back) { Text(tr("← Назад в журнал")) } }
        item { JournalCover(current, updatedAt, Modifier.fillMaxWidth().height(200.dp)) }
        item { Text("${current.source}  ·  ${articleDate(current.publishedAt)}", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge) }
        item { Text(current.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item { Text(if (current.source == "Минздрав РК") stringResource(R.string.original_kz) else tr("Оригинал на английском"),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { OutlinedButton(onClick = bookmark) {
            Text(tr(if (current.bookmarked) "Убрать из сохранённого" else "Сохранить офлайн"))
        } }
        item { Text(current.summary.ifBlank { tr("Краткое описание отсутствует.") }, style = MaterialTheme.typography.bodyLarge) }
        item { Button(onClick = { runCatching { uri.openUri(current.link) } }) { Text(tr("Читать в источнике ↗")) } }
    }
}
