package at.elitezettl.kanban.client.season

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.unit.toSize

/** How much later the board's fly-bys start than the header's. */
private const val BOARD_FLY_BY_OFFSET_MILLIS = 75_000L

/** The moment the still picture shows under reduced motion: bursts and fly-by-free scenery in view. */
private const val STILL_MILLIS = 4_200L

/**
 * Where the decoration may draw, in root coordinates, reported by the board's layout and read only while drawing,
 * so a scroll or resize redraws the decoration but never recomposes the board.
 */
@Stable
class DecorationLayout {
    var header by mutableStateOf(Rect.Zero)
    var headerFree by mutableStateOf(Rect.Zero)
    var board by mutableStateOf(Rect.Zero)
    var dialog by mutableStateOf(Rect.Zero)
    var dialogFree by mutableStateOf(Rect.Zero)
    var stage by mutableStateOf(Rect.Zero)
    var stageTop by mutableStateOf(0f)
    val lanes = mutableStateMapOf<Int, Rect>()
}

/**
 * The decoration of one season as the page shows it: the [scene] that draws it, the light or [dark] variant, the frame
 * [time] (milliseconds since the decoration appeared; frozen when [moving] is false) and the fly-by [scheduler].
 */
@Stable
class DecorationState(val season: Season, val dark: Boolean, private val clock: MutableLongState, val moving: Boolean) {
    val tint = seasonalTint(season, dark)
    val scene: Scene = sceneOf(season)
    val layout = DecorationLayout()
    val scheduler = FlyByScheduler(scene.flyByCount, start = 0L)

    /** The board's own fly-bys, a minute and a quarter behind the header's so the two rarely meet. */
    val boardScheduler = FlyByScheduler(scene.boardFlyByCount, start = BOARD_FLY_BY_OFFSET_MILLIS)

    /** Read inside draw lambdas only: a new frame then invalidates the decoration layers and nothing else. */
    val time: Long get() = clock.longValue

    internal val frame = Frame()
}

val LocalDecoration = staticCompositionLocalOf<DecorationState?> { null }

/**
 * The decoration for [season] (none for `null`) in the current theme. While it is shown and the browser does not ask
 * for reduced motion, a frame loop advances its time 30 times a second ([paceFrames]); without a season no loop runs.
 */
@Composable
fun rememberDecoration(season: Season?): DecorationState? {
    if (season == null) return null
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val reduced = remember { prefersReducedMotion() }
    val clock = remember(season) { mutableLongStateOf(if (reduced) STILL_MILLIS else 0L) }
    val state = remember(season, dark) { DecorationState(season, dark, clock, moving = !reduced) }
    if (!reduced) {
        LaunchedEffect(clock) {
            var start = -1L
            paceFrames(checkNotNull(coroutineContext[MonotonicFrameClock])) { now ->
                if (start < 0) start = now - clock.longValue
                clock.longValue = now - start
            }
        }
    }
    return state
}

/** The places the board offers the decoration; see `DecorationSlot`. */
enum class Slot {
    /** The board area, drawn behind the lanes: visible in the margins and gaps. */
    BOARD,

    /** Inside a lane, behind its cards, faint. */
    LANE_BACK,

    /** A lane's top padding, over the lane. */
    LANE_HEAD,

    /** A lane's bottom padding, over the lane. */
    LANE_BOTTOM,

    /** Behind the header's content: the free space between its texts and controls. */
    HEADER_BACK,

    /** Over the header: the garland in its bottom padding and the fly-bys. */
    HEADER_OVER,

    /** Behind the card dialog's content: its title band, tinted, with motifs beside the title. */
    DIALOG_BACK,

    /** Over the card dialog: the garland below the title, strands along the side padding, a strip at the bottom. */
    DIALOG_OVER,

    /** Over a card dialog button: the season's easter egg lying on it ([DecorationSlot]'s `lane` is the variant). */
    BUTTON_EGG,

    /** Over the whole board area, above lanes and cards: the board's fly-bys. */
    BOARD_OVER,

    /** The free space below the card dialog's fields (see [decorationStageTop]): a little animated tableau. */
    DIALOG_STAGE,
}

/**
 * An empty node that draws [slot] of the current decoration in its own layer, without pointer input, so clicks and
 * drags reach the board as without decoration. [edge] is the padding band the slot may fill (lane head and bottom);
 * [lane] the lane's index. Nothing at all is composed without a decoration.
 */
@Composable
fun DecorationSlot(slot: Slot, modifier: Modifier, edge: Dp = Dp.Hairline, lane: Int = 0) {
    val decoration = LocalDecoration.current ?: return
    Spacer(
        modifier
            .graphicsLayer()
            .then(
                when (slot) {
                    Slot.BOARD -> Modifier.onGloballyPositioned { decoration.layout.board = it.boundsInRoot() }
                    Slot.HEADER_BACK -> Modifier.onGloballyPositioned { decoration.layout.header = it.boundsInRoot() }
                    Slot.DIALOG_BACK -> Modifier.onGloballyPositioned { decoration.layout.dialog = it.boundsInRoot() }
                    Slot.DIALOG_STAGE -> Modifier.onGloballyPositioned { decoration.layout.stage = it.boundsInRoot() }
                    else -> Modifier
                },
            )
            .drawWithCache {
                // The cache block reads only size, density and the layout state the slot's drawers read, never the
                // frame time: the still picture is drawn again on a resize, a theme or layout change, not per frame
                val edgePx = edge.toPx()
                val sz = size.toIntSize()
                val cache = SlotCache(
                    renderPicture(sz.width, sz.height, this, layoutDirection) {
                        decoration.draw(this, slot, edgePx, lane, still = true, cache = null)
                    },
                )
                onDrawBehind {
                    cache.still?.let { drawImage(it) }
                    decoration.draw(this, slot, edgePx, lane, still = false, cache = cache)
                }
            },
    )
}

/** Reports the free space beside the card dialog's title for [Slot.DIALOG_BACK]; see [decorationHeaderFree]. */
fun Modifier.decorationDialogFree(decoration: DecorationState?): Modifier =
    if (decoration == null) {
        this
    } else {
        onGloballyPositioned { decoration.layout.dialogFree = Rect(it.positionInRoot(), it.size.toSize()) }
    }

/** Marks where the card dialog's fields end; the stage uses the room between there and the column's bottom. */
fun Modifier.decorationStageTop(decoration: DecorationState?): Modifier =
    if (decoration == null) this else onGloballyPositioned { decoration.layout.stageTop = it.positionInRoot().y }

/** Reports the bounds of lane [index] for the gap motifs of [Slot.BOARD]. */
fun Modifier.decorationLane(decoration: DecorationState?, index: Int): Modifier =
    if (decoration == null) this else onGloballyPositioned { decoration.layout.lanes[index] = it.boundsInRoot() }

/**
 * Reports the header's free space for [Slot.HEADER_BACK]. Its node is a spacer without height, whose clipped bounds
 * would be empty, so position and width are taken unclipped.
 */
fun Modifier.decorationHeaderFree(decoration: DecorationState?): Modifier =
    if (decoration == null) {
        this
    } else {
        onGloballyPositioned { decoration.layout.headerFree = Rect(it.positionInRoot(), it.size.toSize()) }
    }

/**
 * The card dialog's side and bottom padding ([edge] wide) below its title band: the lane-head strand of the season
 * turned along the left and the right edge, and the lane-bottom strip along the bottom.
 */
private fun DrawScope.dialogEdges(scene: Scene, f: Frame, band: Float, edge: Float) {
    val w = size.width
    val h = size.height
    val length = h - band
    if (length <= 0f) return
    with(scene) {
        // Left edge: the strand's top edge lies on the dialog's left edge, running from the bottom up to the band
        withTransform({ translate(0f, h); rotate(-90f, Offset.Zero) }) {
            withLogicalSize(length, edge) { laneHead(f, 11, edge) }
        }
        withTransform({ translate(w, band); rotate(90f, Offset.Zero) }) {
            withLogicalSize(length, edge) { laneHead(f, 12, edge) }
        }
        laneBottom(f, 13, edge)
    }
}

/**
 * Draws [slot]: with [still] true the parts that do not move (drawn once into the slot's still picture; the time is
 * not read, so frames never invalidate it), otherwise the moving parts of the current frame, with [cache]
 * holding the slot's band pictures.
 */
private fun DecorationState.draw(scope: DrawScope, slot: Slot, edge: Float, lane: Int, still: Boolean, cache: SlotCache?) {
    val f = frame
    f.still = still
    f.slot = cache
    f.t = if (still) 0L else time
    f.dark = dark
    f.density = scope.density
    with(scene) {
        when (slot) {
            Slot.BOARD -> scope.board(f, layout)
            Slot.LANE_BACK -> scope.laneBack(f, lane)
            Slot.LANE_HEAD -> scope.laneHead(f, lane, edge)
            Slot.LANE_BOTTOM -> scope.laneBottom(f, lane, edge)
            Slot.HEADER_BACK -> {
                val free = layout.headerFree.translate(-layout.header.left, -layout.header.top)
                scope.headerBack(f, free)
            }
            Slot.DIALOG_BACK, Slot.DIALOG_OVER -> {
                val free = layout.dialogFree.translate(-layout.dialog.left, -layout.dialog.top)
                if (free.width <= 0f) return
                // The band from the top edge to a little below the title (the title row starts at [edge] and has
                // the free space in its middle); everything stays inside it, the motifs right of the title
                val band = (free.center.y * 2f - edge * 0.75f).coerceIn(0f, scope.size.height)
                if (slot == Slot.DIALOG_BACK) {
                    // Faint ambient motion over the rest of the dialog, behind the text field and the fields
                    scope.clipRect(top = band) { scene.run { laneBack(f, 7) } }
                } else {
                    scope.dialogEdges(scene, f, band, edge)
                }
                scope.inset(0f, 0f, 0f, scope.size.height - band) {
                    if (slot == Slot.DIALOG_BACK) {
                        if (still) drawRect(tint.header)
                        clipRect(left = free.left) { scene.run { headerBack(f, free) } }
                    } else {
                        clipRect(bottom = size.height + edge * 0.25f) { scene.run { headerOver(f) } }
                    }
                }
            }
            Slot.BUTTON_EGG -> scene.run { scope.buttonEgg(f, lane) }
            Slot.DIALOG_STAGE -> {
                // Only in the free room below the fields, at most 170 dp high; nothing when less than 64 dp are left
                val free = layout.stage.bottom - layout.stageTop
                val height = minOf(free - 8f * f.density, 170f * f.density)
                if (height >= 64f * f.density) {
                    scope.inset(0f, scope.size.height - height, 0f, 0f) { scene.run { dialogStage(f) } }
                }
            }
            Slot.BOARD_OVER -> if (moving && !still) {
                boardScheduler.update(f.t)
                if (boardScheduler.active) scene.run { scope.boardFlyBy(f, boardScheduler.index, boardScheduler.progress) }
            }
            Slot.HEADER_OVER -> {
                scope.headerOver(f)
                if (moving && !still) {
                    scheduler.update(f.t)
                    if (scheduler.active) scope.flyBy(f, scheduler.index, scheduler.progress)
                }
            }
        }
    }
}
