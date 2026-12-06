package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardSummaryDto
import at.elitezettl.kanban.client.api.Change
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.ErrorBody
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.api.MoveRequest
import at.elitezettl.kanban.client.api.UpdateCardRequest
import at.elitezettl.kanban.client.api.updateBody
import at.elitezettl.kanban.client.api.kanbanJson
import at.elitezettl.kanban.client.api.moveBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.builtins.ListSerializer

class DtoTest {

    @Test
    fun cardExampleDecodes() {
        val card = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD)
        assertEquals(42, card.id)
        assertEquals("Anruf Lidl (Gudrun) bis Fr 20.11.", card.title)
        assertEquals("Rückruf wegen Lieferschein", card.rest)
        assertEquals(3, card.ageDays)
        assertEquals("Georg Huber", card.createdByName)
        assertTrue(card.unread)
        assertNull(card.doneAt)
    }

    @Test
    fun boardListDecodes() {
        val boards = kanbanJson.decodeFromString(
            ListSerializer(BoardSummaryDto.serializer()),
            """[{"name":"cms","openCardCount":12,"myOpenCardCount":2,"deletable":false},""" +
                """{"name":"elektrik","openCardCount":3},{"name":"lager","openCardCount":0,"deletable":true}]""",
        )
        assertEquals(
            listOf(BoardSummaryDto("cms", 12, 2), BoardSummaryDto("elektrik", 3, 0), BoardSummaryDto("lager", 0, 0, true)),
            boards,
        )
    }

    @Test
    fun laneExampleDecodes() {
        val lane = kanbanJson.decodeFromString(LaneDto.serializer(), Examples.LANE)
        assertEquals(LaneKind.PERSON, lane.kind)
        assertEquals("Sina Muster", lane.displayName)
        assertEquals(2, lane.openCardCount)
        assertEquals(emptyList(), lane.cards)
    }

    @Test
    fun boardWithUnknownFieldsDecodes() {
        val board = kanbanJson.decodeFromString(BoardDto.serializer(), Examples.BOARD)
        assertEquals(listOf("Offen", "Sina Muster"), board.lanes.map { it.displayName })
        assertNull(board.lanes[0].username)
        assertEquals(1, board.overdueCardCount)
        assertEquals(1, board.unreadCardCount)
        assertEquals(42, board.lanes[1].cards.single().id)
    }

    @Test
    fun boardFieldsDecode() {
        val board = kanbanJson.decodeFromString(
            BoardDto.serializer(),
            """{"board":"elektrik","focus":true,"lanes":[{"kind":"OPEN","displayName":"Offen","cards":[
               {"id":1,"text":"A","title":"A","board":"cms","foreign":true,"ageDays":0,"overdue":false,"done":false,
                "createdAt":"2026-12-01T08:00:00Z"}]}]}""",
        )
        assertEquals("elektrik", board.board)
        assertTrue(board.focus)
        assertEquals("cms", board.lanes[0].cards[0].board)
        assertTrue(board.lanes[0].cards[0].foreign)
    }

    @Test
    fun exampleBoardAndItsCardsCarryTheirBoard() {
        val board = kanbanJson.decodeFromString(BoardDto.serializer(), Examples.BOARD)
        assertEquals("cms", board.board)
        assertEquals(false, board.focus)
        assertTrue(board.lanes.flatMap { it.cards }.all { it.board == "cms" && !it.foreign })
    }

    @Test
    fun errorBodyDecodes() {
        val error = kanbanJson.decodeFromString(ErrorBody.serializer(), Examples.ERROR)
        assertEquals(400, error.status)
        assertEquals("The text must not be empty.", error.fields["text"])
    }

    @Test
    fun moveBodySendsNullAssigneeForOffen() {
        assertEquals("""{"assignee":null}""", moveBody(MoveRequest(null)).toString())
        assertEquals("""{"assignee":"a@b","position":1}""", moveBody(MoveRequest("a@b", 1)).toString())
        assertEquals(
            """{"assignee":"a@b","position":0,"board":"cms"}""",
            moveBody(MoveRequest("a@b", 0, "cms")).toString(),
        )
    }

    @Test
    fun patchLeavesOutUnchangedFields() {
        assertEquals("""{"text":"Neu"}""", updateBody(UpdateCardRequest(text = "Neu")).toString())
    }

    @Test
    fun patchSendsThePriority() {
        assertEquals("""{"priority":"high"}""", updateBody(UpdateCardRequest(priority = "high")).toString())
    }

    @Test
    fun patchSendsClearedDueDateAndOffenAsNull() {
        assertEquals(
            """{"dueDate":null,"assignee":null}""",
            updateBody(UpdateCardRequest(dueDate = Change(null), assignee = Change(null))).toString(),
        )
        assertEquals(
            """{"text":"Neu","dueDate":"2026-11-20","assignee":"a@b"}""",
            updateBody(UpdateCardRequest("Neu", dueDate = Change("2026-11-20"), assignee = Change("a@b"))).toString(),
        )
    }

    @Test
    fun dueDateAndQuickPickRankDecode() {
        val card = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD)
        assertEquals("2026-11-20", card.dueDate)
        assertEquals(2, card.dueInDays)
        val lane = kanbanJson.decodeFromString(LaneDto.serializer(), Examples.LANE)
        assertEquals(1, lane.quickPickRank)
        val withoutDue = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD.replace(DUE_FIELDS, ""))
        assertEquals(null, withoutDue.dueDate)
        assertEquals(null, withoutDue.dueInDays)
    }

    @Test
    fun parkedCardDecodesWithoutDueFields() {
        val json = Examples.CARD.replace(DUE_FIELDS, """
      "dueDate": null,
      "dueInDays": null,""").replace(""""ageDays": 3""", """"ageDays": 3, "priority": "parked"""")
        val card = kanbanJson.decodeFromString(CardDto.serializer(), json)
        assertTrue(card.isParked)
        assertEquals(false, card.isHigh)
        assertNull(card.dueDate)
        assertNull(card.dueInDays)
        assertFalse(card.overdue)
    }

    @Test
    fun overdueDecodesWithoutStaleFields() {
        val card = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD.replace(""""overdue": false""", """"overdue": true"""))
        assertTrue(card.overdue)
        assertFalse(Examples.CARD.contains("stale"))
    }

    @Test
    fun checklistCountsDecode() {
        val json = Examples.CARD.replace(DUE_FIELDS, DUE_FIELDS + """
      "checklistTotal": 5,
      "checklistDone": 2,""")
        val card = kanbanJson.decodeFromString(CardDto.serializer(), json)
        assertEquals(5, card.checklistTotal)
        assertEquals(2, card.checklistDone)
        val without = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD)
        assertEquals(0, without.checklistTotal)
        assertEquals(0, without.checklistDone)
    }

    @Test
    fun restSkipsTheTitleLine() {
        val card = Examples.card(1).copy(text = "\n  Titel  \nZeile 2\nZeile 3\n")
        assertEquals("Zeile 2\nZeile 3", card.rest)
        assertEquals("", Examples.card(2).rest)
    }
}
