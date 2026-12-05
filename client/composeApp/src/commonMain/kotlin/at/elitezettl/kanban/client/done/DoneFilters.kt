package at.elitezettl.kanban.client.done

import at.elitezettl.kanban.client.BoardNames
import at.elitezettl.kanban.client.CalendarDay

/**
 * The filters of the done cards view, as `GET /api/cards/done` and the address `/done` take them; `null` means "any".
 * [from] and [to] are ISO dates (`YYYY-MM-DD`), the days the cards were finished on.
 */
data class DoneFilters(
    val board: String? = null,
    val createdBy: String? = null,
    val assignee: String? = null,
    val q: String? = null,
    val from: String? = null,
    val to: String? = null,
) {
    /** [from] lies after [to]: the server would refuse it, so the view marks it and asks nothing. */
    val rangeInvalid: Boolean get() = from != null && to != null && from > to

    /** The set filters as query parameters, in the order the address shows them. */
    fun parameters(): List<Pair<String, String>> = listOfNotNull(
        board?.let { BOARD to it },
        createdBy?.let { CREATED_BY to it },
        assignee?.let { ASSIGNEE to it },
        q?.let { Q to it },
        from?.let { FROM to it },
        to?.let { TO to it },
    )

    companion object {
        const val BOARD = "board"
        const val CREATED_BY = "createdBy"
        const val ASSIGNEE = "assignee"
        const val Q = "q"
        const val FROM = "from"
        const val TO = "to"

        /** The query parameters of the address that belong to the view. */
        val KEYS = setOf(BOARD, CREATED_BY, ASSIGNEE, Q, FROM, TO)

        /**
         * The filters of an address; blank values, an invalid board name and dates that are not `YYYY-MM-DD` are
         * dropped, so a hand-edited address never makes the server answer `400`.
         */
        fun of(query: Map<String, String>): DoneFilters {
            fun value(key: String) = query[key]?.trim()?.takeIf { it.isNotEmpty() }
            fun day(key: String) = value(key)?.takeIf { CalendarDay.parseIso(it) != null }
            return DoneFilters(
                board = value(BOARD)?.lowercase()?.takeIf(BoardNames::isValid),
                createdBy = value(CREATED_BY),
                assignee = value(ASSIGNEE),
                q = value(Q),
                from = day(FROM),
                to = day(TO),
            )
        }
    }
}

private val FILTER_DATE_INPUT = Regex("""(\d{1,2})\.(\d{1,2})\.(\d{2}|\d{4})?""")

/**
 * Parses a date field of the done cards view: `TT.MM.JJJJ` as in the card dialog, `TT.MM.JJ`, or `TT.MM.` for a day
 * of [thisYear] (the filters look back, so a day without year never jumps to the next year). Empty means no limit.
 * Fails for anything that is not a valid date.
 */
fun parseFilterDate(input: String, thisYear: Int): Result<CalendarDay?> {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return Result.success(null)
    val match = FILTER_DATE_INPUT.matchEntire(trimmed) ?: return Result.failure(IllegalArgumentException(trimmed))
    val (day, month, yearText) = match.destructured
    val year = when (yearText.length) {
        0 -> thisYear
        2 -> 2000 + yearText.toInt()
        else -> yearText.toInt()
    }
    return CalendarDay.of(year, month.toInt(), day.toInt())?.let { Result.success(it) }
        ?: Result.failure(IllegalArgumentException(trimmed))
}

/** The text of a date field for an ISO date of the filters, `TT.MM.JJJJ`; empty without one. */
fun filterDateText(iso: String?): String = iso?.let(CalendarDay::parseIso)?.display().orEmpty()
