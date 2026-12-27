package com.skonester.shiira.browser.arc.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.skonester.shiira.browser.arc.EASEL_BACKGROUND
import com.skonester.shiira.browser.arc.EASEL_COLORS
import com.skonester.shiira.browser.arc.EaselItem
import com.skonester.shiira.browser.arc.EaselType
import com.skonester.shiira.browser.arc.easelBounds
import com.skonester.shiira.browser.arc.easelExportScale
import java.io.ByteArrayOutputStream
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws an easel's items, on screen and in the exported picture. The look follows the desktop's
 * drawEasel in workspace-model.js.
 */
internal class EaselPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val paths = HashMap<String, Pair<List<Float>, Path>>()
    private val layouts = HashMap<String, Pair<Triple<String, Float, Int>, StaticLayout>>()

    fun draw(canvas: Canvas, items: List<EaselItem>, picture: (String) -> Bitmap?) {
        items.forEach { draw(canvas, it, picture) }
        if (paths.size + layouts.size > items.size * 2 + 64) {
            val ids = items.mapTo(HashSet()) { it.id }
            paths.keys.retainAll(ids)
            layouts.keys.retainAll(ids)
        }
    }

    fun draw(canvas: Canvas, item: EaselItem, picture: (String) -> Bitmap?) {
        val color = EASEL_COLORS[item.color] ?: EASEL_COLORS.values.first()
        val saved = canvas.save()
        canvas.translate(item.x, item.y)
        paint.color = color
        paint.strokeWidth = item.strokeWidth
        paint.style = if (item.filled) Paint.Style.FILL else Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeJoin = Paint.Join.MITER
        when (item.type) {
            EaselType.RECT -> canvas.drawRect(0f, 0f, item.width, item.height, paint)
            EaselType.ELLIPSE -> canvas.drawOval(0f, 0f, item.width, item.height, paint)
            EaselType.ARROW -> drawArrow(canvas, item)
            EaselType.PEN -> {
                canvas.scale(item.width / max(1f, item.penWidth), item.height / max(1f, item.penHeight))
                drawStroke(canvas, path(item), color, item.strokeWidth)
            }
            EaselType.NOTE -> {
                paint.style = Paint.Style.FILL
                canvas.drawRect(0f, 0f, item.width, item.height, paint)
                drawText(canvas, item, NOTE_TEXT)
            }
            EaselType.TEXT -> drawText(canvas, item, color)
            EaselType.IMAGE -> {
                box.set(0f, 0f, item.width, item.height)
                val bitmap = item.image?.let(picture)
                if (bitmap != null) {
                    canvas.drawBitmap(bitmap, null, box, paint)
                } else {
                    paint.color = PICTURE_MISSING
                    paint.style = Paint.Style.FILL
                    canvas.drawRect(box, paint)
                }
            }
        }
        canvas.restoreToCount(saved)
    }

    fun drawStroke(canvas: Canvas, path: Path, color: Int, width: Float) {
        paint.color = color
        paint.strokeWidth = width
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path, paint)
    }

    private fun drawArrow(canvas: Canvas, item: EaselItem) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(0f, 0f, item.width, item.height, paint)
        val angle = atan2(item.height, item.width)
        val head = 15f + item.strokeWidth
        for (side in listOf(angle - 0.5f, angle + 0.5f)) {
            canvas.drawLine(item.width, item.height, item.width - head * cos(side), item.height - head * sin(side), paint)
        }
    }

    private fun path(item: EaselItem): Path {
        paths[item.id]?.let { (points, path) -> if (points === item.points) return path }
        val path = Path()
        for (n in 0 until item.points.size - 1 step 2) {
            if (n == 0) path.moveTo(item.points[0], item.points[1]) else path.lineTo(item.points[n], item.points[n + 1])
        }
        // A single tap is a dot, which a path with no length would not draw.
        if (item.points.size in 2..3) path.lineTo(item.points[0] + 0.1f, item.points[1])
        paths[item.id] = item.points to path
        return path
    }

    private fun drawText(canvas: Canvas, item: EaselItem, color: Int) {
        if (item.text.isEmpty()) return
        val layout = layout(item)
        layout.paint.color = color
        canvas.clipRect(0f, 0f, item.width, item.height)
        canvas.translate(TEXT_MARGIN, TEXT_MARGIN)
        layout.draw(canvas)
    }

    private fun layout(item: EaselItem): StaticLayout {
        val key = Triple(item.text, item.textSize, max(1, (item.width - TEXT_MARGIN * 2).toInt()))
        layouts[item.id]?.let { (known, layout) -> if (known == key) return layout }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = item.textSize }
        val metrics = textPaint.fontMetrics
        val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, textPaint, key.third)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(item.textSize * 1.35f - (metrics.descent - metrics.ascent), 1f)
            .build()
        layouts[item.id] = key to layout
        return layout
    }

    /** Makes a text or note tall enough for its text. */
    fun fitted(item: EaselItem): EaselItem {
        val needed = ceil(layout(item).height + TEXT_MARGIN * 2)
        return if (item.type == EaselType.TEXT) item.copy(height = needed) else item.copy(height = max(item.height, needed))
    }

    companion object {
        const val TEXT_MARGIN = 12f
        private const val NOTE_TEXT = 0xFF10191F.toInt()
        private const val PICTURE_MISSING = 0x33FFFFFF

        /** A PNG of everything on the canvas. */
        fun export(items: List<EaselItem>, picture: (String) -> Bitmap?): ByteArray {
            val bounds = easelBounds(items)
            val scale = easelExportScale(bounds)
            val bitmap = Bitmap.createBitmap(
                max(1, ceil(bounds.width * scale).toInt()), max(1, ceil(bounds.height * scale).toInt()), Bitmap.Config.ARGB_8888
            )
            try {
                val canvas = Canvas(bitmap)
                canvas.drawColor(EASEL_BACKGROUND)
                canvas.scale(scale, scale)
                canvas.translate(-bounds.x, -bounds.y)
                EaselPainter().draw(canvas, items, picture)
                return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }
    }
}
