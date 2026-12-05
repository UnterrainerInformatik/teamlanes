package at.elitezettl.kanban.client.board

import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.StringsEn
import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardSummaryDto
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.CreateCardRequest
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.api.MeDto
import at.elitezettl.kanban.client.api.NotificationSettingDto
import at.elitezettl.kanban.client.api.MoveRequest
import at.elitezettl.kanban.client.api.PRIORITY_NORMAL
import at.elitezettl.kanban.client.api.SeasonDto
import at.elitezettl.kanban.client.api.SeasonsDto
import at.elitezettl.kanban.client.auth.PersonChoice
import at.elitezettl.kanban.client.cards.CardDraft
import at.elitezettl.kanban.client.cards.changes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** A short message for the snackbar; [undoCardId] offers `Rückgängig` (reopen) for a card just finished. */
data class Notice(val text: String, val undoCardId: Long? = null)

/** What a dialog does with the answer to its command. */
sealed interface Outcome {
    data object Ok : Outcome

    /** `400`: keep the dialog open and show [fields] at their inputs; [message] when no field fits. */
    data class Invalid(val fields: Map<String, String>, val message: String) : Outcome

    /** Shown as a [Notice] already. */
    data object Failed : Outcome
}

/** The answer to an autosave of an opened card. */
sealed interface SaveResult {
    /** The card as the server saved it, the baseline of the next save. */
    data class Saved(val card: CardDto) : SaveResult

    data class Invalid(val outcome: Outcome.Invalid) : SaveResult

    /** Shown as a [Notice] already. */
    data object Failed : SaveResult
}

/** The answer to setting a season's extra dates. */
sealed interface SeasonSave {
    data class Saved(val season: SeasonDto) : SeasonSave

    /** `400` or `409`: nothing changed; [message] is the server's (English) sentence. */
    data class Refused(val message: String) : SeasonSave

    /** `403`: the caller is not an administrator (any more); nothing changed. */
    data object Forbidden : SeasonSave

    /** Shown as a [Notice] already. */
    data object Failed : SeasonSave
}

/** The outcome of creating a board or changing its access. */
sealed interface AccessChange {
    data object Done : AccessChange

    /** The server refused; [message] is in the interface language, for the dialog. */
    data class Refused(val message: String) : AccessChange
}

/** The outcome of `Senden` in the test-mail dialog. */
sealed interface TestMailResult {
    /** The mail server accepted the mail for [to]. */
    data class Sent(val to: String) : TestMailResult

    /** Not sent; [message] is in the interface language, with the mail server's reply for a `502`. */
    data class Refused(val message: String) : TestMailResult
}

/** The outcome of a change to the people (open mode). */
sealed interface PeopleChange {
    data object Done : PeopleChange

    /** Name taken, empty or too long, or the person is gone: [message] is German, for the dialog. */
    data class Refused(val message: String) : PeopleChange

    /** Shown as a [Notice] already. */
    data object Failed : PeopleChange
}

/**
 * The client's state: the open board ([view]) and the last snapshot of it the server sent, the board list, the
 * signed-in person and the people for the picker. Holds no logic of its own: every snapshot and every `move` answer
 * of the open board replaces [board] as it is, so lanes and cards keep the server's order, age and overdue flag.
 */
class BoardStore(
    private val api: KanbanApi,
    private val events: EventLoop,
    private val scope: CoroutineScope,
    private val personChoice: PersonChoice? = null,
    /** The texts of the interface language, read when a notice or refusal is made. */
    private val texts: () -> Strings = { StringsEn },
) {
    /** Open mode: no sign-in, a person may be chosen per browser and the people are managed in the app. */
    val openMode: Boolean get() = personChoice != null

    private val _board = MutableStateFlow<BoardDto?>(null)
    val board: StateFlow<BoardDto?> = _board.asStateFlow()

    private val _view = MutableStateFlow<BoardView?>(null)

    /** The open board, `null` while none is (the board list). */
    val view: StateFlow<BoardView?> = _view.asStateFlow()

    private var stream: Job? = null

    private val _boards = MutableStateFlow<List<BoardSummaryDto>?>(null)

    /** Every stored board from `GET /api/boards`; `null` while loading with [loadBoards]. */
    val boards: StateFlow<List<BoardSummaryDto>?> = _boards.asStateFlow()

    private val _me = MutableStateFlow<MeDto?>(null)
    val me: StateFlow<MeDto?> = _me.asStateFlow()

    private val _notifications = MutableStateFlow<NotificationSettingDto?>(null)

    /** The e-mail notification switch, loaded once after sign-in; `null` in open mode or when it failed to load. */
    val notifications: StateFlow<NotificationSettingDto?> = _notifications.asStateFlow()

    private val _people = MutableStateFlow<List<LaneDto>?>(null)

    /** `Offen` and every person from `GET /api/lanes`; `null` until loaded with [loadPeople]. */
    val people: StateFlow<List<LaneDto>?> = _people.asStateFlow()

    val outdated: StateFlow<Boolean> = events.outdated

    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices: Flow<Notice> = _notices.receiveAsFlow()

    /**
     * Loads the signed-in (open mode: the chosen) person and, signed in, the e-mail notification switch; boards are
     * opened with [open].
     */
    fun start() {
        scope.launch { loadMe() }
        if (!openMode) scope.launch { loadNotifications() }
    }

    /** Loads the switch; this also tells the server the interface language for the mails (`Accept-Language`). */
    private suspend fun loadNotifications() {
        try {
            _notifications.value = api.notifications()
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiException) {
            // The menu shows no notification section
        }
    }

    /** Sets the e-mail notification switch; on a failure it keeps its old state and a notice is shown. */
    suspend fun setNotifications(enabled: Boolean): Outcome =
        attempt(Conflicts.NONE) { _notifications.value = api.setNotifications(enabled) }

    /** Loads the person; a chosen person the server no longer knows as active is cleared (open mode). */
    private suspend fun loadMe() {
        try {
            val me = api.me()
            _me.value = me
            if (me.username == null && personChoice?.current?.value != null) personChoice.choose(null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiException) {
            // The header shows no name; the board works without it
        }
    }

    /**
     * Open mode: acts for [username] from now on (`null`: guest), then reloads the person and the open board, which
     * then shows that person's lane and unread marks.
     */
    fun choosePerson(username: String?) {
        val choice = personChoice ?: return
        choice.choose(username)
        _me.value = null
        scope.launch { loadMe() }
        _view.value?.let { reconnect(it) }
    }

    private fun reconnect(target: BoardView) {
        stream?.cancel()
        _board.value = null
        stream = scope.launch { events.run(target, ::notFound) { show(it) } }
    }

    /**
     * Shows [target]: the stream of the board open so far is closed, the board is empty until the first snapshot of
     * [target] arrives. Opening the board that is open already changes nothing.
     */
    fun open(target: BoardView) {
        if (_view.value == target && stream?.isActive == true) return
        stream?.cancel()
        _view.value = target
        _board.value = null
        stream = scope.launch { events.run(target, ::notFound) { show(it) } }
    }

    /**
     * The open board's stream was answered with `404`: the caller may not see the board (it was locked with a role
     * they do not hold), so its last snapshot goes, as for a board that does not exist.
     */
    private fun notFound() {
        _board.value = null
    }

    /** Closes the open board's stream, for the board list. */
    fun close() {
        stream?.cancel()
        stream = null
        _view.value = null
        _board.value = null
    }

    /**
     * Replaces the board; the event loop and the `move` answer both end up here. A late answer for another board is
     * dropped. In open mode a chosen person who is no longer an active lane of a non-kiosk view (the own lane is
     * always shown there) is cleared, and the browser goes on as a guest.
     */
    fun show(board: BoardDto) {
        val view = _view.value
        if (board.board != view?.board) return
        _board.value = board
        val chosen = _me.value?.username
        if (personChoice?.current?.value != null && chosen != null && !view.kiosk &&
            board.lanes.none { it.username == chosen && it.active }
        ) {
            choosePerson(null)
        }
    }

    /** Loads the board list again; a failure leaves an empty list and shows a notice. */
    suspend fun loadBoards() {
        _boards.value = null
        if (attempt(Conflicts.NONE) { _boards.value = api.boards() } != Outcome.Ok) _boards.value = emptyList()
    }

    /**
     * Deletes the empty board [name] at once, without asking, then loads the list again. A refusal (`409`: someone
     * created a card on it meanwhile) shows a notice; the reloaded list shows the board again.
     */
    suspend fun deleteBoard(name: String) {
        try {
            api.deleteBoard(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e !is ApiException.SignInRequired) {
                _notices.trySend(Notice(failureText(e, texts(), conflict = texts().noticeBoardNotEmpty)))
            }
        }
        loadBoards()
    }

    /** The seasons with their windows and extra dates; `null` after a failure, which is shown as a notice. */
    suspend fun loadSeasons(): SeasonsDto? {
        var seasons: SeasonsDto? = null
        attempt(Conflicts.NONE) { seasons = api.seasons() }
        return seasons
    }

    /**
     * Replaces the extra dates of season [id]. A refusal goes back to the dialog; the board switches by itself through
     * the next snapshot when today's season changes.
     */
    suspend fun setExtraDates(id: String, dates: List<String>): SeasonSave {
        return try {
            SeasonSave.Saved(api.setExtraDates(id, dates))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException.Conflict) {
            SeasonSave.Refused(e.message ?: "")
        } catch (e: ApiException.Invalid) {
            SeasonSave.Refused(e.fields.values.firstOrNull() ?: e.message ?: "")
        } catch (e: ApiException.Failed) {
            if (e.status == 403) {
                SeasonSave.Forbidden
            } else {
                _notices.trySend(Notice(describe(e, Conflicts.NONE)))
                SeasonSave.Failed
            }
        } catch (e: ApiException) {
            if (e !is ApiException.SignInRequired) _notices.trySend(Notice(describe(e, Conflicts.NONE)))
            SeasonSave.Failed
        }
    }

    /**
     * Sends a test mail to [to] and waits for the mail server's answer; every refusal comes back to the dialog in the
     * interface language.
     */
    suspend fun sendTestMail(to: String): TestMailResult = try {
        TestMailResult.Sent(api.testMail(to.trim()).to)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        TestMailResult.Refused(testMailRefusal(e, texts()))
    }

    /**
     * `Personen und Rollen neu laden`: reads people and board role holders from Keycloak now, shows how many people
     * there are and loads the people again, so a protected board's picker offers new role holders at once.
     */
    suspend fun reloadPeople() {
        val outcome = attempt(Conflicts.NONE) {
            val lanes = api.syncLanes()
            _notices.trySend(Notice(texts().reloadPeopleDone(activePersonCount(lanes))))
        }
        if (outcome == Outcome.Ok) loadPeople()
    }

    /**
     * Loads `Offen` and the people; on a protected board only the holders of its role are kept (see
     * [restrictToMembers]), so the picker and the quick picks offer nobody the server would refuse.
     */
    suspend fun loadPeople() {
        attempt(Conflicts.NONE) {
            val lanes = api.lanes()
            val current = _board.value
            val role = current?.role
            _people.value = if (role == null) lanes else restrictToMembers(lanes, api.boardAccess(current.board).members)
        }
    }

    /**
     * The access dialog: protects the board [name] with [role] (which also stores an unstored board), or makes it
     * public with `null`. A refusal comes back in the interface language.
     */
    suspend fun setAccess(name: String, role: String?): AccessChange = try {
        api.setBoardAccess(name, role)
        AccessChange.Done
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        AccessChange.Refused(accessRefusal(e, texts()))
    }

    /**
     * Creates a card on the open board. An empty due date ([dueDate] `null`) and normal priority are left out.
     */
    suspend fun create(text: String, assignee: String?, dueDate: String?, priority: String): Outcome =
        attempt(Conflicts.NONE, dialog = true) {
            api.create(
                CreateCardRequest(
                    text,
                    assignee,
                    dueDate,
                    priority.takeIf { it != PRIORITY_NORMAL },
                    _view.value?.board,
                ),
            )
        }

    /**
     * Saves [draft] against [saved], the card as last saved: sends only what [changes] finds and answers with the card
     * the server saved, or with [saved] itself when nothing differs.
     */
    suspend fun update(saved: CardDto, draft: CardDraft): SaveResult {
        val request = changes(saved, draft) ?: return SaveResult.Saved(saved)
        var answer = saved
        return when (val outcome = attempt(Conflicts.DONE, dialog = true) { answer = api.update(saved.id, request) }) {
            Outcome.Ok -> SaveResult.Saved(answer)
            is Outcome.Invalid -> SaveResult.Invalid(outcome)
            Outcome.Failed -> SaveResult.Failed
        }
    }

    /**
     * Marks a card read in the background; the next snapshot drops its dot. A failure is only logged: the card stays
     * unread and is marked on the next opening.
     */
    fun markRead(cardId: Long) {
        scope.launch {
            try {
                api.markRead(cardId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                println("Could not mark card $cardId as read: ${e.message}")
            }
        }
    }

    suspend fun delete(card: CardDto): Outcome = attempt(Conflicts.NONE) { api.delete(card.id) }

    /**
     * Drag and drop or the person picker; [position] counts in the lane as the open board shows it, `null` lets the
     * server place the card by due date. The answer is the open board's snapshot.
     */
    suspend fun move(card: CardDto, assignee: String?, position: Int?): Outcome = attempt(Conflicts.DONE) {
        show(api.move(card.id, MoveRequest(assignee, position, _view.value?.board)))
    }

    suspend fun finish(card: CardDto): Outcome {
        val outcome = attempt(Conflicts.DONE) { api.done(card.id) }
        if (outcome == Outcome.Ok) _notices.trySend(Notice("${texts().noticeDone} ${card.title}", card.id))
        return outcome
    }

    suspend fun reopen(cardId: Long): Outcome = attempt(Conflicts.OPEN) { api.reopen(cardId) }

    /** Open mode: adds a person; a refusal comes back in the interface language for the dialog. */
    suspend fun addPerson(displayName: String): PeopleChange = changePeople { api.addPerson(displayName) }

    /** Open mode: renames a person; the `username` stays. */
    suspend fun renamePerson(username: String, displayName: String): PeopleChange =
        changePeople { api.renamePerson(username, displayName) }

    /** Open mode: removes a person; the lane keeps its open cards. */
    suspend fun removePerson(username: String): PeopleChange = changePeople { api.removePerson(username) }

    private suspend fun changePeople(command: suspend () -> Unit): PeopleChange = try {
        command()
        attempt(Conflicts.NONE) { _people.value = api.lanes() }
        PeopleChange.Done
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        when (e) {
            is ApiException.Conflict -> PeopleChange.Refused(texts().peopleNameTaken)
            is ApiException.Invalid -> PeopleChange.Refused(
                if (e.fields.values.any { "longer" in it }) texts().peopleNameTooLong else texts().peopleNameEmpty,
            )
            is ApiException.NotFound -> PeopleChange.Refused(texts().peopleNotFound)
            else -> {
                _notices.trySend(Notice(describe(e, Conflicts.NONE)))
                PeopleChange.Failed
            }
        }
    }

    private enum class Conflicts { NONE, DONE, OPEN }

    /** Runs [command]; a `400` goes back to the dialog when [dialog], every other failure becomes a notice. */
    private suspend fun attempt(
        conflicts: Conflicts,
        dialog: Boolean = false,
        command: suspend () -> Unit,
    ): Outcome = try {
        command()
        Outcome.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        when (e) {
            is ApiException.Invalid if dialog -> Outcome.Invalid(e.fields, e.message ?: "")
            is ApiException.SignInRequired -> Outcome.Failed
            else -> {
                _notices.trySend(Notice(describe(e, conflicts)))
                Outcome.Failed
            }
        }
    }

    private fun describe(e: ApiException, conflicts: Conflicts): String = failureText(
        e,
        texts(),
        conflict = if (conflicts == Conflicts.OPEN) texts().noticeAlreadyOpen else texts().noticeAlreadyDone,
    )
}

/** The number of active person lanes among [lanes]. */
internal fun activePersonCount(lanes: List<LaneDto>): Int = lanes.count { it.kind == LaneKind.PERSON && it.active }

/** `Offen` and the people among [people] whose user names are in [members]: the holders of a protected board's role. */
internal fun restrictToMembers(people: List<LaneDto>, members: List<String>): List<LaneDto> {
    val holders = members.toSet()
    return people.filter { it.kind == LaneKind.OPEN || it.username in holders }
}

/** Why the access of a board could not be changed, in the language of [texts]. */
internal fun accessRefusal(e: ApiException, texts: Strings): String = when {
    e is ApiException.Invalid && "role" in e.fields -> texts.accessRoleNotHeld
    e is ApiException.Invalid -> texts.accessInvalidName
    e is ApiException.NotFound -> texts.accessNotFound
    else -> failureText(e, texts, conflict = "${texts.noticeFailed} 409: ${e.message.orEmpty()}")
}

/** Why the test mail was not sent, in the language of [texts]. */
internal fun testMailRefusal(e: ApiException, texts: Strings): String = when {
    e is ApiException.Invalid -> texts.testMailInvalidAddress
    e is ApiException.Conflict && "KANBAN_SMTP_HOST" in (e.message ?: "") -> texts.testMailNoSmtpHost
    e is ApiException.Conflict -> texts.testMailOpenMode
    e is ApiException.Failed && e.status == 403 -> texts.notAdmin
    e is ApiException.Failed && e.status == 502 -> texts.testMailServerError(
        (e.message ?: "").removePrefix("The mail server did not accept the test mail: "),
    )
    else -> failureText(e, texts, conflict = texts.testMailOpenMode)
}

/** The notice for a failed command in the language of [texts]; [conflict] is the text for a `409`. */
internal fun failureText(e: ApiException, texts: Strings, conflict: String): String = when (e) {
    is ApiException.NotFound -> texts.noticeNotFound
    is ApiException.Conflict -> conflict
    is ApiException.Unreachable -> texts.noticeUnreachable
    is ApiException.Failed -> "${texts.noticeFailed} ${e.status}: ${e.message}"
    is ApiException.Invalid -> "${texts.noticeInvalid} ${e.message}"
    is ApiException.SignInRequired -> ""
}
