package com.costafotiadis.deckard.looks

import androidx.compose.runtime.Composable
import com.costafotiadis.deckard.looks.both.BothLook
import com.costafotiadis.deckard.looks.oldman.OldManLook
import com.costafotiadis.deckard.looks.paper.PaperLook
import com.costafotiadis.deckard.looks.pencil.PencilLook
import com.costafotiadis.deckard.looks.slop.SlopLook
import com.costafotiadis.deckard.looks.today.TodayLook
import com.costafotiadis.deckard.looks.word.WordLook

/**
 * One direction the product could take (COS-452). [key] is what `scripts/looks` and the intent
 * extras of [LooksActivity] call it.
 */
enum class Look(val key: String, val title: String, val ui: LookUi) {
    Both("both", "The old man's pencil", BothLook),
    Pencil("pencil", "Red pencil", PencilLook),
    Word("word", "One word", WordLook),
    OldMan("oldman", "The old man", OldManLook),
    Paper("paper", "By hand, by machine", PaperLook),
    Slop("slop", "Slop", SlopLook),
    Today("today", "Today", TodayLook),
    ;

    companion object {
        /** The look called [key], or the first one when nothing is called that. */
        fun of(key: String?): Look = entries.firstOrNull { it.key == key } ?: entries.first()
    }
}

/**
 * Everything a look has to draw. The overlay parts are functions of the [Stage]'s clock, so a run can
 * be held at any moment for a screenshot or stepped through for a clip.
 */
interface LookUi {

    /** What waits at the left edge of every app, inside a window of [TAB_WIDTH] by [TAB_HEIGHT]. */
    @Composable
    fun Tab(stage: Stage)

    /** Everything a run puts over the app in front, from the double tap until it is dismissed. */
    @Composable
    fun Overlay(stage: Stage)

    /** The screen that asks for the two permissions and starts him. */
    @Composable
    fun Setup(model: AppScreensModel)

    /** The screen with what can be changed. */
    @Composable
    fun Settings(model: AppScreensModel)
}
