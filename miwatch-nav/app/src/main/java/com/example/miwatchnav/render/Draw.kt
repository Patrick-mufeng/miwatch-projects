package com.example.miwatchnav.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max

/** Shared, reusable paints and scratch objects (the watch is single-threaded for drawing). */
class Paints {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val textFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    val textHalo = Paint(textFill).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
    }
    val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
    val path = Path()
    val rect = RectF()
    val mat = Matrix()
}

/**
 * Firmware font sizes 1..7 are 12/16/22/30/40/54/76 px glyph boxes (0.79 of the box is the cap
 * height). Roboto's cap height is 0.711 em, so the text size is 0.79/0.711 ≈ 1.11 × the box.
 */
fun fontPx(legacySize: Int): Float = when (legacySize) {
    1 -> 13.4f
    2 -> 17.8f
    3 -> 24.4f
    4 -> 33.4f
    5 -> 44.5f
    6 -> 60f
    else -> 84.5f
}

/** Baseline offset from the top of the glyph box. */
private fun capPx(legacySize: Int): Float = fontPx(legacySize) * 0.711f

fun Canvas.disc(p: Paints, cx: Float, cy: Float, r: Float, color: Int) {
    p.fill.color = color
    drawCircle(cx, cy, r, p.fill)
}

fun Canvas.rrect(p: Paints, x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
    p.fill.color = color
    p.rect.set(x, y, x + w, y + h)
    drawRoundRect(p.rect, r, r, p.fill)
}

/** Text whose top edge is at [top], centred horizontally on [cx], with a black outline like the HUD. */
fun Canvas.outlinedText(p: Paints, text: String, cx: Float, top: Float, size: Int, color: Int, halo: Int = Color.BLACK) {
    val base = top + capPx(size)
    val px = fontPx(size)
    p.textHalo.textSize = px
    p.textHalo.strokeWidth = max(1.5f, px / 14f)
    p.textHalo.color = halo
    drawText(text, cx, base, p.textHalo)
    p.textFill.textSize = px
    p.textFill.color = color
    drawText(text, cx, base, p.textFill)
}

/** Same, but without the outline, and optionally left-aligned at [cx]. */
fun Canvas.plainText(p: Paints, text: String, cx: Float, top: Float, size: Int, color: Int, center: Boolean = true) {
    val base = top + capPx(size)
    p.textFill.textSize = fontPx(size)
    p.textFill.color = color
    p.textFill.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
    drawText(text, cx, base, p.textFill)
    p.textFill.textAlign = Paint.Align.CENTER
}

/** Dims what is underneath, keeping [keep]/255 of it (the lane strip and banners). */
fun Canvas.dimRect(p: Paints, x: Float, y: Float, w: Float, h: Float, r: Float, keep: Int) {
    p.fill.color = Color.argb((255 - keep).coerceIn(0, 255), 0, 0, 0)
    p.rect.set(x, y, x + w, y + h)
    drawRoundRect(p.rect, r, r, p.fill)
}

/** Width of a string in the HUD font, in 466-space pixels. */
fun textWidth(p: Paints, text: String, size: Int): Float {
    p.textFill.textSize = fontPx(size)
    return p.textFill.measureText(text)
}

/** Scratch matrix helper: build from the 2×3 affine parts. */
fun Matrix.setAffine(a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float) {
    setValues(floatArrayOf(a, b, tx, c, d, ty, 0f, 0f, 1f))
}

/** Fill a path with a colour. */
fun Canvas.fillPath(p: Paints, path: Path, color: Int) {
    p.fill.color = color
    drawPath(path, p.fill)
}
