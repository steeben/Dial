package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * The layout direction of the app around the player.
 *
 * The player itself is always laid out left to right (see
 * [playerLayoutDirections]). Its drawers and dialogs are app screens, not
 * playback controls, so they get this direction back (see
 * [InAppLayoutDirection]).
 */
val LocalAppLayoutDirection = staticCompositionLocalOf { LayoutDirection.Ltr }

/**
 * The values that keep the player left to right on a right-to-left phone
 * (Arabic, Hebrew). Give them to the CompositionLocalProvider that mounts
 * [NowPlayingScreen].
 *
 * The player puts its parts at left-to-right positions that it calculates
 * itself: the sleeve, the banner, the header thumbnail and the flight to the
 * mini player. Mirrored, the sleeve went off the right edge of the screen
 * (issue #184). The credit line, the time labels and the transport controls
 * also changed order. Playback controls and the timeline are not mirrored in
 * right-to-left layouts (Material Design, bidirectionality), so this is also
 * what the player should do. Text still aligns by its own script.
 *
 * Read in composition, before the provider applies them: the app's own
 * direction goes into [LocalAppLayoutDirection].
 */
@Composable
fun playerLayoutDirections(): Array<ProvidedValue<*>> = arrayOf(
    LocalAppLayoutDirection provides LocalLayoutDirection.current,
    LocalLayoutDirection provides LayoutDirection.Ltr,
)

/** Runs [content] in the app's own layout direction, for what the player opens over itself. */
@Composable
internal fun InAppLayoutDirection(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LocalAppLayoutDirection.current,
        content = content,
    )
}
