package at.elitezettl.kanban.client

import kotlin.test.Test
import kotlin.test.assertEquals

class DateTextsTest {
    private val due = CalendarDay(2026, 12, 8)

    @Test
    fun weekdayAndDateInEveryLanguage() {
        assertEquals(
            listOf("Tue, Dec 8", "Di., 8. Dez.", "mar. 8 déc.", "mar 8 dic", "mar, 8 dic", "Вт, 8 груд."),
            Language.entries.map { it.strings.dates.weekdayDate(due, withYear = false) },
        )
    }

    @Test
    fun yearWhenNotThisYear() {
        assertEquals("Tue, Dec 8, 2026", DateTextsEn.weekdayDate(due, withYear = true))
        assertEquals("Di., 8. Dez. 2026", DateTextsDe.weekdayDate(due, withYear = true))
        assertEquals("Вт, 8 груд. 2026", DateTextsUk.weekdayDate(due, withYear = true))
    }

    @Test
    fun dayMonthAndDateTime() {
        assertEquals(
            listOf("Dec 8", "8. Dez.", "8 déc.", "8 dic", "8 dic", "8 груд."),
            Language.entries.map { it.strings.dates.dayMonth(due) },
        )
        assertEquals(
            listOf("Dec 8", "08.12.", "08/12", "08/12", "08/12", "08.12"),
            Language.entries.map { it.strings.dates.shortDayMonth(due) },
        )
        assertEquals("08.12.2026, 09:05", DateTextsDe.dateTime(due, 9, 5))
        assertEquals("Dec 8, 2026, 09:05", DateTextsEn.dateTime(due, 9, 5))
        assertEquals("08.12.2026, 09:05", DateTextsUk.dateTime(due, 9, 5))
    }

    @Test
    fun dueSupportingLineFollowsTheLanguage() {
        val today = CalendarDay(2026, 12, 3)
        assertEquals("Tue, Dec 8", dueSupportingLine(due, DueMode.DAYS, today, StringsEn))
        assertEquals("Di., 8. Dez.", dueSupportingLine(due, DueMode.DAYS, today, StringsDe))
        assertEquals("5 d left", dueSupportingLine(due, DueMode.DATE, today, StringsEn))
        assertEquals("Mon, Jan 4, 2027", dueSupportingLine(CalendarDay(2027, 1, 4), DueMode.DAYS, today, StringsEn))
    }
}
