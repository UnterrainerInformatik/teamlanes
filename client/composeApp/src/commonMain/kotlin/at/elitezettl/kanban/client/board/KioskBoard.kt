package at.elitezettl.kanban.client.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.localTime
import at.elitezettl.kanban.client.season.DecorationSlot
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.SeasonOverride
import at.elitezettl.kanban.client.season.Slot
import at.elitezettl.kanban.client.season.decorationHeaderFree
import at.elitezettl.kanban.client.season.decorationLane
import at.elitezettl.kanban.client.season.effectiveSeason
import at.elitezettl.kanban.client.season.rememberDecoration
import at.elitezettl.kanban.client.season.seasonalLane
import at.elitezettl.kanban.client.theme.LaneColor
import at.elitezettl.kanban.client.theme.ThemeMode
import at.elitezettl.kanban.client.theme.dense
import at.elitezettl.kanban.client.theme.laneColor

/** From this number of lanes on, the kiosk uses the smaller type and spacing set. */
const val DENSE_LANE_COUNT = 6

/**
 * The board at the wall (`?kiosk=1`): read only, header with board name, overdue count and indicator only, every lane
 * side by side with equal width and no scrolling. Cards that do not fit a lane go compact, then end in `+N weitere`.
 * The seasonal decoration is drawn in slots that take no room, so it never changes how many cards fit.
 */
@Composable
fun KioskBoardScreen(
    store: BoardStore,
    seasonOverride: SeasonOverride = SeasonOverride.None,
    decorationOn: Boolean = true,
    onSelectDecoration: (Boolean) -> Unit = {},
    onSetKiosk: (Boolean) -> Unit = {},
) {
    val board by store.board.collectAsState()
    val outdated by store.outdated.collectAsState()
    val view by store.view.collectAsState()
    val decoration = rememberDecoration(effectiveSeason(seasonOverride, decorationOn, board?.season))
    CompositionLocalProvider(LocalDecoration provides decoration) {
    Surface(
        Modifier.fillMaxSize(),
        color = decoration?.tint?.background ?: MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxSize()) {
            SeasonalHeader(decoration) {
            Header(
                boardName = view?.board,
                access = board?.role?.let { AccessLock(it, onClick = null) },
                overdueCount = board?.overdueCardCount ?: 0,
                unreadCount = 0,
                outdatedSince = board?.generatedAt?.let { localTime(it, strings.dates) },
                outdated = outdated,
                name = null,
                themeMode = ThemeMode.SYSTEM,
                compact = false,
                kiosk = true,
                onNewCard = {},
                onOpenUnread = {},
                onSelectTheme = {},
                onSignOut = {},
                onOpenPage = {},
                onOpenBoardList = {},
                decorationOn = decorationOn,
                onSelectDecoration = onSelectDecoration,
                onSetKiosk = onSetKiosk,
                freeSpace = Modifier.decorationHeaderFree(decoration),
            )
            }
            val current = board
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(strings.loading) }
            } else if (current.lanes.size >= DENSE_LANE_COUNT) {
                MaterialTheme(MaterialTheme.colorScheme, MaterialTheme.shapes, MaterialTheme.typography.dense()) {
                    KioskLanes(current, Spacing.Dense)
                }
            } else {
                KioskLanes(current, Spacing.Normal)
            }
        }
    }
    }
}

private enum class Spacing(val board: Dp, val gap: Dp, val lane: Dp, val card: Dp) {
    Normal(16.dp, 12.dp, 10.dp, 10.dp),
    Dense(8.dp, 6.dp, 6.dp, 6.dp),
}

@Composable
private fun KioskLanes(board: BoardDto, spacing: Spacing) {
    val decoration = LocalDecoration.current
    Box(Modifier.fillMaxSize()) {
    DecorationSlot(Slot.BOARD, Modifier.matchParentSize())
    Row(
        Modifier.fillMaxSize().padding(spacing.board),
        horizontalArrangement = Arrangement.spacedBy(spacing.gap),
    ) {
        board.lanes.forEachIndexed { index, lane ->
            val color = laneColor(lane.colorIndex)
            val narrow = isNarrow(board, lane)
            DisposableEffect(decoration, index) { onDispose { decoration?.layout?.lanes?.remove(index) } }
            Box(
                Modifier
                    .then(if (narrow) Modifier.width(narrowLaneWidth(lane, spacing.lane)) else Modifier.weight(1f))
                    .fillMaxHeight()
                    .background(
                        seasonalLane(color?.container ?: MaterialTheme.colorScheme.surfaceContainer, decoration),
                        RoundedCornerShape(14.dp),
                    )
                    .decorationLane(decoration, index),
            ) {
            DecorationSlot(Slot.LANE_BACK, Modifier.matchParentSize(), lane = index)
            Column(
                Modifier.fillMaxSize().padding(spacing.lane),
                verticalArrangement = Arrangement.spacedBy(spacing.card),
            ) {
                LaneHeader(lane)
                if (lane.cards.isEmpty() && !narrow) {
                    Text(
                        emptyHint(board, lane, strings),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                } else if (lane.cards.isNotEmpty()) {
                    FittedCards(lane, color, board.focus, spacing.card, Modifier.fillMaxSize())
                }
            }
            DecorationSlot(Slot.LANE_HEAD, Modifier.matchParentSize(), edge = spacing.lane, lane = index)
            DecorationSlot(Slot.LANE_BOTTOM, Modifier.matchParentSize(), edge = spacing.lane, lane = index)
            }
        }
    }
    DecorationSlot(Slot.BOARD_OVER, Modifier.matchParentSize())
    }
}

private fun emptyHint(board: BoardDto, lane: LaneDto, strings: Strings): String =
    if (board.lanes.size == 1) strings.emptyBoard else strings.emptyLane

/** How a lane shows its cards: all [compact] or not, the first [shown] in server order, the rest as `+N weitere`. */
data class LaneFit(val compact: Boolean, val shown: Int)

/**
 * Decides how cards with the measured heights fit into [available] pixels with [gap] between them: all at normal
 * size, else all compact, else as many compact cards as fit above the `+N weitere` line. [compact] and [moreLine]
 * are only measured when needed.
 */
fun fitCards(available: Int, gap: Int, normal: List<Int>, compact: () -> List<Int>, moreLine: () -> Int): LaneFit {
    if (stackHeight(normal, gap) <= available) return LaneFit(compact = false, shown = normal.size)
    val small = compact()
    if (stackHeight(small, gap) <= available) return LaneFit(compact = true, shown = small.size)
    val more = moreLine()
    var used = 0
    var shown = 0
    for (height in small) {
        val next = used + (if (shown > 0) gap else 0) + height
        if (next + gap + more > available) break
        used = next
        shown++
    }
    return LaneFit(compact = true, shown = shown)
}

private fun stackHeight(heights: List<Int>, gap: Int): Int =
    if (heights.isEmpty()) 0 else heights.sum() + gap * (heights.size - 1)

/** The lane's cards measured against its height; measured again only when cards or size change, not per frame. */
@Composable
private fun FittedCards(lane: LaneDto, color: LaneColor?, focus: Boolean, gap: Dp, modifier: Modifier) {
    val cards = lane.cards
    SubcomposeLayout(modifier) { constraints ->
        val width = Constraints.fixedWidth(constraints.maxWidth)
        val gapPx = gap.roundToPx()
        val normal = subcompose(FitSlot.Normal) {
            cards.forEach { CardTile(it, onClick = null, laneColor = color, showUnread = false, focus = focus) }
        }.map { it.measure(width) }
        var compact = emptyList<Placeable>()
        val fit = fitCards(
            available = constraints.maxHeight,
            gap = gapPx,
            normal = normal.map { it.height },
            compact = {
                compact = subcompose(FitSlot.Compact) {
                    cards.forEach {
                        CardTile(it, onClick = null, compact = true, laneColor = color, showUnread = false, focus = focus)
                    }
                }
                    .map { it.measure(width) }
                compact.map { it.height }
            },
            // One line whatever the number, so the height of the final line is known before N is
            moreLine = { subcompose(FitSlot.MoreProbe) { MoreLine(cards.size) }.single().measure(width).height },
        )
        val placed = (if (fit.compact) compact else normal).take(fit.shown)
        val more = if (fit.shown < cards.size) {
            subcompose(FitSlot.More) { MoreLine(cards.size - fit.shown) }.single().measure(width)
        } else {
            null
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = 0
            placed.forEach {
                it.place(0, y)
                y += it.height + gapPx
            }
            more?.place(0, y)
        }
    }
}

private enum class FitSlot { Normal, Compact, MoreProbe, More }

@Composable
private fun MoreLine(count: Int) {
    Text(
        strings.moreCards(count),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}
