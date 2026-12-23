package com.costafotiadis.deckard.keys

/** What there is of a key, without the key itself. */
sealed interface KeyState {
    data object Missing : KeyState

    /** It came with the build, out of `local.properties`. Only a debug build has any. */
    data object BuiltIn : KeyState

    /** Somebody pasted it in. [ending] is how it ends, to tell it from another. */
    data class Saved(val ending: String) : KeyState
}
