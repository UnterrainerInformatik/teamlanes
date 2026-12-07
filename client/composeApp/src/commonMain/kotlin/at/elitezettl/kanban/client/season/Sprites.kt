package at.elitezettl.kanban.client.season

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.skia.PictureRecorder
import kotlin.math.ceil
import kotlin.math.roundToInt

// Decoration pictures are immutable bitmaps: Skia uploads each one as a texture once and draws it with one call per
// frame. The 2026-12-07 measurement found replaying recorded drawings (picture layers) and re-uploading mutable
// bitmaps every frame far more expensive.

/** Phases of a periodic motion's sprite sheet or band: one picture per eighth of the period. */
const val PHASES = 8

/** A sprite's picture spans this many times the motif's size, so parts reaching past the 100-unit box fit. */
private const val SPRITE_SPAN = 1.6f

/** The phase (0 until [PHASES]) of a motion with [period] seconds at [seconds], shifted by [offset] seconds. */
fun phaseAt(seconds: Float, period: Float, offset: Float = 0f): Int {
    if (period <= 0f) return 0
    return (wrap(seconds + offset, period) / period * PHASES).toInt().coerceIn(0, PHASES - 1)
}

/** The pixel size a sprite is drawn in for a motif of [size] px: rounded to 2 px steps, at least 2 px. */
fun spritePixels(size: Float): Int = maxOf(2, (size / 2f).roundToInt() * 2)

/** The cache key of a sprite: motif [id], [variant] (colours, salt), [phase], [flip] and [pixels]. */
fun spriteKey(id: Int, variant: Int, phase: Int, flip: Boolean, pixels: Int): Long =
    ((id.toLong() and 0xFFF) shl 44) or
        ((variant.toLong() and 0xFFFF) shl 28) or
        ((phase.toLong() and 0xF) shl 24) or
        ((if (flip) 1L else 0L) shl 23) or
        (pixels.toLong() and 0x7FFFFF)

/**
 * Draws [block] into an immutable bitmap of [width] × [height] px, or returns `null` if it draws nothing (so an empty
 * still part costs no texture and no call).
 */
fun renderPicture(width: Int, height: Int, density: Density, layoutDirection: LayoutDirection, block: DrawScope.() -> Unit): ImageBitmap? {
    if (width <= 0 || height <= 0) return null
    val recorder = PictureRecorder()
    val recording = recorder.beginRecording(org.jetbrains.skia.Rect.makeWH(width.toFloat(), height.toFloat()))
    CanvasDrawScope().draw(density, layoutDirection, recording.asComposeCanvas(), Size(width.toFloat(), height.toFloat())) { block() }
    val picture = recorder.finishRecordingAsPicture()
    try {
        if (picture.approximateOpCount == 0) return null
        val image = ImageBitmap(width, height)
        Canvas(image).nativeCanvas.drawPicture(picture)
        image.asSkiaBitmap().setImmutable()
        return image
    } finally {
        picture.close()
        recorder.close()
    }
}

/**
 * Motifs drawn once per pixel size (and phase) into a picture, then placed with one call per frame. Keys come from
 * [spriteKey]; the table is an open-addressing hash on a `LongArray`, so a lookup allocates nothing. When it fills
 * up (a resize leaves old sizes behind), it starts over.
 */
class SpriteCache {
    private val keys = LongArray(CAPACITY) { EMPTY }
    private val images = arrayOfNulls<ImageBitmap>(CAPACITY)
    private var count = 0
    private val renderer = CanvasDrawScope()

    operator fun get(key: Long): ImageBitmap? {
        var i = slot(key)
        while (true) {
            val k = keys[i]
            if (k == EMPTY) return null
            if (k == key) return images[i]
            i = (i + 1) and (CAPACITY - 1)
        }
    }

    fun put(key: Long, image: ImageBitmap) {
        if (count >= CAPACITY * 3 / 4) clear()
        var i = slot(key)
        while (keys[i] != EMPTY && keys[i] != key) i = (i + 1) and (CAPACITY - 1)
        if (keys[i] == EMPTY) count++
        keys[i] = key
        images[i] = image
    }

    fun clear() {
        keys.fill(EMPTY)
        images.fill(null)
        count = 0
    }

    /** Draws [block] (a motif in its 100-unit box) at [pixels] px into a new immutable picture, centred. */
    fun render(pixels: Int, flip: Boolean, density: Float, block: DrawScope.() -> Unit): ImageBitmap {
        val side = ceil(pixels * SPRITE_SPAN).toInt().let { it + (it and 1) }
        val image = ImageBitmap(side, side)
        val half = side / 2f
        val scale = pixels / 100f
        renderer.draw(Density(density), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) {
            translate(half, half) {
                scale(if (flip) -scale else scale, scale, Offset.Zero) { block() }
            }
        }
        image.asSkiaBitmap().setImmutable()
        return image
    }

    private fun slot(key: Long): Int {
        var h = key * -0x61c8864680b583ebL
        h = h xor (h ushr 29)
        return h.toInt() and (CAPACITY - 1)
    }

    private companion object {
        const val CAPACITY = 1024
        const val EMPTY = Long.MIN_VALUE
    }
}

/**
 * Draws a motif as a sprite: like [motif], but the motif is drawn only once per pixel size and phase and then placed
 * with one call (a few more when rotated). [id] and [variant] must tell apart everything the drawing depends on
 * besides the time; [period] (seconds, 0 for a still motif) and [offset] pick one of [PHASES] pictures, which [draw]
 * gets as its frame. [unit] is how many pixels one unit of the current coordinates is (inside a [motif] of size `s`:
 * `s / 100`), so the picture has the right resolution there. [alpha] fades the whole sprite; [zoom] scales it for a
 * small pulse without drawing a new picture.
 */
inline fun DrawScope.sprite(
    f: Frame,
    id: Int,
    variant: Int,
    x: Float,
    y: Float,
    size: Float,
    rotation: Float = 0f,
    flip: Boolean = false,
    alpha: Float = 1f,
    period: Float = 0f,
    offset: Float = 0f,
    unit: Float = 1f,
    zoom: Float = 1f,
    crossinline draw: DrawScope.(Frame) -> Unit,
) {
    if (alpha <= 0f || size <= 0f) return
    val pixels = spritePixels(size * unit)
    val phase = phaseAt(f.s, period, offset)
    val key = spriteKey(id, variant, phase, flip, pixels)
    val cache = f.sprites
    val image = cache[key] ?: run {
        val at = f.phaseFrame(phase, period, offset)
        cache.render(pixels, flip, f.density) { draw(at) }.also { cache.put(key, it) }
    }
    val half = image.width / 2f
    val scale = zoom / unit
    if (rotation == 0f && scale == 1f) {
        drawImage(image, Offset(x - half, y - half), alpha = alpha)
    } else {
        withTransform({
            translate(x, y)
            if (rotation != 0f) rotate(rotation, Offset.Zero)
            if (scale != 1f) scale(scale, scale, Offset.Zero)
        }) {
            drawImage(image, Offset(-half, -half), alpha = alpha)
        }
    }
}

/**
 * The cached pictures of one slot, rebuilt by `drawWithCache` whenever the slot's size, density, theme or the layout
 * state it reads changes: the [still] picture (`null` when the slot has no still parts), and the phase pictures of
 * whole bands ([phaseBand]) that move periodically.
 */
class SlotCache(val still: ImageBitmap?) {
    private val ids = IntArray(MAX_BANDS)
    private val images = arrayOfNulls<ImageBitmap>(MAX_BANDS * PHASES)
    private var bands = 0

    /** The picture of band [id] in [phase], or `null` if it has not been drawn yet. */
    fun band(id: Int, phase: Int): ImageBitmap? {
        val b = index(id)
        return if (b < 0) null else images[b * PHASES + phase]
    }

    /** Keeps [image] as band [id] in [phase]; does nothing if the slot has no room for another band. */
    fun putBand(id: Int, phase: Int, image: ImageBitmap) {
        var b = index(id)
        if (b < 0) {
            if (bands == MAX_BANDS) return
            b = bands++
            ids[b] = id
        }
        images[b * PHASES + phase] = image
    }

    private fun index(id: Int): Int {
        for (b in 0 until bands) if (ids[b] == id) return b
        return -1
    }

    private companion object {
        const val MAX_BANDS = 4
    }
}

/**
 * Draws a band of the draw area that moves as a whole with [period] seconds (bunting, a chain of swinging motifs) as
 * one of [PHASES] cached pictures: one call per frame. [id] tells the bands of one slot apart. Without a slot cache
 * (inside a sprite) the band is drawn directly.
 */
inline fun DrawScope.phaseBand(f: Frame, id: Int, period: Float, crossinline draw: DrawScope.(Frame) -> Unit) {
    val slot = f.slot
    if (slot == null) {
        draw(f)
        return
    }
    val phase = phaseAt(f.s, period)
    val sz = drawContext.size
    val image = slot.band(id, phase) ?: run {
        val at = f.phaseFrame(phase, period, 0f)
        renderPicture(ceil(sz.width).toInt(), ceil(sz.height).toInt(), this, layoutDirection) { draw(at) }?.also { slot.putBand(id, phase, it) }
    }
    if (image != null) drawImage(image)
}
