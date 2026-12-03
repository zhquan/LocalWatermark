package com.freebuff.marcaagua

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * Vista que dibuja una imagen y encima una marca de agua de texto.
 *
 * Un dedo arrastra la marca de agua; dos dedos la escalan y la rotan
 * alrededor de su centro.
 */
class WatermarkView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var source: Bitmap? = null

    private val imageRect = RectF()
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val grayscaleFilter = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(0f) }
    )

    var watermarkText: String = ""
        set(value) {
            field = value.trim()
            invalidate()
        }

    var grayscale: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var watermarkColor: Int = Color.WHITE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var watermarkOpacity: Float = 1f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field == clamped) return
            field = clamped
            invalidate()
        }

    val hasImage: Boolean get() = source != null

    // Estado de las transformaciones, disponible para los tests.
    internal val currentOffsetX: Float get() = offsetX
    internal val currentOffsetY: Float get() = offsetY
    internal val currentUserScale: Float get() = userScale
    internal val currentRotation: Float get() = rotationDegrees

    internal fun watermarkSpec(): WatermarkSpec {
        val width = imageRect.width().takeIf { it > 0f } ?: 1f
        val height = imageRect.height().takeIf { it > 0f } ?: 1f
        return WatermarkSpec(
            text = watermarkText,
            color = watermarkColor,
            opacity = watermarkOpacity,
            zoom = userScale,
            rotation = rotationDegrees,
            offsetXRatio = offsetX / width,
            offsetYRatio = offsetY / height,
            grayscale = grayscale,
        )
    }

    private var offsetX = 0f
    private var offsetY = 0f
    private var userScale = 1f
    private var rotationDegrees = 0f

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastDistance = 0f
    private var lastAngle = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var moved = false

    fun setImage(bitmap: Bitmap) {
        if (source !== bitmap) {
            source?.recycle()
            source = bitmap
        }
        offsetX = 0f
        offsetY = 0f
        userScale = 1f
        rotationDegrees = 0f
        updateImageRect()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateImageRect()
    }

    private fun updateImageRect() {
        val bitmap = source
        if (bitmap == null || width == 0 || height == 0) {
            imageRect.setEmpty()
            return
        }
        val scale = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        imageRect.set(left, top, left + drawWidth, top + drawHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(PREVIEW_BACKGROUND)

        val bitmap = source
        if (bitmap != null) {
            if (imageRect.isEmpty) updateImageRect()
            imagePaint.colorFilter = if (grayscale) grayscaleFilter else null
            canvas.drawBitmap(bitmap, null, imageRect, imagePaint)
        }
        drawWatermark(canvas)
    }

    private fun drawWatermark(canvas: Canvas) {
        if (imageRect.isEmpty) return
        WatermarkRenderer.draw(canvas, imageRect, watermarkSpec())
    }

    /**
     * Genera un PNG con la imagen original (o en gris) y la marca de agua
     * colocada tal y como se ve en pantalla.
     */
    fun exportBitmap(): Bitmap? {
        val bitmap = source ?: return null
        if (imageRect.isEmpty) updateImageRect()
        if (imageRect.isEmpty) return null

        val outputWidth = bitmap.width
        val outputHeight = bitmap.height
        val output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (grayscale) paint.colorFilter = grayscaleFilter
        canvas.drawBitmap(
            bitmap,
            null,
            RectF(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat()),
            paint
        )

        WatermarkRenderer.draw(
            canvas,
            RectF(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat()),
            watermarkSpec(),
        )
        return output
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (source == null) return super.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                moved = false
                lastTouchX = event.x
                lastTouchY = event.y
                if (event.pointerCount > 1) startTwoFinger(event)
            }

            MotionEvent.ACTION_POINTER_DOWN -> startTwoFinger(event)

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    moveTwoFinger(event)
                } else {
                    offsetX += event.x - lastTouchX
                    offsetY += event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    moved = true
                    invalidate()
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // Si queda un dedo, continúa el arrastre desde su posición actual.
                lastDistance = 0f
                val remainingIndex = if (event.actionIndex == 0) 1 else 0
                if (remainingIndex < event.pointerCount) {
                    lastTouchX = event.getX(remainingIndex)
                    lastTouchY = event.getY(remainingIndex)
                }
            }

            MotionEvent.ACTION_UP -> {
                lastDistance = 0f
                if (!moved) performClick()
            }

            MotionEvent.ACTION_CANCEL -> lastDistance = 0f
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun startTwoFinger(event: MotionEvent) {
        if (event.pointerCount < 2) return
        lastDistance = distanceBetween(event)
        lastAngle = angleBetween(event)
        lastFocusX = (event.getX(0) + event.getX(1)) / 2f
        lastFocusY = (event.getY(0) + event.getY(1)) / 2f
        moved = true
    }

    private fun moveTwoFinger(event: MotionEvent) {
        val distance = distanceBetween(event)
        val angle = angleBetween(event)
        val focusX = (event.getX(0) + event.getX(1)) / 2f
        val focusY = (event.getY(0) + event.getY(1)) / 2f

        if (lastDistance > 0f && distance > 0f) {
            userScale = (userScale * (distance / lastDistance)).coerceIn(0.1f, 8f)
        }

        var deltaAngle = angle - lastAngle
        while (deltaAngle > 180f) deltaAngle -= 360f
        while (deltaAngle < -180f) deltaAngle += 360f
        rotationDegrees = (rotationDegrees + deltaAngle + 360f) % 360f

        offsetX += focusX - lastFocusX
        offsetY += focusY - lastFocusY

        lastDistance = distance
        lastAngle = angle
        lastFocusX = focusX
        lastFocusY = focusY
        moved = true
        invalidate()
    }

    private fun distanceBetween(event: MotionEvent): Float {
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return hypot(dx, dy)
    }

    private fun angleBetween(event: MotionEvent): Float {
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    }

    companion object {
        private const val PREVIEW_BACKGROUND = 0xFF0D0F14.toInt()
    }
}
