// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withSave
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.DefaultColors
import java.util.Random
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** A theme with a picture behind translucent keys. The pictures are drawn by the app, only photos are files.
 *  @param colors all large areas of the picture, letters must be readable on any of them */
class PictureTheme(
    val name: String,
    val isDark: Boolean,
    private val accent: Int,
    /** for popups and the navigation bar, which are not transparent */
    private val background: Int,
    val colors: List<Int>,
    private val paint: (Canvas, Float, Float) -> Unit
) {
    fun toColors(style: String, hasBorders: Boolean): Colors = DefaultColors(
        style, hasBorders, accent, background, keyColor,
        functionalKey = if (isDark) 0x1AFFFFFF else 0x66FFFFFF,
        spaceBar = keyColor,
        keyText = textColor,
        keyHintText = if (isDark) 0xE0FFFFFF.toInt() else 0xFF49454F.toInt(),
        suggestionText = textColor,
        keyboardBackground = toDrawable()
    )

    val textColor get() = if (isDark) Color.WHITE else 0xFF1D1B20.toInt()
    val keyColor get() = if (isDark) 0x29FFFFFF else 0x99FFFFFF.toInt()

    fun draw(canvas: Canvas, width: Float, height: Float) = canvas.withSave {
        clipRect(0f, 0f, width, height)
        paint(this, width, height)
    }

    /** Fits any size without stretching, so every view needs its own one. */
    fun toDrawable(): Drawable = PictureThemeDrawable(this)

    companion object {
        /** Returns null if the theme has no picture or its photo is gone. */
        fun find(name: String, context: Context): PictureTheme? =
            all[name] ?: PhotoTheme.parse(name)?.let { ThemePhotos.load(context, it) }

        fun isPicture(name: String) = name in all || PhotoTheme.parse(name) != null

        val gradients = listOf(
            gradient("peach", false, "#C2536B", "#FFE3D3", "#FFC9D6"),
            gradient("mint", false, "#1F7F8C", "#D9F7E8", "#B5E6EC"),
            gradient("sky", false, "#4C5FC4", "#DCEBFF", "#C5CCFF"),
            gradient("lavender", false, "#8A4FA8", "#EFE1FF", "#FFD6EC"),
            gradient("lemon", false, "#A8641E", "#FFF6C9", "#FFDDB0"),
            gradient("pearl", false, "#4A6178", "#F5F7FA", "#DCE3EC"),
            gradient("sunset", true, "#D9578A", "#4A2C6D", "#A8456A"),
            gradient("sea", true, "#0B8C99", "#0E3B5C", "#157A8A"),
            gradient("berry", true, "#B5479C", "#3C1053", "#7C2A6B"),
            gradient("emerald", true, "#1C9467", "#0B3B36", "#1E7A56"),
            gradient("night", true, "#5F67C9", "#141A36", "#3B3F78"),
            gradient("coal", true, "#6D6D7C", "#1C1C22", "#45454F"),
        )

        val scenes = listOf(
            scene("mountains", true, "#C06A8E", "#2E3F6E", "#5B5A92", "#9A6A93", "#4C5587", "#36436F", "#232F54") { w, h, c ->
                sky(w, h * 0.75f, c[0], c[1], c[2])
                peaks(w, h, 0.42f, 0.20f, 7, 3, c[3])
                peaks(w, h, 0.60f, 0.18f, 6, 11, c[4])
                peaks(w, h, 0.80f, 0.14f, 8, 5, c[5])
            },
            scene("sea", false, "#1C7C99", "#CFEBFA", "#F3F8FB", "#FFF1CC", "#A9DCEB", "#8CCDE2", "#74BEDA") { w, h, c ->
                sky(w, h * 0.5f, c[0], c[1])
                circle(w * 0.72f, h * 0.36f, h * 0.15f, c[2])
                hills(w, h, 0.46f, 0.012f, 3f, 0f, c[3])
                hills(w, h, 0.64f, 0.022f, 2.5f, 1.4f, c[4])
                hills(w, h, 0.82f, 0.028f, 2f, 2.9f, c[5])
            },
            scene("dunes", false, "#B0592A", "#FCE7CF", "#F9D3B0", "#FFF3DC", "#F0BF8E", "#E5A872", "#D8935C") { w, h, c ->
                sky(w, h * 0.6f, c[0], c[1])
                circle(w * 0.24f, h * 0.27f, h * 0.12f, c[2])
                hills(w, h, 0.50f, 0.07f, 1.1f, 0.6f, c[3])
                hills(w, h, 0.66f, 0.08f, 0.9f, 2.6f, c[4])
                hills(w, h, 0.84f, 0.07f, 1.2f, 4.4f, c[5])
            },
            scene("meadow", false, "#3E7D3A", "#D8F0FA", "#EEF9F2", "#C3E6B8", "#A6D79B", "#8AC782") { w, h, c ->
                sky(w, h * 0.55f, c[0], c[1])
                hills(w, h, 0.42f, 0.06f, 1.3f, 0.3f, c[2])
                hills(w, h, 0.60f, 0.07f, 1f, 2.2f, c[3])
                hills(w, h, 0.80f, 0.06f, 1.4f, 4f, c[4])
            },
            scene("forest", true, "#2E8F86", "#4F7A78", "#3A6463", "#2F5654", "#234543", "#183332") { w, h, c ->
                sky(w, h * 0.7f, c[0], c[1])
                trees(w, h, 0.50f, 0.20f, 17, 2, c[2])
                trees(w, h, 0.70f, 0.24f, 13, 7, c[3])
                trees(w, h, 0.92f, 0.28f, 10, 4, c[4])
            },
            scene("stars", true, "#6E6BD1", "#0B1030", "#1B2350", "#33306B", "#5A5C92") { w, h, c ->
                sky(w, h, c[0], c[1], c[2])
                stars(w, h, 90, 5)
                circle(w * 0.82f, h * 0.24f, h * 0.10f, c[3])
                circle(w * 0.80f, h * 0.22f, h * 0.09f, c[1])
            },
            scene("aurora", true, "#1F9C86", "#07152B", "#0F2C46", "#2E8F7C", "#06101F") { w, h, c ->
                sky(w, h, c[0], c[1])
                stars(w, h * 0.6f, 40, 9)
                aurora(w, h, 0.30f, 0.34f, 0.5f, c[2])
                aurora(w, h, 0.46f, 0.30f, 2.4f, c[2])
                peaks(w, h, 0.84f, 0.14f, 7, 8, c[3])
            },
            scene("city", true, "#C25C9E", "#1E2248", "#4A3A78", "#8C4F86", "#2A2857", "#1C1B40") { w, h, c ->
                sky(w, h * 0.85f, c[0], c[1], c[2])
                houses(w, h, 0.42f, 0.24f, 11, 3, c[3])
                houses(w, h, 0.66f, 0.20f, 9, 8, c[4])
            },
            scene("snow", false, "#3F6C9E", "#DCE8F5", "#F4F8FC", "#E3ECF6", "#CFDEED", "#BACFE3") { w, h, c ->
                sky(w, h * 0.6f, c[0], c[1])
                peaks(w, h, 0.44f, 0.20f, 6, 6, c[3])
                hills(w, h, 0.62f, 0.05f, 1.2f, 1f, c[2])
                trees(w, h, 0.80f, 0.16f, 12, 3, c[4])
                hills(w, h, 0.80f, 0.04f, 1.6f, 3f, c[2])
            },
        )

        private val all = (gradients + scenes).associateBy { it.name }

        private fun gradient(name: String, isDark: Boolean, accent: String, from: String, to: String): PictureTheme {
            val colors = listOf(from.toColorInt(), to.toColorInt())
            return PictureTheme("gradient_$name", isDark, accent.toColorInt(), colors[if (isDark) 0 else 1], colors) { canvas, w, h ->
                canvas.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply {
                    shader = LinearGradient(0f, 0f, w, h, colors[0], colors[1], Shader.TileMode.CLAMP)
                })
            }
        }

        private fun scene(name: String, isDark: Boolean, accent: String, vararg hex: String,
                          paint: Canvas.(Float, Float, List<Int>) -> Unit): PictureTheme {
            val colors = hex.map { it.toColorInt() }
            // the lowest layer is drawn next to the navigation bar
            return PictureTheme("scene_$name", isDark, accent.toColorInt(), colors.last(), colors) { canvas, w, h ->
                canvas.paint(w, h, colors)
            }
        }
    }
}

private class PictureThemeDrawable(private val theme: PictureTheme) : Drawable() {
    override fun draw(canvas: Canvas) = canvas.withSave {
        translate(bounds.left.toFloat(), bounds.top.toFloat())
        theme.draw(this, bounds.width().toFloat(), bounds.height().toFloat())
    }
    override fun onBoundsChange(bounds: Rect) = invalidateSelf()
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
    override fun getConstantState() = object : ConstantState() {
        override fun newDrawable(): Drawable = PictureThemeDrawable(theme)
        override fun getChangingConfigurations() = 0
    }
}

// Parts of the scenes. Positions and sizes are parts of the height or the width of the keyboard.

private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

/** The last color continues below [height]. */
private fun Canvas.sky(width: Float, height: Float, vararg colors: Int) =
    drawPaint(Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, height, colors, null, Shader.TileMode.CLAMP) })

private fun Canvas.circle(x: Float, y: Float, radius: Float, color: Int) = drawCircle(x, y, radius, fill(color))

private fun Canvas.fillBelow(w: Float, h: Float, color: Int, line: Path.() -> Unit) = drawPath(Path().apply {
    moveTo(0f, h)
    line()
    lineTo(w, h)
    close()
}, fill(color))

private fun Canvas.hills(w: Float, h: Float, top: Float, size: Float, waves: Float, start: Float, color: Int) = fillBelow(w, h, color) {
    for (i in 0..60) {
        val angle = start + waves * 2 * PI.toFloat() * i / 60
        lineTo(w * i / 60, h * (top + size * (sin(angle) + 0.35f * sin(angle * 2.3f + 1))))
    }
}

private fun Canvas.peaks(w: Float, h: Float, top: Float, size: Float, count: Int, seed: Long, color: Int) = fillBelow(w, h, color) {
    val random = Random(seed)
    for (i in 0..count * 2) {
        val x = if (i == 0) 0f else if (i == count * 2) 1f else (i + (random.nextFloat() - 0.5f) * 0.7f) / (count * 2)
        val y = if (i % 2 == 0) top + size * (0.55f + 0.45f * random.nextFloat()) else top + size * 0.4f * random.nextFloat()
        lineTo(w * x, h * y)
    }
}

/** [bottom] is where the ground starts. */
private fun Canvas.trees(w: Float, h: Float, bottom: Float, size: Float, count: Int, seed: Long, color: Int) {
    val random = Random(seed)
    val paint = fill(color)
    drawRect(0f, h * bottom - 1, w, h, paint)
    for (i in 0..count) {
        val x = w * (i + (random.nextFloat() - 0.5f) * 0.6f) / count
        val height = h * size * (0.6f + 0.4f * random.nextFloat())
        drawPath(Path().apply {
            for (part in 0..2) {
                val partTop = h * bottom - height * (1 - part * 0.27f)
                val halfWidth = height * (0.14f + part * 0.07f)
                moveTo(x, partTop)
                lineTo(x + halfWidth, partTop + height * 0.46f)
                lineTo(x - halfWidth, partTop + height * 0.46f)
                close()
            }
        }, paint)
    }
}

private fun Canvas.stars(w: Float, h: Float, count: Int, seed: Long) {
    val random = Random(seed)
    val paint = fill(Color.WHITE)
    val size = max(w, h) / 900
    repeat(count) {
        paint.alpha = 70 + random.nextInt(130)
        drawCircle(w * random.nextFloat(), h * random.nextFloat(), size * (0.6f + random.nextFloat()), paint)
    }
}

/** A wavy band that fades upwards. */
private fun Canvas.aurora(w: Float, h: Float, bottom: Float, size: Float, start: Float, color: Int) {
    fun y(i: Int) = h * (bottom + 0.06f * sin(start + 5f * i / 60) + 0.03f * sin(start + 13f * i / 60))
    val path = Path().apply {
        moveTo(0f, y(0))
        for (i in 1..60) lineTo(w * i / 60, y(i))
        for (i in 60 downTo 0) lineTo(w * i / 60, y(i) - h * size)
        close()
    }
    drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = LinearGradient(0f, h * (bottom - size), 0f, h * (bottom + 0.09f), color and 0xFFFFFF,
            (color and 0xFFFFFF) or (0xB0 shl 24), Shader.TileMode.CLAMP)
    })
}

private fun Canvas.houses(w: Float, h: Float, top: Float, size: Float, count: Int, seed: Long, color: Int) {
    val random = Random(seed)
    val wall = fill(color)
    val window = fill(0x50FFD98A)
    val width = w / count
    for (i in 0 until count) {
        val houseTop = h * (top + size * random.nextFloat())
        drawRect(width * i, houseTop, width * (i + 1) + 1, h, wall)
        val step = width / 4
        for (row in 1..12) for (column in 0..2) {
            if (random.nextInt(4) != 0) continue
            val x = width * i + step * (column + 0.75f)
            val y = houseTop + step * row
            drawRect(x, y, x + step * 0.5f, y + step * 0.5f, window)
        }
    }
}
