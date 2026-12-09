package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.markdown.CARD_ICONS
import at.elitezettl.kanban.client.markdown.HighlightColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CardIconsTest {

    @Test
    fun atLeastThirtyDistinctIcons() {
        assertTrue(CARD_ICONS.size >= 30)
        assertEquals(CARD_ICONS.size, CARD_ICONS.toSet().size)
    }

    @Test
    fun noHighlightColourEmoji() {
        val highlights = HighlightColor.entries.map { it.emoji.removeSuffix("️") }
        CARD_ICONS.forEach { icon -> assertTrue(icon.removeSuffix("️") !in highlights, icon) }
    }
}
