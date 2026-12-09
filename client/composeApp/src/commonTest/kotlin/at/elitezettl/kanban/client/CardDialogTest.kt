package at.elitezettl.kanban.client

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.cards.CardDialogLayout
import at.elitezettl.kanban.client.cards.DueField
import at.elitezettl.kanban.client.cards.EditStart
import at.elitezettl.kanban.client.cards.PriorityFields
import at.elitezettl.kanban.client.cards.cardDialogLayout
import at.elitezettl.kanban.client.cards.editStartValue
import at.elitezettl.kanban.client.cards.filterPeople
import at.elitezettl.kanban.client.cards.quickPicks
import at.elitezettl.kanban.client.cards.typedChar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardDialogTest {

    private val TODAY = CalendarDay(2026, 12, 3)

    @Test
    fun wideWindowsGetTwoColumns() {
        assertEquals(CardDialogLayout.TWO_COLUMNS, cardDialogLayout(960.dp))
        assertEquals(CardDialogLayout.TWO_COLUMNS, cardDialogLayout(1920.dp))
        assertEquals(CardDialogLayout.ONE_COLUMN, cardDialogLayout(959.dp))
        assertEquals(CardDialogLayout.ONE_COLUMN, cardDialogLayout(400.dp))
    }

    @Test
    fun parkANewCard() {
        val fields = PriorityFields.of(null, TODAY)
        assertFalse(fields.parked)
        assertEquals("normal", fields.priority)
        assertEquals(DueMode.DAYS, fields.due.mode)

        val parked = fields.copy(high = true, due = fields.due.copy(text = "5")).withParked(true)

        assertEquals("parked", parked.priority)
        assertEquals("", parked.due.text)
    }

    @Test
    fun parkHidesTheDueFieldAndTheSwitch() {
        val card = Examples.card(1).copy(priority = "parked")
        val fields = PriorityFields.of(card, TODAY)

        assertTrue(fields.parked)
        assertFalse(fields.showsDueFields)
        assertTrue(fields.withParked(false).showsDueFields)
    }

    @Test
    fun pickAParkedCardUpAgain() {
        val card = Examples.card(1).copy(priority = "parked")

        val picked = PriorityFields.of(card, TODAY).withParked(false)

        assertEquals(PriorityFields(parked = false, high = false, due = DueField()), picked)
        assertEquals("normal", picked.priority)
        assertEquals("high", picked.copy(high = true).priority)
        // The server answers with the default deadline, which the field shows in days
        val answer = card.copy(priority = "normal", dueDate = "2026-12-10", dueInDays = 7)
        assertEquals("7", DueField.of(answer, picked.due.mode, TODAY).text)
    }

    @Test
    fun pickerSearchesNamesAndKeepsServerOrder() {
        val people = listOf(
            LaneDto(LaneKind.OPEN, null, displayName = "Offen"),
            LaneDto(LaneKind.PERSON, "lukas.huber@x", "Lukas", "Huber", "Lukas Huber", "lukas.huber@x"),
            LaneDto(LaneKind.PERSON, "sina.muster@x", "Sina", "Muster", "Sina Muster", "sina.muster@x"),
        )
        assertEquals(people, filterPeople(people, ""))
        assertEquals(listOf("Lukas Huber"), filterPeople(people, "luk").map { it.displayName })
        assertEquals(listOf("Sina Muster"), filterPeople(people, "MUSTER").map { it.displayName })
        assertEquals(listOf("Offen"), filterPeople(people, "off").map { it.displayName })
    }

    @Test
    fun quickPicksFollowTheServerRank() {
        val people = listOf(
            LaneDto(LaneKind.OPEN, null, displayName = "Offen", openCardCount = 9),
            LaneDto(LaneKind.PERSON, "anna@x", displayName = "Anna Berger", quickPickRank = 3),
            LaneDto(LaneKind.PERSON, "georg@x", displayName = "Georg Huber", quickPickRank = 1),
            LaneDto(LaneKind.PERSON, "luki@x", displayName = "Luki Huber"),
            LaneDto(LaneKind.PERSON, "sina@x", displayName = "Sina Muster", quickPickRank = 2),
        )
        assertEquals(
            listOf("Georg Huber", "Sina Muster", "Anna Berger"),
            quickPicks(people).map { it.displayName },
        )
        assertEquals(emptyList(), quickPicks(null))
        assertEquals(emptyList(), quickPicks(people.map { it.copy(quickPickRank = null) }))
    }

    @Test
    fun dueDateWithoutYearIsTheNextOccurrence() {
        val today = CalendarDay(2026, 11, 19)
        assertEquals(CalendarDay(2027, 1, 5), parseDueDate("05.01.", today).getOrThrow())
        assertEquals(CalendarDay(2026, 11, 19), parseDueDate("19.11.", today).getOrThrow())
        assertEquals(CalendarDay(2026, 11, 20), parseDueDate(" 20.11. ", today).getOrThrow())
        assertEquals(CalendarDay(2028, 2, 29), parseDueDate("29.2.", today).getOrThrow())
    }

    @Test
    fun dueDateWithYear() {
        val today = CalendarDay(2026, 11, 19)
        assertEquals(CalendarDay(2026, 12, 24), parseDueDate("24.12.26", today).getOrThrow())
        assertEquals(CalendarDay(2025, 3, 1), parseDueDate("1.3.2025", today).getOrThrow())
        assertEquals(null, parseDueDate("  ", today).getOrThrow())
    }

    @Test
    fun invalidDueDatesFail() {
        val today = CalendarDay(2026, 11, 19)
        for (input in listOf("31.11.", "29.02.2027", "00.01.", "1.13.", "morgen", "20.11", "20.11.202", "2026-11-20")) {
            assertTrue(parseDueDate(input, today).isFailure, input)
        }
    }

    @Test
    fun dueDateIsShownWithFullYear() {
        assertEquals("05.01.2027", formatDueInput(CalendarDay(2027, 1, 5), DueMode.DATE, TODAY))
        assertEquals("", formatDueInput(null, DueMode.DATE, TODAY))
        assertEquals("2027-01-05", CalendarDay(2027, 1, 5).iso())
    }

    @Test
    fun dueTexts() {
        assertEquals("noch 3 T.", StringsDe.due(3))
        assertEquals("noch 1 T.", StringsDe.due(1))
        assertEquals("heute fällig", StringsDe.due(0))
        assertEquals("2 T. über", StringsDe.due(-2))
    }

    @Test
    fun typingInTheRenderedViewAppendsTheCharacter() {
        assertEquals(' ', typedChar(Key.Spacebar, ' '.code, ctrl = false, alt = false, meta = false))
        assertEquals('ä', typedChar(Key.Unknown, 'ä'.code, ctrl = false, alt = false, meta = false))
        assertEquals('S', typedChar(Key.S, 'S'.code, ctrl = false, alt = false, meta = false))
        // AltGr reports Ctrl and Alt together
        assertEquals('@', typedChar(Key.Q, '@'.code, ctrl = true, alt = true, meta = false))
        // The same code points as the navigation keys below, typed by character keys
        assertEquals('#', typedChar(Key.Unknown, 35, ctrl = false, alt = false, meta = false))
        assertEquals('.', typedChar(Key.Period, 46, ctrl = false, alt = false, meta = false))
    }

    @Test
    fun shortcutsAndControlKeysTypeNothing() {
        assertNull(typedChar(Key.C, 'c'.code, ctrl = true, alt = false, meta = false))
        assertNull(typedChar(Key.V, 'v'.code, ctrl = false, alt = false, meta = true))
        assertNull(typedChar(Key.X, 'x'.code, ctrl = false, alt = true, meta = false))
        assertNull(typedChar(Key.Unknown, 0, ctrl = false, alt = false, meta = false))
        assertNull(typedChar(Key.Unknown, 27, ctrl = false, alt = false, meta = false))
        assertNull(typedChar(Key.Unknown, 13, ctrl = false, alt = false, meta = false))
        assertNull(typedChar(Key.Unknown, 0x7F, ctrl = false, alt = false, meta = false))
        assertNull(typedChar(Key.Unknown, 0x1F534, ctrl = false, alt = false, meta = false))
    }

    @Test
    fun navigationAndFunctionKeysTypeNothing() {
        // On Compose/Wasm these report their DOM keyCode, a printable code point
        val keys = listOf(
            Key.PageUp to 33, Key.PageDown to 34, Key.MoveEnd to 35, Key.MoveHome to 36,
            Key.DirectionLeft to 37, Key.DirectionUp to 38, Key.DirectionRight to 39, Key.DirectionDown to 40,
            Key.Insert to 45, Key.Delete to 46, Key.F5 to 116,
        )
        for ((key, codePoint) in keys) {
            assertNull(typedChar(key, codePoint, ctrl = false, alt = false, meta = false), "$key")
        }
    }

    @Test
    fun editingStartsWhereClicked() {
        val text = "Drucker tauschen\n- [ ] Toner"
        assertEquals(TextRange(19), editStartValue(text, EditStart.At(19)).selection)
        assertEquals(TextRange(text.length), editStartValue(text, EditStart.At(99)).selection)
        assertEquals(TextRange(text.length), editStartValue(text, EditStart.End).selection)
        assertEquals(text, editStartValue(text, EditStart.End).text)
    }

    @Test
    fun clickBelowTheTextAddsAnEmptyLastLine() {
        val below = editStartValue("Drucker tauschen\n- [ ] Toner", EditStart.NewLineAtEnd)
        assertEquals("Drucker tauschen\n- [ ] Toner\n", below.text)
        assertEquals(TextRange(below.text.length), below.selection)
        assertEquals("Drucker\n", editStartValue("Drucker\n", EditStart.NewLineAtEnd).text)
        assertEquals("", editStartValue("", EditStart.NewLineAtEnd).text)
    }
}
