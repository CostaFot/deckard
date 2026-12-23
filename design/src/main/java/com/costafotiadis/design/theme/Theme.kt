package com.costafotiadis.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Deckard's look as a Material scheme, so that stock components inherit it and nothing has to be handed to
 * them where they are used. A card is the surface, what he says over another app is
 * `surfaceContainerLow`, the chips on that are `surfaceContainerHigh`, and the blue of his hat is the
 * primary. The background is the lower end of the [Sky], for a page that has not drawn it yet.
 */
private val ByDay = lightColorScheme(
    primary = HatBlue,
    onPrimary = White,
    primaryContainer = PaleBlue,
    onPrimaryContainer = InkByDay,
    inversePrimary = PaleBlue,
    secondary = MutedByDay,
    onSecondary = White,
    secondaryContainer = ChipByDay,
    onSecondaryContainer = InkByDay,
    tertiary = HatBlue,
    onTertiary = White,
    tertiaryContainer = PaleBlue,
    onTertiaryContainer = InkByDay,
    error = WrongByDay,
    onError = White,
    background = SkyByDay.bottom,
    onBackground = InkByDay,
    surface = White,
    onSurface = InkByDay,
    surfaceVariant = ChipByDay,
    onSurfaceVariant = MutedByDay,
    surfaceTint = HatBlue,
    surfaceDim = ChipByDay,
    surfaceBright = White,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = ChipByDay,
    surfaceContainerHighest = ChipByDay,
    outline = MutedByDay,
    outlineVariant = LineByDay,
    inverseSurface = InkByDay,
    inverseOnSurface = White,
)

private val ByNight = darkColorScheme(
    primary = HatBlueByNight,
    onPrimary = White,
    primaryContainer = HatBlue,
    onPrimaryContainer = InkByNight,
    inversePrimary = HatBlue,
    secondary = MutedByNight,
    onSecondary = CardByNight,
    secondaryContainer = ChipByNight,
    onSecondaryContainer = InkByNight,
    tertiary = HatBlueByNight,
    onTertiary = White,
    tertiaryContainer = HatBlue,
    onTertiaryContainer = InkByNight,
    error = WrongByNight,
    onError = CardByNight,
    background = SkyByNight.bottom,
    onBackground = InkByNight,
    surface = CardByNight,
    onSurface = InkByNight,
    surfaceVariant = LineByNight,
    onSurfaceVariant = MutedByNight,
    surfaceTint = HatBlueByNight,
    surfaceDim = SpeechByNight,
    surfaceBright = LineByNight,
    surfaceContainerLowest = SkyByNight.top,
    surfaceContainerLow = SpeechByNight,
    surfaceContainer = CardByNight,
    surfaceContainerHigh = ChipByNight,
    surfaceContainerHighest = LineByNight,
    outline = MutedByNight,
    outlineVariant = LineByNight,
    inverseSurface = InkByNight,
    inverseOnSurface = CardByNight,
)

private val LocalSky = staticCompositionLocalOf { SkyByDay }

@Composable
fun AppTheme(
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSky provides if (useDarkTheme) SkyByNight else SkyByDay) {
        MaterialTheme(
            colorScheme = if (useDarkTheme) ByNight else ByDay,
            typography = DeckardTypography,
            content = content,
        )
    }
}

/** The sky that goes with the current [AppTheme], reached the way the colour scheme is. */
val MaterialTheme.sky: Sky
    @Composable
    @ReadOnlyComposable
    get() = LocalSky.current
