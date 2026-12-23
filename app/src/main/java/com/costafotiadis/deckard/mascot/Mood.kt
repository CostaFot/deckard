package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.costafotiadis.deckard.pencil.mix
import com.costafotiadis.deckard.slop.SlopLabel

/**
 * Everything on his face that can move, so that any two moods have every mood between them. Lids go from
 * 0, wide open, to 1, shut. A brow is how high it sits and how far it is turned.
 */
@Immutable
internal data class Mood(
    val look: Offset = Offset.Zero,
    val leftLid: Float = 0.12f,
    val rightLid: Float = 0.12f,
    val leftBrow: Offset = Offset(-28f, -2f),
    val rightBrow: Offset = Offset(-28f, 2f),
    val happy: Float = 0f,
    val frown: Float = 0f,
    val skew: Float = 0f,
    val hat: HatColor = HatColor.Blue,
) {
    /** This mood on its way to [other], [f] of it. */
    fun towards(other: Mood, f: Float): Mood = Mood(
        look = mix(look, other.look, f),
        leftLid = mix(leftLid, other.leftLid, f),
        rightLid = mix(rightLid, other.rightLid, f),
        leftBrow = mix(leftBrow, other.leftBrow, f),
        rightBrow = mix(rightBrow, other.rightBrow, f),
        happy = mix(happy, other.happy, f),
        frown = mix(frown, other.frown, f),
        skew = mix(skew, other.skew, f),
        hat = hat.towards(other.hat, f),
    )

    /** The same mood with his eyes [f] of the way shut. */
    fun blinking(f: Float): Mood = copy(leftLid = mix(leftLid, 1f, f), rightLid = mix(rightLid, 1f, f))

    companion object {
        /** Looking about for the post. */
        val Looking = Mood(leftBrow = Offset(-31f, -4f), rightBrow = Offset(-31f, 4f), leftLid = 0.05f, rightLid = 0.05f)

        /** Reading it. */
        val Reading = Mood(
            look = Offset(0f, 0.75f),
            leftLid = 0.33f,
            rightLid = 0.33f,
            leftBrow = Offset(-24f, 5f),
            rightBrow = Offset(-24f, -5f),
        )

        /** Having come to nothing. */
        val Sorry = Mood(
            look = Offset(0.25f, 0.1f),
            leftLid = 0.24f,
            rightLid = 0.24f,
            leftBrow = Offset(-29f, -13f),
            rightBrow = Offset(-29f, 13f),
            frown = 0.55f,
        )

        /** What he makes of a text. The hat goes with it, so it can be read from across the room. */
        fun of(label: SlopLabel): Mood = when (label) {
            SlopLabel.AI -> Mood(
                look = Offset(0f, 0.1f),
                leftLid = 0.5f,
                rightLid = 0.5f,
                leftBrow = Offset(-20f, 12f),
                rightBrow = Offset(-20f, -12f),
                frown = 1f,
                hat = HatColor.Red,
            )

            SlopLabel.ASSISTED -> Mood(
                look = Offset(0.8f, 0.1f),
                leftLid = 0.46f,
                rightLid = 0.04f,
                leftBrow = Offset(-20f, 8f),
                rightBrow = Offset(-36f, 9f),
                skew = 1f,
                hat = HatColor.Amber,
            )

            SlopLabel.HUMAN -> Mood(
                leftBrow = Offset(-34f, -8f),
                rightBrow = Offset(-34f, 8f),
                happy = 1f,
                hat = HatColor.Green,
            )
        }
    }
}

/** What his hat is made of, the same in the shade, and what can be read on it. */
@Immutable
internal data class HatColor(val cloth: Color, val shade: Color, val lettering: Color = Color.White) {

    /** This colour on its way to [other], [f] of it. */
    fun towards(other: HatColor, f: Float): HatColor = HatColor(
        cloth = lerp(cloth, other.cloth, f.coerceIn(0f, 1f)),
        shade = lerp(shade, other.shade, f.coerceIn(0f, 1f)),
        lettering = other.lettering,
    )

    companion object {
        /** What he wears until he knows. */
        val Blue = HatColor(Color(0xFF3D4796), Color(0xFF2C3474))
        val Red = HatColor(Color(0xFFD8402F), Color(0xFFA92B1E))
        val Amber = HatColor(Color(0xFFE5A02B), Color(0xFFB87914), lettering = Color(0xFF1C2036))
        val Green = HatColor(Color(0xFF1F8F63), Color(0xFF136B48))
    }
}
