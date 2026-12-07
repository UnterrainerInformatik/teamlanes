package at.elitezettl.kanban.client.season

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Every motif is drawn in a 100 x 100 unit box around the origin (y grows downwards) and placed with [motif] or, as a
// cached picture, with [sprite]. Paths and strokes are built once, so drawing a motif allocates nothing. All drawn for
// this project. A motif that moves by itself repeats after its period (the constants below, in seconds), so a sprite
// sheet of [PHASES] pictures per period shows it.

private const val TAU = (2 * PI).toFloat()
const val FIR_PERIOD = TAU / 3f
const val SLEIGH_PERIOD = TAU / 8f
const val REINDEER_PERIOD = TAU / 10f
const val CHRISTKIND_PERIOD = TAU / 9f
const val SWEEP_PERIOD = TAU / 10f
const val CHAMPAGNE_PERIOD = 26f / 18f
const val ROCKET_PERIOD = TAU / 25f
const val BUNNY_PERIOD = TAU / 4f
const val CHICK_PERIOD = TAU / 6f
const val BUTTERFLY_PERIOD = TAU / 14f
const val CUPID_PERIOD = TAU / 10f
const val BAT_PERIOD = TAU / 18f
const val WITCH_PERIOD = TAU / 9f
const val FLUTE_PERIOD = 26f / 16f
const val LOUNGE_PERIOD = TAU / 3f
const val SNOWMAN_PERIOD = TAU / 3f

private val WHITE = Color.White
private val BLACK = Color(0xFF1A1A1A)
private val SKIN = Color(0xFFFFD7B5)
private val GOLD = Color(0xFFFFC107)
private val RED = Color(0xFFD32F2F)
private val GREEN = Color(0xFF2E7D32)
private val BROWN = Color(0xFF795548)

private fun shape(fill: PathFillType = PathFillType.NonZero, build: Path.() -> Unit): Path =
    Path().apply { fillType = fill; build() }

private val STROKE_2 = Stroke(2f, cap = StrokeCap.Round)
private val STROKE_3 = Stroke(3f, cap = StrokeCap.Round)
private val STROKE_5 = Stroke(5f, cap = StrokeCap.Round)
private val STROKE_12 = Stroke(12f, cap = StrokeCap.Round)
private val CANE_STRIPES = Stroke(12f, cap = StrokeCap.Butt, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 9f)))

private val HEART = shape {
    moveTo(0f, 38f)
    cubicTo(-62f, -2f, -38f, -58f, 0f, -24f)
    cubicTo(38f, -58f, 62f, -2f, 0f, 38f)
    close()
}

private val STAR = shape {
    for (k in 0 until 10) {
        val r = if (k % 2 == 0) 50f else 21f
        val a = (-PI / 2 + PI * k / 5).toFloat()
        if (k == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r)
    }
    close()
}

private val CANE = shape {
    moveTo(10f, 48f)
    lineTo(10f, -22f)
    cubicTo(10f, -50f, -28f, -50f, -28f, -22f)
}

fun DrawScope.heartShape(color: Color, alpha: Float = 1f) {
    drawPath(HEART, color, alpha)
    drawCircle(WHITE, 7f, Offset(-16f, -14f), alpha * 0.5f)
}

fun DrawScope.starShape(color: Color, alpha: Float = 1f) {
    drawPath(STAR, color, alpha)
}

fun DrawScope.candyCane() {
    drawPath(CANE, WHITE, style = STROKE_12)
    drawPath(CANE, RED, style = CANE_STRIPES)
}

fun DrawScope.bauble(color: Color) {
    drawRect(GOLD, Offset(-7f, -44f), Size(14f, 10f))
    drawCircle(color, 34f, Offset(0f, 0f))
    drawCircle(WHITE, 10f, Offset(-12f, -12f), 0.6f)
    drawLine(WHITE, Offset(-30f, 6f), Offset(30f, 6f), 3f, alpha = 0.5f)
}

fun DrawScope.snowflake(color: Color, alpha: Float = 1f) {
    for (k in 0 until 6) {
        val a = (PI * k / 3).toFloat()
        val ex = cos(a) * 45f
        val ey = sin(a) * 45f
        drawLine(color, Offset.Zero, Offset(ex, ey), 5f, StrokeCap.Round, alpha = alpha)
        for (b in 1..2) {
            val bx = cos(a) * 18f * b
            val by = sin(a) * 18f * b
            val l = 14f - b * 3f
            drawLine(color, Offset(bx, by), Offset(bx + cos(a + 0.8f) * l, by + sin(a + 0.8f) * l), 4f, StrokeCap.Round, alpha = alpha)
            drawLine(color, Offset(bx, by), Offset(bx + cos(a - 0.8f) * l, by + sin(a - 0.8f) * l), 4f, StrokeCap.Round, alpha = alpha)
        }
    }
}

fun DrawScope.present(box: Color, ribbon: Color) {
    drawRect(box, Offset(-36f, -18f), Size(72f, 58f))
    drawRect(box.copy(alpha = 1f), Offset(-40f, -30f), Size(80f, 14f))
    drawRect(ribbon, Offset(-6f, -30f), Size(12f, 70f))
    drawRect(ribbon, Offset(-40f, -2f), Size(80f, 10f))
    drawOval(ribbon, Offset(-26f, -48f), Size(24f, 18f), style = STROKE_5)
    drawOval(ribbon, Offset(2f, -48f), Size(24f, 18f), style = STROKE_5)
}

private val FIR = shape {
    moveTo(0f, -48f); lineTo(-22f, -14f); lineTo(-12f, -14f)
    lineTo(-30f, 12f); lineTo(-16f, 12f); lineTo(-38f, 38f)
    lineTo(38f, 38f); lineTo(16f, 12f); lineTo(30f, 12f)
    lineTo(12f, -14f); lineTo(22f, -14f); close()
}

fun DrawScope.firTree(f: Frame, salt: Int) {
    drawRect(BROWN, Offset(-6f, 38f), Size(12f, 12f))
    drawPath(FIR, GREEN)
    for (k in 0 until 7) {
        val x = -26f + rnd(k, salt) * 52f * (0.3f + k / 10f)
        val y = -20f + k * 8.5f
        val twinkle = 0.5f + 0.5f * sin(f.s * 3f + k)
        drawCircle(LIGHT_COLORS[k % LIGHT_COLORS.size], 4.5f, Offset(x, y), 0.5f + 0.5f * twinkle)
    }
    translateStar(0f, -50f, 16f)
}

private fun DrawScope.translateStar(x: Float, y: Float, size: Float) {
    motif(x, y, size) { starShape(GOLD) }
}

private val SLEIGH = shape {
    moveTo(-46f, -22f); lineTo(-46f, 8f); lineTo(30f, 8f)
    cubicTo(46f, 8f, 52f, -10f, 46f, -24f); lineTo(38f, -20f)
    cubicTo(40f, -10f, 34f, -4f, 26f, -4f); lineTo(-30f, -4f); lineTo(-34f, -22f); close()
}

private val RUNNER = shape {
    moveTo(-52f, 20f); lineTo(38f, 20f); cubicTo(54f, 20f, 58f, 8f, 50f, 2f)
}

private val SANTA_HAT = shape { moveTo(-26f, -36f); lineTo(-6f, -36f); lineTo(4f, -56f); close() }

/** Santa Claus in his sleigh, facing right. */
fun DrawScope.santaSleigh(f: Frame) {
    drawCircle(Color(0xFF8D6E63), 13f, Offset(-36f, -18f))
    drawCircle(RED, 14f, Offset(-16f, -16f))
    drawCircle(SKIN, 8.5f, Offset(-16f, -34f))
    drawArc(WHITE, 0f, 180f, true, Offset(-26f, -38f), Size(20f, 22f))
    drawPath(SANTA_HAT, RED)
    drawRect(WHITE, Offset(-27f, -39f), Size(22f, 4f))
    drawCircle(WHITE, 3.5f, Offset(4f, -56f))
    drawLine(SKIN, Offset(-8f, -18f), Offset(8f, -22f), 4f, StrokeCap.Round)
    drawPath(SLEIGH, Color(0xFFC62828))
    drawLine(GOLD, Offset(-44f, -2f), Offset(28f, -2f), 3f)
    drawPath(RUNNER, GOLD, style = STROKE_3)
    drawLine(GOLD, Offset(-30f, 8f), Offset(-30f, 20f), 3f)
    drawLine(GOLD, Offset(20f, 8f), Offset(20f, 20f), 3f)
    val sparkle = 0.5f + 0.5f * sin(f.s * 8f)
    drawCircle(GOLD, 2f, Offset(-56f, 16f), sparkle)
}

/** A reindeer facing right, legs galloping with the frame time; [nose] red for the leader. */
fun DrawScope.reindeer(f: Frame, phase: Float, nose: Color) {
    val body = Color(0xFF8D5524)
    val swing = sin(f.s * 10f + phase) * 9f
    drawLine(body, Offset(-18f, 8f), Offset(-18f - swing, 28f), 5f, StrokeCap.Round)
    drawLine(body, Offset(-8f, 8f), Offset(-8f + swing, 28f), 5f, StrokeCap.Round)
    drawLine(body, Offset(12f, 8f), Offset(12f + swing, 28f), 5f, StrokeCap.Round)
    drawLine(body, Offset(20f, 8f), Offset(20f - swing, 28f), 5f, StrokeCap.Round)
    drawOval(body, Offset(-26f, -8f), Size(52f, 22f))
    drawCircle(Color(0xFFEFEBE9), 4f, Offset(-26f, -2f))
    drawLine(body, Offset(18f, -2f), Offset(28f, -18f), 9f, StrokeCap.Round)
    drawCircle(body, 8f, Offset(30f, -22f))
    drawOval(body, Offset(32f, -24f), Size(12f, 8f))
    drawCircle(nose, 3.2f, Offset(44f, -20f))
    drawCircle(BLACK, 1.6f, Offset(31f, -25f))
    val antler = Color(0xFFD7CCC8)
    drawLine(antler, Offset(27f, -28f), Offset(22f, -42f), 2.5f, StrokeCap.Round)
    drawLine(antler, Offset(24f, -36f), Offset(16f, -42f), 2.5f, StrokeCap.Round)
    drawLine(antler, Offset(31f, -29f), Offset(34f, -43f), 2.5f, StrokeCap.Round)
    drawLine(antler, Offset(33f, -37f), Offset(40f, -42f), 2.5f, StrokeCap.Round)
    drawLine(Color(0xFFC62828), Offset(22f, -10f), Offset(30f, -14f), 3f)
}

private val ROBE = shape { moveTo(0f, -22f); lineTo(-20f, 32f); quadraticTo(0f, 38f, 20f, 32f); close() }

/** The Christkind: golden curls, halo, white robe, fluttering wings and a star in its hand. */
fun DrawScope.christkind(f: Frame) {
    val flap = 0.6f + 0.4f * sin(f.s * 9f)
    val wing = Color(0xFFE3F2FD)
    drawOval(wing, Offset(-38f, -24f), Size(32f, 26f * flap + 6f))
    drawOval(wing, Offset(6f, -24f), Size(32f, 26f * flap + 6f))
    drawPath(ROBE, Color(0xFFFFFDE7))
    drawLine(GOLD, Offset(-9f, 2f), Offset(9f, 2f), 3f)
    drawCircle(GOLD, 12f, Offset(0f, -31f))
    drawCircle(SKIN, 8.5f, Offset(0f, -29f))
    drawOval(GOLD, Offset(-11f, -50f), Size(22f, 6f), style = STROKE_2)
    drawLine(SKIN, Offset(8f, -8f), Offset(22f, -14f), 3.5f, StrokeCap.Round)
    translateStar(26f, -18f, 16f + 3f * flap)
}

fun DrawScope.luckyPig() {
    val pink = Color(0xFFF8A5C2)
    val dark = Color(0xFFE57399)
    drawRect(dark, Offset(-22f, 12f), Size(7f, 14f))
    drawRect(dark, Offset(10f, 12f), Size(7f, 14f))
    drawOval(pink, Offset(-32f, -16f), Size(60f, 36f))
    drawArc(dark, 90f, 270f, false, Offset(-42f, -8f), Size(12f, 12f), style = STROKE_3)
    drawCircle(pink, 15f, Offset(28f, -6f))
    drawPath(PIG_EAR, dark)
    drawOval(dark, Offset(34f, -10f), Size(14f, 11f))
    drawCircle(BLACK, 1.8f, Offset(39f, -5f))
    drawCircle(BLACK, 1.8f, Offset(44f, -5f))
    drawCircle(BLACK, 2f, Offset(28f, -11f))
    drawRect(GOLD, Offset(-12f, -20f), Size(10f, 4f))
}

private val PIG_EAR = shape { moveTo(20f, -18f); lineTo(24f, -30f); lineTo(30f, -19f); close() }

fun DrawScope.clover() {
    val green = Color(0xFF43A047)
    drawLine(Color(0xFF2E7D32), Offset(0f, 6f), Offset(10f, 44f), 5f, StrokeCap.Round)
    for (k in 0 until 4) {
        val a = (PI / 4 + PI / 2 * k).toFloat()
        motif(cos(a) * 16f, sin(a) * 16f, 52f, rotation = 90f * k + 135f) { heartShape(green) }
    }
    drawCircle(Color(0xFF1B5E20), 4f, Offset.Zero)
}

fun DrawScope.horseshoe() {
    val metal = Color(0xFFB0BEC5)
    drawArc(metal, 0f, 180f, false, Offset(-28f, -10f), Size(56f, 56f), style = STROKE_12)
    drawLine(metal, Offset(-28f, 18f), Offset(-30f, -30f), 12f, StrokeCap.Round)
    drawLine(metal, Offset(28f, 18f), Offset(30f, -30f), 12f, StrokeCap.Round)
    for (k in 0 until 3) {
        drawCircle(Color(0xFF546E7A), 2f, Offset(-29f, -22f + k * 14f))
        drawCircle(Color(0xFF546E7A), 2f, Offset(29f, -22f + k * 14f))
    }
}

fun DrawScope.chimneySweep(f: Frame) {
    drawLine(BROWN, Offset(18f, -40f), Offset(18f, 44f), 3f)
    for (k in 0 until 10) {
        val a = (2 * PI * k / 10).toFloat() + f.s
        drawLine(BLACK, Offset(18f, -44f), Offset(18f + cos(a) * 11f, -44f + sin(a) * 11f), 2.5f)
    }
    drawRoundRect(BLACK, Offset(-13f, -10f), Size(26f, 40f), androidx.compose.ui.geometry.CornerRadius(6f))
    drawLine(BLACK, Offset(-6f, 30f), Offset(-7f, 46f), 6f, StrokeCap.Round)
    drawLine(BLACK, Offset(6f, 30f), Offset(7f, 46f), 6f, StrokeCap.Round)
    drawCircle(GOLD, 2f, Offset(0f, 0f))
    drawCircle(GOLD, 2f, Offset(0f, 10f))
    drawCircle(GOLD, 2f, Offset(0f, 20f))
    drawCircle(SKIN, 9f, Offset(0f, -19f))
    drawCircle(BLACK, 1.5f, Offset(3f, -20f))
    drawRect(BLACK, Offset(-10f, -46f), Size(20f, 18f))
    drawLine(BLACK, Offset(-15f, -28f), Offset(15f, -28f), 3f)
    drawLine(SKIN, Offset(10f, -6f), Offset(18f, -14f), 4f, StrokeCap.Round)
}

private val FLUTE = shape { moveTo(-9f, -42f); lineTo(9f, -42f); lineTo(6f, 0f); quadraticTo(0f, 7f, -6f, 0f); close() }
private val FLUTE_WINE = shape { moveTo(-7.5f, -28f); lineTo(7.5f, -28f); lineTo(5.6f, -1f); quadraticTo(0f, 5f, -5.6f, -1f); close() }

/** Two champagne flutes clinking, bubbles rising. */
fun DrawScope.champagne(f: Frame) {
    for (side in 0..1) {
        val dx = if (side == 0) -14f else 14f
        val tilt = if (side == 0) 12f else -12f
        motif(dx, 0f, 100f, rotation = tilt) {
            drawPath(FLUTE_WINE, Color(0xFFFFE082))
            for (k in 0 until 4) {
                val y = -2f - wrap(f.s * 18f + k * 7f, 26f)
                drawCircle(WHITE, 1.5f, Offset(-2f + (k % 2) * 4f, y), 0.8f)
            }
            drawPath(FLUTE, Color(0xFFECEFF1), style = STROKE_2)
            drawLine(Color(0xFFECEFF1), Offset(0f, 4f), Offset(0f, 32f), 2.5f)
            drawLine(Color(0xFFECEFF1), Offset(-10f, 32f), Offset(10f, 32f), 3f, StrokeCap.Round)
        }
    }
    val sparkle = 0.4f + 0.6f * sin(f.s * TAU / CHAMPAGNE_PERIOD).coerceAtLeast(0f)
    motif(0f, -44f, 14f) { starShape(GOLD, sparkle) }
}

fun DrawScope.rocket(f: Frame, color: Color) {
    val flicker = 0.7f + 0.3f * sin(f.s * 25f)
    drawOval(Color(0xFFFFAB40), Offset(-6f, 12f), Size(12f, 18f * flicker))
    drawOval(Color(0xFFFFEB3B), Offset(-3f, 14f), Size(6f, 10f * flicker))
    drawLine(BROWN, Offset(0f, 10f), Offset(0f, 48f), 2.5f)
    drawRect(color, Offset(-6f, -18f), Size(12f, 30f))
    drawPath(ROCKET_NOSE, GOLD)
}

private val ROCKET_NOSE = shape { moveTo(-6f, -18f); lineTo(0f, -30f); lineTo(6f, -18f); close() }

fun DrawScope.bunny(f: Frame, basket: Boolean) {
    val fur = Color(0xFFBCAAA4)
    val light = Color(0xFFEFEBE9)
    val pink = Color(0xFFF8BBD0)
    val twitch = sin(f.s * 4f) * 4f
    drawOval(fur, Offset(0f, -50f), Size(9f, 30f))
    drawOval(fur, Offset(12f, -48f + twitch * 0.3f), Size(9f, 30f))
    drawOval(pink, Offset(2.5f, -46f), Size(4f, 22f))
    drawOval(pink, Offset(14.5f, -44f + twitch * 0.3f), Size(4f, 22f))
    drawCircle(fur, 18f, Offset(-2f, 12f))
    drawCircle(light, 7f, Offset(-20f, 18f))
    drawCircle(fur, 12f, Offset(10f, -14f))
    drawOval(light, Offset(-2f, 18f), Size(14f, 10f))
    drawOval(fur, Offset(-12f, 26f), Size(22f, 8f))
    drawCircle(BLACK, 2f, Offset(15f, -16f))
    drawCircle(pink, 2.4f, Offset(21f, -11f))
    if (basket) {
        drawArc(BROWN, 180f, 180f, false, Offset(14f, -2f), Size(26f, 26f), style = STROKE_3)
        drawRect(Color(0xFFA1887F), Offset(14f, 10f), Size(26f, 14f))
        drawOval(EGG_COLORS[0], Offset(16f, 3f), Size(8f, 11f))
        drawOval(EGG_COLORS[2], Offset(24f, 2f), Size(8f, 11f))
        drawOval(EGG_COLORS[4], Offset(31f, 4f), Size(8f, 10f))
    }
}

val EGG_COLORS = listOf(
    Color(0xFFF48FB1), Color(0xFF81D4FA), Color(0xFFFFF176), Color(0xFFA5D6A7), Color(0xFFCE93D8), Color(0xFFFFAB91),
)

/** A painted egg with a zigzag band and dots. */
fun DrawScope.egg(colorIndex: Int) {
    val base = EGG_COLORS[colorIndex % EGG_COLORS.size]
    val band = EGG_COLORS[(colorIndex + 3) % EGG_COLORS.size]
    drawOval(base, Offset(-30f, -42f), Size(60f, 80f))
    for (k in 0 until 6) {
        val x0 = -28f + k * 9.5f
        drawLine(band, Offset(x0, if (k % 2 == 0) -4f else 6f), Offset(x0 + 9.5f, if (k % 2 == 0) 6f else -4f), 5f, StrokeCap.Round)
    }
    drawCircle(WHITE, 4f, Offset(-12f, -22f), 0.9f)
    drawCircle(WHITE, 4f, Offset(4f, -26f), 0.9f)
    drawCircle(WHITE, 4f, Offset(14f, -16f), 0.9f)
    drawCircle(band, 4f, Offset(-8f, 22f))
    drawCircle(band, 4f, Offset(8f, 24f))
    drawCircle(WHITE, 6f, Offset(-14f, -28f), 0.35f)
}

fun DrawScope.chick(f: Frame) {
    val yellow = Color(0xFFFFEB3B)
    val beak = Color(0xFFFF9800)
    drawLine(beak, Offset(-4f, 18f), Offset(-6f, 30f), 3f)
    drawLine(beak, Offset(5f, 18f), Offset(6f, 30f), 3f)
    drawCircle(yellow, 18f, Offset(0f, 4f))
    drawCircle(yellow, 12f, Offset(10f, -16f))
    drawOval(Color(0xFFFBC02D), Offset(-14f, -2f), Size(16f, 12f + sin(f.s * 6f) * 3f))
    drawPath(BEAK, beak)
    drawCircle(BLACK, 2f, Offset(13f, -18f))
    drawArc(WHITE, 0f, 180f, true, Offset(-22f, 6f), Size(44f, 34f))
    drawLine(Color(0xFFBDBDBD), Offset(-22f, 22f), Offset(22f, 22f), 1.5f)
}

private val BEAK = shape { moveTo(20f, -18f); lineTo(30f, -14f); lineTo(20f, -11f); close() }

fun DrawScope.pussyWillow() {
    drawLine(Color(0xFF6D4C41), Offset(-40f, 40f), Offset(36f, -40f), 3.5f, StrokeCap.Round)
    drawLine(Color(0xFF6D4C41), Offset(-4f, 2f), Offset(-30f, -34f), 2.5f, StrokeCap.Round)
    for (k in 0 until 6) {
        val fr = (k + 0.5f) / 6f
        val x = -40f + 76f * fr
        val y = 40f - 80f * fr
        val side = if (k % 2 == 0) -1f else 1f
        drawOval(Color(0xFFE0E0E0), Offset(x + side * 4f - 5f, y - 7f), Size(10f, 14f))
        drawCircle(Color(0xFF8D6E63), 2f, Offset(x + side * 4f, y + 6f))
    }
    for (k in 0 until 3) {
        val x = -4f - 9f * k
        val y = 2f - 12f * k
        drawOval(Color(0xFFEEEEEE), Offset(x - 9f, y - 12f), Size(10f, 13f))
    }
}

fun DrawScope.butterfly(f: Frame, color: Color, phase: Float) {
    val flap = 0.25f + 0.75f * kotlin.math.abs(cos(f.s * 7f + phase))
    drawOval(color, Offset(-30f * flap, -26f), Size(30f * flap, 26f))
    drawOval(color, Offset(0f, -26f), Size(30f * flap, 26f))
    drawOval(color.copy(alpha = 0.8f), Offset(-22f * flap, -2f), Size(22f * flap, 18f))
    drawOval(color.copy(alpha = 0.8f), Offset(0f, -2f), Size(22f * flap, 18f))
    drawLine(BLACK, Offset(0f, -22f), Offset(0f, 16f), 3f, StrokeCap.Round)
    drawLine(BLACK, Offset(0f, -22f), Offset(-6f, -32f), 1.5f)
    drawLine(BLACK, Offset(0f, -22f), Offset(6f, -32f), 1.5f)
}

/** Blades of grass along the bottom edge of the draw area, [height] px tall, swaying; frame pass only. */
fun DrawScope.grass(f: Frame, height: Float, salt: Int, color: Color) {
    if (f.still) return
    val w = size.width
    val step = height * 0.35f + 1f
    var x = 0f
    var i = 0
    while (x < w) {
        val h = height * (0.55f + 0.45f * rnd(i, salt))
        val sway = sin(f.s * 1.6f + x * 0.03f) * h * 0.25f
        drawLine(color, Offset(x, size.height), Offset(x + sway, size.height - h), step * 0.6f, StrokeCap.Round)
        x += step
        i++
    }
}

private val MASK = shape(PathFillType.EvenOdd) {
    moveTo(-44f, -12f)
    cubicTo(-32f, -28f, -10f, -22f, 0f, -14f)
    cubicTo(10f, -22f, 32f, -28f, 44f, -12f)
    cubicTo(42f, 10f, 22f, 16f, 0f, 6f)
    cubicTo(-22f, 16f, -42f, 10f, -44f, -12f)
    close()
    addOval(Rect(-26f, -12f, -9f, 0f))
    addOval(Rect(9f, -12f, 26f, 0f))
}

fun DrawScope.carnivalMask(color: Color) {
    drawOval(Color(0xFF00897B), Offset(18f, -52f), Size(12f, 40f))
    drawOval(Color(0xFFE91E63), Offset(28f, -48f), Size(10f, 34f))
    drawPath(MASK, color)
    drawPath(MASK, GOLD, style = STROKE_2)
    drawLine(GOLD, Offset(-40f, 4f), Offset(-46f, 44f), 3f, StrokeCap.Round)
    drawCircle(GOLD, 3f, Offset(0f, -10f))
}

fun DrawScope.krapfen() {
    drawCircle(Color(0xFFC88A3A), 34f, Offset(0f, 4f))
    drawOval(Color(0xFFF3D9A4), Offset(-34f, 0f), Size(68f, 10f))
    drawOval(Color(0xFFB0712C), Offset(-26f, -26f), Size(52f, 22f))
    for (k in 0 until 14) {
        drawCircle(WHITE, 2.4f, Offset(-24f + rnd(k, 3) * 48f, -24f + rnd(k, 4) * 18f), 0.9f)
    }
    drawCircle(Color(0xFFC62828), 6f, Offset(22f, 6f))
}

fun DrawScope.rose() {
    val leaf = Color(0xFF388E3C)
    drawLine(leaf, Offset(0f, 8f), Offset(2f, 48f), 4f, StrokeCap.Round)
    drawOval(leaf, Offset(-20f, 18f), Size(20f, 10f))
    drawOval(leaf, Offset(4f, 28f), Size(20f, 10f))
    drawCircle(Color(0xFFC2185B), 22f, Offset(0f, -10f))
    drawCircle(Color(0xFFE91E63), 15f, Offset(0f, -12f))
    drawArc(Color(0xFF880E4F), 30f, 260f, false, Offset(-10f, -22f), Size(20f, 20f), style = STROKE_3)
    drawArc(Color(0xFF880E4F), 200f, 220f, false, Offset(-5f, -17f), Size(10f, 10f), style = STROKE_2)
}

/** Cupid with wings, bow drawn and an arrow ready; [aim] 0 to 1 pulls the string. */
fun DrawScope.cupid(f: Frame, aim: Float) {
    val flap = 0.6f + 0.4f * sin(f.s * 10f)
    drawOval(WHITE, Offset(-34f, -26f), Size(26f, 20f * flap + 6f))
    drawOval(WHITE, Offset(-24f, -30f), Size(22f, 18f * flap + 6f), 0.8f)
    drawCircle(SKIN, 14f, Offset(-6f, 4f))
    drawCircle(SKIN, 10f, Offset(2f, -18f))
    drawCircle(GOLD, 4f, Offset(-4f, -27f))
    drawCircle(GOLD, 4f, Offset(4f, -28f))
    drawCircle(BLACK, 1.5f, Offset(6f, -19f))
    drawOval(Color(0xFFF8BBD0), Offset(-16f, 8f), Size(22f, 12f))
    drawArc(BROWN, -70f, 140f, false, Offset(8f, -24f), Size(28f, 48f), style = STROKE_3)
    val pull = 8f * aim
    drawLine(Color(0xFFE0E0E0), Offset(26f, -21f), Offset(22f - pull, 0f), 1.2f)
    drawLine(Color(0xFFE0E0E0), Offset(22f - pull, 0f), Offset(26f, 21f), 1.2f)
    drawLine(SKIN, Offset(0f, -2f), Offset(22f - pull, 0f), 4f, StrokeCap.Round)
}

fun DrawScope.arrow() {
    drawLine(BROWN, Offset(-40f, 0f), Offset(30f, 0f), 3f)
    motif(36f, 0f, 22f, rotation = 90f) { heartShape(Color(0xFFE53935)) }
    drawLine(Color(0xFFE91E63), Offset(-40f, 0f), Offset(-48f, -6f), 2.5f)
    drawLine(Color(0xFFE91E63), Offset(-40f, 0f), Offset(-48f, 6f), 2.5f)
}

private val PUMPKIN_FACE = shape {
    moveTo(-18f, -8f); lineTo(-8f, -8f); lineTo(-13f, -18f); close()
    moveTo(8f, -8f); lineTo(18f, -8f); lineTo(13f, -18f); close()
    moveTo(-20f, 6f); lineTo(-12f, 14f); lineTo(-6f, 8f); lineTo(0f, 14f); lineTo(6f, 8f); lineTo(12f, 14f)
    lineTo(20f, 6f); quadraticTo(0f, 22f, -20f, 6f); close()
}

/** A carved pumpkin whose face flickers like a candle inside. */
fun DrawScope.pumpkin(f: Frame, salt: Int) {
    pumpkinLit(pumpkinFlicker(f, salt))
}

/** How bright the candle in pumpkin [salt] burns at the frame time, 0.3 to 1. */
fun pumpkinFlicker(f: Frame, salt: Int) = 0.65f + 0.35f * sin(f.s * 11f + salt) * sin(f.s * 7.3f + salt * 2)

/** A carved pumpkin whose face glows with [flicker] (0 to 1). */
fun DrawScope.pumpkinLit(flicker: Float) {
    val orange = Color(0xFFF57C00)
    drawRect(Color(0xFF558B2F), Offset(-4f, -44f), Size(8f, 14f))
    drawOval(Color(0xFFEF6C00), Offset(-42f, -32f), Size(40f, 62f))
    drawOval(Color(0xFFEF6C00), Offset(2f, -32f), Size(40f, 62f))
    drawOval(orange, Offset(-26f, -34f), Size(52f, 66f))
    drawPath(PUMPKIN_FACE, Color(0xFF3E2723))
    drawPath(PUMPKIN_FACE, Color(0xFFFFEB3B), flicker)
}

private val BAT = shape {
    moveTo(0f, -4f)
    lineTo(-12f, -12f); lineTo(-34f, -14f)
    quadraticTo(-28f, -6f, -30f, 4f); quadraticTo(-24f, -2f, -20f, 6f); quadraticTo(-12f, 0f, -6f, 8f)
    lineTo(6f, 8f)
    quadraticTo(12f, 0f, 20f, 6f); quadraticTo(24f, -2f, 30f, 4f); quadraticTo(28f, -6f, 34f, -14f)
    lineTo(12f, -12f); close()
}

fun DrawScope.bat(f: Frame, phase: Float, color: Color) {
    val flap = 0.3f + 0.7f * kotlin.math.abs(sin(f.s * 9f + phase))
    motif(0f, 0f, 100f) {
        scaleY(flap) { drawPath(BAT, color) }
    }
    drawOval(color, Offset(-6f, -10f), Size(12f, 18f))
    drawPath(BAT_EARS, color)
    drawCircle(Color(0xFFFFEB3B), 1.3f, Offset(-2.5f, -6f))
    drawCircle(Color(0xFFFFEB3B), 1.3f, Offset(2.5f, -6f))
}

private inline fun DrawScope.scaleY(factor: Float, block: DrawScope.() -> Unit) {
    scale(1f, factor, Offset.Zero) { block() }
}

private val BAT_EARS = shape { moveTo(-5f, -8f); lineTo(-4f, -15f); lineTo(-1f, -9f); moveTo(5f, -8f); lineTo(4f, -15f); lineTo(1f, -9f) }

private val GHOST = shape {
    moveTo(-20f, 26f); lineTo(-20f, -6f)
    cubicTo(-20f, -36f, 20f, -36f, 20f, -6f)
    lineTo(20f, 26f)
    quadraticTo(15f, 18f, 10f, 26f); quadraticTo(5f, 18f, 0f, 26f); quadraticTo(-5f, 18f, -10f, 26f)
    quadraticTo(-15f, 18f, -20f, 26f); close()
}

fun DrawScope.ghost(alpha: Float) {
    drawPath(GHOST, Color(0xFFFAFAFA), alpha)
    drawOval(BLACK, Offset(-10f, -14f), Size(6f, 9f), alpha)
    drawOval(BLACK, Offset(4f, -14f), Size(6f, 9f), alpha)
    drawOval(BLACK, Offset(-4f, -1f), Size(8f, 10f), alpha)
}

/** A cobweb in a corner: [dirX], [dirY] (±1) point from the corner into the area; [radius] px. */
fun DrawScope.cobweb(cx: Float, cy: Float, radius: Float, dirX: Float, dirY: Float, color: Color, alpha: Float) {
    val spokes = 5
    val rings = 4
    val stroke = radius * 0.012f + 0.6f
    for (k in 0 until spokes) {
        val a = (PI / 2 * k / (spokes - 1)).toFloat()
        drawLine(color, Offset(cx, cy), Offset(cx + cos(a) * radius * dirX, cy + sin(a) * radius * dirY), stroke, alpha = alpha)
    }
    for (r in 1..rings) {
        val rr = radius * r / rings
        for (k in 0 until spokes - 1) {
            val a0 = (PI / 2 * k / (spokes - 1)).toFloat()
            val a1 = (PI / 2 * (k + 1) / (spokes - 1)).toFloat()
            val mid = (a0 + a1) / 2
            val sagR = rr * 0.85f
            drawLine(color, Offset(cx + cos(a0) * rr * dirX, cy + sin(a0) * rr * dirY),
                Offset(cx + cos(mid) * sagR * dirX, cy + sin(mid) * sagR * dirY), stroke, alpha = alpha)
            drawLine(color, Offset(cx + cos(mid) * sagR * dirX, cy + sin(mid) * sagR * dirY),
                Offset(cx + cos(a1) * rr * dirX, cy + sin(a1) * rr * dirY), stroke, alpha = alpha)
        }
    }
}

private val CLOAK = shape { moveTo(-12f, 2f); lineTo(12f, 2f); lineTo(4f, -28f); close() }
private val WITCH_HAT = shape { moveTo(-8f, -36f); lineTo(16f, -36f); lineTo(14f, -58f); close() }

/** A witch on her broom, facing right, cape fluttering. */
fun DrawScope.witch(f: Frame) {
    drawLine(BROWN, Offset(-46f, 6f), Offset(44f, -4f), 4f, StrokeCap.Round)
    for (k in -3..3) {
        drawLine(Color(0xFFD7A86E), Offset(-44f, 6f), Offset(-64f, 6f + k * 4f + sin(f.s * 12f + k) * 1.5f), 2.5f, StrokeCap.Round)
    }
    val flutter = sin(f.s * 9f) * 4f
    drawLine(Color(0xFF4A148C), Offset(-6f, -18f), Offset(-28f, -10f + flutter), 6f, StrokeCap.Round)
    drawPath(CLOAK, BLACK)
    drawLine(BLACK, Offset(4f, 2f), Offset(10f, 14f), 4f, StrokeCap.Round)
    drawLine(Color(0xFFFF7043), Offset(0f, -32f), Offset(-8f, -22f), 2f)
    drawLine(Color(0xFFFF7043), Offset(2f, -31f), Offset(-6f, -18f), 2f)
    drawCircle(Color(0xFFC5E1A5), 7f, Offset(6f, -32f))
    drawCircle(BLACK, 1.3f, Offset(9f, -33f))
    drawPath(WITCH_HAT, BLACK)
    drawLine(BLACK, Offset(-10f, -36f), Offset(18f, -36f), 3f, StrokeCap.Round)
    drawLine(Color(0xFF7B1FA2), Offset(-6f, -38f), Offset(15f, -38f), 2f)
    drawLine(Color(0xFFC5E1A5), Offset(10f, -18f), Offset(20f, -4f), 3f, StrokeCap.Round)
}

/** A champagne flute on its own, bubbles rising; used in the easter eggs. */
fun DrawScope.flute(f: Frame) {
    drawPath(FLUTE_WINE, Color(0xFFFFE082))
    for (k in 0 until 3) {
        drawCircle(WHITE, 1.5f, Offset(-2f + k * 2f, -2f - wrap(f.s * 16f + k * 9f, 26f)), 0.8f)
    }
    drawPath(FLUTE, Color(0xFFECEFF1), style = STROKE_2)
    drawLine(Color(0xFFECEFF1), Offset(0f, 4f), Offset(0f, 32f), 2.5f)
    drawLine(Color(0xFFECEFF1), Offset(-10f, 32f), Offset(10f, 32f), 3f, StrokeCap.Round)
}

/**
 * A reindeer lying on its belly, Santa hat askew, eyes closed with delight, a glass of sparkling wine in its hoof; its
 * belly rests on y = 24.
 */
fun DrawScope.loungingReindeer(f: Frame, withFlute: Boolean = true) {
    val body = Color(0xFF8D5524)
    val dark = Color(0xFF6D4C41)
    val wag = sin(f.s * 3f) * 4f
    drawLine(dark, Offset(-40f, 6f), Offset(-48f, 0f + wag), 4f, StrokeCap.Round)
    drawOval(body, Offset(-42f, -4f), Size(70f, 28f))
    drawOval(Color(0xFFEFEBE9), Offset(-20f, 8f), Size(30f, 12f))
    drawOval(dark, Offset(-36f, 16f), Size(22f, 9f))
    drawOval(dark, Offset(6f, 16f), Size(22f, 9f))
    drawLine(body, Offset(18f, 2f), Offset(28f, -12f), 10f, StrokeCap.Round)
    drawCircle(body, 11f, Offset(30f, -18f))
    drawOval(body, Offset(34f, -20f), Size(15f, 10f))
    drawCircle(Color(0xFFE53935), 3.6f, Offset(49f, -15f))
    drawArc(BLACK, 200f, 140f, false, Offset(27f, -24f), Size(7f, 5f), style = STROKE_2)
    val antler = Color(0xFFD7CCC8)
    drawLine(antler, Offset(24f, -27f), Offset(16f, -40f), 2.5f, StrokeCap.Round)
    drawLine(antler, Offset(19f, -35f), Offset(11f, -38f), 2.5f, StrokeCap.Round)
    motif(32f, -31f, 100f, rotation = 25f) {
        drawPath(LOUNGE_HAT, RED)
        drawRect(WHITE, Offset(-11f, -2f), Size(22f, 4f))
        drawCircle(WHITE, 3.2f, Offset(10f, -18f))
    }
    drawLine(body, Offset(14f, 6f), Offset(38f, 2f), 6f, StrokeCap.Round)
    if (withFlute) motif(42f, -10f, 40f, rotation = loungeFluteTilt(f)) { flute(f) }
}

/** The tilt of the lounging reindeer's glass, which sways on its own beat. */
fun loungeFluteTilt(f: Frame) = -12f + sin(f.s * 2f) * 4f

private val LOUNGE_HAT = shape { moveTo(-11f, 0f); lineTo(11f, 0f); lineTo(9f, -18f); close() }

/** A snowman with top hat, carrot nose, scarf and stick arms, waving with the frame time. */
fun DrawScope.snowman(f: Frame) {
    val snow = Color(0xFFF5F9FF)
    val wave = sin(f.s * 3f) * 10f
    drawLine(BROWN, Offset(-14f, -2f), Offset(-34f, -16f), 3f, StrokeCap.Round)
    drawLine(BROWN, Offset(14f, -2f), Offset(34f, -22f + wave), 3f, StrokeCap.Round)
    drawCircle(snow, 24f, Offset(0f, 26f))
    drawCircle(Color(0xFFB0BEC5), 24f, Offset(0f, 26f), style = STROKE_2)
    drawCircle(snow, 17f, Offset(0f, -6f))
    drawCircle(Color(0xFFB0BEC5), 17f, Offset(0f, -6f), style = STROKE_2)
    drawCircle(snow, 12f, Offset(0f, -30f))
    drawCircle(Color(0xFFB0BEC5), 12f, Offset(0f, -30f), style = STROKE_2)
    drawRect(RED, Offset(-13f, -22f), Size(26f, 5f))
    drawRect(RED, Offset(4f, -20f), Size(6f, 14f))
    drawCircle(BLACK, 1.6f, Offset(-4f, -33f))
    drawCircle(BLACK, 1.6f, Offset(4f, -33f))
    drawPath(CARROT, Color(0xFFFF7043))
    for (k in 0 until 3) drawCircle(BLACK, 2f, Offset(0f, -2f + k * 8f))
    drawRect(BLACK, Offset(-9f, -56f), Size(18f, 16f))
    drawLine(BLACK, Offset(-14f, -40f), Offset(14f, -40f), 3f)
    drawRect(RED, Offset(-9f, -45f), Size(18f, 3f))
}

private val CARROT = shape { moveTo(0f, -31f); lineTo(14f, -28f); lineTo(0f, -26f); close() }

/** A stack of three presents. */
fun DrawScope.presentStack() {
    motif(-16f, 22f, 52f) { present(Color(0xFFC62828), Color(0xFFFFD54F)) }
    motif(18f, 26f, 42f) { present(Color(0xFF1565C0), Color(0xFFE0E0E0)) }
    motif(2f, -10f, 40f) { present(Color(0xFF2E7D32), Color(0xFFE53935)) }
}

private val TRAILER = shape {
    moveTo(-34f, -10f); lineTo(-34f, 10f); lineTo(30f, 10f); lineTo(30f, -10f); lineTo(22f, -10f); lineTo(22f, 2f)
    lineTo(-26f, 2f); lineTo(-26f, -10f); close()
}

/** Santa's trailer: a little sleigh piled with presents, on golden runners. */
fun DrawScope.presentTrailer() {
    motif(-12f, -16f, 34f) { present(Color(0xFF1565C0), Color(0xFFFFD54F)) }
    motif(12f, -18f, 30f) { present(Color(0xFFAD1457), Color(0xFFE0E0E0)) }
    motif(0f, -38f, 26f) { present(Color(0xFF2E7D32), Color(0xFFE53935)) }
    drawPath(TRAILER, Color(0xFF2E7D32))
    drawLine(GOLD, Offset(-34f, -1f), Offset(30f, -1f), 2.5f)
    drawPath(RUNNER, GOLD, style = STROKE_3)
    drawLine(GOLD, Offset(-26f, 10f), Offset(-26f, 20f), 3f)
    drawLine(GOLD, Offset(18f, 10f), Offset(18f, 20f), 3f)
}

/** A sparkling wine bottle in a cooler; every few seconds the cork pops and flies up in an arc, foam spilling. */
fun DrawScope.poppingBottle(f: Frame) {
    poppingBottleBody()
    poppingBottleCork(f)
}

/** The bottle in its cooler, without the cork. */
fun DrawScope.poppingBottleBody() {
    drawRect(Color(0xFFB0BEC5), Offset(-24f, 8f), Size(48f, 34f))
    drawRect(Color(0xFF90A4AE), Offset(-24f, 8f), Size(48f, 5f))
    drawRoundRect(Color(0xFF1B5E20), Offset(-10f, -26f), Size(20f, 50f), androidx.compose.ui.geometry.CornerRadius(6f))
    drawRect(Color(0xFF1B5E20), Offset(-4f, -44f), Size(8f, 20f))
    drawRect(GOLD, Offset(-5f, -46f), Size(10f, 10f))
    drawRect(Color(0xFFFFF8E1), Offset(-8f, -10f), Size(16f, 14f))
}

/** The cork flying off and the foam, every five seconds. */
fun DrawScope.poppingBottleCork(f: Frame) {
    val cycle = wrap(f.s, 5f) / 5f
    if (cycle < 0.45f) {
        val p = cycle / 0.45f
        drawCircle(Color(0xFFD7A86E), 4f, Offset(-50f * p, -50f - 70f * p + 90f * p * p))
        for (k in 0 until 6) {
            drawCircle(Color.White, 3f + k * 0.4f, Offset(-2f + sin(k * 2f) * 6f * p, -50f - k * 5f * p), 1f - p)
        }
    }
}

/** A nest of twigs full of painted eggs. */
fun DrawScope.nest() {
    motif(-12f, -6f, 30f) { egg(0) }
    motif(10f, -8f, 30f) { egg(2) }
    motif(-1f, -12f, 30f) { egg(4) }
    drawOval(Color(0xFF8D6E63), Offset(-34f, -4f), Size(68f, 26f))
    for (k in 0 until 9) {
        drawLine(Color(0xFF5D4037), Offset(-30f + k * 7f, -2f), Offset(-26f + k * 6f, 18f), 2f)
        drawLine(Color(0xFFA1887F), Offset(-32f, 4f + (k % 3) * 5f), Offset(32f, 2f + (k % 4) * 4f), 1.5f)
    }
}
