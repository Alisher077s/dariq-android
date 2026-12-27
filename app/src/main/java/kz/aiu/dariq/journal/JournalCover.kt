package kz.aiu.dariq.journal

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun JournalCover(article: Article, updatedAt: Long, modifier: Modifier, animated: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<android.graphics.Bitmap?>(null, article.imageUrl, updatedAt) {
        value = article.imageUrl?.let { url -> withContext(Dispatchers.IO) { JournalImages.read(context, url) } }
    }
    val loaded = bitmap
    if (loaded != null) {
        // Decorative: the title is always shown next to the cover, so TalkBack does not repeat it.
        Image(loaded.asImageBitmap(), contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
    } else JournalArt(article.category, modifier, animated)
}
