package cc.samlab.ticket

import cc.samlab.ticket.announcement.Announcement
import cc.samlab.ticket.ui.travel.TravelBlock
import cc.samlab.ticket.ui.travel.travelBlocks
import org.commonmark.parser.Parser
import org.junit.Assert.*
import org.junit.Test

class AnnouncementTest {
    @Test fun onlyChangedContentResetsReminder() {
        val muted = Announcement("# A\n\nBody", muted = true)
        assertFalse(muted.automatic)
        assertSame(muted, muted.updated("# A\r\n\r\nBody\r\n"))
        val changed = muted.updated("# A\n\nNew body")
        assertTrue(changed.automatic)
        assertFalse(changed.muted)
        assertFalse(changed.updated("  ").automatic)
        assertTrue(changed.updated(muted.body).automatic)
    }

    @Test fun releaseNotesKeepTextAroundImageWithoutTravelCards() {
        val document = Parser.builder().build().parse(
            "# 0.13.0\n\n![Preview](https://example.org/preview.png)\n\n{G1}",
        )
        val blocks = travelBlocks(document, allowCards = false)
        assertEquals(3, blocks.size)
        assertTrue(blocks.first() is TravelBlock.Markdown)
        assertEquals(TravelBlock.Picture("https://example.org/preview.png", "Preview"), blocks[1])
        assertTrue(blocks.last() is TravelBlock.Markdown)
    }
}
