package at.elitezettl.kanban.client.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.PERSONAL_SEGMENT
import at.elitezettl.kanban.client.admin.TestMailDialog
import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.api.PersonalBoardDto
import at.elitezettl.kanban.client.board.AdminMenu
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.CardStyle
import at.elitezettl.kanban.client.board.DragPreview
import at.elitezettl.kanban.client.board.DropBar
import at.elitezettl.kanban.client.board.Header
import at.elitezettl.kanban.client.board.MyCardsEntry
import at.elitezettl.kanban.client.board.OpenModeMenu
import at.elitezettl.kanban.client.board.PHONE_WIDTH
import at.elitezettl.kanban.client.board.PhoneBoard
import at.elitezettl.kanban.client.board.SeasonalHeader
import at.elitezettl.kanban.client.board.WideBoard
import at.elitezettl.kanban.client.cards.CardDialog
import at.elitezettl.kanban.client.cards.CardDialogMode
import at.elitezettl.kanban.client.cards.DragState
import at.elitezettl.kanban.client.cards.DropTarget
import at.elitezettl.kanban.client.cards.PersonPicker
import at.elitezettl.kanban.client.cards.ReadMarker
import at.elitezettl.kanban.client.cards.orphanedDrag
import at.elitezettl.kanban.client.localTime
import at.elitezettl.kanban.client.people.ChoosePersonDialog
import at.elitezettl.kanban.client.people.PeopleDialog
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.SeasonDatesDialog
import at.elitezettl.kanban.client.season.SeasonOverride
import at.elitezettl.kanban.client.season.decorationHeaderFree
import at.elitezettl.kanban.client.season.effectiveSeason
import at.elitezettl.kanban.client.season.rememberDecoration
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.theme.Icons
import at.elitezettl.kanban.client.theme.ThemeMode
import kotlinx.coroutines.launch

/** Prefix of the lane keys the drag bookkeeping uses for personal lanes, which have ids instead of user names. */
private const val LANE_KEY_PREFIX = "personal-lane:"

internal fun laneKey(id: Long): String = LANE_KEY_PREFIX + id

internal fun laneIdOf(key: String?): Long? = key?.removePrefix(LANE_KEY_PREFIX)?.toLongOrNull()

/**
 * The personal board drawn with the team board's lane composables: one lane per personal lane, keyed by
 * [laneKey], in the person's lane colour, without focus (no card is greyed).
 */
internal fun PersonalBoardDto.asBoard(): BoardDto = BoardDto(
    lanes = lanes.map { lane ->
        LaneDto(
            kind = LaneKind.PERSON,
            username = laneKey(lane.id),
            displayName = lane.name,
            colorIndex = colorIndex,
            openCardCount = lane.cards.size,
            cards = lane.cards,
        )
    },
    board = PERSONAL_SEGMENT,
    focus = false,
    overdueCardCount = lanes.sumOf { lane -> lane.cards.count { it.overdue } },
    unreadCardCount = lanes.sumOf { lane -> lane.cards.count { it.unread } },
    generatedAt = generatedAt,
)

/** The key of the personal lane that holds [card] on [board], `null` when it holds none. */
internal fun laneKeyOf(board: PersonalBoardDto?, card: CardDto): String? =
    board?.lanes?.firstOrNull { lane -> lane.cards.any { it.id == card.id } }?.let { laneKey(it.id) }

/**
 * `/me`: the person's own lanes with their open cards from every board, drag and drop between them, the lane menu,
 * `+ Spalte`, the board filter and the same card dialog as on the board. [onBack] opens the board shown last (or the
 * board list); [onSetFilter] keeps the filter in the address; [onOpenDone] opens the done cards. A guest in open
 * mode sees the hint to choose a person. The seasonal decoration follows [seasonOverride] (the address),
 * [decorationOn] (the switch in the user menu) and the snapshot's season, as on a team board; the guest's hint stays
 * plain.
 */
@Composable
fun PersonalBoardScreen(
    store: BoardStore,
    personal: PersonalBoardStore,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onOpenPage: (String) -> Unit,
    onBack: () -> Unit,
    onSetFilter: (String?) -> Unit,
    onOpenDone: (() -> Unit)? = null,
    seasonOverride: SeasonOverride = SeasonOverride.None,
    decorationOn: Boolean = true,
    onSelectDecoration: (Boolean) -> Unit = {},
    onSetKiosk: (Boolean) -> Unit = {},
) {
    val board by personal.board.collectAsState()
    val filter by personal.filter.collectAsState()
    val me by store.me.collectAsState()
    val people by store.people.collectAsState()
    val outdated by personal.outdated.collectAsState()
    val scope = rememberCoroutineScope()
    val currentBoard by rememberUpdatedState(board)
    val drag = remember { DragState { card -> laneKeyOf(currentBoard, card) } }
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<CardDialogMode?>(null) }
    var assigning by remember { mutableStateOf<CardDto?>(null) }
    var naming by remember { mutableStateOf<LaneNaming?>(null) }
    var deleting by remember { mutableStateOf<LaneDto?>(null) }
    var choosingPerson by remember { mutableStateOf(false) }
    var managingPeople by remember { mutableStateOf(false) }
    var seasonDates by remember { mutableStateOf(false) }
    var testMail by remember { mutableStateOf(false) }
    val guest = store.openMode && me != null && me?.username == null
    val shown = board?.asBoard()
    val decoration = rememberDecoration(
        if (guest) null else effectiveSeason(seasonOverride, decorationOn, board?.season),
    )
    val readMarker = remember { ReadMarker() }
    val openCardId = (dialog as? CardDialogMode.Edit)?.card?.id
    LaunchedEffect(shown, openCardId) {
        readMarker.toMark(shown, openCardId)?.let(store::markRead)
    }
    // A finished card (drop on `Erledigt` or `Erledigt` in the card dialog) offers `Rückgängig`, as on the team board
    val noticeTexts by rememberUpdatedState(strings)
    LaunchedEffect(store) {
        store.notices.collect { notice ->
            val result = snackbar.showSnackbar(
                message = notice.text,
                actionLabel = if (notice.undoCardId != null) noticeTexts.undo else null,
                duration = if (notice.undoCardId != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) notice.undoCardId?.let { store.reopen(it) }
        }
    }
    LaunchedEffect(personal) { personal.notices.collect { snackbar.showSnackbar(it.text) } }

    val ownName = me?.displayName ?: me?.username ?: ""
    val onDrop: (CardDto, DropTarget) -> Unit = { card, target ->
        when (target) {
            is DropTarget.Lane -> laneIdOf(target.assignee)?.let { scope.launch { personal.place(card, it, target.index) } }
            DropTarget.Done -> scope.launch { store.finish(card) }
            DropTarget.Assign -> {
                assigning = card
                scope.launch { store.loadPeople() }
            }
        }
    }
    val laneMenu: @Composable (LaneDto) -> Unit = { lane ->
        val lanes = board?.lanes.orEmpty()
        val index = lanes.indexOfFirst { laneKey(it.id) == lane.username }
        val id = laneIdOf(lane.username)
        if (id != null && index >= 0) {
            LaneMenu(
                canMoveLeft = index > 0,
                canMoveRight = index < lanes.lastIndex,
                canDelete = lanes.size > 1,
                onRename = { naming = LaneNaming(id, lane.displayName) },
                onMove = { offset -> scope.launch { personal.moveLane(id, index + offset) } },
                onDelete = { deleting = lane },
            )
        }
    }

    CompositionLocalProvider(LocalDecoration provides decoration) {
    BoxWithConstraints(Modifier.fillMaxSize().orphanedDrag(drag, onDrop)) {
        val width = maxWidth
        val phone = width < PHONE_WIDTH
        var origin by remember { mutableStateOf(Offset.Zero) }
        Surface(
            Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() },
            color = decoration?.tint?.background ?: MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.fillMaxSize()) {
                SeasonalHeader(decoration) {
                Header(
                    boardName = strings.myCards,
                    overdueCount = shown?.overdueCardCount ?: 0,
                    unreadCount = shown?.unreadCardCount ?: 0,
                    outdatedSince = board?.generatedAt?.let { localTime(it, strings.dates) },
                    outdated = outdated,
                    name = me?.displayName ?: me?.username ?: strings.guest.takeIf { store.openMode && me != null },
                    themeMode = themeMode,
                    compact = phone,
                    kiosk = false,
                    onNewCard = {},
                    onOpenUnread = {
                        board?.lanes?.firstNotNullOfOrNull { lane -> lane.cards.firstOrNull { it.unread } }
                            ?.let { dialog = CardDialogMode.Edit(it, ownName) }
                    },
                    onSelectTheme = onSelectTheme,
                    onSignOut = onSignOut,
                    onOpenPage = onOpenPage,
                    onOpenBoardList = onBack,
                    onOpenDone = onOpenDone,
                    decorationOn = decorationOn,
                    onSelectDecoration = onSelectDecoration,
                    onSetKiosk = onSetKiosk,
                    openMode = if (store.openMode) {
                        OpenModeMenu(onChoosePerson = { choosingPerson = true }, onManagePeople = { managingPeople = true })
                    } else {
                        null
                    },
                    admin = AdminMenu(
                        onOpenSeasonDates = { seasonDates = true },
                        onOpenTestMail = { testMail = true },
                        onReloadPeople = if (store.openMode) null else ({ scope.launch { store.reloadPeople() } }),
                    )
                        .takeIf { me?.admin == true },
                    freeSpace = Modifier.decorationHeaderFree(decoration),
                    myCards = MyCardsEntry(onPersonal = true, enabled = true, onClick = onBack),
                    showNewCard = false,
                )
                }
                val current = board
                when {
                    guest -> Hint(strings.personalGuest)
                    current == null || shown == null -> Hint(strings.personalLoading)
                    else -> {
                        FilterRow(current, filter, phone, onSetFilter, onAddLane = { naming = LaneNaming(null, "") })
                        val open: (CardDto) -> Unit = { dialog = CardDialogMode.Edit(it, ownName) }
                        if (phone) {
                            PhoneBoard(shown, drag, open, onDrop, CardStyle.PERSONAL, laneMenu)
                        } else {
                            WideBoard(
                                shown, drag, width, open, onDrop, CardStyle.PERSONAL, laneMenu,
                                trailing = {
                                    AddLaneButton(Modifier.width(ADD_LANE_WIDTH).fillMaxHeight()) {
                                        naming = LaneNaming(null, "")
                                    }
                                },
                                trailingWidth = ADD_LANE_WIDTH,
                            )
                        }
                    }
                }
            }
        }
        if (drag.card != null) {
            DropBar(drag, Modifier.align(Alignment.BottomCenter))
            DragPreview(drag, origin, board?.colorIndex, focus = false, style = CardStyle.PERSONAL)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    }

    dialog?.let { mode ->
        CardDialog(
            mode = mode,
            people = people,
            onLoadPeople = { scope.launch { store.loadPeople() } },
            onCreate = { text, assignee, dueDate, priority -> store.create(text, assignee, dueDate, priority) },
            onUpdate = { saved, draft -> store.update(saved, draft) },
            onDelete = { store.delete(it) },
            onFinish = { store.finish(it) },
            onClose = { dialog = null },
        )
    }
    assigning?.let { card ->
        PersonPicker(
            people = people,
            onPick = { lane ->
                assigning = null
                scope.launch { store.move(card, lane.username, null) }
            },
            onCancel = { assigning = null },
        )
    }
    naming?.let { current ->
        LaneNameDialog(
            initial = current.name,
            title = if (current.id == null) strings.personalAddLaneTitle else strings.personalRenameLaneTitle,
            onSave = { name ->
                if (current.id == null) personal.addLane(name) else personal.renameLane(current.id, name)
            },
            onClose = { naming = null },
        )
    }
    deleting?.let { lane ->
        val first = board?.lanes?.firstOrNull { laneKey(it.id) != lane.username }?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(strings.personalDeleteTitle) },
            text = { Text(strings.deletePersonalLaneText(lane.displayName, lane.cards.size, first)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    laneIdOf(lane.username)?.let { scope.launch { personal.deleteLane(it) } }
                }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(strings.cancel) } },
        )
    }
    if (choosingPerson) ChoosePersonDialog(store, onClose = { choosingPerson = false })
    if (managingPeople) PeopleDialog(store, onClose = { managingPeople = false })
    if (seasonDates) SeasonDatesDialog(store, onClose = { seasonDates = false })
    if (testMail) TestMailDialog(store, me?.email, onClose = { testMail = false })
    }
}

/** Room for `+ Spalte` after the last lane. */
private val ADD_LANE_WIDTH = 140.dp

/** A lane being named: [id] `null` for a new lane. */
private data class LaneNaming(val id: Long?, val name: String)

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** The board filter (`Alle Boards` or one of the person's boards) and, on a phone, `+ Spalte`. */
@Composable
private fun FilterRow(
    board: PersonalBoardDto,
    filter: String?,
    phone: Boolean,
    onSetFilter: (String?) -> Unit,
    onAddLane: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(filter ?: strings.personalAllBoards)
                Icon(Icons.ArrowDropDown, contentDescription = strings.personalFilter)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text(strings.personalAllBoards) }, onClick = {
                    expanded = false
                    onSetFilter(null)
                })
                (board.boards + listOfNotNull(filter)).distinct().sorted().forEach { name ->
                    DropdownMenuItem(text = { Text(name) }, onClick = {
                        expanded = false
                        onSetFilter(name)
                    })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (phone) AddLaneButton(Modifier, onAddLane)
    }
}

@Composable
private fun AddLaneButton(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        OutlinedButton(onClick = onClick) {
            Icon(Icons.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(strings.personalAddLane)
        }
    }
}

/** The lane head menu: `Umbenennen`, `Nach links`, `Nach rechts`, `Löschen` (disabled for the last lane). */
@Composable
private fun LaneMenu(
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    canDelete: Boolean,
    onRename: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.MoreVert, contentDescription = strings.personalLaneMenu)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(strings.personalRename) }, onClick = { choose(onRename) })
            DropdownMenuItem(
                text = { Text(strings.personalMoveLeft) },
                onClick = { choose { onMove(-1) } },
                enabled = canMoveLeft,
            )
            DropdownMenuItem(
                text = { Text(strings.personalMoveRight) },
                onClick = { choose { onMove(1) } },
                enabled = canMoveRight,
            )
            DropdownMenuItem(text = { Text(strings.delete) }, onClick = { choose(onDelete) }, enabled = canDelete)
        }
    }
}

/** Asks for a lane name; a refusal (taken, empty, too long) stays in the dialog. */
@Composable
private fun LaneNameDialog(
    initial: String,
    title: String,
    onSave: suspend (String) -> LaneChange,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            when (val result = onSave(name)) {
                LaneChange.Done, LaneChange.Failed -> onClose()
                is LaneChange.Refused -> error = result.message
            }
            saving = false
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text(strings.personalLaneName) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = ::save, enabled = !saving) { Text(strings.personalSave) } },
        dismissButton = { TextButton(onClick = onClose) { Text(strings.cancel) } },
    )
}
