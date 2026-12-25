package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Immutable
import com.costafotiadis.deckard.pencil.mix

/**
 * How he is there behind an edge: his face, how much further up he has come than he usually does, in his own
 * units, how far he leans over, and how firmly he holds on.
 */
@Immutable
internal data class Pose(val mood: Mood, val rise: Float = 0f, val turn: Float = -2f, val grip: Float = 1f) {

    /** This pose on its way to [other], [f] of it. */
    fun towards(other: Pose, f: Float): Pose = Pose(
        mood = mood.towards(other.mood, f),
        rise = mix(rise, other.rise, f),
        turn = mix(turn, other.turn, f),
        grip = mix(grip, other.grip, f),
    )
}

/** Something he does behind an edge. It is over after [lasts] milliseconds, and he keeps the last [Pose] of it. */
@Immutable
internal interface Act {
    val lasts: Float

    /** His pose [t] milliseconds into it. */
    fun at(t: Float): Pose
}

/** Nothing but being there. */
@Immutable
internal data class Still(val pose: Pose) : Act {
    constructor(mood: Mood) : this(Pose(mood))

    override val lasts: Float get() = 0f

    override fun at(t: Float): Pose = pose
}
