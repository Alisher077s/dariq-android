package kz.aiu.dariq.journal

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph

/**
 * Save-for-offline toggle. The glyph fills and the label changes, and TalkBack hears the article
 * title with the saved state, so the feedback is not only visual.
 */
@Composable
internal fun BookmarkButton(article: Article, onToggle: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val description = stringResource(R.string.journal_save_desc, displayHeadline(article.title))
    val state = stringResource(if (article.bookmarked) R.string.journal_saved_state else R.string.journal_not_saved_state)
    val color = if (article.bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.heightIn(min = 48.dp)
        .toggleable(article.bookmarked, role = Role.Switch, onValueChange = { onToggle() })
        .semantics { contentDescription = description; stateDescription = state }
        .padding(horizontal = if (compact) 0.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AnimatedContent(article.bookmarked, label = "bookmark") { saved ->
            DariqGlyph(if (saved) Glyph.BookmarkFilled else Glyph.Bookmark, Modifier.clearAndSetSemantics { }, tint = color,
                size = if (compact) 16.dp else 20.dp)
        }
        Text(stringResource(if (article.bookmarked) R.string.journal_saved else R.string.journal_save),
            Modifier.clearAndSetSemantics { }, color = color,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
    }
}
