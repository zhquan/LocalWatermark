package com.freebuff.marcaagua

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WatermarkViewTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @Test
    fun `el patron cubre todas las franjas verticales y horizontales`() {
        val view = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
            watermarkOpacity = 1f
        }
        val output = render(view)

        val vertical = countBands(output, bands = 4, vertical = true, predicate = ::isRed)
        val horizontal = countBands(output, bands = 4, vertical = false, predicate = ::isRed)

        assertTrue("franjas verticales: ${vertical.contentToString()}", vertical.all { it > 0 })
        assertTrue("franjas horizontales: ${horizontal.contentToString()}", horizontal.all { it > 0 })
    }

    @Test
    fun `la opacidad cero oculta la marca`() {
        val view = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
            watermarkOpacity = 0f
        }

        assertEquals(0, countPixels(render(view), ::isRed))
    }

    @Test
    fun `la opacidad controla la intensidad de la marca`() {
        val full = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
            watermarkOpacity = 1f
        }
        val half = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
            watermarkOpacity = 0.5f
        }

        val fullImage = render(full)
        val halfImage = render(half)

        assertTrue(countPixels(fullImage, ::isStrongRed) > 0)
        assertTrue(countPixels(halfImage, ::isRed) > 0)
        assertEquals(0, countPixels(halfImage, ::isStrongRed))
    }

    @Test
    fun `la opacidad se limita entre cero y uno`() {
        val view = createView()

        view.watermarkOpacity = 2f
        assertEquals(1f, view.watermarkOpacity)

        view.watermarkOpacity = -0.5f
        assertEquals(0f, view.watermarkOpacity)
    }

    @Test
    fun `el color elegido se aplica a la marca`() {
        val redView = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
        }
        val blueView = createView().apply {
            watermarkText = "MARCA"
            watermarkColor = Color.BLUE
        }

        val redImage = render(redView)
        val blueImage = render(blueView)

        assertTrue(countPixels(redImage, ::isRed) > 0)
        assertEquals(0, countPixels(redImage, ::isBlue))
        assertTrue(countPixels(blueImage, ::isBlue) > 0)
        assertEquals(0, countPixels(blueImage, ::isRed))
    }

    @Test
    fun `la escala de grises elimina el color de la imagen`() {
        val view = createView().apply {
            setImage(createColorQuadrants())
            watermarkText = ""
            grayscale = true
        }
        val output = render(view)

        var coloredPixels = 0
        for (y in 0 until output.height) {
            for (x in 0 until output.width) {
                val pixel = output.getPixel(x, y)
                val max = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                val min = minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                if (max - min > 4) coloredPixels++
            }
        }

        assertEquals(0, coloredPixels)
    }

    @Test
    fun `la exportacion de la foto aplica la escala de grises`() {
        val view = createView().apply {
            setImage(createColorQuadrants())
            watermarkText = ""
            grayscale = true
        }
        val output = requireNotNull(view.exportBitmap())

        var coloredPixels = 0
        for (y in 0 until output.height) {
            for (x in 0 until output.width) {
                val pixel = output.getPixel(x, y)
                val max = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                val min = minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                if (max - min > 4) coloredPixels++
            }
        }

        assertEquals(0, coloredPixels)
    }

    @Test
    fun `la especificacion incluye la escala de grises`() {
        val grayView = createView().apply { grayscale = true }
        val colorView = createView().apply { grayscale = false }

        assertTrue(grayView.watermarkSpec().grayscale)
        assertFalse(colorView.watermarkSpec().grayscale)
    }

    @Test
    fun `la exportacion conserva la resolucion y cubre la imagen`() {
        val view = createView(
            sourceWidth = 600,
            sourceHeight = 300,
            viewWidth = 400,
            viewHeight = 400,
        ).apply {
            watermarkText = "MARCA"
            watermarkColor = Color.RED
        }

        val exported = view.exportBitmap()
        assertNotNull(exported)
        requireNotNull(exported)

        assertEquals(600, exported.width)
        assertEquals(300, exported.height)
        val bands = countBands(exported, bands = 4, vertical = true, predicate = ::isRed)
        assertTrue("franjas exportadas: ${bands.contentToString()}", bands.all { it > 0 })
    }

    @Test
    fun `un dedo arrastra la marca`() {
        val view = createView()

        dispatch(view, MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 200f, 200f, 0))
        dispatch(view, MotionEvent.obtain(0L, 16L, MotionEvent.ACTION_MOVE, 250f, 230f, 0))
        dispatch(view, MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_UP, 250f, 230f, 0))

        assertEquals(50f, view.currentOffsetX, 0.01f)
        assertEquals(30f, view.currentOffsetY, 0.01f)
        assertEquals(1f, view.currentUserScale, 0.0001f)
        assertEquals(0f, view.currentRotation, 0.0001f)
    }

    @Test
    fun `dos dedos escalan y rotan la marca`() {
        val view = createView()

        dispatch(view, MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 100f, 100f, 0))
        dispatch(
            view,
            multiTouchEvent(
                MotionEvent.ACTION_POINTER_DOWN or
                    (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                100f,
                100f,
                200f,
                100f,
            ),
        )
        dispatch(view, multiTouchEvent(MotionEvent.ACTION_MOVE, 100f, 100f, 200f, 200f))

        assertEquals(1.4142f, view.currentUserScale, 0.01f)
        assertEquals(45f, view.currentRotation, 0.01f)
        assertEquals(0f, view.currentOffsetX, 0.01f)
        assertEquals(50f, view.currentOffsetY, 0.01f)
    }

    @Test
    fun `la especificacion normaliza el desplazamiento para exportar`() {
        val view = createView()
        view.watermarkText = "MARCA"

        dispatch(view, MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 200f, 200f, 0))
        dispatch(view, MotionEvent.obtain(0L, 16L, MotionEvent.ACTION_MOVE, 240f, 220f, 0))
        dispatch(view, MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_UP, 240f, 220f, 0))

        val spec = view.watermarkSpec()
        assertEquals("MARCA", spec.text)
        assertEquals(0.1f, spec.offsetXRatio, 0.001f)
        assertEquals(0.05f, spec.offsetYRatio, 0.001f)
    }

    private fun createView(
        sourceWidth: Int = 400,
        sourceHeight: Int = 400,
        viewWidth: Int = 400,
        viewHeight: Int = 400,
    ): WatermarkView {
        val source = Bitmap.createBitmap(sourceWidth, sourceHeight, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.WHITE)

        val view = WatermarkView(context)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(viewWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewHeight, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, viewWidth, viewHeight)
        view.setImage(source)
        return view
    }

    private fun render(view: WatermarkView): Bitmap {
        val output = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(output))
        return output
    }

    private fun createColorQuadrants(): Bitmap {
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()

        paint.color = Color.RED
        canvas.drawRect(0f, 0f, 200f, 200f, paint)
        paint.color = Color.GREEN
        canvas.drawRect(200f, 0f, 400f, 200f, paint)
        paint.color = Color.BLUE
        canvas.drawRect(0f, 200f, 200f, 400f, paint)
        paint.color = Color.YELLOW
        canvas.drawRect(200f, 200f, 400f, 400f, paint)
        return bitmap
    }

    private fun countPixels(bitmap: Bitmap, predicate: (Int) -> Boolean): Int {
        var count = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (predicate(bitmap.getPixel(x, y))) count++
            }
        }
        return count
    }

    private fun countBands(
        bitmap: Bitmap,
        bands: Int,
        vertical: Boolean,
        predicate: (Int) -> Boolean,
    ): IntArray {
        val counts = IntArray(bands)
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (!predicate(bitmap.getPixel(x, y))) continue
                val index = if (vertical) {
                    y * bands / bitmap.height
                } else {
                    x * bands / bitmap.width
                }
                counts[index.coerceAtMost(bands - 1)]++
            }
        }
        return counts
    }

    private fun isRed(pixel: Int): Boolean {
        val red = Color.red(pixel)
        return red > 180 && red > Color.green(pixel) + 50 && red > Color.blue(pixel) + 50
    }

    private fun isStrongRed(pixel: Int): Boolean =
        Color.red(pixel) > 200 && Color.green(pixel) < 80 && Color.blue(pixel) < 80

    private fun isBlue(pixel: Int): Boolean {
        val blue = Color.blue(pixel)
        return blue > 180 && blue > Color.red(pixel) + 50 && blue > Color.green(pixel) + 50
    }

    private fun dispatch(view: WatermarkView, event: MotionEvent) {
        try {
            view.onTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun multiTouchEvent(
        action: Int,
        firstX: Float,
        firstY: Float,
        secondX: Float,
        secondY: Float,
    ): MotionEvent {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            },
            MotionEvent.PointerProperties().apply {
                id = 1
                toolType = MotionEvent.TOOL_TYPE_FINGER
            },
        )
        val coordinates = arrayOf(
            MotionEvent.PointerCoords().apply {
                x = firstX
                y = firstY
                pressure = 1f
                size = 1f
            },
            MotionEvent.PointerCoords().apply {
                x = secondX
                y = secondY
                pressure = 1f
                size = 1f
            },
        )
        return MotionEvent.obtain(
            0L,
            0L,
            action,
            2,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            0,
            0,
            0,
            0,
        )
    }
}
