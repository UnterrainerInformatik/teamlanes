package at.elitezettl.kanban.client.cards

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.season.DecorationSlot
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.Slot
import at.elitezettl.kanban.client.season.decorationDialogFree
import at.elitezettl.kanban.client.season.decorationStageTop
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import at.elitezettl.kanban.client.CalendarDay
import at.elitezettl.kanban.client.DueMode
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.PRIORITY_HIGH
import at.elitezettl.kanban.client.api.PRIORITY_NORMAL
import at.elitezettl.kanban.client.api.PRIORITY_PARKED
import at.elitezettl.kanban.client.board.Outcome
import at.elitezettl.kanban.client.board.SCROLLBAR_THICKNESS
import at.elitezettl.kanban.client.board.SaveResult
import at.elitezettl.kanban.client.board.VerticalScrollbarFor
import at.elitezettl.kanban.client.board.hasFinePointer
import at.elitezettl.kanban.client.dueSupportingLine
import at.elitezettl.kanban.client.formatDueInput
import at.elitezettl.kanban.client.localDateTime
import at.elitezettl.kanban.client.localToday
import at.elitezettl.kanban.client.markdown.CARD_ICONS
import at.elitezettl.kanban.client.markdown.EmojiBlockTransformation
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.markdown.LocalIconFonts
import at.elitezettl.kanban.client.markdown.applyHighlight
import at.elitezettl.kanban.client.markdown.continueList
import at.elitezettl.kanban.client.markdown.insertLink
import at.elitezettl.kanban.client.markdown.insertText
import at.elitezettl.kanban.client.markdown.markdownInlineContent
import at.elitezettl.kanban.client.markdown.markdownStyle
import at.elitezettl.kanban.client.markdown.rememberMarkdown
import at.elitezettl.kanban.client.markdown.sourceOffset
import at.elitezettl.kanban.client.markdown.toggleBullet
import at.elitezettl.kanban.client.markdown.toggleCheckbox
import at.elitezettl.kanban.client.markdown.toggleCheckboxItem
import at.elitezettl.kanban.client.markdown.wrapInline
import at.elitezettl.kanban.client.parseDueInput
import at.elitezettl.kanban.client.theme.Icons
import at.elitezettl.kanban.client.theme.LocalHighlightPalette
import kotlin.time.Clock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the card dialog is opened for. */
sealed interface CardDialogMode {
    /** A new card, for [assignee] (`null` for `Offen`) unless the user picks someone else. */
    data class Create(val assignee: String?, val assigneeName: String) : CardDialogMode
    /** An opened card; [assigneeName] is the display name of its lane, `Offen` without a person. */
    data class Edit(val card: CardDto, val assigneeName: String) : CardDialogMode
}

/** Longest card text the server accepts, after trimming; shown in the dialog's counter. */
const val MAX_CARD_TEXT_LENGTH = 100_000

/**
 * The due date field `Fällig`: [text] as typed in [mode]. [filled] is what the dialog itself last wrote into the field
 * (on opening, after a save, on a mode switch) and the date it stands for, so the field resolves to that date while
 * the text is unchanged, even where the text alone would not parse (the negative days of an overdue card).
 */
data class DueField(val text: String = "", val mode: DueMode = DueMode.DAYS, val filled: Filled? = null) {

    /** A text the dialog wrote and the due date it stands for. */
    data class Filled(val text: String, val date: CalendarDay?)

    /** The due date the field stands for (`null`: empty, the default deadline), or a failure for an invalid entry. */
    fun resolve(today: CalendarDay): Result<CalendarDay?> =
        if (filled != null && filled.text == text) Result.success(filled.date) else parseDueInput(text, mode, today)

    /** The hint for an invalid entry in the current mode. */
    fun hint(strings: Strings): String = if (mode == DueMode.DAYS) strings.fieldDueDaysHint else strings.fieldDueDateHint

    /** The field in [newMode]: a valid entry is converted and keeps its date, an invalid one stays as typed. */
    fun switchedTo(newMode: DueMode, today: CalendarDay): DueField = when {
        newMode == mode -> this
        else -> resolve(today).fold({ of(it, newMode, today) }, { copy(mode = newMode, filled = null) })
    }

    companion object {
        /** The field showing [date] in [mode]; [dueInDays], the server's count, is shown in [DueMode.DAYS]. */
        fun of(date: CalendarDay?, mode: DueMode, today: CalendarDay, dueInDays: Int? = null): DueField {
            val text = formatDueInput(date, mode, today, dueInDays)
            return DueField(text, mode, Filled(text, date))
        }

        /** The field for the due date of an opened [card] in [mode], empty for a new card or a parked one. */
        fun of(card: CardDto?, mode: DueMode, today: CalendarDay): DueField =
            of(card?.dueDate?.let(CalendarDay::parseIso), mode, today, card?.dueInDays)
    }
}

/**
 * The checkbox `Liegt noch rum`, the switch `Hohe Priorität` and the due date field of the dialog, as typed. While
 * [parked] the due date field and the switch are hidden; checking or unchecking it empties the field and switches
 * [high] off, so a card picked up again gets a fresh deadline from the server unless the user enters one.
 */
data class PriorityFields(val parked: Boolean, val high: Boolean, val due: DueField) {
    /** The due date field and the high switch are shown. */
    val showsDueFields: Boolean get() = !parked

    /** The priority to save. */
    val priority: String
        get() = when {
            parked -> PRIORITY_PARKED
            high -> PRIORITY_HIGH
            else -> PRIORITY_NORMAL
        }

    fun withParked(checked: Boolean): PriorityFields =
        if (checked == parked) this else PriorityFields(parked = checked, high = false, due = DueField(mode = due.mode))

    companion object {
        /** The fields of an opened [card], or empty for a new one; the due date field starts in [DueMode.DAYS]. */
        fun of(card: CardDto?, today: CalendarDay) = PriorityFields(
            parked = card?.isParked == true,
            high = card?.isHigh == true,
            due = DueField.of(card, DueMode.DAYS, today),
        )
    }
}

/** How the last autosave of an opened card went; with the pending state it makes the status in the button row. */
private enum class SaveStatus { NONE, SAVED, FAILED }

/** Pause after the last keystroke before the text of an opened card is saved. */
private const val TEXT_SAVE_DELAY_MS = 1_000L

/** Narrower than a text button's default 12 dp, so the buttons fit in one row at phone width. */
private val DELETE_BUTTON_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/** Narrower than an outlined button's default 24 dp, for the same reason; tighter still in a narrow dialog. */
private val FINISH_BUTTON_PADDING = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val FINISH_BUTTON_PADDING_NARROW = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/** `Schließen` in a narrow dialog: narrower than a button's default 24 dp, so it does not wrap at phone width. */
private val CLOSE_BUTTON_PADDING_NARROW = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/**
 * Wakes the autosave loop of an opened card. Conflated, so the loop always saves the newest draft once, however many
 * changes came in; [immediate] (plain field, read by the loop) skips the pause after typing.
 */
private class SaveTriggers {
    val channel = Channel<Unit>(Channel.CONFLATED)
    var immediate = false

    fun send(immediate: Boolean) {
        if (immediate) this.immediate = true
        channel.trySend(Unit)
    }
}

/**
 * Create or edit a card: the text (first line is the title; an opened card shows it rendered as Markdown until the
 * user clicks it (the cursor lands at the clicked place, in a new last line for a click below the text, see
 * [EditStart]) or types, then the text field with a toolbar above it for bold, italics, lists, checkboxes, links and
 * highlights, the colours in a menu, icons from a menu ([CARD_ICONS]), and `Vorschau`, which switches back to the rendered draft, as does a tap anywhere
 * in the dialog outside the text field and the toolbar, while the tapped element still does its own thing; the user
 * can switch both ways as often as they like), the due date (as days from today or as a date), the checkbox `Liegt noch rum`, the
 * switch `Hohe Priorität` and the person, chosen with a quick-pick button for the busiest people or through the person
 * picker. The lanes are loaded when the dialog opens.
 *
 * In a window at least [TWO_COLUMN_MIN_WIDTH] wide the text stands in a left column filling the dialog's height and
 * scrolls inside, the rest in a right column that scrolls on its own; narrower, everything stands in one column that
 * scrolls as a whole. The button row stays at the bottom in both. A resize switches the layout at once; the text part
 * is moved, not recreated, so draft, cursor and focus stay.
 *
 * A new card is sent once with `Anlegen` through [onCreate] and closes on [Outcome.Ok]; `Abbrechen` discards it. An
 * opened card saves itself through [onUpdate], one save at a time against the card as last saved: the text one second
 * after the last keystroke and at once on switching to the rendered view, checkboxes, priority, `Liegt noch rum` and
 * the person at once, the due date when its field loses the focus. The button row holds `Erledigt` at the left end,
 * then the status (`Speichert …`, `Gespeichert`, `Nicht gespeichert`), then `Löschen` and `Schließen` at the right.
 * Closing (`Schließen`, `Esc`, `Ctrl+Enter`, a tap next to the dialog) first saves what is pending and stays open when
 * an entry is invalid or the save failed. `Erledigt` does the same and then finishes the card through [onFinish]
 * before closing; without confirmation, the board's notice offers `Rückgängig`; if the finish fails the dialog stays
 * open. Validation errors of a `400` appear at their field; the rest of the change is saved without the
 * rejected field until it is edited. `Löschen` asks first and drops what is pending.
 * Keys, wherever the focus is in the dialog: `Ctrl+Enter` creates or closes, `Esc` cancels or closes, `Ctrl+Entf`
 * asks to delete (opened card only); in the confirmation `Enter` deletes and `Esc` goes back; with the highlight or
 * icon menu open `Esc` only closes the menu; `Ctrl+Z` undoes and `Ctrl+Y` or `Ctrl+Shift+Z` redoes a change of the card text
 * (see [TextHistory]), in the text field and in the rendered view, not in the due date field. Ignored
 * while the card is being created or deleted and while picking a person.
 */
@Composable
fun CardDialog(
    mode: CardDialogMode,
    people: List<LaneDto>?,
    onLoadPeople: () -> Unit,
    onCreate: suspend (text: String, assignee: String?, dueDate: String?, priority: String) -> Outcome,
    onUpdate: suspend (saved: CardDto, draft: CardDraft) -> SaveResult,
    onDelete: suspend (CardDto) -> Outcome,
    onFinish: suspend (CardDto) -> Outcome,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val texts = strings
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnFinish by rememberUpdatedState(onFinish)
    val card = (mode as? CardDialogMode.Edit)?.card
    // The cursor starts at the end of the text, nothing selected
    var textValue by remember { mutableStateOf(TextFieldValue(card?.text ?: "", TextRange(card?.text?.length ?: 0))) }
    val text = textValue.text
    // Undo history of the card text; the revision makes the undo and redo buttons follow it
    val history = remember { TextHistory(textValue) }
    var historyRevision by remember { mutableIntStateOf(0) }
    // Set by Shift+Enter: the next change of the text field is a plain line break that continues no list
    var plainBreak by remember { mutableStateOf(false) }
    var fields by remember { mutableStateOf(PriorityFields.of(card, localToday())) }
    var assignee by remember {
        mutableStateOf(
            when (mode) {
                is CardDialogMode.Create -> mode.assignee
                is CardDialogMode.Edit -> mode.card.assignee
            },
        )
    }
    var assigneeName by remember {
        mutableStateOf(
            when (mode) {
                is CardDialogMode.Create -> mode.assigneeName
                is CardDialogMode.Edit -> mode.assigneeName
            },
        )
    }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var general by remember { mutableStateOf<String?>(null) }
    // Only while the card is being created, finished or deleted; autosave never blocks the dialog
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    // Autosave of an opened card: the card as last saved (the baseline of the next save), the due date field as last
    // left (the save sends this, not what is being typed), the fields the server rejected (left out until edited), the
    // loop's state and the close, finish or delete waiting for it
    var saved by remember { mutableStateOf(card) }
    var committedDue by remember { mutableStateOf(fields.due) }
    var rejected by remember { mutableStateOf(emptySet<String>()) }
    var saveStatus by remember { mutableStateOf(SaveStatus.NONE) }
    var saving by remember { mutableStateOf(false) }
    var inFlight by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    // Set with closing when the close is `Erledigt`: once the save went through, the card is finished, then closed
    var finishing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val triggers = remember { SaveTriggers() }
    // The current view: the text field (true) or the rendered draft (false). A new card starts in the text field, an
    // opened one rendered; a click or typing switches to the text field, `Vorschau` or a tap outside the text field and
    // the toolbar back to the rendered view.
    var editing by remember { mutableStateOf(card == null) }
    val cursorOnFocus = remember { CursorOnFocus() }
    // The toolbar menu that is open (highlight colours or icons); it does not take the focus, so the dialog's key
    // handler closes it on Esc
    var openMenu by remember { mutableStateOf<ToolbarMenu?>(null) }
    // Set when a tap outside closes a toolbar menu; that tap only closes the menu and does not switch the view
    var menuDismissed by remember { mutableStateOf(false) }
    val tapExclusions = remember { TapExclusions() }
    // A tap into one of these fields switches to the rendered view and leaves the focus there
    var dueDateFocused by remember { mutableStateOf(false) }
    var textFocused by remember { mutableStateOf(false) }
    val textFocus = remember { FocusRequester() }
    val dueDateFocus = remember { FocusRequester() }
    val dialogFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val focusMemory = remember { FocusMemory() }
    // Counts the returns from the person picker; each one puts the focus back, so typing goes on
    var pickerClosed by remember { mutableIntStateOf(0) }
    // The quick-pick buttons need the lanes right away
    LaunchedEffect(Unit) { onLoadPeople() }
    // In the text field the focus goes there, so typing goes on; the rendered text focuses the dialog itself, so a
    // phone keyboard stays closed and the dialog's keys (and typing on) still work, unless the tap that switched went
    // into the due date field: text fields take the focus on pointer up, so one frame later that field
    // has it and keeps it. Applied again after the delete confirmation and the person picker.
    LaunchedEffect(editing, confirmingDelete, pickerClosed) {
        when {
            confirmingDelete -> Unit
            editing -> textFocus.requestFocus()
            else -> {
                withFrameNanos { }
                if (!dueDateFocused) dialogFocus.requestFocus()
            }
        }
    }

    /** Asks the autosave loop to save; a new card saves nothing before `Anlegen`. */
    fun requestSave(immediate: Boolean) {
        if (card != null) triggers.send(immediate)
    }

    /** A committed due date the client cannot parse, or a field the server rejected. */
    fun invalid(): Boolean = rejected.isNotEmpty() || committedDue.resolve(localToday()).isFailure

    /** What the autosave would send against [baseline]; rejected and unparsable fields keep the baseline's value. */
    fun draftAgainst(baseline: CardDto) = CardDraft(
        text = if ("text" in rejected) baseline.text else textValue.text,
        dueDate = if ("dueDate" in rejected) {
            baseline.dueDate
        } else {
            committedDue.resolve(localToday()).fold({ it?.iso() }, { baseline.dueDate })
        },
        priority = if ("priority" in rejected) baseline.priority else fields.priority,
        assignee = if ("assignee" in rejected) baseline.assignee else assignee,
    )

    fun pending(): Boolean = saved?.let { changes(it, draftAgainst(it)) != null } == true

    /** Takes the due date as typed once its field is left; an unparsable one shows the hint and is not sent. */
    fun commitDueDate() {
        if (card == null || fields.due == committedDue) return
        committedDue = fields.due
        if (committedDue.resolve(localToday()).isFailure) {
            errors = errors + ("dueDate" to committedDue.hint(texts))
        } else {
            requestSave(immediate = true)
        }
    }

    /**
     * After a save: the saved card's due date (a fresh deadline, a date with its year, the server's days until due)
     * replaces what was sent, in the field unless it has the focus or was edited since.
     */
    fun refreshDueField(answer: CardDto, sentDue: DueField) {
        if (committedDue == sentDue && sentDue.resolve(localToday()).isSuccess && "dueDate" !in rejected) {
            val due = DueField.of(answer, sentDue.mode, localToday())
            if (!dueDateFocused && fields.due == sentDue) fields = fields.copy(due = due)
            committedDue = due
        }
    }

    // The autosave loop of an opened card: one save at a time, always the newest draft against the card as last
    // saved. Text waits for a pause in typing; the delete confirmation holds the save, and a confirmed delete drops
    // it. A close waits for the loop and only closes once nothing is pending and nothing failed.

    /** The end of the close path for `Erledigt`: finishes the card as last saved and closes on success. */
    fun finishAndClose() {
        val opened = card ?: return
        busy = true
        scope.launch {
            if (currentOnFinish(saved ?: opened) == Outcome.Ok) {
                currentOnClose()
            } else {
                closing = false
                finishing = false
            }
            busy = false
        }
    }

    if (card != null) {
        LaunchedEffect(Unit) {
            for (signal in triggers.channel) {
                saving = true
                while (!triggers.immediate && withTimeoutOrNull(TEXT_SAVE_DELAY_MS) { triggers.channel.receive() } != null) {
                    // Typing goes on: wait again
                }
                snapshotFlow { confirmingDelete }.first { !it }
                triggers.immediate = false
                if (deleting) {
                    saving = false
                    continue
                }
                val baseline = saved ?: card
                val draft = draftAgainst(baseline)
                val sentDue = committedDue
                if (changes(baseline, draft) == null) {
                    // Changed back to what is saved
                    if (saveStatus == SaveStatus.FAILED) saveStatus = SaveStatus.SAVED
                } else {
                    inFlight = true
                    val result = currentOnUpdate(baseline, draft)
                    inFlight = false
                    when (result) {
                        is SaveResult.Saved -> {
                            saved = result.card
                            saveStatus = SaveStatus.SAVED
                            general = null
                            refreshDueField(result.card, sentDue)
                        }
                        is SaveResult.Invalid -> {
                            val fieldErrors = result.outcome.fields
                            errors = errors + fieldErrors
                            general = result.outcome.message.takeIf { fieldErrors.keys.none { it in FIELDS } }
                            val newlyRejected = fieldErrors.keys.filter { it in FIELDS } - rejected
                            rejected = rejected + newlyRejected
                            saveStatus = SaveStatus.FAILED
                            // Save the rest without the rejected fields
                            if (newlyRejected.isNotEmpty()) triggers.send(immediate = true)
                        }
                        SaveResult.Failed -> saveStatus = SaveStatus.FAILED
                    }
                }
                saving = false
                if (closing) {
                    when {
                        invalid() || saveStatus == SaveStatus.FAILED -> {
                            closing = false
                            finishing = false
                        }
                        // Changed while the save ran: save that too, then close
                        pending() && draftAgainst(saved ?: card) != draft -> triggers.send(immediate = true)
                        finishing -> finishAndClose()
                        else -> currentOnClose()
                    }
                }
            }
        }
    }

    /** `Schließen`, `Esc`, `Ctrl+Enter` and a tap next to an opened card: save what is pending, then close. */
    fun close() {
        if (card == null) {
            onClose()
            return
        }
        commitDueDate()
        if (!saving && !pending() && !invalid() && saveStatus != SaveStatus.FAILED) {
            if (finishing) finishAndClose() else onClose()
        } else {
            closing = true
            triggers.send(immediate = true)
        }
    }

    /** `Erledigt`: the close path, but with the card finished before the dialog closes. */
    fun finish() {
        if (card == null) return
        finishing = true
        close()
    }

    fun startEditing(value: TextFieldValue) {
        textValue = value
        cursorOnFocus.selection = value.selection
        editing = true
    }

    /** Records [value] in the undo history; [typing] for the text field and typed characters, false for buttons. */
    fun recordHistory(value: TextFieldValue, typing: Boolean) {
        history.record(value, typing, Clock.System.now().toEpochMilliseconds())
        historyRevision++
    }

    val toggle: (Int) -> Unit = remember {
        { line ->
            val toggled = toggleCheckbox(textValue.text, line)
            textValue = TextFieldValue(toggled, TextRange(toggled.length))
            recordHistory(textValue, typing = false)
            rejected = rejected - "text"
            requestSave(immediate = true)
        }
    }

    /** A change of the text field's value, typed ([typing]) or from a toolbar button. */
    fun changeText(value: TextFieldValue, typing: Boolean) {
        val placed = cursorOnFocus.selection
        cursorOnFocus.selection = null
        if (placed != null && value.text == textValue.text && value.selection != placed) {
            // The text field's own cursor on gaining the focus; keep the one placed from the click
            textValue = textValue.copy(selection = placed)
            return
        }
        if (value.text != textValue.text) {
            rejected = rejected - "text"
            requestSave(immediate = false)
        }
        textValue = value
        errors = errors - "text"
        recordHistory(value, typing)
    }

    /**
     * A change typed in the text field: a single Enter in a list item continues or ends the list ([continueList]),
     * recorded as an undo step of its own, unless Shift+Enter asked for a plain line break.
     */
    fun typeText(value: TextFieldValue) {
        val continued = if (plainBreak) null else continueList(textValue, value)
        plainBreak = false
        if (continued != null) changeText(continued, typing = false) else changeText(value, typing = true)
    }

    /**
     * Puts an undone or redone [value] in place: a text change like any other, saved after the typing pause in the
     * text field and at once in the rendered view.
     */
    fun applyHistory(value: TextFieldValue) {
        textValue = value
        errors = errors - "text"
        rejected = rejected - "text"
        historyRevision++
        requestSave(immediate = !editing)
    }

    fun undo() {
        history.undo()?.let(::applyHistory)
    }

    fun redo() {
        history.redo()?.let(::applyHistory)
    }

    /** Back to the rendered view; an opened card saves its text right away. */
    fun showRendered() {
        openMenu = null
        editing = false
        requestSave(immediate = true)
    }

    fun pick(lane: LaneDto) {
        assignee = lane.username
        assigneeName = texts.laneName(lane)
        errors = errors - "assignee"
        rejected = rejected - "assignee"
        requestSave(immediate = true)
    }

    /** `Anlegen`: sends the new card once, as entered. */
    fun create() {
        val due = fields.due.resolve(localToday()).getOrElse {
            errors = mapOf("dueDate" to fields.due.hint(texts))
            return
        }
        busy = true
        scope.launch {
            when (val outcome = onCreate(text, assignee, due?.iso(), fields.priority)) {
                Outcome.Ok -> onClose()
                is Outcome.Invalid -> {
                    errors = outcome.fields
                    general = outcome.message.takeIf { outcome.fields.keys.none { it in FIELDS } }
                }
                Outcome.Failed -> Unit
            }
            busy = false
        }
    }

    /** Drops what the autosave still has pending and waits for a running save, so the delete is never overtaken. */
    fun delete(card: CardDto) {
        confirmingDelete = false
        deleting = true
        busy = true
        scope.launch {
            snapshotFlow { inFlight }.first { !it }
            if (onDelete(card) == Outcome.Ok) onClose()
            deleting = false
            busy = false
        }
    }

    /**
     * The dialog's keys: Escape closes a menu or the dialog, Ctrl+Enter creates or closes, Ctrl+Z / Ctrl+Y undo and
     * redo the card text, Ctrl+Delete asks to delete, typing in the rendered view switches to the text field.
     * Shift+Enter goes through to the text field as a plain line break; any other key clears that.
     */
    fun onDialogKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        plainBreak = event.key.isEnter() && event.isShiftPressed
        if (openMenu != null && event.key == Key.Escape) {
            openMenu = null
            return true
        }
        val ctrl = event.isCtrlPressed || event.isMetaPressed
        // Undo and redo of the card text, in the text field and in the rendered view; consumed there, so the text
        // field's own undo never runs. The due date field keeps its own.
        val undoKey = ctrl && !event.isAltPressed && event.key == Key.Z && !event.isShiftPressed
        val redoKey = ctrl && !event.isAltPressed && (event.key == Key.Y || (event.key == Key.Z && event.isShiftPressed))
        if (undoKey || redoKey) {
            val inCardText = if (editing) textFocused else !dueDateFocused
            if (!inCardText) return false
            if (!busy && !picking) if (undoKey) undo() else redo()
            return true
        }
        val action: (() -> Unit)? = when {
            ctrl && event.key.isEnter() -> if (card == null) ::create else ::close
            event.key == Key.Escape -> ::close
            ctrl && event.key == Key.Delete && card != null -> { { confirmingDelete = true } }
            else -> null
        }
        if (action == null) {
            // Typing while the rendered text is shown switches to the text field and appends the character
            val typed = typedChar(
                event.key,
                event.utf16CodePoint,
                ctrl = event.isCtrlPressed,
                alt = event.isAltPressed,
                meta = event.isMetaPressed,
            )
            if (editing || typed == null || busy || picking) return false
            val appended = text + typed
            startEditing(TextFieldValue(appended, TextRange(appended.length)))
            recordHistory(textValue, typing = true)
            rejected = rejected - "text"
            requestSave(immediate = false)
            return true
        }
        if (!busy && !picking) action()
        return true
    }

    // Watches every tap in the dialog before its children see it and never consumes it, so the tapped element still
    // does its own thing. A tap (up without moving beyond the touch slop) outside the text field, the toolbar and the
    // scrollbar switches to the rendered view; ignored while the card is being created or deleted and while a toolbar menu is open or the tap closed
    // it. Decided by the press position, so a selection drag out of the text field never switches.
    val switchOnTapOutside = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val secondaryButton = down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed
            val menuInvolved = openMenu != null || menuDismissed
            menuDismissed = false
            var tap = editing && !busy && !menuInvolved && !secondaryButton && !tapExclusions.covers(down.position)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (event.changes.size > 1 || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    tap = false
                }
                if (!change.pressed) break
            }
            if (tap && editing && !busy) showRendered()
        }
    }

    fun setParked(checked: Boolean) {
        fields = fields.withParked(checked)
        // The emptied field counts as left: unparking gets a fresh deadline from the server
        committedDue = fields.due
        errors = errors - "priority" - "dueDate"
        rejected = rejected - "priority" - "dueDate"
        requestSave(immediate = true)
    }

    fun setDueDate(value: String) {
        fields = fields.copy(due = fields.due.copy(text = value))
        errors = errors - "dueDate"
        rejected = rejected - "dueDate"
    }

    /**
     * `Tage` or `Datum`: converts a valid entry without sending anything; the committed field follows when it showed
     * the same entry, so the switch alone is no change. An invalid entry stays as typed with its hint.
     */
    fun setDueMode(mode: DueMode) {
        val switched = fields.due.switchedTo(mode, localToday())
        if (committedDue == fields.due) committedDue = switched
        if ("dueDate" in errors && switched.resolve(localToday()).isFailure) errors = errors + ("dueDate" to switched.hint(texts))
        fields = fields.copy(due = switched)
    }

    fun dueDateFocusChanged(focused: Boolean) {
        val left = dueDateFocused && !focused
        dueDateFocused = focused
        if (focused) focusMemory.last = dueDateFocus
        if (left) commitDueDate()
    }

    fun setHigh(high: Boolean) {
        fields = fields.copy(high = high)
        errors = errors - "priority"
        rejected = rejected - "priority"
        requestSave(immediate = true)
    }

    // Moved, not recreated, when the layout switches, so the text field keeps its focus, IME input and scroll. Created
    // once: everything it reads is state or remembered, so the lambda never goes stale.
    val textPart = remember {
        movableContentOf { fill: Boolean ->
            CardTextPart(
                fill = fill,
                editing = editing,
                value = textValue,
                error = errors["text"],
                enabled = !busy,
                canUndo = historyRevision.let { history.canUndo },
                canRedo = historyRevision.let { history.canRedo },
                openMenu = openMenu,
                textFocus = textFocus,
                tapExclusions = tapExclusions,
                onUndo = {
                    undo()
                    textFocus.requestFocus()
                },
                onRedo = {
                    redo()
                    textFocus.requestFocus()
                },
                onMenu = { openMenu = it },
                onMenuDismissed = {
                    openMenu = null
                    menuDismissed = true
                },
                onFormat = { edit ->
                    changeText(edit(textValue), typing = false)
                    textFocus.requestFocus()
                },
                onPreview = ::showRendered,
                onTextChange = ::typeText,
                onTextFocus = {
                    textFocused = it
                    if (it) focusMemory.last = textFocus
                },
                onStartEditing = { start -> startEditing(editStartValue(textValue.text, start)) },
                onToggle = toggle,
            )
        }
    }
    val fieldsPart = @Composable {
        CardFieldsPart(
            fields = fields,
            errors = errors,
            enabled = !busy,
            people = people,
            assignee = assignee,
            assigneeName = assigneeName,
            card = card,
            general = general,
            onParked = ::setParked,
            dueDateFocus = dueDateFocus,
            onDueDate = ::setDueDate,
            onDueMode = ::setDueMode,
            onDueDateFocus = ::dueDateFocusChanged,
            onHigh = ::setHigh,
            onPick = ::pick,
            onOpenPicker = {
                onLoadPeople()
                picking = true
            },
        )
    }

    // Read outside the dialog: the window, not the dialog's own (capped) constraints, decides the layout
    val windowSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val layout = cardDialogLayout(windowSize.width)
    // The text part is moved, not recreated, on a layout switch, but on Compose/Wasm the focus does not survive the
    // move (the text field collapses its selection as it loses it), and the fields are recreated anyway. The element
    // that had the focus and the text's selection, read while composing the switch (before the old layout goes), are
    // put back one frame later.
    val focusBeforeSwitch = remember(layout) { focusMemory.last }
    val selectionBeforeSwitch = remember(layout) { textValue.selection }
    LaunchedEffect(layout) {
        val target = focusBeforeSwitch ?: return@LaunchedEffect
        withFrameNanos { }
        // A field that left with the switch (parked hides the due fields) cannot take it; the dialog does
        runCatching { target.requestFocus() }.onFailure { dialogFocus.requestFocus() }
        if (target == textFocus) {
            withFrameNanos { }
            if (selectionBeforeSwitch.max <= textValue.text.length) textValue = textValue.copy(selection = selectionBeforeSwitch)
        }
    }
    val contentScroll = rememberScrollState()
    val fieldsScroll = rememberScrollState()

    Dialog(onDismissRequest = { if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // A gutter for a scrollbar only where one can appear, so the content never runs under it
        val gutter = if (hasFinePointer()) SCROLLBAR_GUTTER else 0.dp
        val size = when (layout) {
            CardDialogLayout.ONE_COLUMN -> Modifier
                .width(min(ONE_COLUMN_MAX_WIDTH, windowSize.width - DIALOG_MARGIN).coerceAtLeast(0.dp))
                .heightIn(max = (windowSize.height - DIALOG_MARGIN).coerceAtLeast(0.dp))
            CardDialogLayout.TWO_COLUMNS -> Modifier
                .width(min(TWO_COLUMN_MAX_WIDTH, windowSize.width - DIALOG_MARGIN))
                .height(min(TWO_COLUMN_MAX_HEIGHT, windowSize.height - DIALOG_MARGIN).coerceAtLeast(0.dp))
        }
        // The look of Material's AlertDialog, whose width is capped at 560 dp
        Surface(
            modifier = size
                .onPreviewKeyEvent(::onDialogKey)
                .focusRequester(dialogFocus)
                .onFocusChanged { if (it.isFocused) focusMemory.last = dialogFocus }
                .focusable()
                .onGloballyPositioned { tapExclusions.dialog = it }
                .then(switchOnTapOutside),
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Box(propagateMinConstraints = true) {
            // The seasonal decoration: a tinted title band with motifs beside the title, never over text or fields
            DecorationSlot(Slot.DIALOG_BACK, Modifier.matchParentSize(), edge = DIALOG_PADDING)
            Column(Modifier.padding(DIALOG_PADDING)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (card == null) strings.dialogNew else strings.dialogEdit,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AlertDialogDefaults.titleContentColor,
                    )
                    Spacer(Modifier.weight(1f).padding(start = 16.dp).decorationDialogFree(LocalDecoration.current))
                }
                CompositionLocalProvider(
                    LocalContentColor provides AlertDialogDefaults.textContentColor,
                    LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                ) {
                    when (layout) {
                        CardDialogLayout.ONE_COLUMN -> Box(Modifier.weight(1f, fill = false)) {
                            Column(
                                Modifier.fillMaxWidth().verticalScroll(contentScroll).padding(end = gutter),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                textPart(false)
                                fieldsPart()
                                StageMarker()
                            }
                            DecorationSlot(Slot.DIALOG_STAGE, Modifier.matchParentSize())
                            ScrollbarGutter(contentScroll, gutter, ScrollArea.CONTENT, tapExclusions)
                        }
                        CardDialogLayout.TWO_COLUMNS -> Row(
                            Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            Box(Modifier.weight(1f).fillMaxHeight()) { textPart(true) }
                            Box(Modifier.width(FIELDS_COLUMN_WIDTH + gutter).fillMaxHeight()) {
                                Column(
                                    Modifier.fillMaxSize().verticalScroll(fieldsScroll).padding(end = gutter),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    fieldsPart()
                                    StageMarker()
                                }
                                DecorationSlot(Slot.DIALOG_STAGE, Modifier.matchParentSize())
                                ScrollbarGutter(fieldsScroll, gutter, ScrollArea.FIELDS, tapExclusions)
                            }
                        }
                    }
                }
                CardDialogButtons(
                    card = card,
                    status = when {
                        card == null -> null
                        saving -> strings.savePending
                        invalid() || saveStatus == SaveStatus.FAILED -> strings.saveFailed
                        saveStatus == SaveStatus.SAVED -> strings.saveDone
                        else -> null
                    },
                    enabled = !busy,
                    onDelete = { confirmingDelete = true },
                    onFinish = ::finish,
                    onClose = ::close,
                    onCancel = onClose,
                    onCreate = ::create,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
            DecorationSlot(Slot.DIALOG_OVER, Modifier.matchParentSize(), edge = DIALOG_PADDING)
            }
        }
    }

    if (picking) {
        PersonPicker(
            people = people,
            onPick = { lane ->
                pick(lane)
                picking = false
                pickerClosed++
            },
            onCancel = {
                picking = false
                pickerClosed++
            },
        )
    }

    if (confirmingDelete && card != null) {
        LaunchedEffect(Unit) { confirmFocus.requestFocus() }
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            modifier = Modifier
                .onPreviewKeyEvent { event ->
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key.isEnter() -> { delete(card); true }
                        event.key == Key.Escape -> { confirmingDelete = false; true }
                        else -> false
                    }
                }
                .focusRequester(confirmFocus)
                .focusable(),
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteConfirmText) },
            confirmButton = {
                Button(onClick = { delete(card) }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(strings.cancel) } },
        )
    }
}

private val FIELDS = setOf("text", "dueDate", "priority", "assignee")

/**
 * The element of the card dialog that took the focus last: the text field, the due date field, or the
 * dialog itself. A plain field, not state, so a focus change never recomposes the dialog.
 */
private class FocusMemory {
    var last: FocusRequester? = null
}

/** The areas of the card dialog that scroll on their own, each with a scrollbar on a device with a mouse. */
private enum class ScrollArea { CONTENT, FIELDS, RENDERED_TEXT }

/**
 * Where a tap in the card dialog does not switch to the rendered view: the bounds in the window of the text field
 * (with label and counter) and the toolbar, recorded on layout, and the scrollbar gutters, each as long as it is
 * shown. Plain fields, not state, so a layout pass never recomposes the dialog. [dialog] turns a press position in the
 * dialog into window coordinates.
 */
private class TapExclusions {
    var dialog: LayoutCoordinates? = null
    var textField = Rect.Zero
    var toolbar = Rect.Zero
    val scrollbars = mutableMapOf<ScrollArea, LayoutCoordinates>()

    /** Whether [position], local to the dialog, lies in one of the excluded areas. */
    fun covers(position: Offset): Boolean {
        val coordinates = dialog?.takeIf { it.isAttached } ?: return true
        val inWindow = coordinates.localToWindow(position)
        return textField.contains(inWindow) || toolbar.contains(inWindow) ||
            scrollbars.values.any { it.isAttached && it.boundsInWindow().contains(inWindow) }
    }
}

/** Margin of the card dialog to the window edges, both sides together. */
private val DIALOG_MARGIN = 48.dp

/** [button] with the season's easter egg lying on top of it; the egg takes no clicks. */
@Composable
private fun SeasonalEgg(variant: Int = 0, button: @Composable () -> Unit) {
    Box {
        button()
        DecorationSlot(Slot.BUTTON_EGG, Modifier.matchParentSize(), lane = variant)
    }
}

/** Where the fields end, for the season's little tableau in the room below them; takes no space. */
@Composable
private fun StageMarker() {
    val decoration = LocalDecoration.current ?: return
    Spacer(Modifier.fillMaxWidth().decorationStageTop(decoration))
}

/** Inner padding of the dialog, as in Material's AlertDialog; the seasonal garland lies in it below the title. */
private val DIALOG_PADDING = 24.dp

/** Widest one-column card dialog, as wide as Material's `AlertDialog`. */
private val ONE_COLUMN_MAX_WIDTH = 560.dp

/** Widest and tallest two-column card dialog. */
private val TWO_COLUMN_MAX_WIDTH = 1040.dp
private val TWO_COLUMN_MAX_HEIGHT = 1000.dp

/** Width of the right column of the two-column card dialog, without its scrollbar gutter. */
private val FIELDS_COLUMN_WIDTH = 320.dp

/** Room for a scrollbar next to a scrolling area. */
private val SCROLLBAR_GUTTER = SCROLLBAR_THICKNESS + 6.dp

/**
 * The scrollbar (if any) for [state] in a gutter [width] wide at the right edge of the surrounding box, as tall as the
 * box; a tap or drag there never switches the view.
 */
@Composable
private fun BoxScope.ScrollbarGutter(state: ScrollState, width: Dp, area: ScrollArea, tapExclusions: TapExclusions) {
    if (width == 0.dp) return
    Box(Modifier.matchParentSize()) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(width)
                .onGloballyPositioned { tapExclusions.scrollbars[area] = it },
        ) {
            VerticalScrollbarFor(state, Modifier.align(Alignment.TopEnd).fillMaxHeight())
        }
    }
}

/**
 * The card text: the toolbar and the text field while [editing], the rendered draft otherwise. With [fill] it takes
 * the whole height it gets (the left column of the two-column dialog) and scrolls inside; without, the text field
 * grows to 20 lines and the rendered text to 440 dp. A click on the rendered text calls [onStartEditing] with where
 * the cursor goes.
 */
@Composable
private fun CardTextPart(
    fill: Boolean,
    editing: Boolean,
    value: TextFieldValue,
    error: String?,
    enabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    openMenu: ToolbarMenu?,
    textFocus: FocusRequester,
    tapExclusions: TapExclusions,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMenu: (ToolbarMenu?) -> Unit,
    onMenuDismissed: () -> Unit,
    onFormat: ((TextFieldValue) -> TextFieldValue) -> Unit,
    onPreview: () -> Unit,
    onTextChange: (TextFieldValue) -> Unit,
    onTextFocus: (Boolean) -> Unit,
    onStartEditing: (EditStart) -> Unit,
    onToggle: (Int) -> Unit,
) {
    Column(
        if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (editing) {
            EditorToolbar(
                enabled = enabled,
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = onUndo,
                onRedo = onRedo,
                openMenu = openMenu,
                onMenu = onMenu,
                onMenuDismissed = onMenuDismissed,
                onEdit = onFormat,
                onPreview = onPreview,
                modifier = Modifier.onGloballyPositioned { tapExclusions.toolbar = it.boundsInWindow() },
            )
            val palette = LocalHighlightPalette.current
            val iconFonts = LocalIconFonts.current
            OutlinedTextField(
                value = value,
                onValueChange = onTextChange,
                label = { Text(strings.fieldText) },
                minLines = 4,
                maxLines = if (fill) Int.MAX_VALUE else 20,
                isError = error != null,
                supportingText = { Text(error ?: "${value.text.length} / $MAX_CARD_TEXT_LENGTH") },
                visualTransformation = remember(palette, iconFonts) { EmojiBlockTransformation(palette, iconFonts) },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fill) Modifier.weight(1f) else Modifier)
                    .focusRequester(textFocus)
                    .onFocusChanged { onTextFocus(it.isFocused) }
                    .onGloballyPositioned { tapExclusions.textField = it.boundsInWindow() },
            )
        } else {
            RenderedCardText(
                text = value.text,
                error = error,
                fill = fill,
                tapExclusions = tapExclusions,
                onEdit = onStartEditing,
                onToggle = onToggle,
                modifier = if (fill) Modifier.weight(1f) else Modifier,
            )
        }
    }
}

/**
 * Everything of the dialog content below the text: `Liegt noch rum`, the due date with `Tage` / `Datum`, `Hohe Priorität`, the
 * board of a card of another board (read only), the person with the quick-pick buttons and the person picker button, field errors, the creator line of an opened [card]
 * and the [general] error notice. Placed into the surrounding column.
 */
@Composable
private fun CardFieldsPart(
    fields: PriorityFields,
    errors: Map<String, String>,
    enabled: Boolean,
    people: List<LaneDto>?,
    assignee: String?,
    assigneeName: String,
    card: CardDto?,
    general: String?,
    dueDateFocus: FocusRequester,
    onParked: (Boolean) -> Unit,
    onDueDate: (String) -> Unit,
    onDueMode: (DueMode) -> Unit,
    onDueDateFocus: (Boolean) -> Unit,
    onHigh: (Boolean) -> Unit,
    onPick: (LaneDto) -> Unit,
    onOpenPicker: () -> Unit,
) {
    val parkedLabel = strings.parked
    val highLabel = strings.priorityHigh
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Checkbox(
            checked = fields.parked,
            onCheckedChange = onParked,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = parkedLabel },
        )
        Text(strings.parked, style = MaterialTheme.typography.bodyLarge)
    }
    if (fields.showsDueFields) {
        DueDateField(
            due = fields.due,
            error = errors["dueDate"],
            enabled = enabled,
            focus = dueDateFocus,
            onText = onDueDate,
            onMode = onDueMode,
            onFocus = onDueDateFocus,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(
                checked = fields.high,
                onCheckedChange = onHigh,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = highLabel },
            )
            Text(strings.priorityHigh, style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        // A parked card has no due date field; a server error about it still shows
        errors["dueDate"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    errors["priority"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    // The board of a card never changes; only a card of another board names it
    if (card != null && card.foreign) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${strings.fieldBoard}:", style = MaterialTheme.typography.bodyLarge)
            Text(card.board, style = MaterialTheme.typography.bodyLarge)
        }
    }
    errors["board"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${strings.fieldPerson}:", style = MaterialTheme.typography.bodyLarge)
        Text(assigneeName, style = MaterialTheme.typography.bodyLarge)
    }
    QuickPickRow(
        people = people,
        selected = assignee,
        enabled = enabled,
        onPick = onPick,
    )
    OutlinedButton(onClick = onOpenPicker, enabled = enabled) { Text(strings.pickerTitle) }
    errors["assignee"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (card != null) {
        val created = localDateTime(card.createdAt, strings.dates) ?: card.createdAt
        Text(
            "${strings.createdBy} ${card.createdByName ?: card.createdBy.orEmpty()} ${strings.createdAt} $created",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    general?.let { Text("${strings.noticeInvalid} $it", color = MaterialTheme.colorScheme.error) }
}

/**
 * The full-width row at the bottom of the dialog: for an opened [card] `Erledigt` at the left end, the save [status]
 * in the space after it, `Löschen` and `Schließen` at the right; for a new card `Abbrechen` and `Anlegen`. Narrower
 * than [STATUS_INLINE_MIN_WIDTH] the status stands in its own line above the buttons and the buttons get less padding,
 * so all three fit in one row at phone width; the line keeps its height while empty, so the buttons do not jump when
 * the status appears.
 */
@Composable
private fun CardDialogButtons(
    card: CardDto?,
    status: String?,
    enabled: Boolean,
    onDelete: () -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit,
    onCancel: () -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusText = @Composable {
        status?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (it == strings.saveFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val statusInline = maxWidth >= STATUS_INLINE_MIN_WIDTH
        Column(Modifier.fillMaxWidth()) {
            if (card != null && !statusInline) {
                Box(Modifier.fillMaxWidth().heightIn(min = STATUS_LINE_HEIGHT).padding(bottom = 8.dp)) { statusText() }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (statusInline) 8.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (card != null) {
                    // Outlined, so it does not compete with `Schließen`; the space keeps it away from `Löschen`
                    OutlinedButton(
                        onClick = onFinish,
                        enabled = enabled,
                        contentPadding = if (statusInline) FINISH_BUTTON_PADDING else FINISH_BUTTON_PADDING_NARROW,
                    ) {
                        Text(strings.dropDone)
                    }
                    // Inline the status takes the space the buttons leave and wraps there
                    Box(Modifier.weight(1f)) { if (statusInline) statusText() }
                    SeasonalEgg(variant = 1) {
                        TextButton(onClick = onDelete, enabled = enabled, contentPadding = DELETE_BUTTON_PADDING) {
                            Text(strings.delete, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    SeasonalEgg {
                        Button(
                            onClick = onClose,
                            enabled = enabled,
                            contentPadding = if (statusInline) ButtonDefaults.ContentPadding else CLOSE_BUTTON_PADDING_NARROW,
                        ) { Text(strings.close) }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancel, enabled = enabled) { Text(strings.cancel) }
                    SeasonalEgg { Button(onClick = onCreate, enabled = enabled) { Text(strings.create) } }
                }
            }
        }
    }
}

/** Narrowest button row with the save status between `Erledigt` and `Löschen`; checked at phone width in German. */
private val STATUS_INLINE_MIN_WIDTH = 440.dp

/** Height of the status line above the buttons in a narrow dialog, one line of `bodySmall`. */
private val STATUS_LINE_HEIGHT = 16.dp

/**
 * Keys that never type a character. On Compose/Wasm some of them report the DOM `keyCode` as their code point, which
 * is printable (`End` is 35, `#`), so [typedChar] rejects them by [Key] first. Add a key here if one shows up.
 */
private val NON_PRINTING_KEYS = setOf(
    Key.MoveHome, Key.MoveEnd, Key.PageUp, Key.PageDown,
    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
    Key.Insert, Key.Delete, Key.Backspace, Key.Tab, Key.Enter, Key.NumPadEnter, Key.Escape,
    Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12,
    Key.CapsLock, Key.NumLock, Key.ScrollLock, Key.PrintScreen, Key.Break,
    Key.ShiftLeft, Key.ShiftRight, Key.CtrlLeft, Key.CtrlRight, Key.AltLeft, Key.AltRight,
    Key.MetaLeft, Key.MetaRight, Key.Menu,
)

/**
 * The character a press of [key] types, or `null` for keys that type nothing (see [NON_PRINTING_KEYS]) and for
 * shortcuts with Ctrl, Alt or Meta. Ctrl and Alt together are AltGr, which types characters such as `@` on a German
 * keyboard.
 */
fun typedChar(key: Key, codePoint: Int, ctrl: Boolean, alt: Boolean, meta: Boolean): Char? {
    if (key in NON_PRINTING_KEYS) return null
    if (meta || ctrl != alt) return null
    if (codePoint < 0x20 || codePoint > 0xFFFF) return null
    val char = codePoint.toChar()
    return char.takeUnless { it.isISOControl() || it.isSurrogate() }
}

/** Where the cursor goes when a click on the rendered text switches to the text field. */
sealed interface EditStart {
    /** At [offset] in the raw text. */
    data class At(val offset: Int) : EditStart

    /** In a new empty line at the end of the text (a click below the rendered text). */
    data object NewLineAtEnd : EditStart

    /** At the end of the text (an activation without a pointer). */
    data object End : EditStart
}

/**
 * The text field's value when editing starts at [start] in [text], nothing selected. For [EditStart.NewLineAtEnd] a
 * line break is appended unless [text] is empty or already ends with one; the autosave compares the trimmed text, so
 * that line break alone is no change.
 */
fun editStartValue(text: String, start: EditStart): TextFieldValue = when (start) {
    is EditStart.At -> TextFieldValue(text, TextRange(start.offset.coerceIn(0, text.length)))
    EditStart.End -> TextFieldValue(text, TextRange(text.length))
    EditStart.NewLineAtEnd -> {
        val value = if (text.isEmpty() || text.endsWith('\n')) text else text + '\n'
        TextFieldValue(value, TextRange(value.length))
    }
}

/**
 * The press of the click on the rendered text, against the frame and the text layout. [watcher] records the position
 * of every press before the frame's children see it and never consumes it; it forgets the press once the gesture ended,
 * after the click was handled, so a later activation by keyboard finds none.
 */
private class PressTracker {
    var frame: LayoutCoordinates? = null
    var text: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null
    private var position: Offset? = null

    val watcher = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            position = down.position
            do {
                val event = awaitPointerEvent(PointerEventPass.Final)
            } while (event.changes.any { it.pressed })
            position = null
        }
    }

    /** Where the click that is being handled puts the cursor; [toSource] maps an offset in the rendered text. */
    fun resolve(toSource: (Int) -> Int): EditStart {
        val pressed = position ?: return EditStart.End
        val frame = frame?.takeIf { it.isAttached } ?: return EditStart.End
        val text = text?.takeIf { it.isAttached } ?: return EditStart.End
        val layout = layout ?: return EditStart.End
        val local = text.localPositionOf(frame, pressed)
        if (local.y >= layout.size.height) return EditStart.NewLineAtEnd
        return EditStart.At(toSource(layout.getOffsetForPosition(local)))
    }
}

/**
 * The cursor placed when a click on the rendered text switched to the text field. On gaining the focus the text field
 * of Compose for Web reports a cursor of its own (the end of the text, or shifted by the colour emoji before it); the
 * first change that only moves the cursor is replaced by this one, so the browser's input gets it too.
 */
private class CursorOnFocus {
    var selection: TextRange? = null
}

/** Title line of the rendered text: like a card title, a step above the text. */
private val RENDERED_TITLE = SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 1.15.em)

/**
 * The card's text (the current draft) rendered as Markdown, in a frame like the text field's. A click outside a checkbox or a
 * link calls [onEdit] with where the cursor goes (see [EditStart]): the matching place in [text] for a click on the
 * text, a new last line for a click below it, the end for an activation without a pointer (keyboard); a checkbox passes its source line to [onToggle]; links open in a new tab. With [fill] the frame
 * takes the height [modifier] gives it (at least 112 dp) and, on a device with a mouse, has a scrollbar in a gutter
 * beside it, outside the clickable frame; without, it grows from 112 to 440 dp and has none.
 */
@Composable
private fun RenderedCardText(
    text: String,
    error: String?,
    fill: Boolean,
    tapExclusions: TapExclusions,
    onEdit: (EditStart) -> Unit,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val titleLine = text.split('\n').indexOfFirst { it.isNotBlank() }.takeIf { it >= 0 }
    val rendered = rememberMarkdown(text, markdownStyle(interactiveLinks = true), titleLine, RENDERED_TITLE)
    val shape = RoundedCornerShape(4.dp)
    val scroll = rememberScrollState()
    val gutter = if (fill && hasFinePointer()) SCROLLBAR_GUTTER else 0.dp
    val press = remember { PressTracker() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(strings.fieldText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Box(if (fill) Modifier.weight(1f) else Modifier) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(end = gutter)
                    .then(if (fill) Modifier.fillMaxHeight().heightIn(min = 112.dp) else Modifier.heightIn(min = 112.dp, max = 440.dp))
                    .clip(shape)
                    .border(1.dp, if (error != null) colors.error else colors.outline, shape)
                    .onGloballyPositioned { press.frame = it }
                    .then(press.watcher)
                    .clickable(onClickLabel = strings.editText) {
                        onEdit(press.resolve { offset -> sourceOffset(text, rendered.text.text, offset, titleLine) })
                    }
                    .verticalScroll(scroll)
                    .padding(16.dp),
            ) {
                Text(
                    rendered.text,
                    style = MaterialTheme.typography.bodyLarge,
                    inlineContent = markdownInlineContent(rendered.placeholders, onToggle, seasonal = true),
                    onTextLayout = { press.layout = it },
                    modifier = Modifier.onGloballyPositioned { press.text = it },
                )
            }
            ScrollbarGutter(scroll, gutter, ScrollArea.RENDERED_TEXT, tapExclusions)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
    }
}

/**
 * The buttons above the text field: first, set apart, undo and redo ([onUndo], [onRedo], disabled without [canUndo] or
 * [canRedo]), then bold, italic, bullet list, checkbox, link, highlight and icon, each with a tooltip, and set apart
 * at the end `Vorschau`, which calls [onPreview]. [onEdit] gets the edit to apply to the text field's value.
 * The highlight and icon buttons open their menu ([openMenu]) through [onMenu]; a tap outside the menu closes it
 * through [onMenuDismissed]. Neither the buttons nor the menus take the focus, so the text keeps its cursor and
 * selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorToolbar(
    enabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    openMenu: ToolbarMenu?,
    onMenu: (ToolbarMenu?) -> Unit,
    onMenuDismissed: () -> Unit,
    onEdit: ((TextFieldValue) -> TextFieldValue) -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ToolbarButton(Icons.Undo, strings.formatUndo, enabled && canUndo, onUndo)
        ToolbarButton(Icons.Redo, strings.formatRedo, enabled && canRedo, onRedo)
        // Undo and redo stand apart from the formatting buttons
        Spacer(Modifier.width(12.dp))
        ToolbarButton(Icons.FormatBold, strings.formatBold, enabled) { onEdit { wrapInline(it, "**") } }
        ToolbarButton(Icons.FormatItalic, strings.formatItalic, enabled) { onEdit { wrapInline(it, "*") } }
        ToolbarButton(Icons.FormatListBulleted, strings.formatList, enabled) { onEdit(::toggleBullet) }
        ToolbarButton(Icons.CheckBox, strings.formatCheckbox, enabled) { onEdit(::toggleCheckboxItem) }
        ToolbarButton(Icons.Link, strings.formatLink, enabled) { onEdit(::insertLink) }
        Box {
            ToolbarButton(Icons.InkHighlighter, strings.formatHighlight, enabled) { onMenu(ToolbarMenu.HIGHLIGHT) }
            DropdownMenu(
                expanded = openMenu == ToolbarMenu.HIGHLIGHT && enabled,
                onDismissRequest = onMenuDismissed,
                properties = PopupProperties(focusable = false),
            ) {
                HighlightCircles(Modifier.padding(horizontal = 12.dp)) { color ->
                    onMenu(null)
                    onEdit { applyHighlight(it, color) }
                }
            }
        }
        Box {
            ToolbarButton(Icons.Mood, strings.formatIcon, enabled) { onMenu(ToolbarMenu.ICON) }
            DropdownMenu(
                expanded = openMenu == ToolbarMenu.ICON && enabled,
                onDismissRequest = onMenuDismissed,
                properties = PopupProperties(focusable = false),
            ) {
                IconGrid(Modifier.padding(horizontal = 8.dp)) { icon ->
                    onMenu(null)
                    onEdit { insertText(it, icon) }
                }
            }
        }
        // Does not change the text, so it stands apart from the formatting buttons
        Spacer(Modifier.weight(1f))
        ToolbarButton(Icons.Visibility, strings.formatPreview, enabled, onPreview)
    }
}

/** A 40 dp icon button that never takes the focus, with [label] as tooltip and screen reader name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        focusable = false,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .focusProperties { canFocus = false }
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** One drawn circle per highlight colour, named by its colour for screen readers; the circles never take the focus. */
@Composable
private fun HighlightCircles(modifier: Modifier, onPick: (HighlightColor) -> Unit) {
    val palette = LocalHighlightPalette.current
    val outline = MaterialTheme.colorScheme.outline
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HighlightColor.entries.forEach { color ->
            val label = strings.highlight(color)
            Box(
                Modifier
                    .size(32.dp)
                    .focusProperties { canFocus = false }
                    .clip(CircleShape)
                    .background(palette[color])
                    .border(1.dp, outline, CircleShape)
                    .clickable(role = Role.Button) { onPick(color) }
                    .semantics { contentDescription = label },
            )
        }
    }
}

/** The menus of the editor toolbar; at most one is open. */
private enum class ToolbarMenu { HIGHLIGHT, ICON }

/**
 * [CARD_ICONS] in rows of [ICONS_PER_ROW], drawn as in the card text (in the emoji font once loaded, so `⚠️` is in
 * colour too); the cells never take the focus.
 */
@Composable
private fun IconGrid(modifier: Modifier, onPick: (String) -> Unit) {
    val emojiFont = LocalIconFonts.current?.emoji
    Column(modifier) {
        CARD_ICONS.chunked(ICONS_PER_ROW).forEach { row ->
            Row {
                row.forEach { icon ->
                    Box(
                        Modifier
                            .size(40.dp)
                            .focusProperties { canFocus = false }
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { onPick(icon) }
                            .semantics { contentDescription = icon },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(icon, fontSize = 22.sp, fontFamily = emojiFont)
                    }
                }
            }
        }
    }
}

private const val ICONS_PER_ROW = 9

private fun Key.isEnter() = this == Key.Enter || this == Key.NumPadEnter

/**
 * The due date field `Fällig` over the full width, with the choice `Tage` / `Datum` in the line below it, so the
 * supporting line does not wrap. Below the field: the [error], else what a valid
 * entry means in the other form (the date with its weekday in `Tage`, the days until due in `Datum`), else the format
 * the mode takes.
 */
@Composable
private fun DueDateField(
    due: DueField,
    error: String?,
    enabled: Boolean,
    focus: FocusRequester,
    onText: (String) -> Unit,
    onMode: (DueMode) -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    val today = localToday()
    val supporting = error ?: when {
        due.text.isBlank() -> strings.fieldDueEmpty
        else -> due.resolve(today).getOrNull()?.let { dueSupportingLine(it, due.mode, today, strings) } ?: due.hint(strings)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = due.text,
            onValueChange = onText,
            label = { Text(strings.fieldDue) },
            singleLine = true,
            isError = error != null,
            supportingText = { Text(supporting) },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .onFocusChanged { onFocus(it.isFocused) },
        )
        val modes = listOf(DueMode.DAYS to strings.dueModeDays, DueMode.DATE to strings.dueModeDate)
        val modeLabel = strings.dueMode
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.semantics { contentDescription = modeLabel },
        ) {
            modes.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = due.mode == mode,
                    onClick = { onMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    enabled = enabled,
                    icon = {},
                ) { Text(label) }
            }
        }
    }
}
