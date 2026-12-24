package kz.aiu.dariq.ui.medicine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph

/**
 * A medicine label in lists. Shows only what OpenFDA returned; the whole card is one button,
 * so TalkBack reads name, generic name and badges together.
 */
@Composable
fun MedicineCard(medicine: Medicine, onOpen: (Medicine) -> Unit, modifier: Modifier = Modifier,
    saved: Boolean = false, schedules: Int = 0, onRemove: (() -> Unit)? = null) {
    Card(onClick = { onOpen(medicine) }, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Row(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) {
                DariqGlyph(Glyph.Pill, tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 22.dp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(medicine.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (medicine.generic.isNotBlank() && !medicine.generic.equals(medicine.name, ignoreCase = true))
                    Text(medicine.generic, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (medicine.manufacturer.isNotBlank()) Text(medicine.manufacturer, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (saved || schedules > 0) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (saved) Badge(Glyph.BookmarkFilled, stringResource(R.string.med_saved_badge))
                    if (schedules > 0) Badge(Glyph.Clock, stringResource(R.string.med_schedules_count, schedules))
                }
            }
            if (onRemove != null) {
                val label = stringResource(R.string.med_remove_library) + ": " + medicine.name
                IconButton(onClick = onRemove, modifier = Modifier.semantics { contentDescription = label }) {
                    DariqGlyph(Glyph.Trash, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else DariqGlyph(Glyph.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
        }
    }
}

/** Small pill with an icon and text; used for "in library" and schedule counts. */
@Composable
fun Badge(glyph: Glyph, text: String, modifier: Modifier = Modifier) {
    Row(modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DariqGlyph(glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, size = 13.dp)
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
