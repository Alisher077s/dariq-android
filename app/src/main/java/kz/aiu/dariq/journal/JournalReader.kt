package kz.aiu.dariq.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.DariqTopBar
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.NoticeBanner
import kz.aiu.dariq.design.StateTone
import kz.aiu.dariq.design.contentWidth
import kz.aiu.dariq.tr

/**
 * Reader for one journal item: the summary stored from the feed and a link to the original.
 * The app shows only what the source published; it adds no medical text of its own.
 */
@Composable
internal fun JournalReader(current: Article, updatedAt: Long, back: () -> Unit, bookmark: () -> Unit) {
    val uri = LocalUriHandler.current
    var linkFailed by remember(current.link) { mutableStateOf(false) }
    val headline = displayHeadline(current.title)
    Column(Modifier.fillMaxSize()) {
        DariqTopBar(stringResource(R.string.journal_reader_title), back) {
            BookmarkButton(current, bookmark)
        }
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { JournalCover(current, updatedAt, Modifier.contentWidth().height(200.dp)) }
            item {
                Text("${current.source}  ·  ${tr(current.category)}  ·  ${articleDate(current.publishedAt)}", Modifier.contentWidth(),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            item {
                Text(headline, Modifier.contentWidth().semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            item {
                Text(if (current.source == "Минздрав РК") stringResource(R.string.original_kz) else tr("Оригинал на английском"),
                    Modifier.contentWidth(), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Text(current.summary.ifBlank { tr("Краткое описание отсутствует.") }, Modifier.contentWidth(),
                    style = MaterialTheme.typography.bodyLarge)
            }
            if (linkFailed) item {
                NoticeBanner(stringResource(R.string.journal_link_failed), Modifier.contentWidth(), Glyph.Alert, StateTone.Warning)
            }
            item {
                val openDesc = stringResource(R.string.journal_open_source_desc, current.source)
                Button(onClick = { linkFailed = runCatching { uri.openUri(current.link) }.isFailure },
                    modifier = Modifier.contentWidth().heightIn(min = 48.dp).semantics { contentDescription = openDesc }) {
                    Text(stringResource(R.string.journal_open_source))
                    Spacer(Modifier.width(8.dp))
                    DariqGlyph(Glyph.ChevronRight, size = 18.dp)
                }
            }
        }
    }
}
