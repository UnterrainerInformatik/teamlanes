package at.elitezettl.kanban.client

/** An ISO-8601 instant in the browser's time zone, `null` when it cannot be parsed. */
expect fun localStamp(isoInstant: String): LocalStamp?

/** A day and a time of day in the browser's time zone. */
data class LocalStamp(val day: CalendarDay, val hour: Int, val minute: Int)

/** `HH:MM` in the browser's time zone for an ISO-8601 instant, `null` when it cannot be parsed. */
fun localTime(isoInstant: String, dates: DateTexts): String? = localStamp(isoInstant)?.let { dates.time(it.hour, it.minute) }

/** The date and time in the browser's time zone for an ISO-8601 instant, `null` when it cannot be parsed. */
fun localDateTime(isoInstant: String, dates: DateTexts): String? =
    localStamp(isoInstant)?.let { dates.dateTime(it.day, it.hour, it.minute) }

/** The short day and month in the browser's time zone for an ISO-8601 instant, `null` when it cannot be parsed. */
fun localDayMonth(isoInstant: String, dates: DateTexts): String? = localStamp(isoInstant)?.let { dates.shortDayMonth(it.day) }

/** Today in the browser's time zone; only used to complete a date typed without a year. */
expect fun localToday(): CalendarDay

/** A date without time and time zone. */
data class CalendarDay(val year: Int, val month: Int, val day: Int) : Comparable<CalendarDay> {

    /** `YYYY-MM-DD`, as the REST API expects. */
    fun iso(): String = "${year.toString().padStart(4, '0')}-${two(month)}-${two(day)}"

    /** `DD.MM.YYYY`, as the dialog shows it. */
    fun display(): String = "${two(day)}.${two(month)}.$year"

    override fun compareTo(other: CalendarDay): Int = compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    /** The day [days] calendar days later (earlier when negative). */
    fun plusDays(days: Int): CalendarDay = fromEpochDay(epochDay() + days)

    /** Calendar days from this day to [other]: positive when [other] is later. */
    fun daysUntil(other: CalendarDay): Int = (other.epochDay() - epochDay()).toInt()

    /** 0 for Monday to 6 for Sunday (1970-01-01 was a Thursday). */
    fun dayOfWeek(): Int = (epochDay() + 3).mod(7L).toInt()

    /** Days since 1970-01-01 (Howard Hinnant's `days_from_civil`). */
    private fun epochDay(): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = y.floorDiv(400L)
        val yearOfEra = y - era * 400
        val dayOfYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return era * 146097 + dayOfEra - 719468
    }

    companion object {
        /** The inverse of [epochDay] (`civil_from_days`). */
        private fun fromEpochDay(epochDay: Long): CalendarDay {
            val z = epochDay + 719468
            val era = z.floorDiv(146097L)
            val dayOfEra = z - era * 146097
            val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val mp = (5 * dayOfYear + 2) / 153
            val day = (dayOfYear - (153 * mp + 2) / 5 + 1).toInt()
            val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
            val year = (yearOfEra + era * 400 + if (month <= 2) 1 else 0).toInt()
            return CalendarDay(year, month, day)
        }

        /** A valid day, or `null` for dates like 31.11. or 29.02. outside a leap year. */
        fun of(year: Int, month: Int, day: Int): CalendarDay? =
            if (month in 1..12 && day in 1..daysInMonth(year, month)) CalendarDay(year, month, day) else null

        /** Parses `YYYY-MM-DD`; `null` when it is not a valid date. */
        fun parseIso(iso: String): CalendarDay? {
            val parts = iso.split('-')
            if (parts.size != 3) return null
            val numbers = parts.map { it.toIntOrNull() ?: return null }
            return of(numbers[0], numbers[1], numbers[2])
        }

        private fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
}

private fun two(value: Int) = value.toString().padStart(2, '0')

private val DUE_DATE_INPUT = Regex("""(\d{1,2})\.(\d{1,2})\.(\d{2}|\d{4})?""")

/**
 * Parses the due date field: `TT.MM.`, `TT.MM.JJ` or `TT.MM.JJJJ`; empty means no due date. Without a year the date
 * is its next occurrence from [today] on, today included. Fails for anything that is not a valid date.
 */
fun parseDueDate(input: String, today: CalendarDay): Result<CalendarDay?> {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return Result.success(null)
    val match = DUE_DATE_INPUT.matchEntire(trimmed) ?: return Result.failure(IllegalArgumentException(trimmed))
    val day = match.groupValues[1].toInt()
    val month = match.groupValues[2].toInt()
    val yearText = match.groupValues[3]
    val date = if (yearText.isNotEmpty()) {
        CalendarDay.of(if (yearText.length == 2) 2000 + yearText.toInt() else yearText.toInt(), month, day)
    } else {
        // A 29.02. may only come back in a later leap year
        (today.year..today.year + 8).firstNotNullOfOrNull { year ->
            CalendarDay.of(year, month, day)?.takeIf { it >= today }
        }
    }
    return date?.let { Result.success(it) } ?: Result.failure(IllegalArgumentException(trimmed))
}

/** How the due date field takes its entry: a number of days from today, or a date. */
enum class DueMode { DAYS, DATE }

/** The most days the due date field takes in [DueMode.DAYS]. */
const val MAX_DUE_DAYS = 365

/**
 * Parses the due date field in [mode]: in [DueMode.DAYS] a whole number from 0 to [MAX_DUE_DAYS], meaning [today]
 * plus that many days; in [DueMode.DATE] as [parseDueDate]. Empty means no due date (the default deadline). Fails for
 * anything else.
 */
fun parseDueInput(input: String, mode: DueMode, today: CalendarDay): Result<CalendarDay?> = when (mode) {
    DueMode.DATE -> parseDueDate(input, today)
    DueMode.DAYS -> {
        val trimmed = input.trim()
        val days = trimmed.toIntOrNull()
        when {
            trimmed.isEmpty() -> Result.success(null)
            days == null || days !in 0..MAX_DUE_DAYS -> Result.failure(IllegalArgumentException(trimmed))
            else -> Result.success(today.plusDays(days))
        }
    }
}

/**
 * The due date field's text for [date] in [mode]: the days from [today] (or [dueInDays], the server's count of an
 * opened card, which may be negative), or `DD.MM.YYYY`; empty without a date.
 */
fun formatDueInput(date: CalendarDay?, mode: DueMode, today: CalendarDay, dueInDays: Int? = null): String = when {
    date == null -> ""
    mode == DueMode.DATE -> date.display()
    else -> (dueInDays ?: today.daysUntil(date)).toString()
}

/**
 * The line below the due date field in the language of [strings]: the date with its weekday in [DueMode.DAYS] (the
 * year only when it is not this year), the days until due otherwise.
 */
fun dueSupportingLine(date: CalendarDay, mode: DueMode, today: CalendarDay, strings: Strings): String = when (mode) {
    DueMode.DAYS -> strings.dates.weekdayDate(date, withYear = date.year != today.year)
    DueMode.DATE -> strings.due(today.daysUntil(date))
}
