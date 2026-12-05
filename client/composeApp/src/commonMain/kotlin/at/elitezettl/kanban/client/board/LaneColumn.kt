package at.elitezettl.kanban.client.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.cards.DragState
import at.elitezettl.kanban.client.cards.DropTarget
import at.elitezettl.kanban.client.cards.LaneKey
import at.elitezettl.kanban.client.cards.cardDrag
import at.elitezettl.kanban.client.season.DecorationSlot
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.Slot
import at.elitezettl.kanban.client.season.decorationLane
import at.elitezettl.kanban.client.season.seasonalLane
import at.elitezettl.kanban.client.theme.LaneColor
import at.elitezettl.kanban.client.theme.laneColor
import at.elitezettl.kanban.client.theme.laneTitle

/**
 * One lane in its person's colour: name and number of open cards, then the cards in server order, scrolling on its
 * own when they do not fit, with a scrollbar in the lane's right gutter on a device with a mouse. While a card is dragged over the lane, a placeholder shows the slot it would land in.
 * [narrow] (an empty `Offen` next to person lanes) leaves out the empty-lane hint. [focus] (the open board has cards of
 * its own) greys the cards of other boards. [index] is the lane's place on the board, for the seasonal decoration.
 * [style] says what the cards show besides their content; [headerMenu] adds a control at the end of the header (the
 * personal board's lane menu).
 */
@Composable
fun LaneColumn(
    lane: LaneDto,
    drag: DragState,
    onOpen: (CardDto) -> Unit,
    onDrop: (CardDto, DropTarget) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    emptyHint: String = strings.emptyLane,
    narrow: Boolean = false,
    focus: Boolean = false,
    index: Int = 0,
    style: CardStyle = CardStyle.TEAM,
    headerMenu: (@Composable () -> Unit)? = null,
) {
    val color = laneColor(lane.colorIndex)
    val key = LaneKey(lane.username)
    DisposableEffect(key) { onDispose { drag.forgetLane(key) } }
    val decoration = LocalDecoration.current
    DisposableEffect(decoration, index) { onDispose { decoration?.layout?.lanes?.remove(index) } }
    val dragged = drag.card
    val target = drag.target
    val placeholderIndex = (target as? DropTarget.Lane)
        ?.takeIf { it.assignee == lane.username && dragged != null && !drag.isNoOp(dragged, it) }
        ?.index
    Box(
        modifier
            .background(
                seasonalLane(color?.container ?: MaterialTheme.colorScheme.surfaceContainer, decoration),
                RoundedCornerShape(14.dp),
            )
            .onGloballyPositioned { drag.laneBounds(key, it.boundsInRoot()) }
            .decorationLane(decoration, index),
    ) {
        DecorationSlot(Slot.LANE_BACK, Modifier.matchParentSize(), lane = index)
        Column(
            Modifier.fillMaxSize().padding(LANE_PADDING),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showHeader) LaneHeader(lane, headerMenu)
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (lane.cards.isEmpty() && placeholderIndex == null && !narrow) {
                        Text(
                            emptyHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    var others = 0
                    lane.cards.forEach { card ->
                        val isDragged = card.id == dragged?.id
                        if (!isDragged) {
                            if (others == placeholderIndex) Placeholder()
                            others++
                        }
                        PlacedCard(card, color, focus, style, key, drag, isDragged, onOpen, onDrop)
                    }
                    if (placeholderIndex != null && placeholderIndex >= others) Placeholder()
                }
                // In the middle of the lane's right padding, so it never covers a card
                VerticalScrollbarFor(
                    scroll,
                    Modifier.align(Alignment.TopEnd).fillMaxHeight().offset(x = (LANE_PADDING + SCROLLBAR_THICKNESS) / 2),
                )
            }
        }
        // In the lane's top and bottom padding, over the lane but never over a card or the heading
        DecorationSlot(Slot.LANE_HEAD, Modifier.matchParentSize(), edge = LANE_PADDING, lane = index)
        DecorationSlot(Slot.LANE_BOTTOM, Modifier.matchParentSize(), edge = LANE_PADDING, lane = index)
    }
}

private val LANE_PADDING = 10.dp
private val HEADER_PADDING = 4.dp
private val HEADER_GAP = 8.dp
private val BADGE_PADDING = 12.dp

/**
 * What the cards of a lane show besides their content: the board badge on every card ([boardBadges]) and the personal
 * lane label ([personalLabels]).
 */
data class CardStyle(val boardBadges: Boolean, val personalLabels: Boolean) {
    companion object {
        /** The team board: badges only on cards of other boards, personal lane labels shown. */
        val TEAM = CardStyle(boardBadges = false, personalLabels = true)

        /** The personal board: every card with its board, no personal lane label (the lane says it already). */
        val PERSONAL = CardStyle(boardBadges = true, personalLabels = false)
    }
}

/** Name and open-card count, in the lane's colour; neutral for `Offen`. [menu] follows the count. */
@Composable
internal fun LaneHeader(lane: LaneDto, menu: (@Composable () -> Unit)? = null) {
    val color = laneColor(lane.colorIndex)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = HEADER_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            strings.laneName(lane),
            style = MaterialTheme.typography.laneTitle,
            color = color?.accent ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(HEADER_GAP))
        Surface(
            shape = RoundedCornerShape(50),
            color = color?.accent ?: MaterialTheme.colorScheme.secondaryContainer,
            contentColor = color?.onAccent ?: MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Text(
                lane.openCardCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = BADGE_PADDING, vertical = 2.dp),
            )
        }
        menu?.invoke()
    }
}

/**
 * Width of a lane that shows only [lane]'s header with a two-digit count, measured in the current type, for an
 * empty `Offen` next to person lanes. [lanePadding] is the lane's own inner padding.
 */
@Composable
internal fun narrowLaneWidth(lane: LaneDto, lanePadding: Dp = LANE_PADDING): Dp {
    val measurer = rememberTextMeasurer()
    val type = MaterialTheme.typography
    val title = measurer.measure(strings.laneName(lane), type.laneTitle, maxLines = 1).size.width
    val count = measurer.measure("00", type.labelLarge, maxLines = 1).size.width
    val text = with(LocalDensity.current) { (title + count).toDp() }
    return text + lanePadding * 2 + HEADER_PADDING * 2 + HEADER_GAP + BADGE_PADDING * 2 + 4.dp
}

@Composable
private fun PlacedCard(
    card: CardDto,
    color: LaneColor?,
    focus: Boolean,
    style: CardStyle,
    lane: LaneKey,
    drag: DragState,
    isDragged: Boolean,
    onOpen: (CardDto) -> Unit,
    onDrop: (CardDto, DropTarget) -> Unit,
) {
    val holder = remember { CoordinatesHolder() }
    DisposableEffect(card.id) { onDispose { drag.forgetCard(card.id) } }
    CardTile(
        card = card,
        onClick = { onOpen(card) },
        laneColor = color,
        focus = focus,
        boardBadge = style.boardBadges,
        personalLabel = style.personalLabels,
        modifier = Modifier
            .onGloballyPositioned {
                holder.coordinates = it
                // Unclipped bounds: cards scrolled out of sight still count for the drop index
                drag.cardBounds(card.id, lane, Rect(it.positionInRoot(), it.size.toSize()))
            }
            .cardDrag(card, drag, { holder.coordinates }, onDrop)
            .alpha(if (isDragged) 0.35f else 1f),
    )
}

private class CoordinatesHolder {
    var coordinates: LayoutCoordinates? = null
}

@Composable
private fun Placeholder() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
    )
}
