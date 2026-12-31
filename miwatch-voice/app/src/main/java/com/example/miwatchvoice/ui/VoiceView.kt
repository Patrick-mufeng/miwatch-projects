package com.example.miwatchvoice.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View

/**
 * 方向 B「舷窗仪表」的 Canvas 实现。所有尺寸与设计稿（368×448 CSS 像素画布）
 * 1:1 对齐 —— 设计稿的 px 就是这里的 px，勿放大（M0 教训：字号放大一倍即"突兀"）。
 * 深灰座舱 + 琥珀荧光；三态：待机（10% 底量弧）→ 聆听（弧随音量充能 + 计时 + 电平柱）
 * → 等待（扫动）/完成（灰白满圈 + 读数）。
 */
class VoiceView(context: Context) : View(context) {

    enum class Kind { IDLE, REC, WAIT, POLISH, SMART, DONE, FULLTEXT }

    // 与设计稿 :root 一致
    private val cBg = Color.parseColor("#0F1214")
    private val cFg = Color.parseColor("#E8E3D5")
    private val cMuted = Color.parseColor("#8F8A7C")
    private val cAccent = Color.parseColor("#F0A63C")
    private val cPanel = Color.parseColor("#24F0A63C")
    private val cDim = Color.parseColor("#8CE8E3D5")
    private val cDoneArc = Color.parseColor("#40E8E3D5")
    private val cPressDark = Color.parseColor("#12100A")

    private var w = 368
    private var h = 448

    var kind = Kind.IDLE
    var connected = false
    var status = ""
    var finalText = ""
    var finalChars = 0
    private var t0 = 0L
    private var scrollY = 0f
    private var fullLines: List<String> = emptyList()
    private var fullBaselines: FloatArray = FloatArray(0)
    private var fullTotalH = 0f

    private var level = 0f
    private val levels = FloatArray(10)
    private var levelsIdx = 0
    private var waitPhase = 0f

    // 设计稿字号：hud 12.5 / big 40 / label 20 / sub 12 / 正文 17-19 / stat 12 / pill 15
    private val pTicks = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = cDim
        pathEffect = DashPathEffect(floatArrayOf(1.5f, 8.2f), 0f)
    }
    private val pTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = cPanel
    }
    private val pGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#46F0A63C")   // 弧辉光（模拟设计稿的 drop-shadow）
    }
    private val pVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = cAccent
    }
    private val pValGray = Paint(pVal).apply { color = cDim }
    private val pHud = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cMuted
        textSize = 13f
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.1f
    }
    private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cFg
        textSize = 40f
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
        letterSpacing = -0.01f
    }
    private val pLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cFg
        textSize = 20f
        letterSpacing = 0.2f
    }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cMuted
        textSize = 12f
        letterSpacing = 0.3f
    }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cFg
        textSize = 17f
    }
    private val pTextMuted = Paint(pText).apply { color = cMuted }
    private val pStat = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cMuted
        textSize = 12f
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.12f
    }
    private val pPillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = cAccent
    }
    private val pPillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = cAccent
    }
    private val pPillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 15f
        letterSpacing = 0.3f
        typeface = Typeface.DEFAULT_BOLD
    }
    private val pPip = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pBarDim = Paint().apply { color = Color.parseColor("#30E8E3D5") }
    private val pChipFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1C1E23")
    }
    private val pChipStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = Color.parseColor("#3A3938")
    }

    private val gaugeRect = RectF()

    init {
        val dm = resources.displayMetrics
        w = dm.widthPixels
        h = dm.heightPixels
    }

    fun setPressStart() {
        t0 = SystemClock.elapsedRealtime()
        level = 0f
        for (i in levels.indices) levels[i] = 0f
    }

    fun pushLevel(l: Float) {
        val v = l.coerceIn(0f, 1f)
        levels[levelsIdx % levels.size] = v
        levelsIdx++
        level = if (v > level) v else level * 0.82f + v * 0.18f
        postInvalidateOnAnimation()
    }

    fun tickWaiting() {
        waitPhase = (waitPhase + 0.06f) % 1f
        postInvalidateOnAnimation()
    }

    /** 进入全文页（07 屏）：按句分段折行，进度条从顶部开始。 */
    fun enterFullText() {
        if (finalText.isEmpty()) return
        val lines = mutableListOf<String>()
        val baselines = mutableListOf<Float>()
        val maxW = w - 88f
        val lh = pText.textSize * 1.7f
        var cur = StringBuilder()
        var lw = 0f
        var y = 0f
        fun flush(gap: Boolean) {
            lines.add(cur.toString())
            baselines.add(y + pText.textSize)
            y += lh + if (gap) 10f else 0f
        }
        for (ch in finalText) {
            if (ch == '\n') {
                if (cur.isNotEmpty()) flush(true)
                cur = StringBuilder()
                lw = 0f
                continue
            }
            val cw = pText.measureText(ch.toString())
            if (lw + cw > maxW && cur.isNotEmpty()) {
                flush(cur.last() in "。！？；…")
                cur = StringBuilder()
                lw = 0f
            }
            cur.append(ch)
            lw += cw
        }
        if (cur.isNotEmpty()) flush(cur.last() in "。！？；…")
        fullLines = lines
        fullBaselines = baselines.toFloatArray()
        fullTotalH = y
        scrollY = 0f
        kind = Kind.FULLTEXT
        invalidate()
    }

    fun dragScroll(dy: Float) {
        // 手指上滑（dy>0）→ 内容上移 → 看到下方内容
        scrollY = (scrollY + dy).coerceIn(0f, maxScroll())
        postInvalidateOnAnimation()
    }

    fun crownScroll(delta: Float) {
        scrollY = (scrollY + delta * 36f).coerceIn(0f, maxScroll())
        postInvalidateOnAnimation()
    }

    private fun maxScroll() = (fullTotalH - (h - 150f)).coerceAtLeast(0f)

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        // 表冠旋转（Wear OS rotary crown）→ 全文页滚动
        if (event.action == MotionEvent.ACTION_SCROLL && kind == Kind.FULLTEXT) {
            crownScroll(event.getAxisValue(MotionEvent.AXIS_VSCROLL))
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        if (kind == Kind.FULLTEXT) {
            drawFullText(canvas)
            return
        }
        canvas.drawColor(cBg)
        val cx = w / 2f
        val cy = 189f                       // 设计稿：gauge top 64 + 125
        val r = 103f

        drawHud(canvas, cx)

        canvas.drawCircle(cx, cy, 112f, pTicks)
        gaugeRect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(gaugeRect, 135f, 270f, false, pTrack)

        when (kind) {
            Kind.IDLE -> drawVal(canvas, 0.10f, glow = true)
            Kind.REC -> drawVal(canvas, (0.12f + level * 0.60f).coerceIn(0.08f, 0.78f), glow = true)
            Kind.WAIT -> {
                val a0 = 135f + waitPhase * 270f
                canvas.drawArc(gaugeRect, a0, 36f, false, pVal)
            }
            Kind.POLISH -> {
                val a0 = 135f + waitPhase * 270f
                canvas.drawArc(gaugeRect, a0, 36f, false, pValGray)
            }
            Kind.SMART -> drawVal(canvas, 1f, glow = false)
            Kind.DONE -> drawVal(canvas, 1f, glow = false)
            Kind.FULLTEXT -> {}
        }

        when (kind) {
            Kind.IDLE -> {
                drawSpaced(canvas, "待机", cx, cy - 4f, pLabel, 0.5f)
                drawSpaced(canvas, "READY", cx, cy + 26f, pSub, 0.5f)
            }
            Kind.REC -> {
                val sec = (SystemClock.elapsedRealtime() - t0) / 1000.0
                pBig.textAlign = Paint.Align.CENTER
                canvas.drawText(
                    String.format("%02d:%02d", (sec / 60).toInt(), (sec % 60).toInt()),
                    cx, cy + 8f, pBig
                )
                drawBars(canvas, cx, cy + 26f)
            }
            Kind.WAIT -> drawSpaced(canvas, "识别中", cx, cy - 2f, pLabel, 0.3f)
            Kind.POLISH -> {
                drawSpaced(canvas, "整理中", cx, cy - 2f, pLabel, 0.3f)
                pStat.textAlign = Paint.Align.CENTER
                canvas.drawText("原文已先行输入电脑", cx, 330f, pStat)
            }
            Kind.SMART -> {
                drawSpaced(canvas, "已整理", cx, cy - 44f, pLabel, 0.3f)
                if (finalText.isEmpty()) {
                    pTextMuted.textAlign = Paint.Align.CENTER
                    canvas.drawText("润色未生效，已保留原文", cx, cy + 22f, pTextMuted)
                } else {
                    drawClamped(canvas, finalText, cx, cy - 16f, 2, 186)
                }
                if (finalChars > 0) {
                    pStat.textAlign = Paint.Align.CENTER
                    canvas.drawText("$finalChars 字 · 已整理", cx, 330f, pStat)
                }
            }
            Kind.DONE -> {
                drawSpaced(canvas, "完成", cx, cy - 44f, pLabel, 0.3f)
                if (finalText.isEmpty()) {
                    pTextMuted.textAlign = Paint.Align.CENTER
                    canvas.drawText("未识别到内容", cx, cy + 22f, pTextMuted)
                } else {
                    drawClamped(canvas, finalText, cx, cy - 16f, 2, 186)
                }
                if (finalChars > 0) {
                    pStat.textAlign = Paint.Align.CENTER
                    canvas.drawText("$finalChars 字 · 全文在电脑", cx, 330f, pStat)
                }
            }
            Kind.FULLTEXT -> {}
        }

        drawPill(canvas, cx)

        // 一次性状态提示（太短已忽略等）：圆角提示条，置于表盘弧与压杆之间的空隙
        if (status.isNotEmpty()) {
            val tw = pStat.measureText(status)
            val chipW = (tw + 28f).coerceAtMost(w - 60f)
            val chip = RectF(cx - chipW / 2, 312f, cx + chipW / 2, 344f)
            canvas.drawRoundRect(chip, 14f, 14f, pChipFill)
            canvas.drawRoundRect(chip, 14f, 14f, pChipStroke)
            pStat.textAlign = Paint.Align.CENTER
            canvas.drawText(status, cx, 333f, pStat)
        }
        if (kind == Kind.REC || kind == Kind.WAIT || kind == Kind.POLISH) postInvalidateOnAnimation()
    }

    private fun drawVal(canvas: Canvas, frac: Float, glow: Boolean) {
        if (glow) canvas.drawArc(gaugeRect, 135f, 270f * frac.coerceIn(0f, 1f), false, pGlow)
        canvas.drawArc(gaugeRect, 135f, 270f * frac.coerceIn(0f, 1f), false, pVal)
    }

    private fun drawHud(canvas: Canvas, cx: Float) {
        val text = if (connected) "电脑已连接 / 豆包云端" else "连接电脑中… / 豆包云端"
        pHud.textAlign = Paint.Align.CENTER
        val tw = pHud.measureText(text)
        val pipX = cx - tw / 2 - 12f
        pPip.color = when {
            kind == Kind.REC -> cAccent
            connected -> cDim
            else -> Color.parseColor("#558F8A7C")
        }
        canvas.drawCircle(pipX, 39f, 3.5f, pPip)
        canvas.drawText(text, cx, 43f, pHud)
    }

    private fun drawBars(canvas: Canvas, cx: Float, yBase: Float) {
        val n = 5
        val bw = 4.5f
        val gap = 4.5f
        val maxH = 24f
        for (j in 0 until n) {
            val idx = (levelsIdx - n + j + levels.size * 2) % levels.size
            val v = levels[idx].coerceIn(0.06f, 1f)
            val bh = (6f + v * maxH).coerceAtMost(maxH)
            val x = cx + (j - (n - 1) / 2f) * (bw + gap) - bw / 2
            canvas.drawRect(x, yBase + maxH - bh, x + bw, yBase + maxH, pVal)
        }
    }

    private fun drawPill(canvas: Canvas, cx: Float) {
        val left = cx - 110f
        val top = h - 98f
        val right = cx + 110f
        val bottom = h - 40f
        val rect = RectF(left, top, right, bottom)
        val midY = (top + bottom) / 2 + 5f
        when (kind) {
            Kind.REC -> {
                canvas.drawRoundRect(rect, 29f, 29f, pPillFill)
                pPillText.color = cPressDark
                drawSpaced(canvas, "松手发送", cx, midY, pPillText, 0.3f)
            }
            Kind.IDLE -> {
                canvas.drawRoundRect(rect, 29f, 29f, pPillStroke)
                pPillText.color = cAccent
                drawSpaced(canvas, "按住说话", cx, midY, pPillText, 0.3f)
            }
            Kind.WAIT -> {
                pPillStroke.color = cMuted
                canvas.drawRoundRect(rect, 29f, 29f, pPillStroke)
                pPillText.color = cMuted
                drawSpaced(canvas, "识别中", cx, midY, pPillText, 0.3f)
                pPillStroke.color = cAccent
            }
            Kind.POLISH -> {
                pPillStroke.color = cMuted
                canvas.drawRoundRect(rect, 29f, 29f, pPillStroke)
                pPillText.color = cMuted
                drawSpaced(canvas, "无需操作", cx, midY, pPillText, 0.3f)
                pPillStroke.color = cAccent
            }
            Kind.SMART -> {
                pPillStroke.color = cMuted
                canvas.drawRoundRect(rect, 29f, 29f, pPillStroke)
                pPillText.color = cMuted
                drawSpaced(canvas, "回待机", cx, midY, pPillText, 0.3f)
                pPillStroke.color = cAccent
            }
            Kind.DONE -> {
                pPillStroke.color = cMuted
                canvas.drawRoundRect(rect, 29f, 29f, pPillStroke)
                pPillText.color = cMuted
                drawSpaced(canvas, "回待机", cx, midY, pPillText, 0.3f)
                pPillStroke.color = cAccent
            }
            Kind.FULLTEXT -> {}
        }
    }

    private fun drawFullText(canvas: Canvas) {
        canvas.drawColor(cBg)
        val cx = w / 2f
        // 顶部：全文 · N 字 + 进度条
        pHud.textAlign = Paint.Align.CENTER
        canvas.drawText("全文 · ${finalChars} 字", cx, 40f, pHud)
        val trackW = w - 88f
        val frac = if (maxScroll() > 0f) scrollY / maxScroll() else 1f
        canvas.drawRect(cx - trackW / 2, 52f, cx + trackW / 2, 54f, pBarDim)
        canvas.drawRect(cx - trackW / 2, 52f, cx - trackW / 2 + trackW * frac, 54f, pPillFill)
        // 正文（裁剪区内滚动，按句分段的折行）
        canvas.save()
        canvas.clipRect(24f, 72f, w - 24f, h - 64f)
        val top = 86f
        pText.textAlign = Paint.Align.CENTER
        for (i in fullLines.indices) {
            val y = top + fullBaselines[i] - scrollY
            if (y < 60f || y > h - 36f) continue
            canvas.drawText(fullLines[i], cx, y, pText)
        }
        canvas.restore()
        // 底部提示
        pSub.textAlign = Paint.Align.CENTER
        pSub.letterSpacing = 0.1f
        canvas.drawText("表冠滚动 · 双击退出", cx, h - 40f, pSub)
        if (kind == Kind.FULLTEXT) postInvalidateOnAnimation()
    }

    /** CJK 按字符折行 + 超出省略，最多 maxLines 行，水平居中。 */
    private fun drawClamped(canvas: Canvas, text: String, cx: Float, y0: Float, maxLines: Int, maxWidth: Int) {
        if (text.isEmpty()) return
        val lines = mutableListOf<StringBuilder>()
        var cur = StringBuilder()
        var lineW = 0f
        for (ch in text) {
            if (ch == '\n') continue
            val cw = pText.measureText(ch.toString())
            if (lineW + cw > maxWidth && cur.isNotEmpty()) {
                lines.add(cur)
                cur = StringBuilder()
                lineW = 0f
                if (lines.size >= maxLines) break
            }
            cur.append(ch)
            lineW += cw
        }
        if (lines.size < maxLines && cur.isNotEmpty()) lines.add(cur)
        val overflow = lines.size >= maxLines && cur.isNotEmpty() &&
            lines.sumOf { it.length } < text.length
        val shown = lines.take(maxLines).map { it.toString() }.toMutableList()
        if (overflow && shown.isNotEmpty()) {
            val last = shown[shown.size - 1]
            shown[shown.size - 1] = last.dropLast(1) + "…"
        }
        pText.textAlign = Paint.Align.CENTER
        var y = y0 + pText.textSize
        for (s in shown) {
            canvas.drawText(s, cx, y, pText)
            y += pText.textSize * 1.5f
        }
    }

    private fun drawSpaced(canvas: Canvas, text: String, cx: Float, y: Float, paint: Paint, spacing: Float) {
        val old = paint.letterSpacing
        paint.letterSpacing = spacing
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, cx, y, paint)
        paint.letterSpacing = old
    }
}
