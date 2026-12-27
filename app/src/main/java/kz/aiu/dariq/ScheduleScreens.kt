package kz.aiu.dariq

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import kz.aiu.dariq.domain.Weekdays
import java.time.format.TextStyle

// The schedule, history and sync screens now live in ui/schedule, ui/history and ui/sync.
// This shared label stays here because several screens use it.

@Composable
fun weekdaysLabel(mask: Int): String {
    if (mask == Weekdays.ALL_MASK) return tr("Ежедневно")
    val loc = LocalConfiguration.current.locales[0]
    return Weekdays.fromMask(mask).joinToString(", ") { it.getDisplayName(TextStyle.SHORT, loc) }
}
