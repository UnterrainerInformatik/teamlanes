package at.elitezettl.kanban.client

import kotlin.test.Test
import kotlin.test.assertEquals

class HelpPagesTest {

    @Test
    fun menuEntryOpensTheOverview() {
        assertEquals("/help/", HELP_OVERVIEW)
    }

    @Test
    fun menuEntryIsNamedForConnectingLlmTools() {
        assertEquals("KI-Tools verbinden …", StringsDe.helpEntry)
        assertEquals("Connect AI tools …", StringsEn.helpEntry)
    }
}
