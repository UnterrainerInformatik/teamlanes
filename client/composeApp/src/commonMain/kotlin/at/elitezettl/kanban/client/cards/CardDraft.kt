package at.elitezettl.kanban.client.cards

import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.Change
import at.elitezettl.kanban.client.api.UpdateCardRequest

/**
 * What the card dialog would save: [dueDate] (`YYYY-MM-DD`) `null` means the default deadline, [assignee] `null` lane
 * `Offen`.
 */
data class CardDraft(
    val text: String,
    val dueDate: String?,
    val priority: String,
    val assignee: String?,
)

/**
 * The `PATCH` that turns [saved] into [draft], or `null` when nothing differs. Only changed fields are sent; an emptied
 * due date resets it to the default deadline and a different assignee moves the card in the same request. The server strips the text, so surrounding whitespace
 * alone is no change.
 */
fun changes(saved: CardDto, draft: CardDraft): UpdateCardRequest? {
    val request = UpdateCardRequest(
        text = draft.text.takeIf { it.trim() != saved.text },
        dueDate = Change(draft.dueDate).takeIf { draft.dueDate != saved.dueDate },
        priority = draft.priority.takeIf { it != saved.priority },
        assignee = Change(draft.assignee).takeIf { draft.assignee != saved.assignee },
    )
    return request.takeIf { it != UpdateCardRequest() }
}
