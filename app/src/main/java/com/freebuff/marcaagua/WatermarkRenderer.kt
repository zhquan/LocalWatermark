package com.freebuff.marcaagua

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dibuja la marca de agua repetida sobre cualquier rectángulo. Se usa en la
 * vista previa y en cada página del PDF exportado.
 */
internal object WatermarkRenderer {

    private const val BASE_TEXT_RATIO = 0.10f

    fun draw(canvas: Canvas, rect: RectF, spec: WatermarkSpec) {
        val text = spec.text.trim()
        if (text.isEmpty() || rect.isEmpty) return

        val lines = text.split('\n')
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        val outlinePaint = Paint(textPaint).apply {
            style = Paint.Style.STROKE
            color = 0x70000000
            clearShadowLayer()
        }

        val maxTextWidth = rect.width() * 0.96f
        var textSize = (min(rect.width(), rect.height()) * BASE_TEXT_RATIO * spec.zoom)
            .coerceAtLeast(8f)

        textPaint.textSize = textSize
        val widestLine = lines.maxOf { textPaint.measureText(it) }
        if (widestLine > maxTextWidth && widestLine > 0f) {
            textSize = (textSize * maxTextWidth / widestLine).coerceAtLeast(8f)
        }

        val opacity = spec.opacity.coerceIn(0f, 1f)
        val luminance = (
            Color.red(spec.color) * 0.299f +
                Color.green(spec.color) * 0.587f +
                Color.blue(spec.color) * 0.114f
            ) / 255f
        val lightText = luminance > 0.55f

        textPaint.textSize = textSize
        textPaint.color = spec.color
        textPaint.alpha = (255 * opacity).roundToInt()
        textPaint.setShadowLayer(
            textSize * 0.18f,
            0f,
            textSize * 0.06f,
            Color.argb((0x99 * opacity).roundToInt(), 0, 0, 0)
        )
        outlinePaint.textSize = textSize
        outlinePaint.strokeWidth = (textSize * 0.07f).coerceAtLeast(1f)
        outlinePaint.color = if (lightText) Color.BLACK else Color.WHITE
        outlinePaint.alpha = ((if (lightText) 112 else 85) * opacity).roundToInt()

        val tileTextWidth = lines.maxOf { textPaint.measureText(it) }
        val lineHeight = textSize * 1.22f
        val blockHeight = lineHeight * lines.size
        val tileWidth = (tileTextWidth + textSize * 1.8f).coerceAtLeast(1f)
        val rowHeight = (blockHeight + textSize * 0.8f).coerceAtLeast(1f)
        val metrics = textPaint.fontMetrics
        val offsetX = spec.offsetXRatio * rect.width()
        val offsetY = spec.offsetYRatio * rect.height()
        val centerX = rect.centerX() + offsetX
        val centerY = rect.centerY() + offsetY

        // Radio suficiente para cubrir la página aunque el patrón esté girado.
        val coverage = hypot(
            rect.width().toDouble(),
            rect.height().toDouble()
        ).toFloat() + hypot(offsetX.toDouble(), offsetY.toDouble()).toFloat() +
            maxOf(tileWidth, rowHeight)
        val columns = ceil(coverage / tileWidth).toInt().coerceIn(1, 60)
        val rows = ceil(coverage / rowHeight).toInt().coerceIn(1, 60)
        val firstBaselineOffset =
            -blockHeight / 2f + lineHeight / 2f - (metrics.ascent + metrics.descent) / 2f

        canvas.save()
        canvas.clipRect(rect)
        canvas.rotate(spec.rotation, centerX, centerY)
        for (row in -rows..rows) {
            val tileCenterY = centerY + row * rowHeight
            for (column in -columns..columns) {
                val tileCenterX = centerX + column * tileWidth
                lines.forEachIndexed { index, line ->
                    val baseline = tileCenterY + firstBaselineOffset + index * lineHeight
                    canvas.drawText(line, tileCenterX, baseline, outlinePaint)
                    canvas.drawText(line, tileCenterX, baseline, textPaint)
                }
            }
        }
        canvas.restore()
    }
}
