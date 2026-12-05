package at.elitezettl.kanban.client.done

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.board.BoardBadge
import at.elitezettl.kanban.client.localDateTime
import at.elitezettl.kanban.client.localStamp
import at.elitezettl.kanban.client.localToday
import at.elitezettl.kanban.client.markdown.markdownInlineContent
import at.elitezettl.kanban.client.markdown.markdownStyle
import at.elitezettl.kanban.client.markdown.rememberMarkdown
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.theme.Icons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pause after the last key in the search and date fields before the list is loaded again. */
private const val SEARCH_DEBOUNCE_MILLIS = 400L

/** Below this width the filters fold away behind `Filter`. */
private val PHONE_WIDTH = 600.dp

/** Width of the list and the filters on a wide screen. */
private val CONTENT_WIDTH = 1120.dp

/**
 * The done cards view at `/done`: the filters ([filters], from the address), the count, the cards newest finished
 * first with `Wieder öffnen`, and `Mehr laden`. A change of a filter goes to [onFilters], which puts it into the
 * address; [onBack] leads to the board the user came from or the board list, [onOpenBoard] opens a card's board.
 */
@Composable
fun DoneScreen(
    store: DoneStore,
    filters: DoneFilters,
    backLabel: String,
    onBack: () -> Unit,
    onFilters: (DoneFilters) -> Unit,
    onOpenBoard: (String) -> Unit,
) {
    val list by store.list.collectAsState()
    val boards by store.boards.collectAsState()
    val people by store.people.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var reading by remember { mutableStateOf<CardDto?>(null) }
    val texts by rememberUpdatedState(strings)
    val openBoard by rememberUpdatedState(onOpenBoard)
    LaunchedEffect(store) {
        store.notices.collect { notice ->
            val result = snackbar.showSnackbar(
                message = notice.text,
                actionLabel = notice.board?.let { texts.toBoard },
                duration = if (notice.board != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) notice.board?.let { openBoard("/$it") }
        }
    }
    fun reopen(card: CardDto) {
        reading = null
        scope.launch { store.reopen(card) }
    }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < PHONE_WIDTH
            var filtersOpen by remember { mutableStateOf(false) }
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (compact) 8.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = onBack) {
                            Icon(Icons.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(backLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            strings.doneCards,
                            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (compact) {
                            OutlinedButton(onClick = { filtersOpen = !filtersOpen }) { Text(strings.filters) }
                        }
                    }
                    if (!compact || filtersOpen) {
                        FilterBar(filters, boards, people, onFilters)
                    }
                    DoneList(list, people, onRead = { reading = it }, onReopen = ::reopen, onMore = store::loadMore)
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        }
    }
    reading?.let { card ->
        DoneCardDialog(card, people, onReopen = { reopen(card) }, onClose = { reading = null })
    }
}

/** The filters in a wrapping row: board, `Angelegt von`, `Erledigt bei`, search, `Von` and `Bis`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterBar(
    filters: DoneFilters,
    boards: List<String>,
    people: List<LaneDto>,
    onFilters: (DoneFilters) -> Unit,
) {
    val current by rememberUpdatedState(filters)
    val texts = strings
    FlowRow(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val boardOptions = listOf<String?>(null) + (boards + listOfNotNull(filters.board)).distinct().sorted()
        Choice(strings.fieldBoard, boardOptions, filters.board, { it ?: texts.allBoards }) {
            onFilters(current.copy(board = it))
        }
        val personOptions = listOf<String?>(null) + people.mapNotNull { it.username }
        fun personName(username: String?, open: Boolean = false): String = when {
            username == null -> texts.allPeople
            open && username == OPEN_LANE -> texts.openLane
            else -> people.firstOrNull { it.username == username }?.displayName ?: username
        }
        Choice(strings.createdBy, (personOptions + listOfNotNull(filters.createdBy)).distinct(), filters.createdBy, { personName(it) }) {
            onFilters(current.copy(createdBy = it))
        }
        val assigneeOptions = listOf<String?>(null, OPEN_LANE) + people.mapNotNull { it.username }
        Choice(
            strings.filterAssignee,
            (assigneeOptions + listOfNotNull(filters.assignee)).distinct(),
            filters.assignee,
            { personName(it, open = true) },
        ) { onFilters(current.copy(assignee = it)) }
        SearchField(filters.q) { onFilters(current.copy(q = it)) }
        DateField(strings.dateFrom, filters.from, texts.dateRangeInvalid.takeIf { filters.rangeInvalid }) {
            onFilters(current.copy(from = it))
        }
        DateField(strings.dateTo, filters.to) { onFilters(current.copy(to = it)) }
    }
}

/** Query value of `assignee` for cards finished in lane `Offen`. */
private const val OPEN_LANE = "offen"

/** A filter as a button showing [label] and the chosen value; the menu lists [options] by [name]. */
@Composable
private fun Choice(
    label: String,
    options: List<String?>,
    selected: String?,
    name: (String?) -> String,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("$label: ${name(selected)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(name(option)) },
                    onClick = {
                        expanded = false
                        if (option != selected) onSelect(option)
                    },
                    leadingIcon = {
                        if (option == selected) Icon(Icons.Check, contentDescription = null) else Spacer(Modifier.width(24.dp))
                    },
                )
            }
        }
    }
}

/**
 * The search field: sends the trimmed text (`null` when blank) after a pause in typing. A [value] that changes from
 * outside (back and forward in the browser) replaces the text; the field's own sends do not.
 */
@Composable
private fun SearchField(value: String?, onSearch: (String?) -> Unit) {
    var text by remember { mutableStateOf(value.orEmpty()) }
    var sent by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != sent) {
            text = value.orEmpty()
            sent = value
        }
    }
    LaunchedEffect(text) {
        val query = text.trim().ifEmpty { null }
        if (query == sent) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MILLIS)
        sent = query
        onSearch(query)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(strings.search) },
        singleLine = true,
        modifier = Modifier.width(200.dp),
    )
}

/**
 * A date field (`TT.MM.JJJJ`): after a pause in typing, a valid date or an empty field is sent as an ISO date or
 * `null`, so a half-typed year is never sent; anything else is marked and not sent. [error] marks a valid date that
 * does not fit the other field.
 */
@Composable
private fun DateField(label: String, value: String?, error: String? = null, onDate: (String?) -> Unit) {
    var text by remember { mutableStateOf(filterDateText(value)) }
    var sent by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != sent) {
            text = filterDateText(value)
            sent = value
        }
    }
    val parsed = parseFilterDate(text, localToday().year)
    LaunchedEffect(text) {
        val iso = parsed.getOrNull()?.iso()
        if (parsed.isFailure || iso == sent) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MILLIS)
        sent = iso
        onDate(iso)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        placeholder = { Text(strings.fieldDueDateHint) },
        isError = parsed.isFailure || error != null,
        supportingText = when {
            parsed.isFailure -> ({ Text(strings.seasonInvalidDate) })
            error != null -> ({ Text(error) })
            else -> null
        },
        singleLine = true,
        modifier = Modifier.width(150.dp),
    )
}

/** The count, the entries and `Mehr laden`; a hint while loading or when nothing matches. */
@Composable
private fun DoneList(
    list: DoneList?,
    people: List<LaneDto>,
    onRead: (CardDto) -> Unit,
    onReopen: (CardDto) -> Unit,
    onMore: () -> Unit,
) {
    if (list == null || (list.loading && list.cards.isEmpty())) {
        Hint(strings.doneLoading)
        return
    }
    if (list.cards.isEmpty()) {
        Hint(strings.doneEmpty)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Text(strings.doneCount(list.total), style = MaterialTheme.typography.titleSmall)
        }
        items(list.cards, key = { it.id }) { card ->
            DoneEntry(card, people, onClick = { onRead(card) }, onReopen = { onReopen(card) })
        }
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                when {
                    list.loading -> CircularProgressIndicator()
                    list.hasMore -> OutlinedButton(onClick = onMore) { Text(strings.loadMore) }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** One done card: title, board, who had it, who created it, the day it was finished, and `Wieder öffnen`. */
@Composable
private fun DoneEntry(card: CardDto, people: List<LaneDto>, onClick: () -> Unit, onReopen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val title = rememberMarkdown(card.title, markdownStyle(), titleLine = 0)
                Text(
                    title.text,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    inlineContent = markdownInlineContent(title.placeholders),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BoardBadge(card.board)
                    Text(
                        strings.doneEntry(
                            card.lastAssigneeName ?: strings.openLane,
                            creatorName(card, people),
                            doneDay(card, strings),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(onClick = onReopen) { Text(strings.reopen) }
        }
    }
}

/** The card's full text, rendered and read-only, with who created and who finished it. */
@Composable
private fun DoneCardDialog(card: CardDto, people: List<LaneDto>, onReopen: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(card.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BoardBadge(card.board)
                    Text(
                        card.lastAssigneeName ?: strings.openLane,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (card.rest.isNotEmpty()) {
                    val body = rememberMarkdown(card.rest, markdownStyle(interactiveLinks = true))
                    Text(body.text, inlineContent = markdownInlineContent(body.placeholders))
                }
                val dates = strings.dates
                Text(
                    "${strings.createdBy} ${creatorName(card, people)} ${strings.createdAt} " +
                        (localDateTime(card.createdAt, dates) ?: card.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                card.doneAt?.let { doneAt ->
                    val doneBy = card.doneBy?.let { username ->
                        people.firstOrNull { it.username == username }?.displayName ?: username
                    }.orEmpty()
                    Text(
                        "${strings.doneBy} $doneBy ${strings.createdAt} ${localDateTime(doneAt, dates) ?: doneAt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { Button(onClick = onReopen) { Text(strings.reopen) } },
        dismissButton = { TextButton(onClick = onClose) { Text(strings.close) } },
    )
}

private fun creatorName(card: CardDto, people: List<LaneDto>): String =
    card.createdByName ?: card.createdBy?.let { username ->
        people.firstOrNull { it.username == username }?.displayName ?: username
    }.orEmpty()

/** The day [card] was finished in the browser's time zone, the year only when it is not this year. */
private fun doneDay(card: CardDto, strings: Strings): String {
    val doneAt = card.doneAt ?: return ""
    val day = localStamp(doneAt)?.day ?: return doneAt
    return strings.dates.weekdayDate(day, withYear = day.year != localToday().year)
}
