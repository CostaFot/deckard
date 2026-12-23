package com.costafotiadis.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Deckard's palette: an afternoon sky by day and a starry one by night, with cards on it that he can look
 * over the top of. The one accent is the blue of his hat. What he makes of a text has colours of its own,
 * and those are the hat's business: they are drawn, not themed, and are the same by day and by night.
 */

internal val HatBlue = Color(0xFF3D4796)
internal val HatBlueByNight = Color(0xFF5260BE)
internal val White = Color(0xFFFFFFFF)

internal val InkByDay = Color(0xFF1C2036)
internal val MutedByDay = Color(0xFF5D6581)
internal val LineByDay = Color(0xFFE4E8F4)
internal val ChipByDay = Color(0xFFE9ECF6)
internal val PaleBlue = Color(0xFFDCE2F8)

internal val InkByNight = Color(0xFFF1F2F8)
internal val MutedByNight = Color(0xFFB2B9D2)
internal val LineByNight = Color(0xFF3D4674)
internal val CardByNight = Color(0xFF2A3259)
internal val SpeechByNight = Color(0xFF23283D)
internal val ChipByNight = Color(0xFF333A57)

internal val WrongByDay = Color(0xFFB3301F)
internal val WrongByNight = Color(0xFFFF9C8C)

/**
 * What is behind the cards: a colour at the [top] of the screen on its way to one at the [bottom], and stars
 * in it at night. It is no role of the Material scheme, which knows backgrounds of one colour only.
 */
@Immutable
data class Sky(val top: Color, val bottom: Color, val hasStars: Boolean)

internal val SkyByDay = Sky(top = Color(0xFFC3D2F5), bottom = Color(0xFFE7ECFB), hasStars = false)
internal val SkyByNight = Sky(top = Color(0xFF0D1124), bottom = Color(0xFF171D3C), hasStars = true)
