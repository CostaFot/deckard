package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Screens built the way YouTube's were on a phone, with other words in them. */
class VideoScreenTest {

    @Test
    fun `knows the page of a video by how it is built, whether or not it says what the title is`() {
        val terse = youtube(bar(), list(top = 720, below = true), title(), more(), subscribe())
        val talkative = youtube(bar(), list(top = 720, below = true), title(), titleText(), more(), subscribe())

        assertEquals(VideoScreen.Page(title = 2), terse.videoScreen())
        assertEquals(VideoScreen.Page(title = 2), talkative.videoScreen())
    }

    @Test
    fun `marks the title from under the bar of the video to the end of its words`() {
        val screen = youtube(bar(), list(top = 720, below = true), title(), titleText(), more(), subscribe())

        val place = screen.placeOf(screen.videoScreen() as VideoScreen.Page)

        assertEquals(ScreenBox(36, 771, 1_044, 901), place.text)
        assertEquals(720, screen.bottomOfVideo())
    }

    @Test
    fun `there is no page of a video once it is scrolled, on a list of videos, or in any other app`() {
        assertNull(youtube(bar(), list(top = 720, above = true, below = true), title(), more()).videoScreen())
        assertNull(youtube(list(top = 300, below = true), title(), more()).videoScreen())
        assertNull(screen(bar(), list(top = 720, below = true), title(), more()).videoScreen())
    }

    @Test
    fun `finds the button to the transcript in the description, in any of the languages that call it so`() {
        for (name in listOf("Show transcript", "Transkript anzeigen", "Mostrar transcripción", "Mostra trascrizione")) {
            val screen = youtube(bar(), header(bottom = 756), handle(), list(top = 756, above = true, below = true), button("Chapters", 900), button(name, 1_442))

            assertEquals(name, VideoScreen.Description(list = 3, goesOnAbove = true, goesOnBelow = true, button = 5, close = null), screen.videoScreen())
        }
    }

    @Test
    fun `a description that speaks of a transcript has no button to one`() {
        val said = button("There is a transcript of this video on the page of the author, with all of the links", 1_442)
        val screen = youtube(bar(), header(bottom = 756), handle(), list(top = 756), close(), said)

        assertEquals(VideoScreen.Description(list = 3, goesOnAbove = false, goesOnBelow = false, button = null, close = 4), screen.videoScreen())
    }

    @Test
    fun `reads the lines of a transcript, and none of the headings between them`() {
        val screen = transcript(
            line("49 seconds So here is the first thing", 903),
            node("Chapter 2: The next thing", top = 1_200, bottom = 1_300, depth = 3),
            line("1 minute, 7 seconds [Music] and here is >> the second", 1_320),
            follow(),
        )

        val found = screen.videoScreen() as VideoScreen.Transcript

        assertEquals(listOf(903, 1_320), found.lines.map { it.top })
        assertEquals("So here is the first thing and here is the second", found.lines.script())
        assertEquals(3, found.back)
        assertEquals(4, found.close)
        assertEquals(9, found.follow)
    }

    @Test
    fun `knows when a line is said in other languages`() {
        val times = listOf("37 Sekunden", "1 Minute, 49 Sekunden", "1 heure, 2 minutes et 5 secondes", "12 minutos y 3 segundos", "3 minuti e 20 secondi")
        val screen = transcript(*times.mapIndexed { i, time -> line("$time Line $i", 903 + 200 * i) }.toTypedArray())

        val found = screen.videoScreen() as VideoScreen.Transcript

        assertEquals("Line 0 Line 1 Line 2 Line 3 Line 4", found.lines.script())
    }

    @Test
    fun `is in the first minute as long as a line from there can be seen`() {
        val near = transcript(line("52 seconds One", 903), line("1 minute, 3 seconds Two", 1_100)).videoScreen() as VideoScreen.Transcript
        val past = transcript(line("1 minute, 3 seconds Two", 903), line("1 minute, 12 seconds Three", 1_100)).videoScreen() as VideoScreen.Transcript

        assertTrue(near.isInFirstMinute)
        assertFalse(past.isInFirstMinute)
    }

    @Test
    fun `the comments are neither a description nor a transcript`() {
        val screen = youtube(bar(), header(bottom = 1_047), handle(), close(), list(top = 1_047, below = true), button("@someone", 1_251), button("7 replies", 1_500))

        assertEquals(VideoScreen.OtherPanel(close = 3), screen.videoScreen())
    }

    private fun transcript(vararg lines: NodeText) =
        youtube(bar(), header(bottom = 903), handle(), back(), close(), list(top = 903, above = true, below = true), *lines)

    private fun youtube(vararg nodes: NodeText) = screen(*nodes, app = "com.google.android.youtube")

    private fun bar() = node(null, "0 minutes 5 seconds of 18 minutes 39 seconds", top = 663, bottom = 771, depth = 1, type = "android.widget.SeekBar", takesKeys = true)

    private fun list(top: Int, above: Boolean = false, below: Boolean = false) =
        node(null, top = top, bottom = HEIGHT, depth = 1, type = "android.support.v7.widget.RecyclerView", scrolls = true, takesKeys = true).copy(above = above, below = below)

    private fun title() = node(null, top = 720, bottom = 925, depth = 2, takesKeys = true)

    private fun titleText() = node("What it is all about", top = 768, bottom = 834, depth = 3)

    private fun more() = node(null, top = 852, bottom = 901, left = 36, right = 295, depth = 3, takesKeys = true)

    private fun subscribe() = node(null, "Subscribe to someone", top = 951, bottom = 1_047, left = 156, right = 392, depth = 2, takesKeys = true)

    private fun header(bottom: Int) = node(null, top = 720, bottom = bottom, depth = 1, takesKeys = true).copy(role = "heading")

    private fun handle() = node(null, "Drag handle", top = 720, bottom = 756, left = 480, right = 600, depth = 2, type = "android.widget.ImageView", takesKeys = true)

    private fun back() = node(null, "Back", top = 756, bottom = 900, left = 0, right = 144, depth = 2, type = "android.widget.ImageView", takesKeys = true)

    private fun close() = node(null, "Close", top = 756, bottom = 900, left = 936, right = WIDTH, depth = 2, type = "android.widget.ImageView", takesKeys = true)

    private fun button(name: String, top: Int) = node(null, name, top = top, bottom = top + 120, left = 48, right = 1_032, depth = 3, takesKeys = true)

    private fun line(said: String, top: Int) = node(null, said, top = top, bottom = top + 150, left = 48, right = 1_032, depth = 3, takesKeys = true)

    private fun follow() = node("Sync to video", top = 2_200, bottom = 2_284, left = 398, right = 681, depth = 1, type = "android.widget.Button", takesKeys = true)
}
