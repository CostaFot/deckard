package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppRulesTest {

    @Test
    fun `takes the labels off a card in the Reddit feed`() {
        assertEquals(
            "Lost in Rome\n\nWe landed at noon, tired, and\nnever went back",
            withoutRedditLabels(
                "From travel, Posted 3 hours ago, Lost in Rome, Flair: Story, We landed at noon, tired, and\nnever went back, " +
                    "1.2k upvotes, 4 comments, Reposted 0 times",
            ),
        )
        assertEquals(
            "A weekly thread",
            withoutRedditLabels(
                "From AutoModerator, App, This account is automated, Posted 2 days ago, A weekly thread, 1 upvote, 1 comment, Reposted 1 time",
            ),
        )
        assertEquals("We built it", withoutRedditLabels("From jane, Posted 3 days ago, We built it, Flair: Discussion, 6 upvotes, 3 comments"))
        assertEquals(
            "The court has decided",
            withoutRedditLabels("From ann, Posted 1 day ago, Link domain: bbc.com, The court has decided, Image gallery, 0 upvotes, 0 comments"),
        )
    }

    @Test
    fun `takes the labels off an advert on Reddit`() {
        assertEquals("Buy this, now", withoutRedditLabels("From shop, Promoted post, Buy this, now, Video, 0 upvotes, 0 comments"))
        assertEquals("Buy this, now", withoutRedditLabels("Ad from shop, Promoted, Buy this, now"))
    }

    @Test
    fun `a label by itself leaves nothing`() {
        listOf(
            "Level 2 comment by jane, [Author], 17 hours ago, 25 votes, 1 award",
            "Posted by u/jane, Posted in r/travel, 18 hours ago, 0 votes, 33 comments, 1 share",
            "Profile Badge for the Achievement Top 1% Commenter",
            "-2 votes",
            "8434 votes, 112 comments, 4 Heartwarming awards, 569 shares",
            "1 of 20, Image, in image gallery",
            "Show breakdown for poll option: Yes, but not today. Vote count: 1.5k",
        ).forEach { assertEquals(it, "", withoutRedditLabels(it)) }
    }

    @Test
    fun `text without labels is not mistaken for a card`() {
        listOf(
            "From what I remember, he posted it, then left.",
            "3 votes is all it got, which says a lot",
            "1 of 20 people I asked had an image in the gallery",
            "Technical question",
        ).forEach { assertNull(it, withoutRedditLabels(it)) }
    }

    @Test
    fun `Reddit gives the comment in the middle without its labels`() {
        val post = find(
            REDDIT,
            list(),
            row(300, 900),
            words("Level 1 comment by jane, 2 hours ago, 3 votes", 300, 400),
            words("Somebody else said something quite different here", 400, 800),
            row(920, 1500),
            words("Level 2 comment by john, 1 hour ago, 5 votes", 920, 1000),
            words("Edited", 1000, 1050),
            words("The first half of what he said", 1050, 1200),
            words("and the other half of it too", 1210, 1400),
            words("5 votes", 1400, 1500),
        )

        assertEquals(listOf("Edited", "The first half of what he said", "and the other half of it too"), post?.pieces)
        assertEquals("The first half of what he said\n\nand the other half of it too", post?.text)
    }

    @Test
    fun `Reddit gives a comment without what its author has next to their name`() {
        val post = find(
            REDDIT,
            list(),
            row(300, 1500),
            words("Level 1 comment by jane, Moderator, [Moderator | Modern History | The Americas], 6 years ago, 1 vote, Pinned", 300, 400),
            words("Moderator | Modern History  | The Americas", 400, 450),
            words("What she wrote about [Modern History], all of it", 450, 1400),
            words("1 vote", 1400, 1500),
        )

        assertEquals(listOf("What she wrote about [Modern History], all of it"), post?.pieces)
        assertEquals("What she wrote about [Modern History], all of it", post?.text)
    }

    @Test
    fun `every sentence of a comment on Reddit is certain, and in a post only the long ones are`() {
        fun findUnder(label: String) = find(
            REDDIT,
            list(),
            row(300, 1500),
            words(label, 300, 400),
            words("Locked", 400, 450),
            words("I agree with all of that.", 450, 600),
            words("Mostly.", 600, 650),
            words(LONG, 650, 1400),
            words("5 votes", 1400, 1500),
        )

        val comment = findUnder("Level 3 comment by jane, 10 days ago, 29 votes")
        assertEquals(listOf("I agree with all of that.", "Mostly.", LONG), comment?.certain)
        assertEquals("I agree with all of that.\n\nMostly.\n\n$LONG", comment?.text)
        assertEquals(listOf(LONG), findUnder("Posted by u/jane, 5 days ago, 69 votes, 84 comments")?.certain)
    }

    @Test
    fun `Reddit says where to scroll for the rest of a post or a comment that is cut off`() {
        val label = words("Level 1 comment by jane, 2 hours ago, 3 votes", 280, 400)
        val votes = words("3 votes", 2300, HEIGHT)
        fun listIn(vararg entry: NodeText, isMoreAbove: Boolean = true, isMoreBelow: Boolean = true) =
            find(REDDIT, node(null), list().copy(above = isMoreAbove, below = isMoreBelow), row(280, HEIGHT), *entry)?.list

        assertEquals(1, listIn(label, words(LONG, 400, HEIGHT)))
        assertEquals(1, listIn(words(LONG, 280, 2300), votes))
        assertEquals(1, listIn(words(LONG, 280, HEIGHT)))
        assertNull(listIn(label, words(LONG, 400, 2300), votes))
        assertNull(listIn(words(LONG, 280, HEIGHT), isMoreAbove = false, isMoreBelow = false))
        assertNull(listIn(words("From travel, Posted 3 hours ago, Lost in Rome, 12 upvotes, 4 comments", 280, HEIGHT)))
    }

    @Test
    fun `Reddit gives an open post whole when it scrolls by itself, on a page of a pager`() {
        val post = find(
            REDDIT,
            node(null, bottom = HEIGHT, scrolls = true, type = PAGER),
            node(null, bottom = HEIGHT, depth = 1),
            node(null, top = 280, bottom = HEIGHT, depth = 2, scrolls = true),
            node(null, top = 280, bottom = 1700, depth = 3, scrolls = true),
            node("Posted by u/jane, 5 days ago, 69 votes, 84 comments", top = 280, bottom = 400, depth = 4),
            node("How much does it matter?", top = 420, bottom = 500, depth = 4),
            node("The first paragraph of what she wrote", top = 520, bottom = 1100, depth = 4),
            node("and the second paragraph of what she wrote", top = 1120, bottom = 1700, depth = 4),
            node("Level 1 comment by john, 4 days ago, 1 vote", top = 1720, bottom = 1800, depth = 3),
        )

        assertEquals(
            "How much does it matter?\n\nThe first paragraph of what she wrote\n\nand the second paragraph of what she wrote",
            post?.text,
        )
    }

    @Test
    fun `Reddit gives a long comment when its author is off the screen, and not the next one`() {
        val post = find(
            REDDIT,
            list(),
            row(280, 1900),
            words(LONG, 280, 1900),
            row(1920, 2300),
            words("Level 1 comment by john, 1 hour ago, 5 votes", 1920, 2000),
            words("Somebody else said something quite different here", 2000, 2300),
        )

        assertEquals(LONG, post?.text)
    }

    @Test
    fun `Reddit gives a long post that fills the screen, also when it scrolls by itself`() {
        val post = find(
            REDDIT,
            list(),
            node(null, top = 280, bottom = HEIGHT, depth = 1, scrolls = true),
            words(LONG, 280, 1300),
            words("and one more paragraph of it", 1320, HEIGHT),
        )

        assertEquals("$LONG\n\nand one more paragraph of it", post?.text)
        assertEquals(listOf(LONG), post?.certain)
    }

    @Test
    fun `Reddit passes over a strip between posts for the closest one`() {
        val post = find(
            REDDIT,
            list(),
            row(300, 1100),
            words("From jane, Posted 1 day ago, The post above, 3 upvotes, 1 comment", 300, 1100),
            row(1110, 1180),
            words("Recommended for you", 1110, 1180),
            node(null, top = 1180, bottom = 1700, depth = 1, scrolls = true),
            node(LONG, top = 1180, bottom = 1700, left = 40, right = 700, depth = 2),
            node(LONG, top = 1180, bottom = 1700, left = 720, right = WIDTH, depth = 2),
            row(1720, 2300),
            words("From john, Posted 1 day ago, The post below, 3 upvotes, 1 comment", 1720, 2300),
        )

        assertEquals(RulesPost(listOf("The post above"), "The post above"), post?.wherever())
    }

    @Test
    fun `LinkedIn gives what the author of the post in the middle wrote, even when a picture is what is there`() {
        val post = find(
            LINKEDIN,
            list(),
            row(300, 1800),
            words("Jane Smith", 300, 400),
            words("What Jane wrote, all of it, from start to end", 400, 600),
            words("Comment", 1700, 1800),
            row(1820, 2300),
            words(LONG, 1820, 2300),
        )

        assertEquals(certain("What Jane wrote, all of it, from start to end"), post?.wherever())
    }

    @Test
    fun `LinkedIn gives the post in the middle when its bars have made way for the feed`() {
        val post = find(
            LINKEDIN,
            node(null, bottom = HEIGHT, type = SCROLL_VIEW, scrolls = true),
            node("Search", bottom = 100, depth = 1),
            node(null, top = 110, bottom = HEIGHT, depth = 1, scrolls = true),
            node(null, top = 110, bottom = 900, depth = 2),
            node("Jane Smith", top = 110, bottom = 200, depth = 3),
            node("$LONG and more", top = 200, bottom = 900, depth = 3),
            node(null, top = 920, bottom = 2300, depth = 2),
            node("Kim Jones", top = 920, bottom = 1000, depth = 3),
            node(LONG, top = 1000, bottom = 2300, depth = 3),
        )

        assertEquals(certain(LONG), post?.wherever())
    }

    @Test
    fun `LinkedIn gives a comment when the button that sorts them is in the middle`() {
        val post = find(
            LINKEDIN,
            list(),
            row(1160, 1240),
            words("Most relevant", 1160, 1240),
            row(1260, 1700),
            words("Jane Smith", 1260, 1310),
            words(LONG, 1370, 1600),
            words("Reply", 1600, 1700),
        )

        assertEquals(certain(LONG), post?.wherever())
    }

    @Test
    fun `LinkedIn gives the closest of the two when a post passes on another one`() {
        fun post(first: String, second: String, secondTop: Int) = find(
            LINKEDIN,
            list(),
            row(300, 2300),
            words("Jane Smith", 300, 440),
            words(first, 450, 600),
            words("Kim Jones", secondTop - 100, secondTop - 10),
            words(second, secondTop, 2200),
        )
        val longer = "$LONG and more"

        assertEquals(certain(LONG), post(LONG, longer, secondTop = 1900)?.wherever())
        assertEquals(certain(longer), post(LONG, longer, secondTop = 1300)?.wherever())
        assertEquals(certain(LONG), post("Read this", LONG, secondTop = 1900)?.wherever())
    }

    @Test
    fun `LinkedIn gives the comment under a post in the feed to whoever points at it, however short it is`() {
        val short = "Frozen parsnips. Don't tell anyone."
        fun pointedAt(y: Int, post: String = LONG, comment: String = short) = pointedAt(y, *postWithComment(post, comment))?.text

        assertEquals(short, pointedAt(1500))
        assertEquals("on the job of who wrote it", short, pointedAt(1400))
        assertEquals("on the post", LONG, pointedAt(600))
        assertEquals("on the name of its author", LONG, pointedAt(320))
        assertEquals("on its picture", LONG, pointedAt(900))
        assertEquals("on its buttons", LONG, pointedAt(1250))
        assertEquals("$LONG and more", pointedAt(1500, comment = "$LONG and more"))
        assertEquals("a short post over a long comment", "Read this", pointedAt(900, post = "Read this", comment = LONG))
    }

    @Test
    fun `LinkedIn gives the post for a double tap on a short comment under it`() {
        assertEquals(certain(LONG), find(LINKEDIN, *postWithComment(LONG, "Well said"))?.wherever())
    }

    @Test
    fun `LinkedIn gives the comment that is pointed at with its post off the screen, and on the page of the post`() {
        val comment = arrayOf(list(), row(300, 700), *comment("Well said", 300))

        assertEquals("Well said", pointedAt(500, *comment)?.text)
        assertEquals("on the job of who wrote it", "Well said", pointedAt(400, *comment)?.text)
    }

    @Test
    fun `LinkedIn gives the few words somebody passes on a long post with only when those are pointed at`() {
        val nodes = arrayOf(
            list(),
            row(300, 2300),
            node("Jane Smith", top = 300, bottom = 440, left = 180, right = 700, depth = 2),
            words("So true!", 450, 600),
            node("Kim Jones", top = 620, bottom = 760, left = 200, right = 700, depth = 2),
            node(LONG, top = 780, bottom = 1000, left = 40, right = 1040, depth = 2),
            node("How to nod", top = 1100, bottom = 1150, left = 120, right = 540, depth = 2),
            node("·", top = 1100, bottom = 1150, left = 550, right = 570, depth = 2),
            node("8 pages", top = 1100, bottom = 1150, left = 590, right = 730, depth = 2),
            node("Page 1", top = 1200, bottom = 2000, left = 40, right = 1040, depth = 2),
        )

        assertEquals("So true!", pointedAt(500, *nodes)?.text)
        assertEquals(LONG, pointedAt(350, *nodes)?.text)
        assertEquals(LONG, pointedAt(900, *nodes)?.text)
        assertEquals("under the name of a document", LONG, pointedAt(1500, *nodes)?.text)
    }

    @Test
    fun `LinkedIn gives all there is of an article`() {
        val post = find(
            LINKEDIN,
            node("The title of the article, in the bar", bottom = 200),
            node(null, top = 200, bottom = HEIGHT, type = SCROLL_VIEW, scrolls = true),
            words("The first paragraph of what she wrote", 200, 1100),
            words("In short", 1120, 1200),
            words("and the second paragraph of what she wrote", 1220, HEIGHT),
        )

        assertEquals(listOf("The first paragraph of what she wrote", "In short", "and the second paragraph of what she wrote"), post?.pieces)
        assertEquals("The first paragraph of what she wrote\n\nand the second paragraph of what she wrote", post?.text)
    }

    @Test
    fun `what a strip across a post says is not the post`() {
        val written = "What Jane wrote, all of it, from start to end"
        val post = find(
            LINKEDIN,
            list(),
            row(300, 2300),
            words(written, 300, 600),
            node(null, top = 700, bottom = 2000, depth = 3, scrolls = true),
            node(LONG, top = 700, bottom = 2000, left = 40, right = 700, depth = 4),
            node("Slide two", top = 700, bottom = 2000, left = 720, right = WIDTH, depth = 4),
        )

        assertEquals(certain(written), post?.wherever())
    }

    @Test
    fun `Gmail gives the page an email is, without its buttons`() {
        val post = find(
            GMAIL,
            words("Dana Whitfield", 200, 300),
            node(null, top = 300, bottom = 2300, depth = 1, type = WEB_PAGE),
            words("Thanks again for coming in on Tuesday.", 400, 600),
            words("Read more", 700, 760),
            words("The next step is a chat with two people.", 900, 1100),
        )

        assertEquals("Thanks again for coming in on Tuesday.\n\nThe next step is a chat with two people.", post?.text)
    }

    @Test
    fun `Gmail gives the email in the middle of a conversation, all of which is one page`() {
        fun post(secondTop: Int) = find(
            GMAIL,
            node(null, bottom = HEIGHT, type = SCROLL_VIEW, scrolls = true),
            node("Dana Whitfield", top = 300, bottom = 360, depth = 1),
            node("to me", top = 360, bottom = 420, depth = 1),
            node("John Smith", top = secondTop, bottom = secondTop + 60, depth = 1),
            node("to Dana", top = secondTop + 60, bottom = secondTop + 120, depth = 1),
            node(null, top = 300, bottom = HEIGHT, type = WEB_PAGE),
            node("Thanks again for coming in on Tuesday.", top = 450, bottom = 600, depth = 1),
            node("The next step is a chat with two people.", top = 700, bottom = 800, depth = 1),
            node("That is good news, and any day suits me.", top = secondTop + 150, bottom = secondTop + 300, depth = 1),
        )

        assertEquals("Thanks again for coming in on Tuesday.\n\nThe next step is a chat with two people.", post(secondTop = 1900)?.text)
        assertEquals("That is good news, and any day suits me.", post(secondTop = 1100)?.text)
    }

    @Test
    fun `Gmail has nothing to judge in a list of emails, however much one shows`() {
        val post = find(
            GMAIL,
            list(),
            row(900, 1150),
            words("Dana, Your notes from Tuesday, $LONG", 900, 1150),
            row(1160, 1400),
            words("Mum, christmas, what time do you land on the 24th", 1160, 1400),
        )

        assertEquals(RulesPost(emptyList(), ""), post)
    }

    @Test
    fun `Google Maps gives a review without the answers to its form, and a reply as it is`() {
        val review = "We waited for an hour and it was worth every minute."
        val withAnswers = "$review\nFood: 5 | Service: 3\nWait time: 30–60 min"
        val nodes = arrayOf(
            node(null, withAnswers, withLanguage = review),
            node(withAnswers, depth = 1, withLanguage = review),
            node("more", depth = 1),
            node("Thank you for coming.\nThe team"),
        )

        assertEquals(listOf(review, "Thank you for coming.\nThe team"), read(MAPS, *nodes))
        assertEquals(listOf(withAnswers, "more", "Thank you for coming.\nThe team"), read("com.example", *nodes))
    }

    @Test
    fun `Google Maps gives all of a review it shows only the few lines of that were searched for`() {
        val review = "We waited for an hour and it was worth every minute."
        val texts = read(
            MAPS,
            node(null, "$review\nFood: 5", withLanguage = review),
            node("… for an hour and it was worth… more", depth = 1, withLanguage = " for an hour and it was worth"),
        )

        assertEquals(listOf(review), texts)
    }

    @Test
    fun `Google Maps gives an open review without the answers under it`() {
        val texts = read(
            MAPS,
            node("We waited for an hour and it was worth every minute.", withLanguage = "We waited for an hour and it was worth every minute."),
            node(null, "Food, 5"),
            node("Food: 5", depth = 1),
            node(null, "Good to know, Cash only, no cards"),
            node("Good to know: Cash only, no cards", depth = 1),
            node(null, "Thank you for coming."),
            node("Thank you for coming.", depth = 1),
        )

        assertEquals(listOf("We waited for an hour and it was worth every minute.", "Thank you for coming."), texts)
    }

    @Test
    fun `Google Maps gives the reply of an owner without the name over it`() {
        val owner = "Premier Inn London County Hall hotel (Owner)"
        val nodes = arrayOf(
            node(owner),
            node("2 months ago"),
            node(null, "Thank you for coming.", type = "android.widget.FrameLayout"),
            node("Thank you for coming.", depth = 1),
        )

        assertEquals(listOf("2 months ago", "Thank you for coming."), read(MAPS, *nodes))
        assertEquals(listOf(owner, "2 months ago", "Thank you for coming."), read("com.example", *nodes))
    }

    @Test
    fun `what somebody points at counts, and not the middle of the screen`() {
        val screen = screen(list(), row(300, 900), words("Above. $LONG", 300, 900), row(920, 1500), words("In the middle. $LONG", 920, 1500), app = REDDIT)

        assertEquals("In the middle. $LONG", screenText(screen).post?.text)
        assertEquals("Above. $LONG", screenText(screen.copy(pointedAt = ScreenPoint(WIDTH / 2, 600))).post?.text)
    }

    @Test
    fun `there is no post without rules for the app or when its screen looks different`() {
        val feed = arrayOf(list(), row(300, 2300), words("Somebody wrote this and it is long enough", 300, 2300))

        assertNull(find("com.example", *feed))
        assertNull(find(REDDIT, *feed))
        assertNull(find(LINKEDIN, words("Somebody wrote this and it is long enough", 300, 2300)))
        assertNull(find(GMAIL, words("Somebody wrote this and it is long enough", 300, 2300)))
    }

    @Test
    fun `a post comes with where it is, and where the entry of the list is that it is in`() {
        val place = find(
            LINKEDIN,
            list(),
            row(300, 1800),
            words("Jane Smith", 300, 400),
            words(LONG, 420, 900),
            words("Like", 1700, 1800),
        )?.place

        assertEquals(TextPlace(text = ScreenBox(0, 420, WIDTH, 900), whole = ScreenBox(0, 300, WIDTH, 1800)), place)
    }

    @Test
    fun `the place of a comment on Reddit goes from its first sentence to its last`() {
        val place = find(
            REDDIT,
            list(),
            row(300, 1500),
            words("Level 1 comment by jane, 2 hours ago, 3 votes", 300, 400),
            words("The first half of what she said", 420, 700),
            words("and the other half of it too", 710, 1300),
            words("3 votes", 1400, 1500),
        )?.place

        assertEquals(TextPlace(text = ScreenBox(0, 420, WIDTH, 1300), whole = ScreenBox(0, 300, WIDTH, 1500)), place)
    }

    @Test
    fun `nobody knows where in a card on Reddit its text is`() {
        val label = "From travel, Posted 3 hours ago, Lost in Rome, 12 upvotes, 4 comments"
        val place = find(REDDIT, list(), row(300, 1900), words(label, 300, 1900))?.place

        assertEquals(TextPlace(text = ScreenBox(0, 300, WIDTH, 1900), isCard = true), place)
    }

    @Test
    fun `a text that is cut off by the list it is in goes on there`() {
        fun placeOf(top: Int, bottom: Int) = find(
            LINKEDIN,
            list().copy(above = true, below = true),
            row(280, HEIGHT),
            words(LONG, top, bottom),
        )?.place

        assertEquals(true to true, placeOf(280, HEIGHT)?.run { startsAbove to goesOnBelow })
        assertEquals(true to false, placeOf(280, 1900)?.run { startsAbove to goesOnBelow })
        assertEquals(false to true, placeOf(600, HEIGHT)?.run { startsAbove to goesOnBelow })
        assertEquals(false to false, placeOf(600, 1900)?.run { startsAbove to goesOnBelow })
    }

    @Test
    fun `a text that describes more than it draws goes on out of sight`() {
        val place = find(LINKEDIN, list(), row(300, 1800), node("The start of it… more", LONG, top = 400, bottom = 600, depth = 2))?.place

        assertEquals(true, place?.goesOnBelow)
        assertEquals(false, place?.startsAbove)
    }

    @Test
    fun `X gives what the author of the post in the middle wrote`() {
        val feed = feedOnX(postOnX("The one before", 300, 900), postOnX(LONG, 900, 1800), postOnX("The one after", 1800, HEIGHT))

        assertEquals(certain(LONG), find(X, *feed)?.wherever())
        assertEquals(certain("The one after"), pointedAt(2000, *feed, app = X)?.wherever())

        val showLess = node("Show less", top = 1900, bottom = 2000, left = 360, right = 720, depth = 1, type = "android.widget.Button")
        assertEquals(certain(LONG), find(X, *feed, showLess)?.wherever())
    }

    @Test
    fun `X gives the start of a post that was cut short, without the link to the rest and with where that is`() {
        val short = "Only the start of it\u00A0Show more"
        val feed = feedOnX(postOnX(short, 900, 1800, moreAt = 20, passesOn = LONG))
        val post = find(X, *feed)

        assertEquals("Only the start of it", post?.text)
        assertEquals(short, post?.more?.let { feed[it].text })
        assertEquals(true, post?.isPart)
    }

    @Test
    fun `X gives a post that is passed on when that is the long one, or when it is pointed at`() {
        val feed = feedOnX(postOnX("Read this", 900, 1800, passesOn = LONG))
        val passedOn = find(X, *feed)

        assertEquals(LONG, passedOn?.text)
        assertEquals(true, passedOn?.isPart)

        val both = feedOnX(postOnX("My own words, $LONG", 900, 1800, passesOn = "Five words by somebody else"))
        assertEquals("My own words, $LONG", find(X, *both)?.text)
        assertEquals("Five words by somebody else", pointedAt(1550, *both, app = X)?.text)
    }

    @Test
    fun `X gives an advert of which only the parts can be seen`() {
        val advert = postOnX(LONG, 900, 1800).let { arrayOf(it.first().copy(readable = false), *it.drop(1).toTypedArray()) }

        assertEquals(LONG, find(X, *feedOnX(postOnX("The one before", 300, 900), advert))?.text)
    }

    @Test
    fun `X gives a post that was opened once it says what is in there, and before that where it is`() {
        fun page(bottomOfPost: Int, said: String? = null) = arrayOf(
            node(null, id = "PostDetail"),
            node(null, top = 0, bottom = HEIGHT, depth = 1, scrolls = true),
            node(said, top = 500, bottom = bottomOfPost, left = 24, right = 1044, depth = 2),
            node("Like", top = bottomOfPost, bottom = bottomOfPost + 100, left = 0, right = 190, depth = 2),
            node("Share", top = bottomOfPost, bottom = bottomOfPost + 100, left = 930, right = WIDTH, depth = 2),
            *postOnX(LONG, bottomOfPost + 100, HEIGHT, depth = 2),
        )

        assertEquals(2, find(X, *page(1500))?.hidden)
        assertEquals("", find(X, *page(1500))?.text)
        assertEquals(certain("A short one"), find(X, *page(1500, "A short one"))?.wherever())
        assertEquals(500, find(X, *page(1500, "A short one"))?.place?.text?.top)
        listOf(null, "A short one").forEach { assertEquals(certain(LONG), find(X, *page(700, it))?.wherever()) }
    }

    @Test
    fun `leaves a screen on X without any posts to Claude`() {
        val messages = arrayOf(list(), row(300, 1200), words("Ann", 300, 350), words("See you there", 360, 500), words("Yesterday", 510, 560))

        assertNull(find(X, *messages))
        assertNull(find(X, words("Settings", 300, 400)))
    }

    private fun certain(text: String) = RulesPost(listOf(text), text, certain = listOf(text))

    private fun RulesPost.wherever() = copy(place = null)

    private fun find(app: String, vararg nodes: NodeText) = screenText(screen(*nodes, app = app)).post

    private fun pointedAt(y: Int, vararg nodes: NodeText, app: String = LINKEDIN) =
        screenText(screen(*nodes, app = app).copy(pointedAt = ScreenPoint(WIDTH / 2, y))).post

    /** The feed on X, which is a list in a pager of the same size that does not say it is one. */
    private fun feedOnX(vararg posts: Array<NodeText>) = arrayOf(
        node(null, top = 0, bottom = HEIGHT, scrolls = true),
        node(null, top = 0, bottom = HEIGHT, depth = 1, scrolls = true),
        *posts.flatMap { it.toList() }.toTypedArray(),
    )

    private fun postOnX(text: String, top: Int, bottom: Int, depth: Int = 2, moreAt: Int? = null, passesOn: String? = null) = listOfNotNull(
        node(null, top = top, bottom = bottom, depth = depth),
        node("Jane Smith", top = top + 30, bottom = top + 80, left = 192, right = 450, depth = depth + 1),
        node("@jane", top = top + 30, bottom = top + 80, left = 460, right = 600, depth = depth + 1),
        node("· 2h", top = top + 30, bottom = top + 80, left = 610, right = 690, depth = depth + 1),
        node(text, top = top + 90, bottom = top + 400, left = 192, right = 1044, depth = depth + 1, moreAt = moreAt),
        passesOn?.let { node(it, top = top + 500, bottom = bottom - 150, left = 228, right = 1008, depth = depth + 1) },
        node("291", top = bottom - 90, bottom = bottom - 40, left = 240, right = 300, depth = depth + 1),
    ).toTypedArray()

    /** An entry in the feed on LinkedIn, laid out the way it is there. */
    private fun postWithComment(post: String, comment: String) = arrayOf(
        list(),
        row(300, 1700),
        node("Jane Smith", top = 300, bottom = 360, left = 200, right = 700, depth = 2),
        words(post, 400, 700),
        node("View image", top = 710, bottom = 1190, left = 40, right = 1040, depth = 2),
        *listOf("Like", "Comment", "Repost", "Send").mapIndexed { i, button ->
            node(button, top = 1200, bottom = 1300, left = 40 + i * 200, right = 200 + i * 200, depth = 2)
        }.toTypedArray(),
        *comment(comment, top = 1300),
    )

    private fun comment(text: String, top: Int) = arrayOf(
        node("View Kim's profile", top = top, bottom = top + 140, left = 10, right = 150, depth = 2),
        node("Kim Jones", top = top + 20, bottom = top + 70, left = 150, right = 500, depth = 2),
        node("Has had one job after another for longer than Kim can remember", top = top + 75, bottom = top + 120, left = 150, right = 1040, depth = 2),
        node(text, top = top + 140, bottom = top + 280, left = 150, right = 1040, depth = 2),
        node("Like", top = top + 300, bottom = top + 360, left = 160, right = 220, depth = 2),
        node("1", top = top + 306, bottom = top + 350, left = 240, right = 260, depth = 2),
        node("Reply", top = top + 280, bottom = top + 390, left = 280, right = 380, depth = 2),
    )

    private fun read(app: String, vararg nodes: NodeText) = screenText(screen(*nodes, app = app)).items.map { it.text }

    private fun list() = node(null, top = 280, bottom = HEIGHT, scrolls = true)

    private fun row(top: Int, bottom: Int) = node(null, top = top, bottom = bottom, depth = 1)

    private fun words(text: String, top: Int, bottom: Int) = node(text, top = top, bottom = bottom, depth = 2)

    private companion object {
        const val REDDIT = "com.reddit.frontpage"
        const val LINKEDIN = "com.linkedin.android"
        const val GMAIL = "com.google.android.gm"
        const val MAPS = "com.google.android.apps.maps"
        const val X = "com.twitter.android"
        val LONG = List(60) { "word$it" }.joinToString(" ")
    }
}
