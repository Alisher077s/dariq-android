package kz.aiu.dariq.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(onClick = open)) {
            JournalCover(article, updatedAt, Modifier.fillMaxWidth().height(185.dp), animated = true)
            Spacer(Modifier.height(10.dp))
            Text("${article.source}  ·  ${article.category}  ·  ${articleDate(article.publishedAt)}",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            Text(displayHeadline(article.title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = bookmark) { Text(tr(if (article.bookmarked) "Сохранено ✓" else "Сохранить")) }
        }
    } else {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
            .clickable(onClick = open).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JournalCover(article, updatedAt, Modifier.size(96.dp))
            Column(Modifier.weight(1f)) {
                Text("${article.source} · ${articleDate(article.publishedAt)}", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall)
                Text(displayHeadline(article.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = bookmark, contentPadding = PaddingValues(0.dp)) {
                    Text(tr(if (article.bookmarked) "Сохранено ✓" else "Сохранить"), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
