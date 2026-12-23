package com.costafotiadis.deckard.pencil

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** How far through a move that starts at [from] and lasts [length] the time [t] is, from 0 to 1. */
internal fun ramp(t: Float, from: Float, length: Float, easing: Easing = FastOutSlowInEasing): Float =
    easing.transform(((t - from) / length).coerceIn(0f, 1f))

/** A spring let go at [from]: 0 before it, past 1 at the overshoot, 1 once it has settled. */
internal fun springy(t: Float, from: Float, stiffness: Float = 15f, damping: Float = 9f): Float {
    val s = (t - from) / 1_000f
    if (s <= 0f) return 0f
    return 1f - exp(-damping * s) * (cos(stiffness * s) + damping / stiffness * sin(stiffness * s))
}

/** The way from [a] to [b], [f] of it. */
internal fun mix(a: Float, b: Float, f: Float): Float = a + (b - a) * f

/** The way from [a] to [b], [f] of it. */
internal fun mix(a: Offset, b: Offset, f: Float): Offset = a + (b - a) * f
