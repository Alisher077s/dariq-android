package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Small line icons drawn on a 24 × 24 grid. The project has no icon dependency, so these
 * keep the look of the existing navigation and header icons. Glyphs are decorative:
 * the text next to them or the parent's content description carries the meaning.
 */
enum class Glyph { Check, Close, Clock, Alert, Cloud, CloudOff, Refresh, Search, Pill, Calendar, Plus, Trash,
    Edit, Bookmark, BookmarkFilled, Info, Back, ChevronRight, ChevronLeft, Sort, Bell, Conflict, Lock,
    Heart, HeartFilled, Home, User, Sun, News }

@Composable
fun DariqGlyph(glyph: Glyph, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        withTransform({ scale(this.size.width / 24f, this.size.height / 24f, Offset.Zero) }) {
            drawGlyph(glyph, tint)
        }
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val stroke = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(a: Float, b: Float, c: Float, d: Float) = drawLine(color, Offset(a, b), Offset(c, d), 1.9f, StrokeCap.Round)
    fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), color, style = stroke)
    when (glyph) {
        Glyph.Check -> path { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
        Glyph.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
        Glyph.Clock -> {
            drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
            line(12f, 7f, 12f, 12f); line(12f, 12f, 15.5f, 14f)
        }
        Glyph.Alert -> {
            path { moveTo(12f, 3.5f); lineTo(21.5f, 20f); lineTo(2.5f, 20f); close() }
            line(12f, 9.5f, 12f, 14f); drawCircle(color, 1.1f, Offset(12f, 17f))
        }
        Glyph.Cloud, Glyph.CloudOff -> {
            path {
                moveTo(7f, 18.5f); cubicTo(3.5f, 18.5f, 2.5f, 13.5f, 6.2f, 12.6f)
                cubicTo(6.5f, 8f, 12.5f, 6.5f, 14.5f, 10f); cubicTo(18.5f, 9f, 21.5f, 12f, 20.3f, 15.2f)
                cubicTo(19.8f, 17.3f, 18.5f, 18.5f, 16.5f, 18.5f); close()
            }
            if (glyph == Glyph.CloudOff) line(4f, 4f, 20f, 21f)
        }
        Glyph.Refresh -> {
            drawArc(color, 40f, 280f, false, Offset(4f, 4f), Size(16f, 16f), style = stroke)
            path { moveTo(15f, 3.5f); lineTo(19.5f, 6f); lineTo(16.5f, 10f) }
        }
        Glyph.Search -> { drawCircle(color, 6.5f, Offset(10.5f, 10.5f), style = stroke); line(15.5f, 15.5f, 20f, 20f) }
        Glyph.Pill -> {
            withTransform({ rotate(-45f, Offset(12f, 12f)) }) {
                drawRoundRect(color, Offset(3f, 8f), Size(18f, 8f), CornerRadius(4f), style = stroke)
                line(12f, 8f, 12f, 16f)
            }
        }
        Glyph.Calendar -> {
            drawRoundRect(color, Offset(3.5f, 5f), Size(17f, 15.5f), CornerRadius(2.5f), style = stroke)
            line(3.5f, 10f, 20.5f, 10f); line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
        }
        Glyph.Plus -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
        Glyph.Trash -> {
            line(4f, 7f, 20f, 7f)
            path { moveTo(9f, 7f); lineTo(9.5f, 4f); lineTo(14.5f, 4f); lineTo(15f, 7f) }
            path { moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f) }
            line(10f, 11f, 10f, 16f); line(14f, 11f, 14f, 16f)
        }
        Glyph.Edit -> {
            path { moveTo(4f, 20f); lineTo(5f, 15.5f); lineTo(15.5f, 5f); lineTo(19f, 8.5f); lineTo(8.5f, 19f); close() }
            line(13f, 7.5f, 16.5f, 11f)
        }
        Glyph.Bookmark, Glyph.BookmarkFilled -> {
            val shape = Path().apply { moveTo(6f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f); lineTo(12f, 16f); lineTo(6f, 20.5f); close() }
            if (glyph == Glyph.BookmarkFilled) drawPath(shape, color)
            drawPath(shape, color, style = stroke)
        }
        Glyph.Info -> {
            drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
            line(12f, 11f, 12f, 16.5f); drawCircle(color, 1.1f, Offset(12f, 7.8f))
        }
        Glyph.Back -> { line(19f, 12f, 5f, 12f); path { moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) } }
        Glyph.ChevronRight -> path { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
        Glyph.ChevronLeft -> path { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
        Glyph.Sort -> {
            line(7f, 4f, 7f, 20f); path { moveTo(3.5f, 7.5f); lineTo(7f, 4f); lineTo(10.5f, 7.5f) }
            line(17f, 4f, 17f, 20f); path { moveTo(13.5f, 16.5f); lineTo(17f, 20f); lineTo(20.5f, 16.5f) }
        }
        Glyph.Bell -> {
            path {
                moveTo(5f, 17f); lineTo(19f, 17f); cubicTo(17.5f, 15.5f, 17.5f, 13f, 17.5f, 11f)
                cubicTo(17.5f, 7.5f, 15f, 5f, 12f, 5f); cubicTo(9f, 5f, 6.5f, 7.5f, 6.5f, 11f)
                cubicTo(6.5f, 13f, 6.5f, 15.5f, 5f, 17f); close()
            }
            line(10f, 20f, 14f, 20f)
        }
        Glyph.Conflict -> {
            path { moveTo(4f, 8f); lineTo(16f, 8f); moveTo(13f, 5f); lineTo(16f, 8f); lineTo(13f, 11f) }
            path { moveTo(20f, 16f); lineTo(8f, 16f); moveTo(11f, 13f); lineTo(8f, 16f); lineTo(11f, 19f) }
        }
        Glyph.Lock -> {
            drawRoundRect(color, Offset(5f, 10.5f), Size(14f, 10f), CornerRadius(2.5f), style = stroke)
            path { moveTo(8f, 10.5f); lineTo(8f, 7.5f); cubicTo(8f, 2.5f, 16f, 2.5f, 16f, 7.5f); lineTo(16f, 10.5f) }
        }
        Glyph.Heart, Glyph.HeartFilled -> {
            val shape = Path().apply {
                moveTo(12f, 20f); cubicTo(12f, 20f, 3.5f, 15f, 3.5f, 9.2f); cubicTo(3.5f, 6.5f, 5.6f, 4.8f, 8f, 4.8f)
                cubicTo(9.8f, 4.8f, 11.2f, 5.9f, 12f, 7.3f); cubicTo(12.8f, 5.9f, 14.2f, 4.8f, 16f, 4.8f)
                cubicTo(18.4f, 4.8f, 20.5f, 6.5f, 20.5f, 9.2f); cubicTo(20.5f, 15f, 12f, 20f, 12f, 20f); close()
            }
            if (glyph == Glyph.HeartFilled) drawPath(shape, color)
            drawPath(shape, color, style = stroke)
        }
        Glyph.Home -> path { moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f); lineTo(20f, 20f); lineTo(14.5f, 20f); lineTo(14.5f, 14f); lineTo(9.5f, 14f); lineTo(9.5f, 20f); lineTo(4f, 20f); close() }
        Glyph.User -> {
            drawCircle(color, 4f, Offset(12f, 8f), style = stroke)
            path { moveTo(4.5f, 20f); cubicTo(5.5f, 16f, 8.5f, 14f, 12f, 14f); cubicTo(15.5f, 14f, 18.5f, 16f, 19.5f, 20f) }
        }
        Glyph.Sun -> {
            drawCircle(color, 4f, Offset(12f, 12f), style = stroke)
            line(12f, 2.5f, 12f, 5f); line(12f, 19f, 12f, 21.5f); line(2.5f, 12f, 5f, 12f); line(19f, 12f, 21.5f, 12f)
            line(5.3f, 5.3f, 7f, 7f); line(17f, 17f, 18.7f, 18.7f); line(18.7f, 5.3f, 17f, 7f); line(7f, 17f, 5.3f, 18.7f)
        }
        Glyph.News -> {
            drawRoundRect(color, Offset(4f, 4f), Size(16f, 16f), CornerRadius(3f), style = stroke)
            line(8f, 9f, 16f, 9f); line(8f, 13f, 16f, 13f); line(8f, 17f, 13f, 17f)
        }
    }
}
