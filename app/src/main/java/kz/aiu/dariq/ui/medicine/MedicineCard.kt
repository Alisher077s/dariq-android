package kz.aiu.dariq.ui.medicine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.MedicineSource
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.HeartButton
import kz.aiu.dariq.design.MedicineArt
import kz.aiu.dariq.design.medicineShared
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.ui.theme.DariqTheme
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Where the data came from and how old it is, as far as the source says. */
@Composable
fun sourceLine(medicine: Medicine): String {
    val formats = rememberUiFormats()
    val label = labelDate(medicine)
    if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER) {
        return if (label != null) stringResource(R.string.kz_source_dated, formats.date(label))
        else stringResource(R.string.kz_source_plain)
    }
    return when {
        label != null -> stringResource(R.string.med_source_dated, formats.date(label))
        medicine.fetchedAt > 0 -> stringResource(R.string.med_source_fetched,
            formats.date(Instant.ofEpochMilli(medicine.fetchedAt).atZone(formats.zone).toLocalDate()))
        else -> stringResource(R.string.med_source_plain)
    }
}

fun labelDate(medicine: Medicine): LocalDate? =
    runCatching { LocalDate.parse(medicine.labelDate, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()

/**
 * A source record in lists. Shows only what the source returned. The card opens the details; the
 * heart or the remove button next to it are separate targets, so long names never cover them.
 */
@Composable
fun MedicineCard(medicine: Medicine, onOpen: (Medicine) -> Unit, modifier: Modifier = Modifier,
    saved: Boolean = false, schedules: Int = 0, onRemove: (() -> Unit)? = null, onToggleSaved: ((Boolean) -> Unit)? = null) {
    Card(onClick = { onOpen(medicine) }, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            val hero = DariqTheme.colors
            Box(Modifier.medicineShared(medicine.id).size(64.dp)
                .background(Brush.linearGradient(listOf(hero.heroStart, hero.heroMiddle)), MaterialTheme.shapes.medium)) {
                MedicineArt(Modifier.fillMaxSize().padding(4.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(medicine.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (medicine.generic.isNotBlank() && !medicine.generic.equals(medicine.name, ignoreCase = true))
                    Text(stringResource(R.string.med_substance_line, medicine.generic), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (medicine.route.isNotBlank()) Text(medicine.route.lowercase().replaceFirstChar(Char::uppercase),
                    style = MaterialTheme.typography.bodySmall)
                if (medicine.form.isNotBlank()) Text(stringResource(R.string.med_fact_form) + ": " + medicine.form,
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (medicine.manufacturer.isNotBlank()) Text(medicine.manufacturer, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(sourceLine(medicine), style = MaterialTheme.typography.labelSmall, color = hero.info)
                if (schedules > 0) Badge(Glyph.Clock, stringResource(R.string.med_schedules_count, schedules), Modifier.padding(top = 4.dp))
            }
            when {
                onRemove != null -> {
                    val label = stringResource(R.string.med_remove_library) + ": " + medicine.name
                    IconButton(onClick = onRemove, modifier = Modifier.semantics { contentDescription = label }) {
                        DariqGlyph(Glyph.Trash, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                onToggleSaved != null -> HeartButton(saved, medicine.name, { onToggleSaved(!saved) })
                else -> DariqGlyph(Glyph.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
            }
        }
    }
}

/** Small pill with an icon and text; used for "in favorites" and schedule counts. */
@Composable
fun Badge(glyph: Glyph, text: String, modifier: Modifier = Modifier) {
    Row(modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DariqGlyph(glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, size = 13.dp)
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
