package at.elitezettl.kanban.client.season

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private val PENNANT = Path().apply { moveTo(-50f, -50f); lineTo(50f, -50f); lineTo(0f, 50f); close() }

/** A line of pennants across the header's bottom padding, swinging a little. */
private fun DrawScope.bunting(f: Frame, colors: List<Color>, band: Float) {
    val y = size.height - band
    val piece = band * 0.9f
    val step = piece * 1.3f
    val count = (size.width / step).toInt()
    drawLine(Color(0xFF9E9E9E), Offset(0f, y - piece * 0.5f), Offset(size.width, y - piece * 0.5f), band * 0.08f + 0.5f)
    for (k in 0 until count) {
        motif(k * step + step / 2, y, piece, rotation = sin(f.s * 1.3f + k * 0.7f) * 6f) {
            drawPath(PENNANT, colors[k % colors.size])
        }
    }
}

/** A wavy line in changing colours along a lane's top band. */
private fun DrawScope.wavyBand(f: Frame, edge: Float, colors: List<Color>, salt: Int) {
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

/** Small dots in changing colours lying on a lane's bottom band. */
private fun DrawScope.dotsOnBottom(edge: Float, colors: List<Color>, salt: Int) {
    val count = (size.width / (edge * 1.2f)).toInt()
    for (k in 0 until count) {
        val x = (k + rnd(k, salt)) * edge * 1.2f
        val y = size.height - edge * (0.25f + 0.4f * rnd(k, salt + 1))
        drawCircle(colors[(k + salt) % colors.size], edge * 0.18f, Offset(x, y))
    }
}

private fun dp(f: Frame, value: Float) = value * f.density

/** The band in the header's bottom padding the garland lines use, about 5 dp above the edge. */
private fun headerBand(f: Frame) = dp(f, 5f)

object ChristmasScene : Scene() {
    override val flyByCount = 2

    private fun snow(f: Frame) = if (f.dark) Color.White else Color(0xFF9DB7D5)

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        if (f.dark) stars(f, 70, 11, Color(0xFFFFF8E1), dp(f, 1.6f), 0.9f)
        snowfall(f, 90, 21, snow(f), dp(f, 3.2f), 0.9f)
        forEachGap(layout) { i, x, width, top, bottom ->
            val sz = min(width * 2.2f, dp(f, 40f))
            motif(x, bottom - sz * 0.48f, sz) { candyCane() }
            motif(x, top + (bottom - top) * 0.3f, width * 1.1f, rotation = f.s * 12f + i * 30f) { snowflake(snow(f), 0.9f) }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        snowfall(f, 22, 40 + lane, snow(f), dp(f, 2.6f), 0.35f)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        garland(f, edge, size.width - edge, edge * 0.35f, edge * 0.4f, lights = true, baubles = false, salt = lane)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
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
                0 -> motif(x, y, sz * 0.95f) { firTree(f, k) }
                1 -> motif(x, y + sz * 0.1f, sz * 0.7f) { present(Color(0xFFC62828), Color(0xFFFFD54F)) }
                2 -> motif(x, y, sz * 0.9f) { candyCane() }
                3 -> motif(x, y, sz) { santaSleigh(f) }
                4 -> motif(x, y, sz * 0.9f) { reindeer(f, k.toFloat(), Color(0xFFE53935)) }
                5 -> motif(x, y, sz) { christkind(f) }
                6 -> motif(x, y + sz * 0.1f, sz * 0.7f) { present(Color(0xFF2E7D32), Color(0xFFE53935)) }
                else -> motif(x, y, sz * 0.6f) { bauble(BAUBLE_COLORS[k % BAUBLE_COLORS.size]) }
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
        val sz = size.height * 1.25f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.22f, sz) { loungingReindeer(f) }
        } else {
            motif(size.width * 0.15f, -sz * 0.4f, sz, rotation = -12f) { snowman(f) }
        }
    }

    override val boardFlyByCount = 2

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            if (index == 0) {
                // Santa's sleigh with four reindeer ahead and the present trailer behind, climbing to the right
                motif(x, y, sz, rotation = -14f) {
                    for (k in 1..10) {
                        motif(-170f - k * 22f, 20f + sin(k + f.s * 4f) * 8f, 14f) { starShape(Color(0xFFFFD54F), 1f - k / 11f) }
                    }
                    drawLine(Color(0xFF6D4C41), Offset(-80f, -6f), Offset(-46f, -8f), 2f)
                    motif(-120f, 0f, 90f) { presentTrailer() }
                    drawLine(Color(0xFF6D4C41), Offset(4f, -20f), Offset(240f, -14f), 2f)
                    motif(0f, 0f, 100f) { santaSleigh(f) }
                    motif(105f, -2f, 80f) { reindeer(f, 0f, Color(0xFF6D4C41)) }
                    motif(125f, 8f, 80f) { reindeer(f, 0.7f, Color(0xFF6D4C41)) }
                    motif(195f, -8f, 80f) { reindeer(f, 1.4f, Color(0xFF6D4C41)) }
                    motif(215f, 2f, 80f) { reindeer(f, 2.1f, Color(0xFFE53935)) }
                }
            } else {
                for (k in 1..14) {
                    motif(x - sz * 0.3f * k, y + sz * 0.3f * k * 0.4f + sin(k + f.s * 3f) * sz * 0.15f, sz * (0.2f - k * 0.01f)) {
                        starShape(Color(0xFFFFE082), 1f - k / 15f)
                    }
                }
                motif(x, y, sz * 1.2f) { christkind(f) }
            }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        snowfall(f, 26, 91, snow(f), 2.6f * f.density, 0.7f)
        val h = size.height
        drawOval(if (f.dark) Color(0xFFECEFF1) else Color(0xFFDDEAF6), Offset(-h * 0.2f, h * 0.86f), Size(size.width + h * 0.4f, h * 0.3f))
        motif(size.width * 0.18f, h * 0.55f, h * 0.75f) { firTree(f, 3) }
        motif(size.width * 0.42f, h * 0.6f, h * 0.65f) { snowman(f) }
        motif(size.width * 0.65f, h * 0.72f, h * 0.45f) { presentStack() }
        motif(size.width * 0.86f, h * 0.68f, h * 0.55f, flip = true) { reindeer(f, 0f, Color(0xFFE53935)) }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            if (index == 0) {
                for (k in 1..6) {
                    val tx = x - sz * 0.45f * k
                    motif(tx, y + sz * 0.12f + sin(k + f.s * 4f) * sz * 0.05f, sz * 0.12f) { starShape(Color(0xFFFFD54F), 1f - k / 7f) }
                }
                drawLine(Color(0xFF6D4C41), Offset(x + sz * 0.05f, y - sz * 0.2f), Offset(x + sz * 1.6f, y - sz * 0.08f), sz * 0.02f)
                motif(x + sz * 2.05f, y - sz * 0.05f, sz * 0.8f) { reindeer(f, 1.3f, Color(0xFF6D4C41)) }
                motif(x + sz * 1.25f, y, sz * 0.8f) { reindeer(f, 0f, Color(0xFF6D4C41)) }
                motif(x + sz * 2.85f, y - sz * 0.1f, sz * 0.8f) { reindeer(f, 2.1f, Color(0xFFE53935)) }
                motif(x, y, sz) { santaSleigh(f) }
            } else {
                for (k in 1..8) {
                    val tx = x - sz * 0.35f * k
                    val ty = y + sin(k * 1.1f + f.s * 3f) * sz * 0.12f
                    motif(tx, ty, sz * (0.16f - k * 0.012f)) { starShape(Color(0xFFFFE082), 1f - k / 9f) }
                }
                motif(x, y, sz) { christkind(f) }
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
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 2f, dp(f, 34f))
            motif(x, bottom - sz * 0.5f, sz) { if (i % 2 == 0) clover() else horseshoe() }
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
        dotsOnBottom(edge, CONFETTI_COLORS, lane)
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val count = (size.width / dp(f, 70f)).toInt()
        for (k in 0 until count) {
            streamer(f, (k + 0.5f) * size.width / count, 0f, size.height * (0.5f + 0.4f * rnd(k, 3)), dp(f, 2f),
                CONFETTI_COLORS[k % CONFETTI_COLORS.size], k)
        }
        confetti(f, 26, 71, dp(f, 5f), 0.8f)
        val sz = size.height * 0.75f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 6) {
                0 -> motif(x, y, sz) { luckyPig() }
                1 -> motif(x, y, sz * 0.8f) { clover() }
                2 -> motif(x, y, sz) { chimneySweep(f) }
                3 -> motif(x, y, sz * 0.75f) { horseshoe() }
                4 -> motif(x, y, sz) { champagne(f) }
                else -> motif(x, y, sz * 0.7f) { clover() }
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
        val sz = size.height * 0.95f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.18f, sz) { luckyPig(); motif(44f, -26f, 40f, rotation = 10f) { flute(f) } }
        } else {
            motif(size.width * 0.2f, -sz * 0.3f, sz * 0.9f, rotation = -20f) { clover() }
        }
    }

    override val boardFlyByCount = 2

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        if (index == 0) {
            boardAcross(f, progress) { x, y, sz ->
                // The chimney sweep riding a big rocket, the lucky pig holding on behind
                motif(x, y, sz, rotation = -20f) {
                    for (k in 1..8) drawCircle(CONFETTI_COLORS[k % CONFETTI_COLORS.size], 4f, Offset(-70f - k * 14f, sin(k + f.s * 9f) * 8f), 1f - k / 9f)
                    motif(0f, 0f, 150f, rotation = 90f) { rocket(f, Color(0xFFE53935)) }
                    motif(-4f, -34f, 70f) { chimneySweep(f) }
                    motif(-48f, -22f, 55f) { luckyPig() }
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
                val sz = kotlin.math.min(h * 0.12f, 120f * f.density)
                motif(cx - w * 0.15f * (1f - p), h * 1.05f - (h * 1.05f - top) * p, sz, rotation = 15f * (1f - p)) { rocket(f, Color(0xFF1E88E5)) }
            } else {
                val age = (progress - 0.4f) / 0.6f
                val r = kotlin.math.min(w, h) * 0.32f * (1f - (1f - age) * (1f - age))
                for (ring in 1..3) {
                    for (j in 0 until 24) {
                        val a = j * 0.2618f + ring
                        drawCircle(CONFETTI_COLORS[(j + ring) % CONFETTI_COLORS.size], (5f - ring) * f.density,
                            Offset(cx + kotlin.math.cos(a) * r * ring / 3f, top + sin(a) * r * ring / 3f + age * age * h * 0.08f), 1f - age)
                    }
                }
            }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        confetti(f, 20, 93, 5f * f.density, 0.8f)
        val h = size.height
        motif(size.width * 0.2f, h * 0.62f, h * 0.6f) { poppingBottle(f) }
        motif(size.width * 0.45f, h * 0.7f, h * 0.55f) { luckyPig() }
        motif(size.width * 0.68f, h * 0.6f, h * 0.65f) { chimneySweep(f) }
        motif(size.width * 0.88f, h * 0.68f, h * 0.45f) { clover() }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        if (index == 0) {
            flyAcross(f, progress) { x, y, sz ->
                motif(x, y, sz) { chimneySweep(f) }
                motif(x + sz * 1.1f, y + sz * 0.1f + sin(f.s * 6f) * sz * 0.06f, sz * 0.8f) {
                    drawOval(Color.White, Offset(-14f, -40f), Size(18f, 14f + 8f * abs(sin(f.s * 10f))))
                    luckyPig()
                }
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
                    motif(x, y, sz, rotation = 55f) { rocket(f, CONFETTI_COLORS[k * 2]) }
                    for (j in 1..5) drawCircle(Color(0xFFFFD54F), sz * 0.03f, Offset(x - j * sz * 0.12f, y + j * sz * 0.09f), 1f - j / 6f)
                } else {
                    val age = (p - 0.85f) / 0.15f
                    for (j in 0 until 12) {
                        val a = j * 0.5236f
                        drawCircle(CONFETTI_COLORS[(j + k) % CONFETTI_COLORS.size], sz * 0.04f,
                            Offset(x + kotlin.math.cos(a) * sz * 0.6f * age, y + sin(a) * sz * 0.6f * age), 1f - age)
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
        for (k in 0 until 7) {
            val x = wrap(rnd(k, 1) * size.width + f.s * (14f + rnd(k, 2) * 18f) * f.density, size.width + dp(f, 40f)) - dp(f, 20f)
            val y = (0.15f + 0.7f * rnd(k, 3)) * size.height + sin(f.s * 1.3f + k) * dp(f, 26f)
            motif(x, y, dp(f, 22f), rotation = sin(f.s + k) * 15f) { butterfly(f, EGG_COLORS[k % EGG_COLORS.size], k.toFloat()) }
        }
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 1.5f, dp(f, 22f))
            motif(x, bottom - sz * 0.4f, sz) { egg(i) }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        for (k in 0 until 2) {
            val i = lane * 3 + k
            val x = wrap(rnd(i, 4) * size.width + f.s * 16f * f.density, size.width)
            val y = (0.3f + 0.6f * rnd(i, 5)) * size.height + sin(f.s * 1.1f + i) * dp(f, 30f)
            motif(x, y, dp(f, 24f)) { butterfly(f, EGG_COLORS[i % EGG_COLORS.size].copy(alpha = 0.3f), i.toFloat()) }
        }
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        motifChain(f, edge, size.width - edge, edge * 0.15f, edge * 0.7f, Color(0xFFBCAAA4), lane) { egg(it) }
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        grass(f, edge, lane, grassColor(f))
        val count = (size.width / (edge * 6f)).toInt()
        for (k in 0 until count) {
            motif((k + 0.5f + rnd(k, lane) * 0.4f) * edge * 6f, size.height - edge * 0.45f, edge * 0.85f) { egg(k + lane) }
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val sz = size.height * 0.8f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 6) {
                0 -> motif(x, y, sz) { bunny(f, basket = false) }
                1 -> motif(x, y, sz * 0.55f) { egg(k) }
                2 -> motif(x, y, sz * 0.8f) { chick(f) }
                3 -> motif(x, y, sz) { pussyWillow() }
                4 -> motif(x, y, sz * 0.55f) { egg(k + 2) }
                else -> motif(x, y, sz * 0.7f) { butterfly(f, EGG_COLORS[k % EGG_COLORS.size], k.toFloat()) }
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
        val sz = size.height * 0.9f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.3f, sz) { chick(f) }
        } else {
            motif(size.width * 0.2f, -sz * 0.32f, sz * 0.6f, rotation = -15f) { egg(1) }
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        val w = size.width
        val h = size.height
        val sz = kotlin.math.min(h * 0.16f, 150f * f.density)
        val x = -sz * 2f + (w + sz * 4f) * progress
        val hop = kotlin.math.abs(sin(progress * 60f)) * sz * 0.8f
        // Eggs dropped along the way lie behind the bunny
        for (k in 1..6) {
            val ex = x - k * sz * 1.4f
            if (ex > 0) motif(ex, h - sz * 0.35f, sz * 0.35f) { egg(k) }
        }
        motif(x, h - sz * 0.55f - hop, sz) { bunny(f, basket = true) }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        val h = size.height
        grass(f, h * 0.18f, 9, grassColor(f))
        motif(size.width * 0.2f, h * 0.62f, h * 0.7f) { bunny(f, basket = false) }
        motif(size.width * 0.45f, h * 0.78f, h * 0.45f) { nest() }
        motif(size.width * 0.68f, h * 0.68f, h * 0.5f) { chick(f) }
        motif(size.width * 0.88f, h * 0.55f, h * 0.7f) { pussyWillow() }
        motif(size.width * 0.55f + sin(f.s) * size.width * 0.2f, h * 0.25f + sin(f.s * 2f) * h * 0.1f, h * 0.25f) {
            butterfly(f, EGG_COLORS[4], 0f)
        }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress, scaleOfHeight = 0.75f) { x, y, sz ->
            val hop = abs(sin(progress * 40f)) * size.height * 0.18f
            motif(x, y - hop + size.height * 0.08f, sz) { bunny(f, basket = true) }
        }
    }
}

private val CARNIVAL_BUNTING = listOf(Color(0xFFE91E63), Color(0xFFFFEB3B), Color(0xFF00BCD4), Color(0xFF8BC34A), Color(0xFF9C27B0))

object CarnivalScene : Scene() {
    override val flyByCount = 1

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
        dotsOnBottom(edge, CONFETTI_COLORS, lane)
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val count = (size.width / dp(f, 60f)).toInt()
        for (k in 0 until count) {
            streamer(f, (k + 0.5f) * size.width / count, 0f, size.height * (0.5f + 0.4f * rnd(k, 7)), dp(f, 2.2f),
                CARNIVAL_BUNTING[k % CARNIVAL_BUNTING.size], k)
        }
        confetti(f, 30, 77, dp(f, 5f), 0.8f)
        val sz = size.height * 0.75f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 4) {
                0 -> motif(x, y, sz) { carnivalMask(Color(0xFF7B1FA2)) }
                1 -> motif(x, y, sz * 0.7f) { krapfen() }
                2 -> motif(x, y, sz) { carnivalMask(Color(0xFF00897B)) }
                else -> motif(x, y, sz * 0.6f) { krapfen() }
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
        val sz = size.height * 0.9f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.18f, sz) { carnivalMask(Color(0xFF7B1FA2)) }
        } else {
            motif(size.width * 0.2f, -sz * 0.3f, sz * 0.6f) { krapfen() }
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
            motif(x, y, sz * 0.8f, rotation = sin(f.s * 4f) * 15f) { carnivalMask(Color(0xFF00897B)) }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        confetti(f, 26, 95, 5f * f.density, 0.8f)
        val h = size.height
        for (k in 0 until 4) motif(size.width * 0.25f, h * (0.85f - k * 0.17f), h * 0.32f) { krapfen() }
        motif(size.width * 0.55f, h * 0.55f, h * 0.6f, rotation = sin(f.s * 2f) * 10f) { carnivalMask(Color(0xFF7B1FA2)) }
        motif(size.width * 0.82f, h * 0.6f, h * 0.55f, rotation = -sin(f.s * 2f) * 10f) { carnivalMask(Color(0xFF00897B)) }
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

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        risingHearts(f, 30, 13, pink, dp(f, 16f), 0.75f)
        forEachGap(layout) { _, x, width, _, bottom ->
            val sz = min(width * 2.2f, dp(f, 36f))
            motif(x, bottom - sz * 0.45f, sz) { rose() }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        risingHearts(f, 7, 60 + lane, pink, dp(f, 18f), 0.25f)
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        motifChain(f, edge, size.width - edge, edge * 0.15f, edge * 0.7f, Color(0xFFF8BBD0), lane) { heartShape(if (it % 2 == 0) heart else pink) }
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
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
                0 -> motif(x, y, sz * 0.8f * beat) { heartShape(heart) }
                1 -> motif(x, y, sz) { rose() }
                else -> motif(x, y, sz * 0.6f * beat) { heartShape(pink) }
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
        val sz = size.height * 0.8f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.3f, sz) {
                motif(-14f, 0f, 70f, rotation = -12f) { heartShape(pink) }
                motif(14f, -4f, 80f, rotation = 10f) { heartShape(heart) }
            }
        } else {
            motif(size.width * 0.2f, -sz * 0.4f, sz, rotation = -30f) { rose() }
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            for (k in 1..10) {
                motif(x - k * sz * 0.4f, y + k * sz * 0.12f + sin(k + f.s * 3f) * sz * 0.15f, sz * (0.3f - k * 0.02f)) {
                    heartShape(if (k % 2 == 0) heart else pink, 1f - k / 11f)
                }
            }
            motif(x, y, sz * 1.1f) { cupid(f, (progress * 4f).coerceAtMost(1f)) }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        risingHearts(f, 10, 97, pink, 14f * f.density, 0.7f)
        val h = size.height
        val beat = 1f + 0.08f * sin(f.s * 6f)
        motif(size.width * 0.5f, h * 0.5f, h * 0.7f * beat) { heartShape(heart) }
        for (k in 0 until 3) {
            val a = f.s + k * 2.09f
            motif(size.width * 0.5f + kotlin.math.cos(a) * h * 0.55f, h * 0.5f + sin(a) * h * 0.3f, h * 0.2f) { heartShape(pink) }
        }
        motif(size.width * 0.15f, h * 0.6f, h * 0.7f) { rose() }
        motif(size.width * 0.85f, h * 0.6f, h * 0.7f, flip = true) { rose() }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            val aim = (progress * 3f).coerceAtMost(1f)
            motif(x, y, sz) { cupid(f, aim) }
            if (progress > 0.35f) {
                val ax = x + sz * 0.3f + (progress - 0.35f) * size.width * 1.4f
                motif(ax, y, sz * 0.6f) { arrow() }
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

    override fun DrawScope.board(f: Frame, layout: DecorationLayout) {
        val r = min(size.width, size.height) * 0.12f
        cobweb(0f, 0f, r, 1f, 1f, web(f), 0.8f)
        cobweb(size.width, 0f, r, -1f, 1f, web(f), 0.8f)
        cobweb(0f, size.height, r, 1f, -1f, web(f), 0.8f)
        cobweb(size.width, size.height, r, -1f, -1f, web(f), 0.8f)
        for (k in 0 until 8) {
            val x = wrap(rnd(k, 1) * size.width + f.s * (30f + rnd(k, 2) * 40f) * f.density, size.width + dp(f, 60f)) - dp(f, 30f)
            val y = (0.1f + 0.7f * rnd(k, 3)) * size.height + sin(f.s * 2f + k) * dp(f, 20f)
            motif(x, y, dp(f, 30f)) { bat(f, k.toFloat(), batColor(f)) }
        }
        forEachGap(layout) { i, x, width, _, bottom ->
            val sz = min(width * 2f, dp(f, 32f))
            motif(x, bottom - sz * 0.42f, sz) { if (i % 2 == 0) pumpkin(f, i) else ghost(0.9f) }
        }
    }

    override fun DrawScope.laneBack(f: Frame, lane: Int) {
        for (k in 0 until 2) {
            val i = lane * 2 + k
            val x = wrap(rnd(i, 5) * size.width + f.s * 25f * f.density, size.width)
            val y = (0.3f + 0.6f * rnd(i, 6)) * size.height + sin(f.s * 2f + i) * dp(f, 14f)
            motif(x, y, dp(f, 26f)) { bat(f, i.toFloat(), batColor(f).copy(alpha = 0.22f)) }
        }
    }

    override fun DrawScope.laneHead(f: Frame, lane: Int, edge: Float) {
        cobweb(0f, 0f, edge * 1.2f, 1f, 1f, web(f), 0.8f)
        cobweb(size.width, 0f, edge * 1.2f, -1f, 1f, web(f), 0.8f)
    }

    override fun DrawScope.laneBottom(f: Frame, lane: Int, edge: Float) {
        val count = (size.width / (edge * 7f)).toInt()
        for (k in 0 until count) {
            motif((k + 0.5f) * edge * 7f, size.height - edge * 0.5f, edge * 0.95f) { pumpkin(f, k + lane) }
        }
    }

    override fun DrawScope.headerBack(f: Frame, free: Rect) {
        val sz = size.height * 0.8f
        freeSpaceRow(f, free, sz) { k, x, y ->
            when (k % 4) {
                0 -> motif(x, y, sz * 0.85f) { pumpkin(f, k) }
                1 -> motif(x, y + sin(f.s * 2f + k) * sz * 0.08f, sz * 0.9f) { ghost(0.85f + 0.15f * sin(f.s * 1.5f + k)) }
                2 -> motif(x, y, sz * 0.7f) { bat(f, k.toFloat(), batColor(f)) }
                else -> motif(x, y, sz * 0.7f) { pumpkin(f, k) }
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
        val sz = size.height * 0.95f
        if (variant == 0) {
            motif(size.width * 0.72f, -sz * 0.3f, sz) { ghost(0.92f) }
        } else {
            motif(size.width * 0.2f, -sz * 0.3f, sz * 0.7f) { pumpkin(f, 3) }
        }
    }

    override fun DrawScope.boardFlyBy(f: Frame, index: Int, progress: Float) {
        boardAcross(f, progress) { x, y, sz ->
            for (k in 0 until 5) {
                val a = f.s * 3f + k * 1.26f
                motif(x + kotlin.math.cos(a) * sz * 0.9f, y + sin(a) * sz * 0.5f, sz * 0.35f) { bat(f, k.toFloat(), batColor(f)) }
            }
            for (k in 1..8) drawCircle(Color(0xFFCE93D8), sz * 0.03f, Offset(x - sz * 0.8f - k * sz * 0.18f, y + k * sz * 0.05f), 1f - k / 9f)
            motif(x, y, sz * 1.2f) { witch(f) }
        }
    }

    override fun DrawScope.dialogStage(f: Frame) {
        val h = size.height
        cobweb(size.width, 0f, h * 0.6f, -1f, 1f, web(f), 0.8f)
        motif(size.width * 0.18f, h * 0.72f, h * 0.5f) { pumpkin(f, 1) }
        motif(size.width * 0.32f, h * 0.78f, h * 0.38f) { pumpkin(f, 2) }
        motif(size.width * 0.55f, h * 0.45f + sin(f.s * 1.5f) * h * 0.1f, h * 0.6f) { ghost(0.85f + 0.15f * sin(f.s)) }
        val a = f.s * 1.4f
        motif(size.width * 0.75f + kotlin.math.cos(a) * h * 0.3f, h * 0.35f + sin(a) * h * 0.15f, h * 0.3f) { bat(f, 0f, batColor(f)) }
    }

    override fun DrawScope.flyBy(f: Frame, index: Int, progress: Float) {
        flyAcross(f, progress) { x, y, sz ->
            for (k in 1..5) drawCircle(Color(0xFFCE93D8), sz * 0.03f, Offset(x - sz * 0.7f - k * sz * 0.15f, y + sin(k + f.s * 5f) * sz * 0.08f), 1f - k / 6f)
            motif(x, y, sz) { witch(f) }
        }
    }
}
