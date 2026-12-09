package at.elitezettl.kanban.client.board

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.admin.TestMailDialog
import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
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
import at.elitezettl.kanban.client.season.DecorationSlot
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.SeasonDatesDialog
import at.elitezettl.kanban.client.season.SeasonOverride
import at.elitezettl.kanban.client.season.Slot
import at.elitezettl.kanban.client.season.decorationHeaderFree
import at.elitezettl.kanban.client.season.effectiveSeason
import at.elitezettl.kanban.client.season.rememberDecoration
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.theme.ThemeMode
import at.elitezettl.kanban.client.theme.laneColor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Below this width the board shows one lane at a time. */
val PHONE_WIDTH = 600.dp

/** From this width on (a 4K screen at 100–150 % scaling) the larger wall typography is used. */
val WALL_WIDTH = 2400.dp

private val MIN_LANE_WIDTH = 280.dp
private val LANE_GAP = 12.dp

/**
 * The open board with header, lanes, drag and drop, the card dialog, the person picker and the snackbar. A click on
 * the board name in the header calls [onOpenBoardList]. The seasonal decoration follows [seasonOverride] (the
 * address), [decorationOn] (the switch in the user menu) and the board view's season. `Meine Karten` in the user menu
 * calls [onOpenPersonal]; a guest in open mode sees it disabled.
 */
@Composable
fun BoardScreen(
    store: BoardStore,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onOpenPage: (String) -> Unit,
    onOpenBoardList: () -> Unit,
    onOpenDone: (() -> Unit)? = null,
    seasonOverride: SeasonOverride = SeasonOverride.None,
    decorationOn: Boolean = true,
    onSelectDecoration: (Boolean) -> Unit = {},
    onSetKiosk: (Boolean) -> Unit = {},
    onOpenPersonal: () -> Unit = {},
) {
    val board by store.board.collectAsState()
    val view by store.view.collectAsState()
    val me by store.me.collectAsState()
    val notifications by store.notifications.collectAsState()
    val people by store.people.collectAsState()
    val outdated by store.outdated.collectAsState()
    val scope = rememberCoroutineScope()
    val drag = remember { DragState() }
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<CardDialogMode?>(null) }
    var assigning by remember { mutableStateOf<CardDto?>(null) }
    var seasonDates by remember { mutableStateOf(false) }
    var testMail by remember { mutableStateOf(false) }
    var editingAccess by remember { mutableStateOf(false) }
    var choosingPerson by remember { mutableStateOf(false) }
    var managingPeople by remember { mutableStateOf(false) }
    val decoration = rememberDecoration(effectiveSeason(seasonOverride, decorationOn, board?.season))
    val readMarker = remember { ReadMarker() }
    val texts = strings
    // The notice collector outlives a change of language; it reads the texts current when a notice comes
    val noticeTexts by rememberUpdatedState(texts)
    // Opening an unread card, and each snapshot that shows the open card unread, marks it read
    val openCardId = (dialog as? CardDialogMode.Edit)?.card?.id
    LaunchedEffect(board, openCardId) {
        readMarker.toMark(board, openCardId)?.let(store::markRead)
    }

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

    val onDrop: (CardDto, DropTarget) -> Unit = { card, target ->
        when (target) {
            is DropTarget.Lane -> scope.launch { store.move(card, target.assignee, target.index) }
            DropTarget.Done -> scope.launch { store.finish(card) }
            DropTarget.Assign -> {
                assigning = card
                scope.launch { store.loadPeople() }
            }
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
                    boardName = view?.board,
                    overdueCount = board?.overdueCardCount ?: 0,
                    unreadCount = board?.unreadCardCount ?: 0,
                    outdatedSince = board?.generatedAt?.let { localTime(it, strings.dates) },
                    outdated = outdated,
                    name = me?.displayName ?: me?.username ?: strings.guest.takeIf { store.openMode && me != null },
                    themeMode = themeMode,
                    compact = phone,
                    kiosk = false,
                    onNewCard = { dialog = CardDialogMode.Create(null, texts.openLane) },
                    onOpenUnread = {
                        board?.let { current -> current.firstUnread()?.let { dialog = editMode(current, it, texts) } }
                    },
                    onSelectTheme = onSelectTheme,
                    onSignOut = onSignOut,
                    onOpenPage = onOpenPage,
                    onOpenBoardList = onOpenBoardList,
                    onOpenDone = onOpenDone,
                    decorationOn = decorationOn,
                    onSelectDecoration = onSelectDecoration,
                    onSetKiosk = onSetKiosk,
                    openMode = if (store.openMode) {
                        OpenModeMenu(onChoosePerson = { choosingPerson = true }, onManagePeople = { managingPeople = true })
                    } else {
                        null
                    },
                    notifications = notifications?.takeIf { it.available && !store.openMode }?.let { setting ->
                        NotificationsMenu(setting.enabled) { enabled -> scope.launch { store.setNotifications(enabled) } }
                    },
                    admin = AdminMenu(
                        onOpenSeasonDates = { seasonDates = true },
                        onOpenTestMail = { testMail = true },
                        onReloadPeople = if (store.openMode) null else ({ scope.launch { store.reloadPeople() } }),
                    )
                        .takeIf { me?.admin == true },
                    freeSpace = Modifier.decorationHeaderFree(decoration),
                    myCards = MyCardsEntry(
                        onPersonal = false,
                        enabled = !(store.openMode && me != null && me?.username == null),
                        onClick = onOpenPersonal,
                    ),
                    access = board?.takeIf { !store.openMode && showsLock(it.role, me?.boardRoles.orEmpty()) }
                        ?.let { AccessLock(it.role) { editingAccess = true } },
                )
                }
                val current = board
                if (current == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(strings.loading) }
                } else if (phone) {
                    PhoneBoard(current, drag, { dialog = editMode(current, it, texts) }, onDrop)
                } else {
                    WideBoard(current, drag, width, { dialog = editMode(current, it, texts) }, onDrop)
                }
            }
        }

        if (drag.card != null) {
            DropBar(drag, Modifier.align(Alignment.BottomCenter))
            DragPreview(
                drag,
                origin,
                board?.lanes?.firstOrNull { it.username == drag.card?.assignee }?.colorIndex,
                board?.focus ?: false,
            )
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

    if (seasonDates) SeasonDatesDialog(store, onClose = { seasonDates = false })
    if (testMail) TestMailDialog(store, me?.email, onClose = { testMail = false })
    board?.takeIf { editingAccess }?.let { current ->
        BoardAccessDialog(store, current.board, current.role, me?.boardRoles.orEmpty(), hasCards = current.focus,
            onClose = { editingAccess = false })
    }
    if (choosingPerson) ChoosePersonDialog(store, onClose = { choosingPerson = false })
    if (managingPeople) PeopleDialog(store, onClose = { managingPeople = false })
    }
}

/** Opens [card] with the display name of its lane on [board]. */
private fun editMode(board: BoardDto, card: CardDto, strings: Strings) = CardDialogMode.Edit(
    card,
    board.lanes.firstOrNull { it.username == card.assignee }?.let(strings::laneName) ?: strings.openLane,
)

/**
 * The lanes side by side, sharing the [available] width (at least [MIN_LANE_WIDTH] each, scrolling sideways
 * beyond). [style], [laneMenu] and [trailing] (after the last lane, [trailingWidth] wide) serve the personal board.
 */
@Composable
internal fun WideBoard(
    board: BoardDto,
    drag: DragState,
    available: Dp,
    onOpen: (CardDto) -> Unit,
    onDrop: (CardDto, DropTarget) -> Unit,
    style: CardStyle = CardStyle.TEAM,
    laneMenu: (@Composable (LaneDto) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    trailingWidth: Dp = 0.dp,
) {
    val lanes = board.lanes
    val padding = 16.dp
    val narrowLane = lanes.firstOrNull { isNarrow(board, it) }
    val narrowWidth = narrowLane?.let { narrowLaneWidth(it) } ?: 0.dp
    val shared = lanes.size - (if (narrowLane != null) 1 else 0)
    val trailingSpace = if (trailing != null) trailingWidth + LANE_GAP else 0.dp
    val fair = (available - padding * 2 - LANE_GAP * (lanes.size - 1).coerceAtLeast(0) - narrowWidth - trailingSpace) /
        shared.coerceAtLeast(1)
    val laneWidth = max(fair, MIN_LANE_WIDTH)
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        DecorationSlot(Slot.BOARD, Modifier.matchParentSize())
        Row(
            Modifier.fillMaxSize().horizontalScroll(scroll).padding(padding),
            horizontalArrangement = Arrangement.spacedBy(LANE_GAP),
        ) {
            lanes.forEachIndexed { index, lane ->
                LaneColumn(
                    lane = lane,
                    drag = drag,
                    onOpen = onOpen,
                    onDrop = onDrop,
                    modifier = Modifier.width(if (lane === narrowLane) narrowWidth else laneWidth).fillMaxHeight(),
                    emptyHint = emptyHint(board, lane, strings),
                    narrow = lane === narrowLane,
                    focus = board.focus,
                    index = index,
                    style = style,
                    headerMenu = laneMenu?.let { menu -> { menu(lane) } },
                )
            }
            trailing?.invoke()
        }
        DecorationSlot(Slot.BOARD_OVER, Modifier.matchParentSize())
        // In the middle of the board's bottom padding, below the lanes
        HorizontalScrollbarFor(
            scroll,
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .padding(horizontal = padding, vertical = (padding - SCROLLBAR_THICKNESS) / 2),
        )
    }
}

/** One lane at a time with tabs; [style] and [laneMenu] serve the personal board. */
@Composable
internal fun PhoneBoard(
    board: BoardDto,
    drag: DragState,
    onOpen: (CardDto) -> Unit,
    onDrop: (CardDto, DropTarget) -> Unit,
    style: CardStyle = CardStyle.TEAM,
    laneMenu: (@Composable (LaneDto) -> Unit)? = null,
) {
    val lanes = board.lanes
    val pager = rememberPagerState { lanes.size }
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage.coerceIn(0, (lanes.size - 1).coerceAtLeast(0))
    val selectedColor = laneColor(lanes.getOrNull(selected)?.colorIndex)
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selected,
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selected, matchContentSize = true),
                    width = Dp.Unspecified,
                    color = selectedColor?.accent ?: MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            lanes.forEachIndexed { index, lane ->
                val color = laneColor(lane.colorIndex)
                Tab(
                    selected = pager.currentPage == index,
                    onClick = { scope.launch { pager.animateScrollToPage(index) } },
                    text = { Text(strings.laneTab(strings.laneName(lane), lane.openCardCount)) },
                    selectedContentColor = color?.accent ?: MaterialTheme.colorScheme.primary,
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
        DecorationSlot(Slot.BOARD, Modifier.matchParentSize())
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = drag.card == null,
            key = { lanes.getOrNull(it)?.username ?: "" },
        ) { page ->
            val lane = lanes.getOrNull(page) ?: return@HorizontalPager
            LaneColumn(
                lane = lane,
                drag = drag,
                onOpen = onOpen,
                onDrop = onDrop,
                modifier = Modifier.fillMaxSize().padding(12.dp),
                showHeader = laneMenu != null,
                emptyHint = emptyHint(board, lane, strings),
                focus = board.focus,
                index = page,
                style = style,
                headerMenu = laneMenu?.let { menu -> { menu(lane) } },
            )
        }
        DecorationSlot(Slot.BOARD_OVER, Modifier.matchParentSize())
        }
    }
}

private fun emptyHint(board: BoardDto, lane: LaneDto, strings: Strings): String =
    if (lane.kind == LaneKind.OPEN && board.lanes.size == 1) strings.emptyBoard else strings.emptyLane

/** An empty `Offen` next to person lanes is drawn narrow, with header only; alone on the board it keeps its width. */
internal fun isNarrow(board: BoardDto, lane: LaneDto): Boolean =
    lane.kind == LaneKind.OPEN && lane.cards.isEmpty() && board.lanes.size > 1

/** The dragged card under the pointer, at the size and in the colour it had in its lane. */
@Composable
internal fun DragPreview(
    drag: DragState,
    origin: Offset,
    colorIndex: Int?,
    focus: Boolean,
    style: CardStyle = CardStyle.TEAM,
) {
    val card = drag.card ?: return
    val density = LocalDensity.current
    val topLeft = drag.pointer - drag.grip - origin
    val size = drag.startBounds.size
    Box(
        Modifier
            .offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
            .size(with(density) { size.width.toDp() }, with(density) { size.height.toDp() })
            .alpha(0.9f),
    ) {
        CardTile(
            card,
            onClick = null,
            modifier = Modifier.fillMaxWidth(),
            laneColor = laneColor(colorIndex),
            focus = focus,
            boardBadge = style.boardBadges,
            personalLabel = style.personalLabels,
        )
    }
}

/**
 * Whether the header shows the lock of a board protected by [role] (`null`: public): a protected board is only shown
 * to holders of its role, who may change it; a public board only to a caller with [boardRoles] to lock it with.
 */
internal fun showsLock(role: String?, boardRoles: List<String>): Boolean = role != null || boardRoles.isNotEmpty()
