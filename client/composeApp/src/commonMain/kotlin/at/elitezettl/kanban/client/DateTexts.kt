package at.elitezettl.kanban.client

/**
 * How one language writes the few dates the interface shows. Kotlin/Wasm has no `Intl` binding in its standard
 * library, so the names and the order live here. Times are written with 24 hours in every language. The due date
 * field itself takes and shows `DD.MM.YYYY` in every language ([CalendarDay.display]).
 */
abstract class DateTexts(
    /** Monday to Sunday, abbreviated. */
    private val weekdays: List<String>,
    /** January to December, abbreviated. */
    private val months: List<String>,
) {
    init {
        require(weekdays.size == 7 && months.size == 12)
    }

    fun weekday(date: CalendarDay): String = weekdays[date.dayOfWeek()]

    fun month(date: CalendarDay): String = months[date.month - 1]

    /** The day and month, e.g. `8. Dez.` or `Dec 8`. */
    abstract fun dayMonth(date: CalendarDay): String

    /** The day and month as short as the language writes them, for the card tile, e.g. `08.12.` or `Dec 8`. */
    open fun shortDayMonth(date: CalendarDay): String = "${two(date.day)}/${two(date.month)}"

    /** The weekday, day and month, the year only [withYear], e.g. `Di., 8. Dez.` or `Tue, Dec 8`. */
    abstract fun weekdayDate(date: CalendarDay, withYear: Boolean): String

    /** A date with time, e.g. `08.12.2026, 14:05` or `Dec 8, 2026, 14:05`. */
    abstract fun dateTime(date: CalendarDay, hour: Int, minute: Int): String

    /** `HH:MM`. */
    fun time(hour: Int, minute: Int): String = "${two(hour)}:${two(minute)}"
}

object DateTextsEn : DateTexts(
    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
    listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
) {
    // A month name, as day and month in figures are read either way round in English
    override fun shortDayMonth(date: CalendarDay) = dayMonth(date)
    override fun dayMonth(date: CalendarDay) = "${month(date)} ${date.day}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)}, ${dayMonth(date)}" + if (withYear) ", ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${dayMonth(date)}, ${date.year}, ${time(hour, minute)}"
}

object DateTextsDe : DateTexts(
    listOf("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So."),
    listOf("Jan.", "Feb.", "März", "Apr.", "Mai", "Juni", "Juli", "Aug.", "Sept.", "Okt.", "Nov.", "Dez."),
) {
    override fun shortDayMonth(date: CalendarDay) = "${two(date.day)}.${two(date.month)}."
    override fun dayMonth(date: CalendarDay) = "${date.day}. ${month(date)}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)}, ${dayMonth(date)}" + if (withYear) " ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${date.display()}, ${time(hour, minute)}"
}

object DateTextsFr : DateTexts(
    listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim."),
    listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."),
) {
    override fun dayMonth(date: CalendarDay) = "${date.day} ${month(date)}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)} ${dayMonth(date)}" + if (withYear) " ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${dayMonth(date)} ${date.year}, ${time(hour, minute)}"
}

object DateTextsIt : DateTexts(
    listOf("lun", "mar", "mer", "gio", "ven", "sab", "dom"),
    listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic"),
) {
    override fun dayMonth(date: CalendarDay) = "${date.day} ${month(date)}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)} ${dayMonth(date)}" + if (withYear) " ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${dayMonth(date)} ${date.year}, ${time(hour, minute)}"
}

object DateTextsEs : DateTexts(
    listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom"),
    listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic"),
) {
    override fun dayMonth(date: CalendarDay) = "${date.day} ${month(date)}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)}, ${dayMonth(date)}" + if (withYear) " ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${dayMonth(date)} ${date.year}, ${time(hour, minute)}"
}

object DateTextsUk : DateTexts(
    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд"),
    // Genitive, as after a day number: 8 груд.
    listOf("січ.", "лют.", "бер.", "квіт.", "трав.", "черв.", "лип.", "серп.", "вер.", "жовт.", "лист.", "груд."),
) {
    override fun shortDayMonth(date: CalendarDay) = "${two(date.day)}.${two(date.month)}"
    override fun dayMonth(date: CalendarDay) = "${date.day} ${month(date)}"
    override fun weekdayDate(date: CalendarDay, withYear: Boolean) =
        "${weekday(date)}, ${dayMonth(date)}" + if (withYear) " ${date.year}" else ""
    override fun dateTime(date: CalendarDay, hour: Int, minute: Int) = "${date.display()}, ${time(hour, minute)}"
}

private fun two(value: Int) = value.toString().padStart(2, '0')
