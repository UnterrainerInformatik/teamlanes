package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.season.Season

/**
 * Every text of the user interface, one implementation per [Language] ([StringsEn], [StringsDe], [StringsFr],
 * [StringsIt], [StringsEs], [StringsUk]), so a missing translation does not compile. German is the reference wording
 * of the specs. Only characters the bundled fonts can draw before the first screen (Latin-1 plus – … „ “ « », and
 * Cyrillic with ’ and № from the preloaded Noto Sans subset, see `WithFallbackFonts`), otherwise the Wasm runtime tries
 * to download a fallback font, which the CSP blocks. No emoji or symbols: their fonts are loaded only after the first
 * screen, for card texts.
 */
interface Strings {
    val boardTitle: String
    val appTagline: String
    val openLane: String
    val newCard: String
    val signOut: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val overdue: String
    val emptyBoard: String
    val emptyLane: String
    val loading: String
    val boardListTitle: String
    val boardListLoading: String
    val boardListEmpty: String

    /** Label and tooltip of the delete button of an empty board in the board list. */
    val deleteBoard: String
    /** Label of the role choice: `Nur für Rolle`. */
    val onlyForRole: String
    /** The choice that leaves a board public: `Alle`. */
    val everyone: String
    /** Title of the access dialog opened from the header's lock. */
    fun boardAccessTitle(board: String): String
    /** The lock of a protected board for screen readers: `Nur für Rolle <role>`. */
    fun onlyForRoleNamed(role: String): String
    /** The open lock of a public board for screen readers: `Für alle sichtbar`. */
    val visibleToEveryone: String
    /** The warning when a public board with cards is about to be protected by [role]. */
    fun accessCardsWarning(role: String): String
    val save: String
    val accessRoleNotHeld: String
    val accessInvalidName: String
    val accessNotFound: String
    val openBoard: String
    val openBoardHint: String
    val open: String
    val invalidBoard: String
    val toBoardList: String
    val fieldBoard: String
    val signingIn: String
    val waitingForSignIn: String
    val signInFailed: String
    val signInAgain: String
    val userMenu: String
    val serverUnreachable: String
    val retry: String
    val starting: String
    val guest: String
    val choosePerson: String
    val choosePersonTitle: String
    val choosePersonHint: String
    val nobodyGuest: String
    val managePeople: String
    val peopleTitle: String
    val peopleNewName: String
    val peopleAdd: String
    val peopleRename: String
    val peopleRemove: String
    val peopleEmpty: String
    val peopleLoading: String
    val peopleNameTaken: String
    val peopleNameEmpty: String
    val peopleNameTooLong: String
    val peopleNotFound: String
    val peopleRemoveTitle: String

    /** The confirmation of `Entfernen`: how many open cards stay in the lane of [name]. */
    fun removePersonText(name: String, openCards: Int): String
    val unread: String
    val themeTitle: String
    /** The user menu entry that opens the overview of the setup guides for LLM tools. */
    val helpEntry: String
    val seasonTitle: String
    val viewTitle: String
    /** Title of the user menu section with the e-mail switch. */
    val notificationsTitle: String
    /** The switch for e-mails when someone else changes one's cards. */
    val emailOnChanges: String
    val kioskMode: String
    val decorationOn: String
    val decorationOff: String
    val seasonDates: String
    val seasonDatesTitle: String
    val seasonDatesHint: String
    val seasonToday: String
    val seasonNoExtra: String
    val seasonAdd: String
    val seasonRemove: String
    val seasonDate: String
    val seasonInvalidDate: String
    val seasonLoading: String
    val seasonLoadFailed: String

    /** The user menu entry to the personal board `/me`. */
    val myCards: String
    /** The header button on `/me` back to the board shown last. */
    val backToBoard: String
    val personalKiosk: String
    val personalGuest: String
    val personalLoading: String
    val personalAllBoards: String
    val personalFilter: String
    /** The button that adds a personal lane (after a plus icon). */
    val personalAddLane: String
    val personalAddLaneTitle: String
    val personalRenameLaneTitle: String
    val personalLaneName: String
    val personalLaneMenu: String
    val personalRename: String
    val personalMoveLeft: String
    val personalMoveRight: String
    val personalDeleteTitle: String
    val personalSave: String
    val personalLaneRefused: String
    val personalLaneNameInvalid: String
    val personalLaneGone: String
    val personalCardNotYours: String
    /** Screen reader label of the personal lane shown on a team board card. */
    val personalLaneLabel: String

    /** The confirmation of deleting the personal lane [name]: how many of its [cards] move to the end of [first]. */
    fun deletePersonalLaneText(name: String, cards: Int, first: String): String

    val noWebGl: String

    val dropDone: String
    val dropAssign: String
    val undo: String

    val dialogNew: String
    val dialogEdit: String
    val fieldText: String
    val fieldDue: String
    val dueMode: String
    val dueModeDays: String
    val dueModeDate: String
    val fieldDueDaysHint: String
    val fieldDueDateHint: String
    val fieldDueEmpty: String
    val priorityHigh: String
    val parked: String
    val fieldPerson: String
    val create: String
    val close: String
    val cancel: String
    val savePending: String
    val saveDone: String
    val saveFailed: String
    val delete: String
    val deleteConfirmTitle: String
    val deleteConfirmText: String
    val createdBy: String
    val editText: String
    val formatUndo: String
    val formatRedo: String
    val formatBold: String
    val formatItalic: String
    val formatList: String
    val formatCheckbox: String
    val formatLink: String
    val formatHighlight: String
    val formatIcon: String
    val formatPreview: String
    val createdAt: String

    val pickerTitle: String
    val pickerSearch: String
    val pickerEmpty: String
    val pickerLoading: String

    val noticeDone: String
    val noticeNotFound: String
    val noticeAlreadyDone: String

    /** A board to delete got open cards meanwhile (`409`). */
    val noticeBoardNotEmpty: String
    val noticeAlreadyOpen: String
    val noticeUnreachable: String
    val noticeInvalid: String
    val noticeFailed: String

    /** Name of a colour in the card dialog's highlight menu, for screen readers. */
    fun highlight(color: HighlightColor): String

    fun unreadCount(count: Int): String
    /** Days until due from the server's `dueInDays`. */
    fun due(days: Int): String
    /** Screen reader label of a card's checklist bar. */
    fun checklist(done: Int, total: Int): String
    fun outdated(since: String?): String
    fun moreCards(count: Int): String
    /** The caller's cards on a board in the board list. */
    fun mineOnBoard(count: Int): String
    fun seasonWindow(from: String, to: String): String
    fun seasonDateTaken(date: String, season: String): String

    /** The section of the user menu only administrators see. */
    val adminTitle: String
    val testMail: String

    /** Admin entry: reload people and board role holders from Keycloak now. */
    val reloadPeople: String
    val testMailTitle: String
    val testMailHint: String
    val testMailAddress: String
    val testMailSend: String
    val testMailNoSmtpHost: String
    val testMailOpenMode: String
    val testMailInvalidAddress: String

    /** A `403`: the caller is not an administrator (any more). */
    val notAdmin: String
    fun testMailSent(to: String): String

    /** Notice after reloading people and roles; [count] active people. */
    fun reloadPeopleDone(count: Int): String

    /** The mail server refused the test mail; [message] is its reply. */
    fun testMailServerError(message: String): String

    /** The heading of the language section in the user menu. */
    val languageTitle: String

    /** The entry of the language section that follows the browser's languages. */
    val languageSystem: String

    /** Why the sign-in failed: the login refused the code with [error]. */
    fun signInRejected(error: String): String

    /** Why the sign-in failed: the login service could not be reached. */
    val signInUnreachable: String

    /** The done cards view: menu entry and title. */
    val doneCards: String
    val doneLoading: String
    val doneEmpty: String
    val loadMore: String
    val reopen: String
    /** The notice after `Wieder öffnen`, followed by the card's title. */
    val noticeReopened: String
    val toBoard: String
    val allBoards: String
    val allPeople: String
    /** The person filter on who had the card when it was finished. */
    val filterAssignee: String
    val search: String
    val dateFrom: String
    val dateTo: String
    /** `Von` lies after `Bis`. */
    val dateRangeInvalid: String
    val filters: String
    val doneBy: String
    val back: String

    /** How many done cards match the filters. */
    fun doneCount(count: Int): String

    /** The line under a done card's title: who had it, who created it and the day it was finished. */
    fun doneEntry(assignee: String, creator: String, day: String): String

    /** The name of [season], by its id; the server's own label is German. */
    fun seasonName(season: Season): String

    /** Weekday and month names and the order of dates. */
    val dates: DateTexts

    fun overdueCount(count: Int): String = "$count $overdue"

    fun laneTab(name: String, count: Int): String = "$name ($count)"

    /** The name a lane is shown with: lane `Offen` translated, a person's lane as the server names it. */
    fun laneName(lane: LaneDto): String = if (lane.kind == LaneKind.OPEN) openLane else lane.displayName

    /** The name of the season with [id], the server's [label] for an id this client does not know. */
    fun seasonName(id: String, label: String): String = Season.fromId(id)?.let(::seasonName) ?: label
}

/** The overview of the setup guides for LLM tools (static pages of the web client), opened by `KI-Tools verbinden …`. */
const val HELP_OVERVIEW = "/help/"
