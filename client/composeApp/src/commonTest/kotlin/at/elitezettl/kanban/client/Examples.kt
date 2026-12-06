package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind

/** JSON examples as in `docs/rest-api.md`, plus builders for tests. */
/** The due fields of [Examples.CARD], so a test can drop them. */
const val DUE_FIELDS = """
      "dueDate": "2026-11-20",
      "dueInDays": 2,"""

object Examples {
    const val CARD = """{
      "id": 42,
      "text": "Anruf Lidl (Gudrun) bis Fr 20.11.\nRückruf wegen Lieferschein",
      "title": "Anruf Lidl (Gudrun) bis Fr 20.11.",
      "board": "cms",
      "assignee": "sina.muster@cms-building.at",
      "position": 0,
      "ageDays": 3,
      "overdue": false,$DUE_FIELDS
      "unread": true,
      "done": false,
      "createdAt": "2026-11-15T08:12:00Z",
      "createdBy": "georg.huber@cms-building.at",
      "createdByName": "Georg Huber",
      "updatedAt": "2026-11-17T14:03:11Z",
      "updatedBy": "georg.huber@cms-building.at",
      "doneAt": null,
      "doneBy": null
    }"""

    const val LANE = """{
      "kind": "PERSON",
      "username": "sina.muster@cms-building.at",
      "firstName": "Sina",
      "lastName": "Muster",
      "displayName": "Sina Muster",
      "email": "sina.muster@cms-building.at",
      "active": true,
      "colorIndex": 7,
      "openCardCount": 2,
      "quickPickRank": 1
    }"""

    const val BOARD = """{
      "board": "cms",
      "lanes": [
        {"kind": "OPEN", "username": null, "firstName": null, "lastName": null, "displayName": "Offen",
         "email": null, "active": true, "openCardCount": 0, "cards": []},
        {"kind": "PERSON", "username": "sina.muster@cms-building.at", "firstName": "Sina", "lastName": "Muster",
         "displayName": "Sina Muster", "email": "sina.muster@cms-building.at", "active": true, "openCardCount": 1,
         "cards": [$CARD], "somethingNew": 1}
      ],
      "overdueCardCount": 1,
      "unreadCardCount": 1,
      "generatedAt": "2026-11-18T10:00:00Z"
    }"""

    const val ERROR = """{"status": 400, "message": "The request is invalid.",
      "fields": {"text": "The text must not be empty."}}"""

    fun card(
        id: Long,
        assignee: String? = null,
        position: Int = 0,
        title: String = "Card $id",
        unread: Boolean = false,
    ) = CardDto(
        id = id,
        text = title,
        title = title,
        board = "cms",
        assignee = assignee,
        position = position,
        ageDays = 1,
        overdue = false,
        unread = unread,
        done = false,
        createdAt = "2026-11-15T08:12:00Z",
        createdByName = "Georg Huber",
    )

    fun lane(username: String?, vararg cards: CardDto) = LaneDto(
        kind = if (username == null) LaneKind.OPEN else LaneKind.PERSON,
        username = username,
        displayName = username ?: "Offen",
        openCardCount = cards.size,
        cards = cards.toList(),
    )

    fun board(vararg lanes: LaneDto) = BoardDto(lanes.toList(), board = "cms", overdueCardCount = 0, generatedAt = "2026-11-18T10:00:00Z")
}
