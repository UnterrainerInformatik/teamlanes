package at.elitezettl.kanban.client.season

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a scene's drawers read each frame; one per decoration, refilled before every draw, so frames allocate none.
 * A slot is drawn in two passes: once with [still] true into its cached still picture (everything that does not
 * move), then every frame with [still] false for the moving parts on top.
 */
class Frame(
    /** The decoration's sprites; phase frames share their parent's. */
    val sprites: SpriteCache = SpriteCache(),
) {
    /** Milliseconds since the decoration appeared. */
    var t = 0L
    var dark = false
    var density = 1f

    /** True while the still pass draws the slot's still picture; the time is then 0 and must not matter. */
    var still = false

    /** The cached pictures of the slot being drawn; `null` inside a sprite or band picture. */
    var slot: SlotCache? = null

    private var phase: Frame? = null

    /** Seconds, for the motion formulas. */
    val s: Float get() = t / 1000f

    /**
     * A frame standing for [phase] of a motion with [period] seconds shifted by [offset] (see [phaseAt]): the time in
     * the middle of that phase, for drawing a sprite or band picture. Reused; valid until the next call.
     */
    fun phaseFrame(phase: Int, period: Float, offset: Float): Frame {
        val at = this.phase ?: Frame(sprites).also { this.phase = it }
        at.t = if (period <= 0f) 0L else (((phase + 0.5f) * period / PHASES - offset) * 1000f).toLong()
        at.dark = dark
        at.density = density
        return at
    }
}

/**
 * The decoration of one season: a drawer per [Slot]. Every drawer is a pure function of the frame time and the slot's
 * size: particle positions come from seeded pseudo-random start values, so there is no per-particle state. Motifs are
 * drawn in a 100 × 100 unit box around their centre (see [motif] and [sprite]). Each drawer runs in two passes (see
 * [Frame.still]): what does not move is drawn in the still pass only, what moves in the frame pass only.
 */
abstract class Scene {
    /** How many different fly-bys the scene has; they are taken in turn. */
    abstract val flyByCount: Int

    open fun DrawScope.board(f: Frame, layout: DecorationLayout) {}

    open fun DrawScope.laneBack(f: Frame, lane: Int) {}

    open fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {}

    open fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {}

    /** [free] is the header's free space in the header's own coordinates. */
    open fun DrawScope.headerBack(f: Frame, free: Rect) {}

    open fun DrawScope.headerOver(f: Frame) {}

    /** Fly-by [index] at [progress] (0 to 1) along the header band. */
    open fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {}

    /** A list bullet in the card dialog's text, centred in the draw area; drawn still. */
    open fun DrawScope.bullet() {}

    /**
     * The easter egg lying on a card dialog button: drawn upwards from the draw area's top edge; [variant] 0 for the
     * main button (Close / Create), 1 for Delete.
     */
    open fun DrawScope.buttonEgg(f: Frame, variant: Int) {}

    /** How many fly-bys cross the board itself; taken in turn like the header's. */
    open val boardFlyByCount: Int get() = 1

    /** Board fly-by [index] at [progress] across the whole board area, over lanes and cards. */
    open fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {}

    /** A little animated tableau below the card dialog's fields, standing on the draw area's bottom edge. */
    open fun DrawScope.dialogStage(f: Frame) {}
}

/**
 * A board fly-by's position at [progress]: from the lower left to the upper right across the whole board on a gentle
 * arc; [block] gets x, y and the motif size (about a sixth of the board's height, at most 170 dp).
 */
inline fun DrawScope.boardAcross(f: Frame, progress: Float, block: (Float, Float, Float) -> Unit) {
    val w = size.width
    val h = size.height
    val sz = kotlin.math.min(h * 0.17f, 170f * f.density)
    val x = -sz * 4.5f + (w + sz * 9f) * progress
    val y = h * 0.72f - h * 0.42f * progress - sin(PI.toFloat() * progress) * h * 0.1f + sin(f.s * 2.5f) * sz * 0.06f
    block(x, y, sz)
}

/** Draws [block] as if the draw area were [width] × [height], for drawers placed along a rotated edge. */
inline fun DrawScope.withLogicalSize(width: Float, height: Float, block: DrawScope.() -> Unit) {
    val old = drawContext.size
    drawContext.size = androidx.compose.ui.geometry.Size(width, height)
    try {
        block()
    } finally {
        drawContext.size = old
    }
}

fun sceneOf(season: Season): Scene = when (season) {
    Season.CHRISTMAS -> ChristmasScene
    Season.NEW_YEAR -> NewYearScene
    Season.EASTER -> EasterScene
    Season.CARNIVAL -> CarnivalScene
    Season.VALENTINE -> ValentineScene
    Season.HALLOWEEN -> HalloweenScene
}

/** A pseudo-random value in [0, 1) for particle [i] and [salt]: the same every frame, so nothing is stored. */
fun rnd(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}

/** Positive remainder, for wrapping particles around. */
fun wrap(value: Float, range: Float): Float {
    val r = value % range
    return if (r < 0) r + range else r
}

/** Draws [block] with the unit box (100 × 100 around the origin) scaled to [size] pixels at [x], [y]. */
inline fun DrawScope.motif(x: Float, y: Float, size: Float, rotation: Float = 0f, flip: Boolean = false, block: DrawScope.() -> Unit) {
    translate(x, y) {
        rotate(rotation, Offset.Zero) {
            scale(if (flip) -size / 100f else size / 100f, size / 100f, Offset.Zero) {
                block()
            }
        }
    }
}

/** Runs [block] for every gap between two neighbouring lanes, in the [layout]'s board coordinates. */
inline fun forEachGap(layout: DecorationLayout, block: (index: Int, centre: Float, width: Float, top: Float, bottom: Float) -> Unit) {
    val origin = layout.board
    var i = 0
    while (true) {
        val left = layout.lanes[i] ?: return
        val right = layout.lanes[i + 1] ?: return
        val width = right.left - left.right
        if (width > 0) {
            block(i, (left.right + right.left) / 2 - origin.left, width, left.top - origin.top, left.bottom - origin.top)
        }
        i++
    }
}

// Particles always move: they are drawn in the frame pass only, one circle or line each. Skia batches plain circles
// and lines on the GPU, which the 2026-12-07 measurement found far cheaper than points with round caps.

/** Falling snow over the whole draw area: [count] flakes of up to [radius] px, swaying as they fall. */
fun DrawScope.snowfall(f: Frame, count: Int, salt: Int, color: Color, radius: Float, alpha: Float) {
    if (f.still) return
    val w = size.width
    val h = size.height + radius * 4
    val s = f.s
    for (i in 0 until count) {
        val speed = 18f + rnd(i, salt + 1) * 30f
        val x = rnd(i, salt) * w + sin(s * (0.5f + rnd(i, salt + 2)) + i) * 14f * f.density
        val y = wrap(rnd(i, salt + 3) * h + s * speed * f.density, h) - radius * 2
        val r = radius * (0.4f + 0.6f * rnd(i, salt + 4))
        drawCircle(color, r, Offset(x, y), alpha * (0.5f + 0.5f * rnd(i, salt + 5)))
    }
}

/** Twinkling stars of a winter night, still in place. */
fun DrawScope.stars(f: Frame, count: Int, salt: Int, color: Color, radius: Float, alpha: Float) {
    if (f.still) return
    val w = size.width
    val h = size.height
    val s = f.s
    for (i in 0 until count) {
        val twinkle = 0.55f + 0.45f * sin(s * (1f + 2f * rnd(i, salt + 2)) + i * 1.7f)
        val c = Offset(rnd(i, salt) * w, rnd(i, salt + 1) * h)
        val r = radius * (0.5f + rnd(i, salt + 3))
        drawCircle(color, r, c, alpha * twinkle)
        if (rnd(i, salt + 4) > 0.7f) {
            drawLine(color, Offset(c.x - r * 3, c.y), Offset(c.x + r * 3, c.y), r * 0.5f, alpha = alpha * twinkle * 0.7f)
            drawLine(color, Offset(c.x, c.y - r * 3), Offset(c.x, c.y + r * 3), r * 0.5f, alpha = alpha * twinkle * 0.7f)
        }
    }
}

val CONFETTI_COLORS = listOf(
    Color(0xFFE53935), Color(0xFFFDD835), Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA),
    Color(0xFFFF7043), Color(0xFF00ACC1), Color(0xFFEC407A),
)

/** Confetti drifting down and tumbling: short thick strokes whose length follows the tumble. */
fun DrawScope.confetti(f: Frame, count: Int, salt: Int, piece: Float, alpha: Float) {
    if (f.still) return
    val w = size.width
    val h = size.height + piece * 4
    val s = f.s
    for (i in 0 until count) {
        val speed = 14f + rnd(i, salt + 1) * 26f
        val x = rnd(i, salt) * w + sin(s * (0.7f + rnd(i, salt + 2)) + i) * 18f * f.density
        val y = wrap(rnd(i, salt + 3) * h + s * speed * f.density, h) - piece * 2
        val angle = s * (1f + 3f * rnd(i, salt + 4)) + i
        val half = piece * (0.3f + 0.7f * abs(cos(angle)))
        val dx = cos(angle * 0.7f) * half
        val dy = sin(angle * 0.7f) * half
        drawLine(
            CONFETTI_COLORS[i % CONFETTI_COLORS.size], Offset(x - dx, y - dy), Offset(x + dx, y + dy),
            piece * 0.55f, StrokeCap.Butt, alpha = alpha,
        )
    }
}

/** Hearts rising and swaying, fading towards the top; one sprite each. */
fun DrawScope.risingHearts(f: Frame, count: Int, salt: Int, color: Color, heart: Float, alpha: Float) {
    if (f.still) return
    val w = size.width
    val h = size.height + heart * 2
    val s = f.s
    for (i in 0 until count) {
        val speed = 12f + rnd(i, salt + 1) * 20f
        val x = rnd(i, salt) * w + sin(s * (0.6f + rnd(i, salt + 2)) + i) * 16f * f.density
        val y = h - wrap(rnd(i, salt + 3) * h + s * speed * f.density, h)
        val fade = (y / h).coerceIn(0f, 1f)
        val sz = heart * (0.5f + 0.5f * rnd(i, salt + 4))
        sprite(f, SPRITE_RISING_HEART, colorVariant(color), x, y, sz, rotation = sin(s + i) * 15f, alpha = alpha * fade) { heartShape(color) }
    }
}

/** A small number telling the colours of one motif apart in a sprite key. */
fun colorVariant(color: Color): Int = ((color.value.toLong() ushr 32) and 0xFFF).toInt()

/**
 * Fireworks now and then: one burst per [period] slot at most [bursts] at a time, each expanding and fading over
 * [life] ms, placed by the slot number.
 */
fun DrawScope.fireworks(f: Frame, salt: Int, bursts: Int, radius: Float, alpha: Float, period: Long = 1600L, life: Long = 2400L) {
    if (f.still) return
    val w = size.width
    val h = size.height
    val current = f.t / period
    val lookBack = life / period + 1
    for (k in 0..lookBack.toInt()) {
        val slot = (current - k).toInt()
        if (slot < 0) continue
        if (rnd(slot, salt) > bursts / (life / period.toFloat()).coerceAtLeast(1f)) continue
        val age = (f.t - slot * period).toFloat() / life
        if (age < 0f || age > 1f) continue
        val cx = (0.1f + 0.8f * rnd(slot, salt + 1)) * w
        val cy = (0.1f + 0.5f * rnd(slot, salt + 2)) * h
        val color = CONFETTI_COLORS[(rnd(slot, salt + 3) * CONFETTI_COLORS.size).toInt()]
        val r = radius * (0.6f + 0.4f * rnd(slot, salt + 4)) * (1f - (1f - age) * (1f - age))
        val fade = alpha * (1f - age)
        val rays = 14
        for (j in 0 until rays) {
            val a = (2 * PI * j / rays).toFloat() + rnd(slot, salt + 5)
            val drop = age * age * radius * 0.25f
            val px = cx + cos(a) * r
            val py = cy + sin(a) * r + drop
            drawCircle(color, radius * 0.035f + 1f, Offset(px, py), fade)
            drawLine(
                color, Offset(cx + cos(a) * r * 0.7f, cy + sin(a) * r * 0.7f + drop * 0.7f), Offset(px, py),
                radius * 0.018f + 0.6f, StrokeCap.Round, alpha = fade * 0.6f,
            )
        }
    }
}

/**
 * The garland: a fir swag sagging between hooks from [x0] to [x1] at [y], [thick] px strong, with twinkling lights
 * and baubles hanging at the low points. Swag and baubles never move and go into the still picture; the lights twinkle
 * in the frame pass.
 */
fun DrawScope.garland(f: Frame, x0: Float, x1: Float, y: Float, thick: Float, lights: Boolean, baubles: Boolean, salt: Int) {
    val span = thick * 9f
    val count = ((x1 - x0) / span).toInt().coerceAtLeast(1)
    val step = (x1 - x0) / count
    val sag = thick * 0.9f
    val dark = Color(0xFF1B5E20)
    val light = Color(0xFF43A047)
    val segments = 10
    for (c in 0 until count) {
        val start = x0 + c * step
        if (f.still) {
            var px = start
            var py = y
            for (k in 1..segments) {
                val fr = k / segments.toFloat()
                val nx = start + step * fr
                val ny = y + sin(PI.toFloat() * fr) * sag
                drawLine(dark, Offset(px, py), Offset(nx, ny), thick, StrokeCap.Round)
                drawLine(light, Offset(px, py - thick * 0.15f), Offset(nx, ny - thick * 0.15f), thick * 0.45f, StrokeCap.Round)
                px = nx
                py = ny
            }
            if (baubles) {
                val bx = start + step / 2
                val by = y + sag + thick * 0.9f
                val color = BAUBLE_COLORS[(c + salt) % BAUBLE_COLORS.size]
                drawLine(Color(0xFFFFD54F), Offset(bx, y + sag), Offset(bx, by - thick * 0.6f), thick * 0.12f)
                drawCircle(color, thick * 0.65f, Offset(bx, by))
                drawCircle(Color.White, thick * 0.2f, Offset(bx - thick * 0.22f, by - thick * 0.22f), 0.7f)
            }
        } else if (lights) {
            for (k in 1..3) {
                val fr = k / 4f
                val lx = start + step * fr
                val ly = y + sin(PI.toFloat() * fr) * sag + thick * 0.35f
                val i = c * 3 + k + salt
                val twinkle = 0.45f + 0.55f * ((sin(f.s * (2f + rnd(i, 7) * 3f) + i) + 1f) / 2f)
                val color = LIGHT_COLORS[i % LIGHT_COLORS.size]
                drawCircle(color, thick * 0.55f, Offset(lx, ly), twinkle * 0.35f)
                drawCircle(color, thick * 0.25f, Offset(lx, ly), 0.6f + 0.4f * twinkle)
            }
        }
    }
}

val BAUBLE_COLORS = listOf(Color(0xFFD32F2F), Color(0xFFFFC107), Color(0xFF1976D2), Color(0xFFC0CA33), Color(0xFF8E24AA))
val LIGHT_COLORS = listOf(Color(0xFFFFEB3B), Color(0xFFFF5252), Color(0xFF40C4FF), Color(0xFF69F0AE), Color(0xFFFFAB40))

/** A wavy streamer hanging from [x], [y] down by [length] px, fluttering; frame pass only. */
fun DrawScope.streamer(f: Frame, x: Float, y: Float, length: Float, width: Float, color: Color, i: Int) {
    if (f.still) return
    val segments = 12
    var px = x
    var py = y
    for (k in 1..segments) {
        val fr = k / segments.toFloat()
        val nx = x + sin(fr * 9f + f.s * 2.2f + i) * width * 1.6f * fr
        val ny = y + length * fr
        drawLine(color, Offset(px, py), Offset(nx, ny), width, StrokeCap.Round)
        px = nx
        py = ny
    }
}

/** How long the swing of a [motifChain] takes, in seconds. */
const val CHAIN_PERIOD = (2 * PI / 1.5).toFloat()

/** Band ids of [phaseBand]: the bunting, and chains (plus their salt). */
const val BAND_BUNTING = 1
const val BAND_CHAIN = 100

/**
 * A string of small motifs across [x0]..[x1] at [y], swinging gently, for lane heads: the string in the still picture,
 * the swinging motifs as one cached band picture per phase ([phaseBand]; [salt] tells the bands apart).
 */
inline fun DrawScope.motifChain(f: Frame, x0: Float, x1: Float, y: Float, size: Float, line: Color, salt: Int, crossinline drawOne: DrawScope.(Int) -> Unit) {
    val step = size * 2.2f
    val count = ((x1 - x0) / step).toInt()
    if (count <= 0) return
    val sag = size * 0.35f
    val width = x1 - x0
    if (f.still) {
        drawLine(line, Offset(x0, y), Offset(x0 + width / 2, y + sag), size * 0.08f + 0.5f)
        drawLine(line, Offset(x0 + width / 2, y + sag), Offset(x1, y), size * 0.08f + 0.5f)
        return
    }
    phaseBand(f, BAND_CHAIN + salt, CHAIN_PERIOD) { at ->
        for (k in 0 until count) {
            val fr = (k + 0.5f) / count
            val x = x0 + width * fr
            val yy = y + sag * (1f - abs(fr * 2f - 1f)) + size * 0.45f
            motif(x, yy, size, rotation = sin(at.s * 1.5f + k + salt) * 8f) { drawOne(k + salt) }
        }
    }
}

/**
 * The fly-by's position at [progress]: across the header from left to right on a gentle arc with a little bob;
 * [block] gets x, y and the motif size.
 */
inline fun DrawScope.flyAcross(f: Frame, progress: Float, scaleOfHeight: Float = 0.8f, block: (Float, Float, Float) -> Unit) {
    val w = size.width
    val h = size.height
    val motifSize = h * scaleOfHeight
    val x = -motifSize * 2.5f + (w + motifSize * 5f) * progress
    val y = h * 0.55f - sin(PI.toFloat() * progress) * h * 0.12f + sin(f.s * 3f) * h * 0.04f
    block(x, y, motifSize)
}

/** Motifs in a row through the header's [free] space, each [size] px, bobbing slightly; [drawOne] gets the index. */
inline fun DrawScope.freeSpaceRow(f: Frame, free: Rect, size: Float, drawOne: DrawScope.(Int, Float, Float) -> Unit) {
    if (f.still || free.width < size) return
    val step = size * 1.35f
    val count = (free.width / step).toInt().coerceAtLeast(1)
    val used = count * step
    val start = free.left + (free.width - used) / 2 + step / 2
    for (k in 0 until count) {
        val x = start + k * step
        val y = free.center.y + sin(f.s * 1.2f + k * 0.9f) * size * 0.04f
        drawOne(k, x, y)
    }
}
