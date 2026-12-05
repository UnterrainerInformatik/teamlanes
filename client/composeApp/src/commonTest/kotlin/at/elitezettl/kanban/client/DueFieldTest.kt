package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.cards.DueField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The due date field `Fällig` with `Tage` / `Datum`, without the dialog around it. */
class DueFieldTest {

    /** Thursday. */
    private val today = CalendarDay(2026, 12, 3)

    @Test
    fun calendarArithmetic() {
        assertEquals(CalendarDay(2026, 12, 5), today.plusDays(2))
        assertEquals(CalendarDay(2027, 1, 1), CalendarDay(2026, 12, 31).plusDays(1))
        assertEquals(CalendarDay(2028, 2, 29), CalendarDay(2028, 2, 28).plusDays(1))
        assertEquals(CalendarDay(2026, 11, 30), today.plusDays(-3))
        assertEquals(21, today.daysUntil(CalendarDay(2026, 12, 24)))
        assertEquals(-2, today.daysUntil(CalendarDay(2026, 12, 1)))
        assertEquals(3, today.dayOfWeek())
        assertEquals(5, CalendarDay(2026, 12, 5).dayOfWeek())
        assertEquals(3, CalendarDay(1970, 1, 1).dayOfWeek())
    }

    @Test
    fun daysOnANewCard() {
        val due = DueField().copy(text = "2")

        assertEquals(CalendarDay(2026, 12, 5), due.resolve(today).getOrThrow())
        assertEquals("Sa., 5. Dez.", dueSupportingLine(due.resolve(today).getOrThrow()!!, DueMode.DAYS, today, StringsDe))
    }

    @Test
    fun daysRange() {
        assertEquals(today, parseDueInput("0", DueMode.DAYS, today).getOrThrow())
        assertEquals(today.plusDays(365), parseDueInput(" 365 ", DueMode.DAYS, today).getOrThrow())
        assertNull(parseDueInput("  ", DueMode.DAYS, today).getOrThrow())
        for (input in listOf("-3", "366", "abc", "2,5", "24.12.")) {
            assertTrue(parseDueInput(input, DueMode.DAYS, today).isFailure, input)
        }
    }

    @Test
    fun daysCountDown() {
        val card = Examples.card(1).copy(dueDate = "2026-12-05", dueInDays = 2)
        assertEquals("2", DueField.of(card, DueMode.DAYS, today).text)
        val tomorrow = card.copy(dueInDays = 1)
        assertEquals("1", DueField.of(tomorrow, DueMode.DAYS, today.plusDays(1)).text)
    }

    @Test
    fun overdueCardShowsNegativeDaysWithoutAnError() {
        val card = Examples.card(1).copy(dueDate = "2026-12-01", dueInDays = -2, overdue = true)
        val due = DueField.of(card, DueMode.DAYS, today)

        assertEquals("-2", due.text)
        assertEquals(CalendarDay(2026, 12, 1), due.resolve(today).getOrThrow())
        assertEquals("01.12.2026", due.switchedTo(DueMode.DATE, today).text)
        // Typed by the user, a negative number is no valid entry
        assertTrue(due.copy(text = "-3").resolve(today).isFailure)
    }

    @Test
    fun dateOnAnOpenedCard() {
        val due = DueField.of(Examples.card(1).copy(dueDate = "2026-12-05", dueInDays = 2), DueMode.DATE, today)
        assertEquals("05.12.2026", due.text)

        val typed = due.copy(text = "24.12.")
        val date = typed.resolve(today).getOrThrow()!!

        assertEquals("2026-12-24", date.iso())
        assertEquals("noch 21 T.", dueSupportingLine(date, DueMode.DATE, today, StringsDe))
        assertEquals("24.12.2026", formatDueInput(date, DueMode.DATE, today))
    }

    @Test
    fun switchingKeepsTheDueDate() {
        val days = DueField().copy(text = "7")

        val date = days.switchedTo(DueMode.DATE, today)

        assertEquals("10.12.2026", date.text)
        assertEquals(DueMode.DATE, date.mode)
        assertEquals("7", date.switchedTo(DueMode.DAYS, today).text)
        assertEquals(date, date.switchedTo(DueMode.DATE, today))
    }

    @Test
    fun switchingKeepsAnInvalidEntryAsTyped() {
        val invalid = DueField().copy(text = "abc")

        val switched = invalid.switchedTo(DueMode.DATE, today)

        assertEquals("abc", switched.text)
        assertTrue(switched.resolve(today).isFailure)
        assertEquals(StringsDe.fieldDueDateHint, switched.hint(StringsDe))
        assertEquals(StringsDe.fieldDueDaysHint, invalid.hint(StringsDe))
    }

    @Test
    fun emptyFieldIsTheDefaultDeadline() {
        assertNull(DueField().resolve(today).getOrThrow())
        assertEquals("", DueField().switchedTo(DueMode.DATE, today).text)
        assertNull(DueField.of(null as CalendarDay?, DueMode.DAYS, today).resolve(today).getOrThrow())
    }

    @Test
    fun dateWithoutYearInThePastPartOfTheYear() {
        assertEquals(
            CalendarDay(2027, 1, 5),
            parseDueInput("05.01.", DueMode.DATE, CalendarDay(2026, 11, 19)).getOrThrow(),
        )
    }

    @Test
    fun invalidDate() {
        assertTrue(DueField(mode = DueMode.DATE).copy(text = "31.11.").resolve(today).isFailure)
    }
}
