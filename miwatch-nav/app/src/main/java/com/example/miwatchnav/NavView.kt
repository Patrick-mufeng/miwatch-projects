package com.example.miwatchnav

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.os.SystemClock
import com.example.miwatchnav.core.CX
import com.example.miwatchnav.core.NavEngine
import com.example.miwatchnav.core.VIEW_H
import com.example.miwatchnav.render.NavRenderer
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shows the navigation frame scaled to the whole view. Gestures: tap = next theme, double tap =
 * toggle raster basemap (simulator), long press = day/night, hold ≥ 1.5 s = switch data source.
 */
class NavView(context: Context, private val engine: NavEngine, private val renderer: NavRenderer) : View(context), Choreographer.FrameCallback {
    var onSingleTap: (() -> Unit)? = null
    var onDoubleTap: (() -> Unit)? = null
    var onLongPress: (() -> Unit)? = null
    var onHold: (() -> Unit)? = null

    /** Shows fps / draw time in the corners (development aid). */
    var debug = true

    /** Draws a corner-radius calibration pattern instead of the map (launched with `--ez calib true`). */
    var calibrate = false

    private val choreographer = Choreographer.getInstance()
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f; textAlign = Paint.Align.CENTER }
    private var flashText = ""
    private var flashUntil = 0L
    private var running = false
    private var skip = false
    private var frames = 0
    private var fpsAt = 0L
    private var fps = 0f
    private var drawMs = 0L
    private var downAt = 0L
    private var longFired = false

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            downAt = SystemClock.uptimeMillis()
            longFired = false
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            android.util.Log.d("NavView", "tap ${e.x},${e.y} src=${e.source} dev=${e.deviceId} down=${e.downTime} ev=${e.eventTime}")
            onSingleTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            onDoubleTap?.invoke()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            longFired = true
        }
    })

    init {
        isFocusable = true
        setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) android.util.Log.d("NavView", "down ${ev.x},${ev.y} src=${ev.source} dev=${ev.deviceId}")
            gestures.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP && longFired &&
                SystemClock.uptimeMillis() - downAt >= HOLD_MS
            ) onHold?.invoke()
            true
        }
    }

    /** Shows a line for a few seconds (source / connection changes). */
    fun flash(text: String, ms: Long = 3000) {
        flashText = text
        flashUntil = SystemClock.uptimeMillis() + ms
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun resume() {
        if (running) return
        running = true
        fpsAt = SystemClock.uptimeMillis()
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    /** Vsync callback: draw every other frame (≈30 fps) like the firmware's loop. */
    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        skip = !skip
        if (skip) return
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (calibrate) {
            drawCalibration(canvas, width, height)
            return
        }
        val t0 = SystemClock.uptimeMillis()
        val w = width
        val h = height
        val k = min(w / (2 * CX), h / VIEW_H)
        renderer.draw(canvas, engine, w, h, t0)
        drawMs = SystemClock.uptimeMillis() - t0
        frames++
        if (t0 - fpsAt >= 1000) {
            fps = frames * 1000f / (t0 - fpsAt)
            frames = 0
            fpsAt = t0
        }
        if (debug) {
            // Mid-height on the side edges: the corners are rounded (≈62 px) and would clip text there.
            small.textAlign = Paint.Align.LEFT
            canvas.drawText("${fps.roundToInt()}fps ${drawMs}ms", 22f, h / 2f + 4f, small)
            small.textAlign = Paint.Align.RIGHT
            canvas.drawText("sc ${"%.2f".format(engine.view.sc)}", w - 22f, h / 2f + 4f, small)
            small.textAlign = Paint.Align.CENTER
        }
        if (flashUntil > t0) {
            val ty = h * 0.70f
            val tw = flashPaint.measureText(flashText)
            flashPaint.color = Color.argb(170, 0, 0, 0)
            canvas.drawRoundRect(w / 2f - tw / 2 - 12f, ty - 22f, w / 2f + tw / 2 + 12f, ty + 8f, 14f, 14f, flashPaint)
            flashPaint.color = Color.WHITE
            canvas.drawText(flashText, w / 2f, ty, flashPaint)
        }
    }

    companion object {
        private const val HOLD_MS = 1500L

        /**
         * Corner calibration: nested rounded-rectangle outlines hugging the screen edge, one per
         * candidate corner radius, each in its own colour with a legend in the middle. The
         * outermost outline that still bends completely around the corner ≈ the glass corner
         * radius (in screen px); larger ones have their corners hidden under the bezel.
         */
        private val calPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val calText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 12f; textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        private val contourRadii = intArrayOf(60, 65, 70, 75, 80, 85, 90, 95, 100, 110, 120)
        private val contourRect = RectF()

        private fun contourColor(r: Int): Int =
            Color.HSVToColor(floatArrayOf(240f * (1f - (r - contourRadii.first()).toFloat() / (contourRadii.last() - contourRadii.first())), 1f, 1f))

        private fun drawCalibration(c: Canvas, vw: Int, vh: Int) {
            val w = vw.toFloat()
            val h = vh.toFloat()
            c.drawColor(Color.WHITE)
            // Edge rulers: a tick every 10 px, longer every 50 (grey, under the contours).
            calPaint.style = Paint.Style.STROKE
            calPaint.color = Color.rgb(170, 170, 170)
            calPaint.strokeWidth = 1f
            for (x in 10 until vw step 10) {
                val len = if (x % 50 == 0) 30f else 14f
                c.drawLine(x.toFloat(), 0f, x.toFloat(), len, calPaint)
                c.drawLine(x.toFloat(), h, x.toFloat(), h - len, calPaint)
            }
            for (y in 10 until vh step 10) {
                val len = if (y % 50 == 0) 30f else 14f
                c.drawLine(0f, y.toFloat(), len, y.toFloat(), calPaint)
                c.drawLine(w, y.toFloat(), w - len, y.toFloat(), calPaint)
            }
            // Outlines from the largest radius inwards, so inner ones stay readable.
            calPaint.strokeWidth = 2f
            for (i in contourRadii.indices.reversed()) {
                val r = contourRadii[i]
                calPaint.color = contourColor(r)
                contourRect.set(1f, 1f, w - 1f, h - 1f)
                c.drawRoundRect(contourRect, r.toFloat(), r.toFloat(), calPaint)
            }
            // Legend in the middle.
            calText.textAlign = Paint.Align.LEFT
            val rows = contourRadii.size
            val top = h / 2 - rows * 9f - 40f
            calText.textSize = 15f
            calText.textAlign = Paint.Align.CENTER
            c.drawText("圆角校准 4", w / 2, top - 34f, calText)
            calText.textSize = 12f
            c.drawText("角上能完整拐过去的最大的框", w / 2, top - 16f, calText)
            for (i in contourRadii.indices.reversed()) {
                val y = top + i * 18f
                calPaint.style = Paint.Style.STROKE
                calPaint.strokeWidth = 3f
                calPaint.color = contourColor(contourRadii[i])
                c.drawLine(w / 2 - 44f, y, w / 2 - 14f, y, calPaint)
                calText.textAlign = Paint.Align.LEFT
                calText.color = Color.BLACK
                c.drawText("${contourRadii[i]}", w / 2 - 2f, y + 4f, calText)
            }
            calPaint.style = Paint.Style.FILL
            calText.textAlign = Paint.Align.CENTER
            c.drawText("是什么颜色？对照左边的数字", w / 2, top + rows * 18f + 16f, calText)
        }
    }
}
