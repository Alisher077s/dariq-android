package kz.aiu.dariq.journal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr

@Composable
internal fun ArticleCard(article: Article, featured: Boolean, updatedAt: Long, open: () -> Unit, bookmark: () -> Unit) {
    if (featured) {
        Column(Modifier.fillMaxWidth()) {
            // The lead story: picture first, headline on a dark scrim so it reads on any photo.
            Box(Modifier.fillMaxWidth().heightIn(min = 232.dp).clip(MaterialTheme.shapes.extraLarge).clickable(onClick = open)) {
                JournalCover(article, updatedAt, Modifier.matchParentSize(), animated = true)
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, .35f to Color(0xE604201C), 1f to Color(0xF204201C)))
                    .padding(start = 18.dp, end = 18.dp, top = 56.dp, bottom = 16.dp)) {
                    Text("${article.source}  ·  ${tr(article.category)}  ·  ${articleDate(article.publishedAt)}",
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Text(displayHeadline(article.title), color = Color.White, style = MaterialTheme.typography.titleLarge,
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            BookmarkButton(article, bookmark, compact = true)
        }
    } else {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = open).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JournalCover(article, updatedAt, Modifier.size(96.dp))
            Column(Modifier.weight(1f)) {
                Text("${article.source} · ${articleDate(article.publishedAt)}", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall)
                Text(displayHeadline(article.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                BookmarkButton(article, bookmark, compact = true)
            }
        }
    }
}
