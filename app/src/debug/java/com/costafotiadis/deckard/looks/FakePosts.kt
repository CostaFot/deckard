package com.costafotiadis.deckard.looks

import com.costafotiadis.deckard.mascot.UiSlopVerdict
import com.costafotiadis.deckard.slop.SlopLabel

/** A run of text with one author: a person, or a machine. */
data class Passage(val text: String, val byMachine: Boolean)

/** A made-up post by a made-up person, with the verdict a detector could have given it. */
data class FakePost(
    val id: String,
    val author: String,
    val about: String,
    val ago: String,
    val likes: Int,
    val replies: Int,
    val avatar: Long,
    val passages: List<Passage>,
    val label: SlopLabel,
    val confidence: String,
) {
    val text: String = passages.joinToString("\n\n") { it.text }

    val words: Int = text.split(Regex("\\s+")).count { it.isNotBlank() }

    /** The share a person wrote, out of 100. */
    val human: Int = run {
        val byHand = passages.filterNot { it.byMachine }.sumOf { it.text.split(Regex("\\s+")).size }
        Math.round(byHand * 100f / words)
    }

    val machine: Int = 100 - human

    /** The one word every look has for this verdict. */
    val word: String = when (label) {
        SlopLabel.AI -> "AI"
        SlopLabel.ASSISTED -> "Mixed"
        SlopLabel.HUMAN -> "Human"
    }

    /** What the old man says about it, in the voice he already has. */
    val remark: String = when (label) {
        SlopLabel.AI -> "Slop, my son."
        SlopLabel.ASSISTED -> "Someone started this. Something else finished it."
        SlopLabel.HUMAN -> "A person wrote this. You don't see that often."
    }

    /** The same verdict in the shape the current report card takes. */
    fun asVerdict(): UiSlopVerdict = UiSlopVerdict(
        label = label,
        summary = "",
        predictionShort = word,
        headline = when (label) {
            SlopLabel.AI -> "AI Generated"
            SlopLabel.ASSISTED -> "Mixed"
            SlopLabel.HUMAN -> "Fully Human Written"
        },
        prediction = "",
        fractionAi = machine / 100.0,
        fractionAiAssisted = 0.0,
        fractionHuman = human / 100.0,
        numAiSegments = passages.count { it.byMachine },
        numAiAssistedSegments = 0,
        numHumanSegments = passages.count { !it.byMachine },
        dashboardLink = "https://example.com/made-up",
        version = "4.0",
        wordCount = words,
        cutFrom = null,
        analyzedText = text,
        confidence = confidence,
    )
}

/** Three posts nobody wrote, one for each verdict. */
object FakePosts {

    val machine = FakePost(
        id = "ai",
        author = "Marla Voss",
        about = "Head of People at Brightline",
        ago = "2h",
        likes = 1204,
        replies = 86,
        avatar = 0xFF7C5CFF,
        passages = listOf(
            Passage(
                "Yesterday a barista taught me more about leadership than ten years of management books.\n\n" +
                    "She didn't just remember my order. She remembered my daughter's name.\n\n" +
                    "People don't leave companies. They leave places where nobody looks up.\n\n" +
                    "So now I open every stand-up with one question: who haven't we seen this week?\n\n" +
                    "It isn't about coffee. It's about presence.",
                byMachine = true,
            ),
        ),
        label = SlopLabel.AI,
        confidence = "High",
    )

    val mixed = FakePost(
        id = "mixed",
        author = "Ines Duarte",
        about = "Fourth floor, faces south",
        ago = "5h",
        likes = 58,
        replies = 11,
        avatar = 0xFF2A9D74,
        passages = listOf(
            Passage(
                "We repotted the whole balcony on Sunday. Four hours, two bags of compost and one very " +
                    "unhappy cat. The basil was dead already, so that's not on us.",
                byMachine = false,
            ),
            Passage(
                "Urban gardening isn't just a hobby. It's a quiet act of resilience. Every pot is a " +
                    "promise, and every leaf is a lesson in patience. Whether you're a seasoned grower " +
                    "or just getting started, remember: growth takes time.",
                byMachine = true,
            ),
        ),
        label = SlopLabel.ASSISTED,
        confidence = "Medium",
    )

    val human = FakePost(
        id = "human",
        author = "Pete Hallam",
        about = "Gets the 7:42",
        ago = "41m",
        likes = 23,
        replies = 9,
        avatar = 0xFFE07A3F,
        passages = listOf(
            Passage(
                "Heating on the 7:42 stuck on full again. Whole carriage in shirtsleeves in December, " +
                    "one lad eating a choc ice. Third week running.\n\n" +
                    "I rang the number on the poster, got a recording telling me to email, and the email " +
                    "bounced.\n\n" +
                    "If you get on at Kelsall, the last carriage is the cold one. The old boy by the door " +
                    "does a decent commentary.",
                byMachine = false,
            ),
        ),
        label = SlopLabel.HUMAN,
        confidence = "High",
    )

    val all = listOf(human, machine, mixed)

    /** The post called [id], or the machine's when nothing is. */
    fun of(id: String?): FakePost = all.firstOrNull { it.id == id } ?: machine
}
