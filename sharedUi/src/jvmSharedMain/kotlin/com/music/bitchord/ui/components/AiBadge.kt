package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import com.music.bitchord.data.aimusic.AiMusicFilter

/** How see-through the badge is: it sits beside a name and must not compete with it. */
const val AI_BADGE_ALPHA = 0.5f

/**
 * The AI badge: a small outlined tag reading "AI", drawn after the name of an
 * artist that is marked as AI music (by hand, on a community list, or by
 * Spotify's AI Persona label). It is [color] at 50% opacity, as tall as the
 * line of [fontSize] text it follows.
 */
@Composable
fun AiBadge(color: Color, fontSize: TextUnit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val height = with(density) { (fontSize.toDp() * 0.9f).coerceAtLeast(10.dp) }
    Icon(
        imageVector = AiBadgeGlyph,
        contentDescription = "AI",
        tint = color.copy(alpha = color.alpha * AI_BADGE_ALPHA),
        modifier = modifier.height(height).width(height * 1.5f),
    )
}

/**
 * [AiBadge] with a gap of its own in front, for rows that put it straight after
 * a name; nothing at all when [show] is false.
 */
@Composable
fun AiBadgeAfterName(show: Boolean, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier) {
    if (show) AiBadge(color, fontSize, modifier.padding(start = 6.dp))
}

/**
 * Re-reads the badge state when a list, a mark or an AI Persona label changes:
 * read it in the composable that asks [AiMusicFilter] whether to show a badge.
 */
@Composable
fun rememberAiFlags(): Int = AiMusicFilter.flags.collectAsState().value

/** The 24 x 16 tag: a rounded outline, an "A" and an "I", all in one 1.5 stroke. */
private val AiBadgeGlyph: ImageVector by lazy {
    ImageVector.Builder(
        name = "AiBadge",
        defaultWidth = 24.dp,
        defaultHeight = 16.dp,
        viewportWidth = 24f,
        viewportHeight = 16f,
    ).apply {
        val ink = SolidColor(Color.Black)
        // The outline: x 0.75, y 0.75, 22.5 by 14.5, corners 3.25.
        path(
            stroke = ink,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Miter,
        ) {
            moveTo(4f, 0.75f)
            horizontalLineTo(20f)
            arcTo(3.25f, 3.25f, 0f, false, true, 23.25f, 4f)
            verticalLineTo(12f)
            arcTo(3.25f, 3.25f, 0f, false, true, 20f, 15.25f)
            horizontalLineTo(4f)
            arcTo(3.25f, 3.25f, 0f, false, true, 0.75f, 12f)
            verticalLineTo(4f)
            arcTo(3.25f, 3.25f, 0f, false, true, 4f, 0.75f)
            close()
        }
        // The "A" and its bar.
        path(
            stroke = ink,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6.55f, 11.4f)
            lineTo(9.55f, 4.6f)
            lineTo(12.55f, 11.4f)
            moveTo(7.6f, 9.35f)
            lineTo(11.5f, 9.35f)
        }
        // The "I".
        path(
            stroke = ink,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(16f, 4.6f)
            lineTo(16f, 11.4f)
        }
    }.build()
}
