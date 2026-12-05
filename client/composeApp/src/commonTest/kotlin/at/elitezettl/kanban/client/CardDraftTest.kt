package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.Change
import at.elitezettl.kanban.client.api.UpdateCardRequest
import at.elitezettl.kanban.client.cards.CardDraft
import at.elitezettl.kanban.client.cards.changes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardDraftTest {

    private val saved = Examples.card(42, assignee = "sina@x", title = "Drucker tauschen").copy(dueDate = "2026-11-27")

    private fun draft(
        text: String = saved.text,
        dueDate: String? = saved.dueDate,
        priority: String = saved.priority,
        assignee: String? = saved.assignee,
    ) = CardDraft(text, dueDate, priority, assignee)

    @Test
    fun nothingChanged() {
        assertNull(changes(saved, draft()))
        // The server strips the text
        assertNull(changes(saved, draft(text = "Drucker tauschen\n")))
    }

    @Test
    fun onlyTheText() {
        assertEquals(UpdateCardRequest(text = "Drucker tauschen im 2. Stock"), changes(saved, draft(text = "Drucker tauschen im 2. Stock")))
    }

    @Test
    fun emptiedDueDateResetsIt() {
        assertEquals(UpdateCardRequest(dueDate = Change(null)), changes(saved, draft(dueDate = null)))
        assertEquals(UpdateCardRequest(dueDate = Change("2026-11-24")), changes(saved, draft(dueDate = "2026-11-24")))
    }

    @Test
    fun onlyThePriority() {
        assertEquals(UpdateCardRequest(priority = "high"), changes(saved, draft(priority = "high")))
    }

    @Test
    fun parkedBackToNormalLetsTheServerSetTheDeadline() {
        val parked = saved.copy(priority = "parked", dueDate = null)
        assertEquals(UpdateCardRequest(priority = "normal"), changes(parked, draft(dueDate = null, priority = "normal")))
        assertEquals(
            UpdateCardRequest(dueDate = Change(null), priority = "parked"),
            changes(saved, draft(dueDate = null, priority = "parked")),
        )
    }

    @Test
    fun assigneeIncludingOffen() {
        assertEquals(UpdateCardRequest(assignee = Change("georg@x")), changes(saved, draft(assignee = "georg@x")))
        assertEquals(UpdateCardRequest(assignee = Change(null)), changes(saved, draft(assignee = null)))
    }

    @Test
    fun severalFieldsInOneRequest() {
        assertEquals(
            UpdateCardRequest(text = "Neu", assignee = Change("georg@x")),
            changes(saved, draft(text = "Neu", assignee = "georg@x")),
        )
    }
}
