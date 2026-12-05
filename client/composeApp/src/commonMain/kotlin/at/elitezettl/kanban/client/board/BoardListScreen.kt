package at.elitezettl.kanban.client.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.api.BoardSummaryDto
import at.elitezettl.kanban.client.boardPath
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.theme.Icons
import at.elitezettl.kanban.client.theme.TeamLanesLogo
import kotlinx.coroutines.launch

/** Fixed height of one entry of the board list, so the rows that fit can be computed from the height. */
private val ENTRY_HEIGHT = 52.dp

/** Gap between entries and between columns. */
private val ENTRY_GAP = 8.dp

/** Width of one column of the board list; more columns are used only when they fit the window at this width. */
internal val BOARD_COLUMN_WIDTH = 280.dp

/** Width of the content (header and list) while the list has one column. */
private val SINGLE_COLUMN_WIDTH = 560.dp

private val PAGE_PADDING = 24.dp

private val LOGO_SIZE = 64.dp

/**
 * The start page's backdrop: two soft glows of the theme's primary colour (top left, bottom right) over the surface,
 * plus faint vertical lanes, so the page echoes the board without competing with the list.
 */
@Composable
private fun Modifier.startPageBackground(): Modifier {
    val glow = MaterialTheme.colorScheme.primary
    val lane = MaterialTheme.colorScheme.onSurface
    return drawBehind {
        val laneWidth = 120.dp.toPx()
        var x = laneWidth / 2
        while (x < size.width) {
            drawRect(lane.copy(alpha = 0.025f), Offset(x, 0f), Size(laneWidth / 2, size.height))
            x += laneWidth
        }
        drawRect(
            Brush.radialGradient(
                listOf(glow.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.15f, 0f),
                radius = maxOf(size.width, size.height) * 0.7f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(glow.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(size.width, size.height),
                radius = maxOf(size.width, size.height) * 0.6f,
            ),
        )
    }
}

/** How the board list is split: [columns] columns of up to [rows] entries, filled top to bottom. */
internal data class BoardListLayout(val columns: Int, val rows: Int)

/**
 * The column layout of [count] entries when [rowsThatFit] entries fit the visible height and at most [maxColumns]
 * columns fit the width: one column while everything fits, otherwise as many columns as needed, each holding
 * [rowsThatFit] entries (the last one the rest). When the width caps the columns, they grow taller than the visible
 * height and the list scrolls.
 */
internal fun boardListLayout(count: Int, rowsThatFit: Int, maxColumns: Int): BoardListLayout {
    val rowsFit = rowsThatFit.coerceAtLeast(1)
    val needed = (count + rowsFit - 1) / rowsFit
    val columns = needed.coerceIn(1, maxColumns.coerceAtLeast(1))
    val rows = maxOf(rowsFit, (count + columns - 1) / columns)
    return BoardListLayout(columns, rows)
}

/** Entries of fixed [entry] height with [gap] between them that fit into [height]. */
internal fun rowsThatFit(height: Dp, entry: Dp = ENTRY_HEIGHT, gap: Dp = ENTRY_GAP): Int =
    ((height + gap) / (entry + gap)).toInt().coerceAtLeast(1)

/** Columns of [column] width with [gap] between them that fit into [width]; one on the phone layout. */
internal fun columnsThatFit(width: Dp, column: Dp = BOARD_COLUMN_WIDTH, gap: Dp = ENTRY_GAP): Int =
    if (width < PHONE_WIDTH) 1 else ((width + gap) / (column + gap)).toInt().coerceAtLeast(1)

/**
 * The start address `/`: the TeamLanes logo, title and tagline over a soft backdrop, a field `Board öffnen` that opens the board typed in (lowercased) on `Enter` or its button,
 * then every stored board, each with its count; a click opens one. A board without open cards is drawn muted, and a
 * deletable one has a delete button at its end that deletes it at once, without asking, and reloads the list. The boards stand in columns filled top to
 * bottom (see [boardListLayout]), measured from the space below the field, so the list reflows when the window
 * changes. A board with cards of the caller is highlighted and shows how many are theirs; a protected board carries a
 * lock and its role. For a caller with client roles `Neues Board …` next to the field creates a board, protected by
 * one of them if chosen. The list is loaded each time the screen is shown. [onOpen] moves to the address of a board.
 */
@Composable
fun BoardListScreen(store: BoardStore, onOpen: (String) -> Unit) {
    val boards by store.boards.collectAsState()
    val me by store.me.collectAsState()
    LaunchedEffect(store) { store.loadBoards() }
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val boardRoles = me?.boardRoles.orEmpty()
    val openTyped = { if (typed.isNotBlank()) onOpen(boardPath(typed)) }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().startPageBackground().padding(PAGE_PADDING)) {
            // The header's height does not depend on its width, so the list's height is known before laying it out
            val density = LocalDensity.current
            var headerHeight by remember { mutableStateOf(0.dp) }
            val list = boards
            val layout = boardListLayout(list?.size ?: 0, rowsThatFit(maxHeight - headerHeight), columnsThatFit(maxWidth))
            // Header and list share one width: the single column's, or as wide as the columns need
            val contentWidth = if (layout.columns == 1) SINGLE_COLUMN_WIDTH
            else BOARD_COLUMN_WIDTH * layout.columns + ENTRY_GAP * (layout.columns - 1)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = contentWidth).fillMaxWidth().padding(bottom = 16.dp)
                        .onSizeChanged { headerHeight = with(density) { it.height.toDp() } + 16.dp },
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        Modifier.padding(top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        TeamLanesLogo(LOGO_SIZE)
                        Column {
                            Text(
                                strings.boardTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                strings.appTagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it.lowercase() },
                            label = { Text(strings.openBoard) },
                            placeholder = { Text(strings.openBoardHint) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { openTyped() }, onDone = { openTyped() }),
                            modifier = Modifier.weight(1f).onPreviewKeyEvent {
                                val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                                if (enter && it.type == KeyEventType.KeyDown) openTyped()
                                enter
                            },
                        )
                        Button(onClick = openTyped, enabled = typed.isNotBlank()) { Text(strings.open) }
                        if (boardRoles.isNotEmpty()) {
                            OutlinedButton(onClick = { creating = true }) { Text(strings.newBoard, maxLines = 1) }
                        }
                    }
                    Text(
                        strings.boardListTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(Modifier.widthIn(max = contentWidth).fillMaxWidth()) {
                    when {
                        list == null ->
                            Text(strings.boardListLoading, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        list.isEmpty() ->
                            Text(strings.boardListEmpty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(ENTRY_GAP)) {
                            val columns = list.chunked(layout.rows)
                            columns.forEach { column ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ENTRY_GAP)) {
                                    column.forEach { board ->
                                        BoardEntry(
                                            board,
                                            onClick = { onOpen("/" + board.name) },
                                            onDelete = { scope.launch { store.deleteBoard(board.name) } },
                                        )
                                    }
                                }
                            }
                            // Keeps the columns equally wide when the last ones stay empty
                            repeat(layout.columns - columns.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        NewBoardDialog(store, boardRoles, onOpen = onOpen, onClose = { creating = false })
    }
}

@Composable
private fun BoardEntry(board: BoardSummaryDto, onClick: () -> Unit, onDelete: () -> Unit) {
    val mine = board.myOpenCardCount > 0
    val empty = board.openCardCount == 0
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val base = if (empty) colors.surfaceContainerLow else colors.surfaceContainerHigh
    val content = if (empty) colors.onSurfaceVariant else colors.onSurface
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (mine) accent.copy(alpha = 0.14f).compositeOver(base) else base,
        contentColor = content,
        border = if (mine) BorderStroke(2.dp, accent) else null,
        modifier = Modifier.fillMaxWidth().height(ENTRY_HEIGHT).clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = if (board.deletable) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(board.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
            board.role?.let { RoleMark(it, Modifier.widthIn(max = 120.dp)) }
            if (mine) {
                Text(strings.mineOnBoard(board.myOpenCardCount), style = MaterialTheme.typography.labelLarge,
                    color = accent)
            }
            Text(board.openCardCount.toString(), style = MaterialTheme.typography.labelLarge)
            if (board.deletable) DeleteBoardButton(onDelete)
        }
    }
}

/** The delete button of an empty board, with `Board löschen` as tooltip and screen reader name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteBoardButton(onClick: () -> Unit) {
    val label = strings.deleteBoard
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            Icon(Icons.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
