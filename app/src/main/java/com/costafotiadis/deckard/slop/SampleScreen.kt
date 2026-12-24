package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem

/**
 * A made-up screen of a made-up feed, to find out whether a model can tell a post from what goes around it.
 * Nobody ever gets to see it. It has what a model that is not up to it gets wrong: a second post, an advert, and
 * a post in two pieces with the middle of the screen in between.
 */
internal object SampleScreen {

    private const val FIRST_PARAGRAPH = "We gave up on the big oven today. It has been with us for eleven years and it took two of us " +
        "to get the door shut this morning, so the rye went in an hour late and half the street stood outside waiting for it."

    private const val SECOND_PARAGRAPH = "The new one comes on Thursday. Until then there is only flatbread and whatever fits into the " +
        "oven I have at home. Come anyway, the coffee machine still works and my sister has promised to bake something with plums."

    /** The text in the middle, which is the one right answer. */
    const val POST = "$FIRST_PARAGRAPH\n\n$SECOND_PARAGRAPH"

    val screen = ScreenText(
        items = listOf(
            ScreenTextItem("Home", 80, 140),
            ScreenTextItem("Priya Nair", 200, 250),
            ScreenTextItem("Nurse, mostly nights · 3h", 255, 300),
            ScreenTextItem(
                "Somebody left a jigsaw puzzle in the waiting room with a note that says one piece is missing. Four strangers have " +
                    "been at it since midnight and nobody has looked at their phone once.",
                320,
                620,
            ),
            ScreenTextItem("14 likes", 640, 690),
            ScreenTextItem("Comment", 640, 690),
            ScreenTextItem("Tom Okafor", 780, 830),
            ScreenTextItem("Runs a small bakery · 5h", 835, 880),
            ScreenTextItem(FIRST_PARAGRAPH, 900, 1190),
            ScreenTextItem(SECOND_PARAGRAPH, 1210, 1500),
            ScreenTextItem("52 likes", 1520, 1570),
            ScreenTextItem("Comment", 1520, 1570),
            ScreenTextItem("Sponsored", 1660, 1700),
            ScreenTextItem("Lindqvist Shoes", 1705, 1750),
            ScreenTextItem("Walk further this winter. Our lined boots are made to be mended, and the first repair is on us.", 1770, 1900),
            ScreenTextItem("Shop now", 1920, 1980),
            ScreenTextItem("Notifications", 2300, 2360),
            ScreenTextItem("Profile", 2300, 2360),
        ),
        height = 2400,
    )
}
