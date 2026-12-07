package at.elitezettl.kanban.client.season

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Sprite ids (see [sprite]): one per motif, the variant tells colours and salts apart.
const val SPRITE_RISING_HEART = 1
private const val SPRITE_FIR = 2
private const val SPRITE_PRESENT = 3
private const val SPRITE_CANE = 4
private const val SPRITE_SLEIGH = 5
private const val SPRITE_REINDEER = 6
private const val SPRITE_CHRISTKIND = 7
private const val SPRITE_BAUBLE = 8
private const val SPRITE_SNOWFLAKE = 9
private const val SPRITE_STAR = 10
private const val SPRITE_LOUNGE = 11
private const val SPRITE_FLUTE = 12
private const val SPRITE_SNOWMAN = 13
private const val SPRITE_PRESENT_STACK = 14
private const val SPRITE_TRAILER = 15
private const val SPRITE_PIG = 16
private const val SPRITE_CLOVER = 17
private const val SPRITE_SWEEP = 18
private const val SPRITE_HORSESHOE = 19
private const val SPRITE_CHAMPAGNE = 20
private const val SPRITE_ROCKET = 21
private const val SPRITE_BOTTLE = 22
private const val SPRITE_BUNNY = 23
private const val SPRITE_EGG = 24
private const val SPRITE_CHICK = 25
private const val SPRITE_WILLOW = 26
private const val SPRITE_BUTTERFLY = 27
private const val SPRITE_NEST = 28
private const val SPRITE_MASK = 29
private const val SPRITE_KRAPFEN = 30
private const val SPRITE_HEART = 31
private const val SPRITE_ROSE = 32
private const val SPRITE_CUPID = 33
private const val SPRITE_ARROW = 34
private const val SPRITE_PUMPKIN = 35
private const val SPRITE_GHOST = 36
private const val SPRITE_BAT = 37
private const val SPRITE_WITCH = 38
private const val SPRITE_HEART_PAIR = 39

/** Steps of a pumpkin's candle and of Cupid's pull, each a sprite of its own. */
private const val GLOW_STEPS = 8

private val PENNANT = Path().apply { moveTo(-50f, -50f); lineTo(50f, -50f); lineTo(0f, 50f); close() }

/** How long the swing of the bunting takes, in seconds. */
private const val BUNTING_PERIOD = (2 * kotlin.math.PI / 1.3).toFloat()

/** A line of pennants across the header's bottom padding, swinging a little: the line still, the pennants as a band. */
private fun DrawScope.bunting(f: Frame, colors: List<Color>, band: Float) {
    val y = size.height - band
    val piece = band * 0.9f
    val step = piece * 1.3f
    val count = (size.width / step).toInt()
    if (f.still) {
        drawLine(Color(0xFF9E9E9E), Offset(0f, y - piece * 0.5f), Offset(size.width, y - piece * 0.5f), band * 0.08f + 0.5f)
        return
    }
    phaseBand(f, BAND_BUNTING, BUNTING_PERIOD) { at ->
        for (k in 0 until count) {
            motif(k * step + step / 2, y, piece, rotation = sin(at.s * 1.3f + k * 0.7f) * 6f) {
                drawPath(PENNANT, colors[k % colors.size])
            }
        }
    }
}

/** A wavy line in changing colours along a lane's top band; frame pass only. */
private fun DrawScope.wavyBand(f: Frame, edge: Float, colors: List<Color>, salt: Int) {
    if (f.still) return
    val segments = (size.width / (edge * 0.8f)).toInt().coerceAtLeast(2)
    val step = size.width / segments
    var px = 0f
    var py = edge * 0.5f
    for (k in 1..segments) {
        val x = k * step
        val y = edge * 0.5f + sin(k * 0.9f + f.s * 2f + salt) * edge * 0.25f
        drawLine(colors[(k + salt) % colors.size], Offset(px, py), Offset(x, y), edge * 0.28f, StrokeCap.Round)
        px = x
        py = y
    }
}

/** Small dots in changing colours lying on a lane's bottom band; still. */
private fun DrawScope.dotsOnBottom(f: Frame, edge: Float, colors: List<Color>, salt: Int) {
    if (!f.still) return
    val count = (size.width / (edge * 1.2f)).toInt()
    for (k in 0 until count) {
        val x = (k + rnd(k, salt)) * edge * 1.2f
        val y = size.height - edge * (0.25f + 0.4f * rnd(k, salt + 1))
        drawCircle(colors[(k + salt) % colors.size], edge * 0.18f, Offset(x, y))
    }
}

/** Streamers hanging from the top edge, [spacing] px apart; frame pass only. */
private fun DrawScope.streamers(f: Frame, spacing: Float, width: Float, colors: List<Color>, salt: Int) {
    val count = (size.width / spacing).toInt()
    for (k in 0 until count) {
        streamer(f, (k + 0.5f) * size.width / count, 0f, size.height * (0.5f + 0.4f * rnd(k, salt)), width, colors[k % colors.size], k)
    }
}

private fun dp(f: Frame, value: Float) = value * f.density

/** The band in the header's bottom padding the garland lines use, about 5 dp above the edge. */
private fun headerBand(f: Frame) = dp(f, 5f)

private val BROWN_NOSE = Color(0xFF6D4C41)
private val RED_NOSE = Color(0xFFE53935)
private val STAR_GOLD = Color(0xFFFFD54F)
private val STAR_PALE = Color(0xFFFFE082)

private fun DrawScope.reindeerSprite(f: Frame, x: Float, y: Float, size: Float, phase: Float, red: Boolean, flip: Boolean = false, unit: Float = 1f) =
    sprite(f, SPRITE_REINDEER, if (red) 1 else 0, x, y, size, flip = flip, period = REINDEER_PERIOD, offset = phase / 10f, unit = unit) {
        reindeer(it, phase, if (red) RED_NOSE else BROWN_NOSE)
    }

private fun DrawScope.starSprite(f: Frame, x: Float, y: Float, size: Float, pale: Boolean, alpha: Float, unit: Float = 1f) =
    sprite(f, SPRITE_STAR, if (pale) 1 else 0, x, y, size, alpha = alpha, unit = unit) { starShape(if (pale) STAR_PALE else STAR_GOLD) }

private fun DrawScope.eggSprite(f: Frame, x: Float, y: Float, size: Float, colorIndex: Int, rotation: Float = 0f) =
    sprite(f, SPRITE_EGG, colorIndex % EGG_COLORS.size, x, y, size, rotation = rotation) { egg(colorIndex) }

private fun DrawScope.butterflySprite(f: Frame, x: Float, y: Float, size: Float, colorIndex: Int, phase: Float, rotation: Float = 0f, alpha: Float = 1f) =
    sprite(f, SPRITE_BUTTERFLY, colorIndex, x, y, size, rotation = rotation, alpha = alpha, period = BUTTERFLY_PERIOD, offset = phase / 7f) {
        butterfly(it, EGG_COLORS[colorIndex], phase)
    }

private fun DrawScope.heartSprite(f: Frame, x: Float, y: Float, size: Float, color: Color, alpha: Float = 1f, zoom: Float = 1f) =
    sprite(f, SPRITE_HEART, colorVariant(color), x, y, size, alpha = alpha, zoom = zoom) { heartShape(color) }

private fun DrawScope.pumpkinSprite(f: Frame, x: Float, y: Float, size: Float, salt: Int) {
    val step = (pumpkinFlicker(f, salt).coerceIn(0f, 1f) * GLOW_STEPS).toInt().coerceAtMost(GLOW_STEPS - 1)
    sprite(f, SPRITE_PUMPKIN, step, x, y, size) { pumpkinLit((step + 0.5f) / GLOW_STEPS) }
}

private fun DrawScope.batSprite(f: Frame, x: Float, y: Float, size: Float, phase: Float, color: Color, alpha: Float = 1f) =
    sprite(f, SPRITE_BAT, 0, x, y, size, alpha = alpha, period = BAT_PERIOD, offset = phase / 9f) { bat(it, phase, color) }

object ChristmasScene : Scene() {
    override val flyByCount = 2

    private fun snow(f: Frame) = if (f.dark) Color.White else Color(0xFF9DB7D5)

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        if (f.dark) stars(f, 70, 11, Color(0xFFFFF8E1), dp(f, 1.6f), 0.9f)
        snowfall(f, 90, 21, snow(f), dp(f, 3.2f), 0.9f)
        if (f.still) return
        forEachGap(layout) { i, x, width, top, bottom ->
            val sz = min(width * 2.2f, dp(f, 40f))
            sprite(f, SPRITE_CANE, 0, x, bottom - sz * 0.48f, sz) { candyCane() }
            sprite(f, SPRITE_SNOWFLAKE, 0, x, top + (bottom - top) * 0.3f, width * 1.1f, rotation = f.s * 12f + i * 30f) {
                snowflake(snow(it), 0.9f)
            }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        snowfall(f, 22, 40 + lane, snow(f), dp(f, 2.6f), 0.35f)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        garland(f, edge, size.width - edge, edge * 0.35f, edge * 0.4f, lights = true, baubles = false, salt = lane)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        if (!f.still) return
        val drift = if (f.dark) Color(0xFFECEFF1) else Color(0xFFD6E6F5)
        val count = (size.width / (edge * 2.5f)).toInt() + 1
        for (k in 0 until count) {
            val x = k * edge * 2.5f + rnd(k, lane) * edge
            val w = edge * (2.4f + rnd(k, lane + 9) * 1.4f)
            val h = edge * (0.7f + rnd(k, lane + 5) * 0.5f)
            drawOval(drift, Offset(x - w / 2, size.height - h), Size(w, h * 2))
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        snowfall(f, 30, 61, snow(f), dp(f, 2.4f), 0.6f)
        val sz = size.height * 0.78f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 8) {
                0 -> sprite(f, SPRITE_FIR, k, x, y, sz * 0.95f, period = FIR_PERIOD) { firTree(it, k) }
                1 -> sprite(f, SPRITE_PRESENT, 0, x, y + sz * 0.1f, sz * 0.7f) { present(Color(0xFFC62828), Color(0xFFFFD54F)) }
                2 -> sprite(f, SPRITE_CANE, 0, x, y, sz * 0.9f) { candyCane() }
                3 -> sprite(f, SPRITE_SLEIGH, 0, x, y, sz, period = SLEIGH_PERIOD) { santaSleigh(it) }
                4 -> reindeerSprite(f, x, y, sz * 0.9f, k.toFloat(), red = true)
                5 -> sprite(f, SPRITE_CHRISTKIND, 0, x, y, sz, period = CHRISTKIND_PERIOD) { christkind(it) }
                6 -> sprite(f, SPRITE_PRESENT, 1, x, y + sz * 0.1f, sz * 0.7f) { present(Color(0xFF2E7D32), Color(0xFFE53935)) }
                else -> sprite(f, SPRITE_BAUBLE, k % BAUBLE_COLORS.size, x, y, sz * 0.6f) { bauble(BAUBLE_COLORS[k % BAUBLE_COLORS.size]) }
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        val band = headerBand(f)
        garland(f, 0f, size.width, size.height - band, dp(f, 3.5f), lights = true, baubles = true, salt = 3)
    }

    override fun DrawScope.bullet() {
        bauble(BAUBLE_COLORS[0])
    }

    /** Lies on the button's top edge: the reindeer with its glass, on `Löschen` a snowman leaning on it. */
    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 1.25f
        if (variant == 0) {
            val x = size.width * 0.72f
            val y = -sz * 0.22f
            val u = sz / 100f
            sprite(f, SPRITE_LOUNGE, 0, x, y, sz, period = LOUNGE_PERIOD) { loungingReindeer(it, withFlute = false) }
            sprite(f, SPRITE_FLUTE, 0, x + 42f * u, y - 10f * u, 40f * u, rotation = loungeFluteTilt(f), period = FLUTE_PERIOD) { flute(it) }
        } else {
            sprite(f, SPRITE_SNOWMAN, 0, size.width * 0.15f, -sz * 0.4f, sz, rotation = -12f, period = SNOWMAN_PERIOD) { snowman(it) }
        }
    }

    override val boardFlyByCount = 2

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            if (index == 0) {
                // Santa's sleigh with four reindeer ahead and the present trailer behind, climbing to the right
                val u = sz / 100f
                motif(x, y, sz, rotation = -14f) {
                    for (k in 1..10) starSprite(f, -170f - k * 22f, 20f + sin(k + f.s * 4f) * 8f, 14f, pale = false, alpha = 1f - k / 11f, unit = u)
                    drawLine(BROWN_NOSE, Offset(-80f, -6f), Offset(-46f, -8f), 2f)
                    sprite(f, SPRITE_TRAILER, 0, -120f, 0f, 90f, unit = u) { presentTrailer() }
                    drawLine(BROWN_NOSE, Offset(4f, -20f), Offset(240f, -14f), 2f)
                    sprite(f, SPRITE_SLEIGH, 0, 0f, 0f, 100f, period = SLEIGH_PERIOD, unit = u) { santaSleigh(it) }
                    reindeerSprite(f, 105f, -2f, 80f, 0f, red = false, unit = u)
                    reindeerSprite(f, 125f, 8f, 80f, 0.7f, red = false, unit = u)
                    reindeerSprite(f, 195f, -8f, 80f, 1.4f, red = false, unit = u)
                    reindeerSprite(f, 215f, 2f, 80f, 2.1f, red = true, unit = u)
                }
            } else {
                for (k in 1..14) {
                    starSprite(f, x - sz * 0.3f * k, y + sz * 0.3f * k * 0.4f + sin(k + f.s * 3f) * sz * 0.15f, sz * (0.2f - k * 0.01f), pale = true, alpha = 1f - k / 15f)
                }
                sprite(f, SPRITE_CHRISTKIND, 0, x, y, sz * 1.2f, period = CHRISTKIND_PERIOD) { christkind(it) }
            }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        snowfall(f, 26, 91, snow(f), 2.6f * f.density, 0.7f)
        val h = size.height
        if (f.still) {
            drawOval(if (f.dark) Color(0xFFECEFF1) else Color(0xFFDDEAF6), Offset(-h * 0.2f, h * 0.86f), Size(size.width + h * 0.4f, h * 0.3f))
            return
        }
        sprite(f, SPRITE_FIR, 3, size.width * 0.18f, h * 0.55f, h * 0.75f, period = FIR_PERIOD) { firTree(it, 3) }
        sprite(f, SPRITE_SNOWMAN, 0, size.width * 0.42f, h * 0.6f, h * 0.65f, period = SNOWMAN_PERIOD) { snowman(it) }
        sprite(f, SPRITE_PRESENT_STACK, 0, size.width * 0.65f, h * 0.72f, h * 0.45f) { presentStack() }
        reindeerSprite(f, size.width * 0.86f, h * 0.68f, h * 0.55f, 0f, red = true, flip = true)
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            if (index == 0) {
                for (k in 1..6) {
                    starSprite(f, x - sz * 0.45f * k, y + sz * 0.12f + sin(k + f.s * 4f) * sz * 0.05f, sz * 0.12f, pale = false, alpha = 1f - k / 7f)
                }
                drawLine(BROWN_NOSE, Offset(x + sz * 0.05f, y - sz * 0.2f), Offset(x + sz * 1.6f, y - sz * 0.08f), sz * 0.02f)
                reindeerSprite(f, x + sz * 2.05f, y - sz * 0.05f, sz * 0.8f, 1.3f, red = false)
                reindeerSprite(f, x + sz * 1.25f, y, sz * 0.8f, 0f, red = false)
                reindeerSprite(f, x + sz * 2.85f, y - sz * 0.1f, sz * 0.8f, 2.1f, red = true)
                sprite(f, SPRITE_SLEIGH, 0, x, y, sz, period = SLEIGH_PERIOD) { santaSleigh(it) }
            } else {
                for (k in 1..8) {
                    val ty = y + sin(k * 1.1f + f.s * 3f) * sz * 0.12f
                    starSprite(f, x - sz * 0.35f * k, ty, sz * (0.16f - k * 0.012f), pale = true, alpha = 1f - k / 9f)
                }
                sprite(f, SPRITE_CHRISTKIND, 0, x, y, sz, period = CHRISTKIND_PERIOD) { christkind(it) }
            }
        }
    }
}

private val NEW_YEAR_BUNTING = listOf(Color(0xFFFFC107), Color(0xFF212121), Color(0xFFE53935), Color(0xFFFFF8E1))

object NewYearScene : Scene() {
    override val flyByCount = 2

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        fireworks(f, 5, bursts = 2, radius = min(size.width, size.height) * 0.16f, alpha = if (f.dark) 0.45f else 0.35f)
        confetti(f, 50, 17, dp(f, 7f), 0.8f)
        if (f.still) return
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 2f, dp(f, 34f))
            if (i % 2 == 0) {
                sprite(f, SPRITE_CLOVER, 0, x, bottom - sz * 0.5f, sz) { clover() }
            } else {
                sprite(f, SPRITE_HORSESHOE, 0, x, bottom - sz * 0.5f, sz) { horseshoe() }
            }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        // Capped, so a wide area (the card dialog) gets small bursts too, never one behind all of its text
        fireworks(f, 30 + lane, bursts = 1, radius = min(size.width * 0.35f, dp(f, 90f)), alpha = 0.13f, period = 2300L)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        wavyBand(f, edge, CONFETTI_COLORS, lane)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        dotsOnBottom(f, edge, CONFETTI_COLORS, lane)
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        streamers(f, dp(f, 70f), dp(f, 2f), CONFETTI_COLORS, 3)
        confetti(f, 26, 71, dp(f, 5f), 0.8f)
        val sz = size.height * 0.75f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 6) {
                0 -> sprite(f, SPRITE_PIG, 0, x, y, sz) { luckyPig() }
                1 -> sprite(f, SPRITE_CLOVER, 0, x, y, sz * 0.8f) { clover() }
                2 -> sprite(f, SPRITE_SWEEP, 0, x, y, sz, period = SWEEP_PERIOD) { chimneySweep(it) }
                3 -> sprite(f, SPRITE_HORSESHOE, 0, x, y, sz * 0.75f) { horseshoe() }
                4 -> sprite(f, SPRITE_CHAMPAGNE, 0, x, y, sz, period = CHAMPAGNE_PERIOD) { champagne(it) }
                else -> sprite(f, SPRITE_CLOVER, 0, x, y, sz * 0.7f) { clover() }
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        bunting(f, NEW_YEAR_BUNTING, headerBand(f))
    }

    override fun DrawScope.bullet() {
        clover()
    }

    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 0.95f
        if (variant == 0) {
            val x = size.width * 0.72f
            val y = -sz * 0.18f
            val u = sz / 100f
            sprite(f, SPRITE_PIG, 0, x, y, sz) { luckyPig() }
            sprite(f, SPRITE_FLUTE, 0, x + 44f * u, y - 26f * u, 40f * u, rotation = 10f, period = FLUTE_PERIOD) { flute(it) }
        } else {
            sprite(f, SPRITE_CLOVER, 0, size.width * 0.2f, -sz * 0.3f, sz * 0.9f, rotation = -20f) { clover() }
        }
    }

    override val boardFlyByCount = 2

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        if (index == 0) {
            boardAcross(f, progress) { x, y, sz ->
                // The chimney sweep riding a big rocket, the lucky pig holding on behind
                val u = sz / 100f
                motif(x, y, sz, rotation = -20f) {
                    for (k in 1..8) drawCircle(CONFETTI_COLORS[k % CONFETTI_COLORS.size], 4f, Offset(-70f - k * 14f, sin(k + f.s * 9f) * 8f), 1f - k / 9f)
                    sprite(f, SPRITE_ROCKET, 0, 0f, 0f, 150f, rotation = 90f, period = ROCKET_PERIOD, unit = u) { rocket(it, Color(0xFFE53935)) }
                    sprite(f, SPRITE_SWEEP, 0, -4f, -34f, 70f, period = SWEEP_PERIOD, unit = u) { chimneySweep(it) }
                    sprite(f, SPRITE_PIG, 0, -48f, -22f, 55f, unit = u) { luckyPig() }
                }
            }
        } else {
            // A big rocket rises and bursts over the board
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val top = h * 0.3f
            if (progress < 0.4f) {
                val p = progress / 0.4f
                val sz = min(h * 0.12f, 120f * f.density)
                sprite(f, SPRITE_ROCKET, 1, cx - w * 0.15f * (1f - p), h * 1.05f - (h * 1.05f - top) * p, sz, rotation = 15f * (1f - p), period = ROCKET_PERIOD) {
                    rocket(it, Color(0xFF1E88E5))
                }
            } else {
                val age = (progress - 0.4f) / 0.6f
                val r = min(w, h) * 0.32f * (1f - (1f - age) * (1f - age))
                for (ring in 1..3) {
                    for (j in 0 until 24) {
                        val a = j * 0.2618f + ring
                        drawCircle(CONFETTI_COLORS[(j + ring) % CONFETTI_COLORS.size], (5f - ring) * f.density,
                            Offset(cx + cos(a) * r * ring / 3f, top + sin(a) * r * ring / 3f + age * age * h * 0.08f), 1f - age)
                    }
                }
            }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        confetti(f, 20, 93, 5f * f.density, 0.8f)
        if (f.still) return
        val h = size.height
        val bx = size.width * 0.2f
        val by = h * 0.62f
        val bs = h * 0.6f
        sprite(f, SPRITE_BOTTLE, 0, bx, by, bs) { poppingBottleBody() }
        motif(bx, by, bs) { poppingBottleCork(f) }
        sprite(f, SPRITE_PIG, 0, size.width * 0.45f, h * 0.7f, h * 0.55f) { luckyPig() }
        sprite(f, SPRITE_SWEEP, 0, size.width * 0.68f, h * 0.6f, h * 0.65f, period = SWEEP_PERIOD) { chimneySweep(it) }
        sprite(f, SPRITE_CLOVER, 0, size.width * 0.88f, h * 0.68f, h * 0.45f) { clover() }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        if (index == 0) {
            flyAcross(f, progress) { x, y, sz ->
                sprite(f, SPRITE_SWEEP, 0, x, y, sz, period = SWEEP_PERIOD) { chimneySweep(it) }
                val px = x + sz * 1.1f
                val py = y + sz * 0.1f + sin(f.s * 6f) * sz * 0.06f
                motif(px, py, sz * 0.8f) { drawOval(Color.White, Offset(-14f, -40f), Size(18f, 14f + 8f * abs(sin(f.s * 10f)))) }
                sprite(f, SPRITE_PIG, 0, px, py, sz * 0.8f) { luckyPig() }
            }
        } else {
            val w = size.width
            val h = size.height
            val sz = h * 0.6f
            for (k in 0 until 3) {
                val p = (progress * 1.3f - k * 0.15f).coerceIn(0f, 1f)
                if (p <= 0f) continue
                val x = w * (0.08f + k * 0.12f) + w * 0.7f * p
                val y = h * 1.1f - h * 0.8f * p
                if (p < 0.85f) {
                    sprite(f, SPRITE_ROCKET, 2 + k, x, y, sz, rotation = 55f, period = ROCKET_PERIOD) { rocket(it, CONFETTI_COLORS[k * 2]) }
                    for (j in 1..5) drawCircle(STAR_GOLD, sz * 0.03f, Offset(x - j * sz * 0.12f, y + j * sz * 0.09f), 1f - j / 6f)
                } else {
                    val age = (p - 0.85f) / 0.15f
                    for (j in 0 until 12) {
                        val a = j * 0.5236f
                        drawCircle(CONFETTI_COLORS[(j + k) % CONFETTI_COLORS.size], sz * 0.04f,
                            Offset(x + cos(a) * sz * 0.6f * age, y + sin(a) * sz * 0.6f * age), 1f - age)
                    }
                }
            }
        }
    }
}

object EasterScene : Scene() {
    override val flyByCount = 1

    private fun grassColor(f: Frame) = if (f.dark) Color(0xFF558B2F) else Color(0xFF7CB342)

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        grass(f, dp(f, 14f), 3, grassColor(f))
        if (f.still) return
        for (k in 0 until 7) {
            val x = wrap(rnd(k, 1) * size.width + f.s * (14f + rnd(k, 2) * 18f) * f.density, size.width + dp(f, 40f)) - dp(f, 20f)
            val y = (0.15f + 0.7f * rnd(k, 3)) * size.height + sin(f.s * 1.3f + k) * dp(f, 26f)
            butterflySprite(f, x, y, dp(f, 22f), k % EGG_COLORS.size, k.toFloat(), rotation = sin(f.s + k) * 15f)
        }
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 1.5f, dp(f, 22f))
            eggSprite(f, x, bottom - sz * 0.4f, sz, i)
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        if (f.still) return
        for (k in 0 until 2) {
            val i = lane * 3 + k
            val x = wrap(rnd(i, 4) * size.width + f.s * 16f * f.density, size.width)
            val y = (0.3f + 0.6f * rnd(i, 5)) * size.height + sin(f.s * 1.1f + i) * dp(f, 30f)
            butterflySprite(f, x, y, dp(f, 24f), i % EGG_COLORS.size, i.toFloat(), alpha = 0.3f)
        }
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        motifChain(f, edge, size.width - edge, edge * 0.15f, edge * 0.7f, Color(0xFFBCAAA4), lane) { egg(it) }
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        grass(f, edge, lane, grassColor(f))
        if (f.still) return
        val count = (size.width / (edge * 6f)).toInt()
        for (k in 0 until count) {
            eggSprite(f, (k + 0.5f + rnd(k, lane) * 0.4f) * edge * 6f, size.height - edge * 0.45f, edge * 0.85f, k + lane)
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val sz = size.height * 0.8f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 6) {
                0 -> sprite(f, SPRITE_BUNNY, 0, x, y, sz, period = BUNNY_PERIOD) { bunny(it, basket = false) }
                1 -> eggSprite(f, x, y, sz * 0.55f, k)
                2 -> sprite(f, SPRITE_CHICK, 0, x, y, sz * 0.8f, period = CHICK_PERIOD) { chick(it) }
                3 -> sprite(f, SPRITE_WILLOW, 0, x, y, sz) { pussyWillow() }
                4 -> eggSprite(f, x, y, sz * 0.55f, k + 2)
                else -> butterflySprite(f, x, y, sz * 0.7f, k % EGG_COLORS.size, k.toFloat())
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        val band = headerBand(f)
        motifChain(f, 0f, size.width, size.height - band * 1.4f, band * 1.1f, Color(0xFFBCAAA4), 0) { egg(it) }
    }

    override fun DrawScope.bullet() {
        egg(0)
    }

    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 0.9f
        if (variant == 0) {
            sprite(f, SPRITE_CHICK, 0, size.width * 0.72f, -sz * 0.3f, sz, period = CHICK_PERIOD) { chick(it) }
        } else {
            eggSprite(f, size.width * 0.2f, -sz * 0.32f, sz * 0.6f, 1, rotation = -15f)
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        val w = size.width
        val h = size.height
        val sz = min(h * 0.16f, 150f * f.density)
        val x = -sz * 2f + (w + sz * 4f) * progress
        val hop = abs(sin(progress * 60f)) * sz * 0.8f
        // Eggs dropped along the way lie behind the bunny
        for (k in 1..6) {
            val ex = x - k * sz * 1.4f
            if (ex > 0) eggSprite(f, ex, h - sz * 0.35f, sz * 0.35f, k)
        }
        sprite(f, SPRITE_BUNNY, 1, x, h - sz * 0.55f - hop, sz, period = BUNNY_PERIOD) { bunny(it, basket = true) }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        val h = size.height
        grass(f, h * 0.18f, 9, grassColor(f))
        if (f.still) return
        sprite(f, SPRITE_BUNNY, 0, size.width * 0.2f, h * 0.62f, h * 0.7f, period = BUNNY_PERIOD) { bunny(it, basket = false) }
        sprite(f, SPRITE_NEST, 0, size.width * 0.45f, h * 0.78f, h * 0.45f) { nest() }
        sprite(f, SPRITE_CHICK, 0, size.width * 0.68f, h * 0.68f, h * 0.5f, period = CHICK_PERIOD) { chick(it) }
        sprite(f, SPRITE_WILLOW, 0, size.width * 0.88f, h * 0.55f, h * 0.7f) { pussyWillow() }
        butterflySprite(f, size.width * 0.55f + sin(f.s) * size.width * 0.2f, h * 0.25f + sin(f.s * 2f) * h * 0.1f, h * 0.25f, 4, 0f)
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress, scaleOfHeight = 0.75f) { x, y, sz ->
            val hop = abs(sin(progress * 40f)) * size.height * 0.18f
            sprite(f, SPRITE_BUNNY, 1, x, y - hop + size.height * 0.08f, sz, period = BUNNY_PERIOD) { bunny(it, basket = true) }
        }
    }
}

private val CARNIVAL_BUNTING = listOf(Color(0xFFE91E63), Color(0xFFFFEB3B), Color(0xFF00BCD4), Color(0xFF8BC34A), Color(0xFF9C27B0))
private val MASK_PURPLE = Color(0xFF7B1FA2)
private val MASK_TEAL = Color(0xFF00897B)

object CarnivalScene : Scene() {
    override val flyByCount = 1

    private fun DrawScope.mask(f: Frame, x: Float, y: Float, size: Float, teal: Boolean, rotation: Float = 0f) =
        sprite(f, SPRITE_MASK, if (teal) 1 else 0, x, y, size, rotation = rotation) { carnivalMask(if (teal) MASK_TEAL else MASK_PURPLE) }

    private fun DrawScope.krapfenSprite(f: Frame, x: Float, y: Float, size: Float) = sprite(f, SPRITE_KRAPFEN, 0, x, y, size) { krapfen() }

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        confetti(f, 80, 9, dp(f, 7f), 0.85f)
        forEachGap(layout) { i, x, width, top, bottom ->
            streamer(f, x, top, (bottom - top) * 0.35f, width * 0.22f, CARNIVAL_BUNTING[i % CARNIVAL_BUNTING.size], i)
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        confetti(f, 16, 50 + lane, dp(f, 6f), 0.3f)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        wavyBand(f, edge, CARNIVAL_BUNTING, lane)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        dotsOnBottom(f, edge, CONFETTI_COLORS, lane)
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        streamers(f, dp(f, 60f), dp(f, 2.2f), CARNIVAL_BUNTING, 7)
        confetti(f, 30, 77, dp(f, 5f), 0.8f)
        val sz = size.height * 0.75f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 4) {
                0 -> mask(f, x, y, sz, teal = false)
                1 -> krapfenSprite(f, x, y, sz * 0.7f)
                2 -> mask(f, x, y, sz, teal = true)
                else -> krapfenSprite(f, x, y, sz * 0.6f)
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        bunting(f, CARNIVAL_BUNTING, headerBand(f))
    }

    override fun DrawScope.bullet() {
        starShape(CARNIVAL_BUNTING[0])
    }

    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 0.9f
        if (variant == 0) {
            mask(f, size.width * 0.72f, -sz * 0.18f, sz, teal = false)
        } else {
            krapfenSprite(f, size.width * 0.2f, -sz * 0.3f, sz * 0.6f)
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            var px = x
            var py = y
            for (k in 1..60) {
                val nx = x - k * sz * 0.12f
                val ny = y + k * sz * 0.04f + sin(k * 0.35f - f.s * 6f) * sz * 0.35f
                drawLine(CARNIVAL_BUNTING[(k / 4) % CARNIVAL_BUNTING.size], Offset(px, py), Offset(nx, ny), sz * 0.09f, StrokeCap.Round)
                px = nx
                py = ny
            }
            mask(f, x, y, sz * 0.8f, teal = true, rotation = sin(f.s * 4f) * 15f)
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        confetti(f, 26, 95, 5f * f.density, 0.8f)
        if (f.still) return
        val h = size.height
        for (k in 0 until 4) krapfenSprite(f, size.width * 0.25f, h * (0.85f - k * 0.17f), h * 0.32f)
        mask(f, size.width * 0.55f, h * 0.55f, h * 0.6f, teal = false, rotation = sin(f.s * 2f) * 10f)
        mask(f, size.width * 0.82f, h * 0.6f, h * 0.55f, teal = true, rotation = -sin(f.s * 2f) * 10f)
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress, scaleOfHeight = 0.5f) { x, y, sz ->
            val segments = 30
            var px = x
            var py = y
            for (k in 1..segments) {
                val nx = x - k * sz * 0.18f
                val ny = y + sin(k * 0.5f - f.s * 6f) * sz * 0.35f
                drawLine(CARNIVAL_BUNTING[(k / 3) % CARNIVAL_BUNTING.size], Offset(px, py), Offset(nx, ny), sz * 0.12f, StrokeCap.Round)
                px = nx
                py = ny
            }
        }
    }
}

object ValentineScene : Scene() {
    override val flyByCount = 1

    private val heart = Color(0xFFE53935)
    private val pink = Color(0xFFF06292)

    private fun DrawScope.roseSprite(f: Frame, x: Float, y: Float, size: Float, rotation: Float = 0f, flip: Boolean = false) =
        sprite(f, SPRITE_ROSE, 0, x, y, size, rotation = rotation, flip = flip) { rose() }

    private fun DrawScope.cupidSprite(f: Frame, x: Float, y: Float, size: Float, aim: Float) {
        val step = (aim.coerceIn(0f, 1f) * (GLOW_STEPS - 1)).toInt()
        sprite(f, SPRITE_CUPID, step, x, y, size, period = CUPID_PERIOD) { cupid(it, step / (GLOW_STEPS - 1f)) }
    }

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        risingHearts(f, 30, 13, pink, dp(f, 16f), 0.75f)
        if (f.still) return
        forEachGap(layout) { _, x, width, _, bottom ->
            val sz = min(width * 2.2f, dp(f, 36f))
            roseSprite(f, x, bottom - sz * 0.45f, sz)
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        risingHearts(f, 7, 60 + lane, pink, dp(f, 18f), 0.25f)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        motifChain(f, edge, size.width - edge, edge * 0.15f, edge * 0.7f, Color(0xFFF8BBD0), lane) { heartShape(if (it % 2 == 0) heart else pink) }
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        if (!f.still) return
        val count = (size.width / (edge * 1.5f)).toInt()
        for (k in 0 until count) {
            val x = (k + rnd(k, lane)) * edge * 1.5f
            drawOval(if (k % 2 == 0) heart else Color(0xFFC2185B), Offset(x, size.height - edge * (0.4f + 0.3f * rnd(k, lane + 2))),
                Size(edge * 0.5f, edge * 0.3f))
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        risingHearts(f, 14, 81, pink, dp(f, 10f), 0.5f)
        val sz = size.height * 0.75f
        freeSpaceRow(f, free, sz) { k, x, y ->
            val beat = 1f + 0.06f * sin(f.s * 6f + k)
            when (k % 3) {
                0 -> heartSprite(f, x, y, sz * 0.8f, heart, zoom = beat)
                1 -> roseSprite(f, x, y, sz)
                else -> heartSprite(f, x, y, sz * 0.6f, pink, zoom = beat)
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        val band = headerBand(f)
        motifChain(f, 0f, size.width, size.height - band * 1.4f, band * 1.1f, Color(0xFFF8BBD0), 1) { heartShape(if (it % 2 == 0) heart else pink) }
    }

    override fun DrawScope.bullet() {
        heartShape(heart)
    }

    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 0.8f
        if (variant == 0) {
            sprite(f, SPRITE_HEART_PAIR, 0, size.width * 0.72f, -sz * 0.3f, sz) {
                motif(-14f, 0f, 70f, rotation = -12f) { heartShape(pink) }
                motif(14f, -4f, 80f, rotation = 10f) { heartShape(heart) }
            }
        } else {
            roseSprite(f, size.width * 0.2f, -sz * 0.4f, sz, rotation = -30f)
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            for (k in 1..10) {
                heartSprite(f, x - k * sz * 0.4f, y + k * sz * 0.12f + sin(k + f.s * 3f) * sz * 0.15f, sz * (0.3f - k * 0.02f),
                    if (k % 2 == 0) heart else pink, alpha = 1f - k / 11f)
            }
            cupidSprite(f, x, y, sz * 1.1f, (progress * 4f).coerceAtMost(1f))
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        risingHearts(f, 10, 97, pink, 14f * f.density, 0.7f)
        if (f.still) return
        val h = size.height
        val beat = 1f + 0.08f * sin(f.s * 6f)
        heartSprite(f, size.width * 0.5f, h * 0.5f, h * 0.7f, heart, zoom = beat)
        for (k in 0 until 3) {
            val a = f.s + k * 2.09f
            heartSprite(f, size.width * 0.5f + cos(a) * h * 0.55f, h * 0.5f + sin(a) * h * 0.3f, h * 0.2f, pink)
        }
        roseSprite(f, size.width * 0.15f, h * 0.6f, h * 0.7f)
        roseSprite(f, size.width * 0.85f, h * 0.6f, h * 0.7f, flip = true)
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            cupidSprite(f, x, y, sz, (progress * 3f).coerceAtMost(1f))
            if (progress > 0.35f) {
                val ax = x + sz * 0.3f + (progress - 0.35f) * size.width * 1.4f
                sprite(f, SPRITE_ARROW, 0, ax, y, sz * 0.6f) { arrow() }
            }
        }
    }
}

private val HALLOWEEN_BUNTING = listOf(Color(0xFFF57C00), Color(0xFF212121), Color(0xFF7B1FA2))

object HalloweenScene : Scene() {
    /** Frame time 0, for the still bullet. */
    private val STILL = Frame()

    override val flyByCount = 1

    private fun web(f: Frame) = if (f.dark) Color(0xFFE0E0E0) else Color(0xFF757575)

    private fun batColor(f: Frame) = if (f.dark) Color(0xFF000000) else Color(0xFF263238)

    private fun DrawScope.ghostSprite(f: Frame, x: Float, y: Float, size: Float, alpha: Float) =
        sprite(f, SPRITE_GHOST, 0, x, y, size, alpha = alpha) { ghost(1f) }

    private fun DrawScope.witchSprite(f: Frame, x: Float, y: Float, size: Float) =
        sprite(f, SPRITE_WITCH, 0, x, y, size, period = WITCH_PERIOD) { witch(it) }

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        if (f.still) {
            val r = min(size.width, size.height) * 0.12f
            cobweb(0f, 0f, r, 1f, 1f, web(f), 0.8f)
            cobweb(size.width, 0f, r, -1f, 1f, web(f), 0.8f)
            cobweb(0f, size.height, r, 1f, -1f, web(f), 0.8f)
            cobweb(size.width, size.height, r, -1f, -1f, web(f), 0.8f)
            return
        }
        for (k in 0 until 8) {
            val x = wrap(rnd(k, 1) * size.width + f.s * (30f + rnd(k, 2) * 40f) * f.density, size.width + dp(f, 60f)) - dp(f, 30f)
            val y = (0.1f + 0.7f * rnd(k, 3)) * size.height + sin(f.s * 2f + k) * dp(f, 20f)
            batSprite(f, x, y, dp(f, 30f), k.toFloat(), batColor(f))
        }
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 2f, dp(f, 32f))
            if (i % 2 == 0) pumpkinSprite(f, x, bottom - sz * 0.42f, sz, i) else ghostSprite(f, x, bottom - sz * 0.42f, sz, 0.9f)
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        if (f.still) return
        for (k in 0 until 2) {
            val i = lane * 2 + k
            val x = wrap(rnd(i, 5) * size.width + f.s * 25f * f.density, size.width)
            val y = (0.3f + 0.6f * rnd(i, 6)) * size.height + sin(f.s * 2f + i) * dp(f, 14f)
            batSprite(f, x, y, dp(f, 26f), i.toFloat(), batColor(f), alpha = 0.22f)
        }
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        if (!f.still) return
        cobweb(0f, 0f, edge * 1.2f, 1f, 1f, web(f), 0.8f)
        cobweb(size.width, 0f, edge * 1.2f, -1f, 1f, web(f), 0.8f)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        if (f.still) return
        val count = (size.width / (edge * 7f)).toInt()
        for (k in 0 until count) {
            pumpkinSprite(f, (k + 0.5f) * edge * 7f, size.height - edge * 0.5f, edge * 0.95f, k + lane)
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val sz = size.height * 0.8f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 4) {
                0 -> pumpkinSprite(f, x, y, sz * 0.85f, k)
                1 -> ghostSprite(f, x, y + sin(f.s * 2f + k) * sz * 0.08f, sz * 0.9f, 0.85f + 0.15f * sin(f.s * 1.5f + k))
                2 -> batSprite(f, x, y, sz * 0.7f, k.toFloat(), batColor(f))
                else -> pumpkinSprite(f, x, y, sz * 0.7f, k)
            }
        }
    }

    override fun DrawScope.headerOver(f: Frame) {
        bunting(f, HALLOWEEN_BUNTING, headerBand(f))
    }

    override fun DrawScope.bullet() {
        pumpkin(STILL, 0)
    }

    override fun DrawScope.buttonEgg(f: Frame, variant: Int) {
        if (f.still) return
        val sz = size.height * 0.95f
        if (variant == 0) {
            ghostSprite(f, size.width * 0.72f, -sz * 0.3f, sz, 0.92f)
        } else {
            pumpkinSprite(f, size.width * 0.2f, -sz * 0.3f, sz * 0.7f, 3)
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            for (k in 0 until 5) {
                val a = f.s * 3f + k * 1.26f
                batSprite(f, x + cos(a) * sz * 0.9f, y + sin(a) * sz * 0.5f, sz * 0.35f, k.toFloat(), batColor(f))
            }
            for (k in 1..8) drawCircle(Color(0xFFCE93D8), sz * 0.03f, Offset(x - sz * 0.8f - k * sz * 0.18f, y + k * sz * 0.05f), 1f - k / 9f)
            witchSprite(f, x, y, sz * 1.2f)
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        val h = size.height
        if (f.still) {
            cobweb(size.width, 0f, h * 0.6f, -1f, 1f, web(f), 0.8f)
            return
        }
        pumpkinSprite(f, size.width * 0.18f, h * 0.72f, h * 0.5f, 1)
        pumpkinSprite(f, size.width * 0.32f, h * 0.78f, h * 0.38f, 2)
        ghostSprite(f, size.width * 0.55f, h * 0.45f + sin(f.s * 1.5f) * h * 0.1f, h * 0.6f, 0.85f + 0.15f * sin(f.s))
        val a = f.s * 1.4f
        batSprite(f, size.width * 0.75f + cos(a) * h * 0.3f, h * 0.35f + sin(a) * h * 0.15f, h * 0.3f, 0f, batColor(f))
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            for (k in 1..5) drawCircle(Color(0xFFCE93D8), sz * 0.03f, Offset(x - sz * 0.7f - k * sz * 0.15f, y + sin(k + f.s * 5f) * sz * 0.08f), 1f - k / 6f)
            witchSprite(f, x, y, sz)
        }
    }
}
