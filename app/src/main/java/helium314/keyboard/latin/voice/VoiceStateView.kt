// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import kotlin.math.max

/** Shown instead of suggestions while the user is speaking: five bars that follow the voice, and a word about the state. */
@SuppressLint("ViewConstructor")
class VoiceStateView(context: Context) : View(context) {
    private val levels = FloatArray(5)
    private var text = ""
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Settings.getValues().mColors.get(ColorType.SUGGESTED_WORD)
        textSize = pixels(TypedValue.COMPLEX_UNIT_SP, 16f)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Settings.getValues().mColors.get(ColorType.ACTION_KEY_BACKGROUND)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = pixels(TypedValue.COMPLEX_UNIT_DIP, 3f)
    }

    private fun pixels(unit: Int, size: Float) = TypedValue.applyDimension(unit, size, resources.displayMetrics)

    fun show(newText: String, level: Float) {
        if (newText != text) {
            text = newText
            contentDescription = newText
        }
        levels.copyInto(levels, 0, 1)
        levels[levels.lastIndex] = level
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val gap = barPaint.strokeWidth * 2
        val barsWidth = gap * (levels.size - 1)
        val space = gap * 2
        val label = TextUtils.ellipsize(text, textPaint, max(0f, width - barsWidth - space * 3), TextUtils.TruncateAt.END)
        val labelWidth = textPaint.measureText(label, 0, label.length)
        val left = (width - barsWidth - space - labelWidth) / 2
        val middle = height / 2f
        levels.forEachIndexed { i, level ->
            val half = barPaint.strokeWidth / 2 + level * height * 0.3f
            val x = left + i * gap
            canvas.drawLine(x, middle - half, x, middle + half, barPaint)
        }
        val baseline = middle - (textPaint.ascent() + textPaint.descent()) / 2
        canvas.drawText(label, 0, label.length, left + barsWidth + space, baseline, textPaint)
    }
}
