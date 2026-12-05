package at.elitezettl.kanban.client.cards

import at.elitezettl.kanban.client.api.BoardDto

/**
 * Decides when the card dialog marks its card as read: when it opens a card the board shows as unread, and again for
 * every later snapshot that shows the open card as unread while the dialog is open. Each pair of snapshot and card is
 * judged once, so recomposing never sends the same mark twice.
 */
class ReadMarker {
    private var judgedBoard: BoardDto? = null
    private var judgedCardId: Long? = null

    /** The id to mark for [board] while [openCardId] is open (`null`: no dialog or a new card), or `null`. */
    fun toMark(board: BoardDto?, openCardId: Long?): Long? {
        if (board === judgedBoard && openCardId == judgedCardId) return null
        judgedBoard = board
        judgedCardId = openCardId
        if (board == null || openCardId == null) return null
        val card = board.lanes.firstNotNullOfOrNull { lane -> lane.cards.firstOrNull { it.id == openCardId } }
        return card?.id?.takeIf { card.unread }
    }
}
