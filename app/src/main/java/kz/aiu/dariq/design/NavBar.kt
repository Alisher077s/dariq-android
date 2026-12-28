package kz.aiu.dariq.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

data class NavItem(val key: String, val label: String, val glyph: Glyph)

/**
 * Floating bottom bar with one indicator that slides between tabs. It is a normal Scaffold bottom
 * bar, so content ends above it and nothing scrolls underneath.
 */
@Composable
fun DariqNavBar(items: List<NavItem>, selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp,
        tonalElevation = 0.dp) {
        BoxWithConstraints(Modifier.padding(vertical = 6.dp)) {
            val slot = maxWidth / items.size
            val index = items.indexOfFirst { it.key == selected }
            val pill = minOf(56.dp, slot - 4.dp)
            val motion = motionEnabled()
            val offset by animateDpAsState(slot * index.coerceAtLeast(0) + (slot - pill) / 2,
                if (motion) spring(dampingRatio = .8f, stiffness = 500f) else snap(), label = "tab indicator")
            if (index >= 0) Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(pill, 30.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50)))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                items.forEach { item ->
                    val active = item.key == selected
                    val color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).heightIn(min = 50.dp)
                        .selectable(active, role = Role.Tab, onClick = { onSelect(item.key) }).testTag("tab-${item.key}"),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) {
                            DariqGlyph(item.glyph, tint = color, size = 22.dp)
                        }
                        Text(item.label, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
