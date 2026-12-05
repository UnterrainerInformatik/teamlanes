package at.elitezettl.kanban.client.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.localDayMonth
import at.elitezettl.kanban.client.markdown.MarkdownStyle
import at.elitezettl.kanban.client.markdown.RenderedMarkdown
import at.elitezettl.kanban.client.markdown.codeBlockLines
import at.elitezettl.kanban.client.markdown.markdownInlineContent
import at.elitezettl.kanban.client.markdown.markdownStyle
import at.elitezettl.kanban.client.markdown.rememberMarkdown
import at.elitezettl.kanban.client.markdown.renderMarkdown
import at.elitezettl.kanban.client.theme.Icons
import at.elitezettl.kanban.client.theme.LaneColor
import at.elitezettl.kanban.client.theme.LocalBoardColors
import at.elitezettl.kanban.client.theme.cardText
import at.elitezettl.kanban.client.theme.cardTitle
import kotlin.math.sqrt

/**
 * One card, compact: title (up to two lines), the rest of the text (up to three lines), both rendered as Markdown
 * without clickable links or checkboxes, then one line with creator and creation date on the left and the days until
 * due at the right end (overdue in the warning colour; the name is shortened first), with a checklist bar and count
 * between them, taking the free width, when the text has checklist items (see [ChecklistProgress]). An overdue card gets a warning
 * border and background and a clock icon before the due part, so the marking does not rely on colour alone; a card
 * past its due date is hatched as well. A high card has a border 2 dp wider and, unless overdue, a background tinted in
 * the lane colour (in `Offen` a neutral tint). A parked card has a thin dashed border instead of the solid one, a
 * normal card's background, no overdue marking and no due part. Without [onClick] (the kiosk) the card has no click, hover or press
 * effect. [compact] shows title and text together in at most two lines and no details line; it keeps border,
 * background, hatching and clock icon.
 * [laneColor] draws the frame in the colour of the card's lane; the overdue border replaces it. An unread card shows a
 * small dot in the primary colour at its top right corner, in the padding beside the title, unless [showUnread] is
 * off (the kiosk). A card of another board shows its board's name as a small badge beside the title and, while the
 * open board has cards of its own ([focus]), is greyed (see [isGreyed]). [boardBadge] shows the board badge on every
 * card (the personal board). A card the assignee keeps in a personal lane shows that lane's name as a small, muted,
 * outlined label at the end of the details line (in compact form after the title) unless [personalLabel] is off.
 */
@Composable
fun CardTile(
    card: CardDto,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    laneColor: LaneColor? = null,
    showUnread: Boolean = true,
    focus: Boolean = false,
    boardBadge: Boolean = false,
    personalLabel: Boolean = true,
) {
    val colors = LocalBoardColors.current
    val style = TileStyle(boardBadge, personalLabel)
    val overdue = !card.isParked && (card.dueInDays ?: 0) < 0
    val shape = RoundedCornerShape(CARD_CORNER)
    val dashed = if (card.isParked) {
        Modifier.dashedBorder(laneColor?.accent ?: MaterialTheme.colorScheme.outline)
    } else {
        Modifier
    }
    val greyed = if (isGreyed(card, focus)) Modifier.greyed(greyScrim()) else Modifier
    Surface(
        modifier = modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(dashed)
            .then(greyed),
        shape = shape,
        color = when {
            overdue -> colors.hatchBackground
            card.marksOverdue -> colors.overdueContainer
            card.isHigh -> laneColor?.highContainer ?: colors.highContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = cardBorder(card, laneColor),
        shadowElevation = 1.dp,
    ) {
        Box {
            // The hatching is drawn behind the content, inside the card's shape; the Box does not pass on the card's
            // width, so the content takes it itself
            val hatching = Modifier.fillMaxWidth().then(if (overdue) Modifier.hatched(colors.overdueContainer) else Modifier)
            if (compact) CompactContent(card, hatching, style) else FullContent(card, hatching, style)
            if (showUnread && card.unread) UnreadDot(Modifier.align(Alignment.TopEnd))
        }
    }
}

/** What a card shows besides its content: the board badge on every card, and the personal lane label. */
private data class TileStyle(val boardBadge: Boolean, val personalLabel: Boolean)

/** A card of another board carries that board's name as a badge, and every card on the personal board ([always]). */
internal fun showsBoardBadge(card: CardDto, always: Boolean = false): Boolean = always || card.foreign

/** The personal lane label of [card], `null` when it has none or labels are off ([shown]). */
internal fun personalLabel(card: CardDto, shown: Boolean = true): String? =
    card.personalLane?.takeIf { shown && it.isNotBlank() }

/** The name of the assignee's personal lane: small, muted and outlined, so it differs from the filled board badge. */
@Composable
private fun PersonalLaneLabel(name: String, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val label = "${strings.personalLaneLabel}: $name"
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        contentColor = muted,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .widthIn(max = PERSONAL_LABEL_MAX_WIDTH)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

private val PERSONAL_LABEL_MAX_WIDTH = 120.dp

/**
 * A card of another board is greyed while the open board has cards of its own ([focus]); on a board without cards
 * (a personal view such as `/georg`) every card is drawn normally.
 */
internal fun isGreyed(card: CardDto, focus: Boolean): Boolean = card.foreign && focus

/**
 * The veil over a greyed card: the card surface blended about halfway towards white in the light theme and towards
 * black in the dark theme, so the lane colour stays recognisable and the text gets weaker.
 */
@Composable
private fun greyScrim(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.55f)

/** Draws [scrim] over the whole card, border included, inside its rounded shape. */
private fun Modifier.greyed(scrim: Color): Modifier = drawWithContent {
    drawContent()
    val corner = CARD_CORNER.toPx()
    drawRoundRect(color = scrim, cornerRadius = CornerRadius(corner, corner))
}

/** The name of a card's board, small, beside the title. */
@Composable
internal fun BoardBadge(board: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            board,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** 8 dp, 4 dp from the edge, inside the content's side padding (14 dp, compact 12 dp), so it never covers text. */
@Composable
private fun UnreadDot(modifier: Modifier) {
    val label = strings.unread
    Box(
        modifier
            .padding(top = 6.dp, end = 4.dp)
            .size(UNREAD_DOT_SIZE)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .clearAndSetSemantics { contentDescription = label },
    )
}

private val UNREAD_DOT_SIZE = 8.dp

/** Title, up to three lines of text and the details line. */
@Composable
private fun FullContent(card: CardDto, hatching: Modifier, style: TileStyle) {
    val type = MaterialTheme.typography
    Column(
        hatching.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val markdown = boardMarkdownStyle()
        val title = rememberMarkdown(card.title, markdown, titleLine = 0)
        Row(verticalAlignment = Alignment.Top) {
            Text(
                title.text,
                style = type.cardTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                inlineContent = markdownInlineContent(title.placeholders),
                modifier = Modifier.weight(1f),
            )
            if (showsBoardBadge(card, style.boardBadge)) {
                Spacer(Modifier.width(6.dp))
                BoardBadge(card.board)
            }
        }
        val rest = card.rest
        if (rest.isNotEmpty()) {
            val details = remember(rest, markdown) { renderClipped(rest, 3, markdown) }
            ClippedText(
                details.text,
                maxLines = 3,
                style = type.cardText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                inlineContent = markdownInlineContent(details.placeholders),
            )
        }
        CardFooter(card, personalLabel(card, style.personalLabel))
    }
}

/**
 * Creator and creation date on the left, then the checklist bar and count when the card has checklist items; the days
 * until due at the right end, with the clock icon before them while the card is overdue. The bar takes the width left
 * between date and due part (see [FooterStart]). Date, checklist count and due part are never cut.
 */
@Composable
private fun CardFooter(card: CardDto, label: String?) {
    val colors = LocalBoardColors.current
    val type = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FooterStart(card, Modifier.weight(1f))
        label?.let { PersonalLaneLabel(it, Modifier.padding(start = 8.dp)) }
        if (card.marksOverdue) {
            Icon(
                Icons.Clock,
                contentDescription = strings.overdue,
                tint = colors.overdue,
                modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(18.dp),
            )
        }
        dueLabel(card, strings)?.let { label ->
            val overdue = (card.dueInDays ?: 0) < 0
            Text(
                label,
                style = type.labelMedium,
                color = if (overdue) colors.overdue else muted,
                fontWeight = if (overdue) FontWeight.Bold else null,
                maxLines = 1,
                softWrap = false,
                modifier = if (card.marksOverdue) Modifier else Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Name, ` · TT.MM.` and, with checklist items, [ChecklistProgress], in the given width. The progress group gets its
 * minimum width first; the name gets what is left after that, shortened with `…` when it does not fit, and the bar
 * then grows into the remaining width. So the bar shrinks to [CHECKLIST_BAR_MIN_WIDTH] before the name is shortened.
 * Only when even date, minimum bar and count do not fit (a lane far narrower than a phone) the bar gets narrower than
 * its minimum; nothing is ever drawn past the given width, so the due part is never covered.
 */
@Composable
private fun FooterStart(card: CardDto, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        modifier = modifier.clipToBounds(),
        content = {
            Text(
                card.createdByName ?: card.createdBy.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                " · " + (localDayMonth(card.createdAt, strings.dates) ?: ""),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                maxLines = 1,
                softWrap = false,
            )
            if (card.checklistTotal > 0) {
                ChecklistProgress(card.checklistDone, card.checklistTotal)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val date = measurables[1].measure(loose.copy(maxWidth = Constraints.Infinity))
        val progress = measurables.getOrNull(2)
        val progressMin = progress?.minIntrinsicWidth(Constraints.Infinity) ?: 0
        val nameMax = (constraints.maxWidth - date.width - progressMin).coerceAtLeast(0)
        val name = measurables[0].measure(loose.copy(maxWidth = nameMax))
        // Never wider than what is left: below the minimum the bar gives way first, the count stays.
        val progressWidth = (constraints.maxWidth - name.width - date.width).coerceAtLeast(0)
        val bar = progress?.measure(loose.copy(minWidth = progressWidth, maxWidth = progressWidth))
        val placeables = listOfNotNull(name, date, bar)
        val height = placeables.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            var x = 0
            placeables.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width
            }
        }
    }
}

/**
 * A rounded bar filled with the share [done] of [total], blue on a grey track and all green once every item is
 * ticked, then `done/total`. The bar takes the width the group is given, at least [CHECKLIST_BAR_MIN_WIDTH]. A screen
 * reader reads the group once as `2 von 5 erledigt`.
 */
@Composable
private fun ChecklistProgress(done: Int, total: Int) {
    val colors = LocalBoardColors.current
    val complete = done >= total
    val label = strings.checklist(done, total)
    Row(
        Modifier.padding(start = 8.dp).clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(50)
        Box(
            Modifier.weight(1f).widthIn(min = CHECKLIST_BAR_MIN_WIDTH).height(CHECKLIST_BAR_HEIGHT)
                .background(MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            if (done > 0) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(done.coerceAtMost(total).toFloat() / total)
                        .background(if (complete) colors.checklistDone else colors.checklistProgress, shape),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(
            "$done/$total",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val CHECKLIST_BAR_MIN_WIDTH = 36.dp
private val CHECKLIST_BAR_HEIGHT = 6.dp

/** The due part at the right end of the footer; `null` for a parked card, which has no due date. */
internal fun dueLabel(card: CardDto, strings: Strings): String? = if (card.isParked) null else card.dueInDays?.let(strings::due)

/** Overdue marking (warning border, background and clock icon); never on a parked card. */
internal val CardDto.marksOverdue: Boolean get() = overdue && !isParked

/**
 * Overdue: warning colour, 3 dp; otherwise the lane colour, 2 dp; in `Offen` none. A high card adds 2 dp, and in
 * `Offen` gets 2 dp in the outline colour. A parked card has no solid border (see [dashedBorder]).
 */
@Composable
private fun cardBorder(card: CardDto, laneColor: LaneColor?): BorderStroke? {
    val width = cardBorderWidth(card, inPersonLane = laneColor != null) ?: return null
    val color = when {
        card.marksOverdue -> LocalBoardColors.current.overdue
        laneColor != null -> laneColor.accent
        else -> MaterialTheme.colorScheme.outline
    }
    return BorderStroke(width, color)
}

/** What a high card adds to the border of the same normal card. */
private val HIGH_EXTRA_BORDER = 2.dp

/** Width of the card's solid border as described at [cardBorder], `null` for none (and for a parked card). */
internal fun cardBorderWidth(card: CardDto, inPersonLane: Boolean): Dp? {
    if (card.isParked) return null
    val extra = if (card.isHigh) HIGH_EXTRA_BORDER else 0.dp
    return when {
        card.marksOverdue -> 3.dp + extra
        inPersonLane -> 2.dp + extra
        card.isHigh -> HIGH_EXTRA_BORDER
        else -> null
    }
}

private val CARD_CORNER = 10.dp

/** Width of a parked card's dashed border. */
private val DASHED_BORDER = 1.5.dp

/** A dashed rounded frame in [color] drawn over the card, inside its bounds, so the layout does not change. */
private fun Modifier.dashedBorder(color: Color): Modifier = drawWithContent {
    drawContent()
    val width = DASHED_BORDER.toPx()
    val inset = width / 2
    val corner = CARD_CORNER.toPx() - inset
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** Diagonal stripes at 45° in [color] behind the content, about 6 dp wide with 6 dp gaps. */
private fun Modifier.hatched(color: Color): Modifier = drawBehind {
    val stripe = 6.dp.toPx()
    // Horizontal distance between stripes, so the gap across them is as wide as a stripe
    val step = 2 * stripe * sqrt(2f)
    var x = -size.height
    while (x < size.width + stripe) {
        drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = stripe)
        x += step
    }
}

/**
 * The first [maxLines] lines of [rest] (see [clipLines]), rendered. Code blocks are found in the whole of [rest], so a
 * block whose closing fence is cut off is still shown as code.
 */
internal fun renderClipped(rest: String, maxLines: Int, style: MarkdownStyle): RenderedMarkdown =
    renderMarkdown(clipLines(rest, maxLines), style, codeLines = codeBlockLines(rest.split('\n')))

/** Card texts on the board: links not clickable, headings no larger than the card title. */
@Composable
private fun boardMarkdownStyle(): MarkdownStyle {
    val type = MaterialTheme.typography
    return markdownStyle(maxHeadingScale = type.cardTitle.fontSize.value / type.cardText.fontSize.value)
}

@Composable
private fun CompactContent(card: CardDto, hatching: Modifier, style: TileStyle) {
    val colors = LocalBoardColors.current
    val type = MaterialTheme.typography
    val markdown = boardMarkdownStyle()
    val title = rememberMarkdown(card.title, markdown, titleLine = 0)
    // The title takes the first line, so one line of the details is left
    val rest = card.rest
    val details = remember(rest, markdown) { if (rest.isEmpty()) null else renderClipped(rest, 1, markdown) }
    val detailStyle = type.cardText.toSpanStyle().copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val titleStyle = type.cardTitle.toSpanStyle()
    val text = remember(title, details, titleStyle, detailStyle) {
        buildAnnotatedString {
            withStyle(titleStyle) { append(title.text) }
            if (details != null) {
                append("\n")
                withStyle(detailStyle) { append(details.text) }
            }
        }
    }
    val placeholders = title.placeholders + details?.placeholders.orEmpty()
    Row(hatching.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ClippedText(
            text,
            maxLines = 2,
            style = type.cardTitle,
            modifier = Modifier.weight(1f),
            inlineContent = markdownInlineContent(placeholders),
        )
        if (showsBoardBadge(card, style.boardBadge)) {
            Spacer(Modifier.width(6.dp))
            BoardBadge(card.board)
        }
        personalLabel(card, style.personalLabel)?.let {
            Spacer(Modifier.width(6.dp))
            PersonalLaneLabel(it)
        }
        if (card.marksOverdue) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Clock, contentDescription = strings.overdue, tint = colors.overdue, modifier = Modifier.size(18.dp))
        }
    }
}
