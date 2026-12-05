package at.elitezettl.kanban.client.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * JSON as the backend sends it; fields the client does not know yet are ignored. `null` request fields are left out,
 * because `PATCH` treats a present field as a change ([moveBody] and [updateBody] write an explicit `null` themselves).
 */
val kanbanJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

@Serializable
enum class LaneKind { OPEN, PERSON }

@Serializable
data class CardDto(
    val id: Long,
    val text: String,
    val title: String,
    /** The board the card belongs to; it never changes. */
    val board: String = DEFAULT_BOARD,
    val assignee: String? = null,
    val position: Int? = null,
    /**
     * [PRIORITY_NORMAL], [PRIORITY_HIGH] or [PRIORITY_PARKED]; the server orders the high cards first and the parked
     * ones last.
     */
    val priority: String = PRIORITY_NORMAL,
    val ageDays: Int,
    /** Open, not parked and past [dueDate], as the server decides. */
    val overdue: Boolean = false,
    /** Due date `YYYY-MM-DD`; `null` for a parked card, which has no deadline. */
    val dueDate: String? = null,
    /** Days until [dueDate] as the server counts them: `0` on the day, negative when overdue; `null` without one. */
    val dueInDays: Int? = null,
    /** Checklist items in [text] as the server counts them; `0` without any. */
    val checklistTotal: Int = 0,
    /** Ticked checklist items, at most [checklistTotal]. */
    val checklistDone: Int = 0,
    /** Someone else changed the card since the signed-in person last read it, as the server decides. */
    val unread: Boolean = false,
    /** Name of the personal lane the assignee keeps the card in, `null` when none; the server decides. */
    val personalLane: String? = null,
    val done: Boolean,
    val createdAt: String,
    val createdBy: String? = null,
    val createdByName: String? = null,
    val updatedAt: String? = null,
    val updatedBy: String? = null,
    val doneAt: String? = null,
    val doneBy: String? = null,
    /** A done card: the person whose lane it was in when it was finished (main account), `null` for `Offen`. */
    val lastAssignee: String? = null,
    /** Display name of [lastAssignee]. */
    val lastAssigneeName: String? = null,
    /** In a board snapshot: the card belongs to another board than the one shown, as the server decides. */
    val foreign: Boolean = false,
) {
    val isHigh: Boolean get() = priority == PRIORITY_HIGH

    val isParked: Boolean get() = priority == PRIORITY_PARKED

    /** Everything after the title line, for the card body. */
    val rest: String
        get() {
            val lines = text.lines()
            val titleIndex = lines.indexOfFirst { it.isNotBlank() }
            return if (titleIndex < 0) "" else lines.drop(titleIndex + 1).joinToString("\n").trim()
        }
}

/** One page of `GET /api/cards/done`: done cards, newest finished first, and how many match in all. */
@Serializable
data class DoneCardsDto(val cards: List<CardDto>, val total: Int)

/** A lane from `GET /api/lanes` (no cards) or from the board (with cards). */
@Serializable
data class LaneDto(
    val kind: LaneKind,
    val username: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val displayName: String,
    val email: String? = null,
    val active: Boolean = true,
    /** Colour of the person lane, 0 to 11, assigned by the server; `null` for `Offen`. */
    val colorIndex: Int? = null,
    val openCardCount: Int = 0,
    /** 1 to 6 for the busiest person lanes of `GET /api/lanes`, `null` for every other lane. */
    val quickPickRank: Int? = null,
    val cards: List<CardDto> = emptyList(),
)

/**
 * The view of one board. [focus] is `true` when the board has open cards of its own; then the cards of other boards
 * ([CardDto.foreign]) are drawn greyed and the counts cover only the board's own cards.
 */
@Serializable
data class BoardDto(
    val lanes: List<LaneDto>,
    val board: String = DEFAULT_BOARD,
    /** The client role that protects the board, `null` for a public board. */
    val role: String? = null,
    val focus: Boolean = false,
    val overdueCardCount: Int = 0,
    /** Open cards with [CardDto.unread] counted by the server (only the board's own cards with [focus]). */
    val unreadCardCount: Int = 0,
    /** Id of today's season (`christmas`, `new-year`, …), `null` when there is none; see [at.elitezettl.kanban.client.season.Season.fromId]. */
    val season: String? = null,
    val generatedAt: String? = null,
) {
    /** The first card with [CardDto.unread] in board order (lane order, then order within the lane), or `null`. */
    fun firstUnread(): CardDto? = lanes.firstNotNullOfOrNull { lane -> lane.cards.firstOrNull { it.unread } }
}

/** One lane of the personal board with its cards in the person's order; position 0 is the inbox. */
@Serializable
data class PersonalLaneDto(
    val id: Long,
    val name: String,
    val position: Int = 0,
    val cards: List<CardDto> = emptyList(),
)

/**
 * `GET /api/me/board`: the person's own lanes with every open card assigned to them, across boards. [board] is the
 * filter the answer was limited to, `null` for all boards; [boards] names every board with open cards of the person;
 * [colorIndex] is the colour of the person's team lane.
 */
@Serializable
data class PersonalBoardDto(
    val lanes: List<PersonalLaneDto> = emptyList(),
    val username: String? = null,
    val board: String? = null,
    val boards: List<String> = emptyList(),
    val colorIndex: Int? = null,
    val generatedAt: String? = null,
)

/** Body of `POST /api/me/cards/{id}/place`. */
@Serializable
data class PlaceRequest(val laneId: Long, val position: Int? = null)

/** Body of `POST /api/me/lanes` and of `PATCH /api/me/lanes/{id}`; a `null` field is left out. */
@Serializable
data class PersonalLaneRequest(val name: String? = null, val position: Int? = null)

/** A season's calendar window, both days included, as ISO dates. */
@Serializable
data class SeasonWindowDto(val from: String, val to: String)

/** One season of `GET /api/seasons`. */
@Serializable
data class SeasonDto(
    val id: String,
    val label: String,
    val nextWindow: SeasonWindowDto? = null,
    val extraDates: List<String> = emptyList(),
)

/** `GET /api/seasons`: today's season ([current], `null` when none) and every season in priority order. */
@Serializable
data class SeasonsDto(val current: String? = null, val seasons: List<SeasonDto> = emptyList())

/**
 * One entry of `GET /api/boards`: a stored board, its open cards, how many of them are the caller's, whether it can
 * be deleted (no open cards, not the default board), and the role that protects it (`null`: public).
 */
@Serializable
data class BoardSummaryDto(
    val name: String,
    val openCardCount: Int = 0,
    val myOpenCardCount: Int = 0,
    val deletable: Boolean = false,
    val role: String? = null,
)

/**
 * `GET` / `PUT /api/boards/{name}/access`: the role that protects the board (`null`: public) and the user names of
 * the people who hold it, the only ones its cards can be assigned to.
 */
@Serializable
data class BoardAccessDto(
    val board: String,
    val role: String? = null,
    val members: List<String> = emptyList(),
)

/** The caller's e-mail notification switch from `GET` / `PUT /api/me/notifications`. */
@Serializable
data class NotificationSettingDto(
    /** The server sends mail and the caller has an e-mail address; otherwise the menu hides the switch. */
    val available: Boolean = false,
    val enabled: Boolean = true,
)

/** Body of `PUT /api/me/notifications`. */
@Serializable
data class NotificationSettingRequest(val enabled: Boolean)

@Serializable
data class MeDto(
    /** `null` for an anonymous caller in open mode. */
    val username: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val roles: List<String> = emptyList(),
    /** Whether the caller is an administrator (always in open mode); the server checks on its own. */
    val admin: Boolean = false,
    /** The caller's client roles, which can protect a board; empty in open mode. */
    val boardRoles: List<String> = emptyList(),
)

/** Body of `POST /api/admin/test-mail`. */
@Serializable
data class TestMailRequest(val to: String)

/** Answer of `POST /api/admin/test-mail` when the mail server accepted the mail. */
@Serializable
data class TestMailDto(val sent: Boolean, val to: String)

@Serializable
data class ErrorBody(
    val status: Int,
    val message: String? = null,
    val fields: Map<String, String> = emptyMap(),
)

/** Board of cards from before boards existed, and of requests without a board. */
const val DEFAULT_BOARD = "cms"

const val PRIORITY_NORMAL = "normal"
const val PRIORITY_HIGH = "high"
const val PRIORITY_PARKED = "parked"

/** `null` fields are left out, so the server fills in due date and priority. */
@Serializable
data class CreateCardRequest(
    val text: String,
    val assignee: String?,
    val dueDate: String? = null,
    val priority: String? = null,
    /** The open board; `null` means the server's default `cms`. */
    val board: String? = null,
)

/** A `PATCH` field that is sent, with a [value] that may be `null` (due date reset, card to `Offen`). */
data class Change<out T>(val value: T)

/** Fields of `PATCH /api/cards/{id}`; `null` leaves a field out, so the server keeps it. */
data class UpdateCardRequest(
    val text: String? = null,
    val dueDate: Change<String?>? = null,
    val priority: String? = null,
    val assignee: Change<String?>? = null,
)

/** The body of `PATCH`: only the fields to change, a reset due date and `Offen` as explicit `null`. */
fun updateBody(request: UpdateCardRequest): JsonObject = buildJsonObject {
    request.text?.let { put("text", it) }
    request.dueDate?.let { put("dueDate", it.value) }
    request.priority?.let { put("priority", it) }
    request.assignee?.let { put("assignee", it.value) }
}

/**
 * `assignee` `null` means lane `Offen`; `position` `null` lets the server place the card by due date. [board] is the
 * open board: the position counts in its view of the lane, and the answer is its snapshot.
 */
data class MoveRequest(val assignee: String?, val position: Int? = null, val board: String? = null)

/** The body of `move`: `assignee` is required and must be sent even when it is `null`. */
fun moveBody(request: MoveRequest): JsonObject = buildJsonObject {
    put("assignee", request.assignee)
    request.position?.let { put("position", it) }
    request.board?.let { put("board", it) }
}

/** What a snapshot and the event stream are asked for: a board, and for the wall screen its kiosk view. */
data class BoardView(val board: String, val kiosk: Boolean = false) {
    /** The query of `GET /api/board` and of the event stream. */
    fun query(): String = "board=$board" + if (kiosk) "&kiosk=1" else ""
}

/** Body of `POST /api/people` and `PATCH /api/people/{username}`. */
@Serializable
data class PersonRequest(val displayName: String)
