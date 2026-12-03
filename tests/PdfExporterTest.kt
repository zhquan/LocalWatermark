package com.freebuff.marcaagua

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PdfExporterTest {

    @Test
    fun `la copia en gris elimina el color de la pagina`() {
        val source = colorBitmap()
        val gray = PdfExporter.grayscale(source)

        assertEquals(source.width, gray.width)
        assertEquals(source.height, gray.height)

        var coloredPixels = 0
        for (y in 0 until gray.height) {
            for (x in 0 until gray.width) {
                val pixel = gray.getPixel(x, y)
                val max = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                val min = minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                if (max - min > 4) coloredPixels++
            }
        }

        assertEquals(0, coloredPixels)
    }

    private fun colorBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()

        paint.color = Color.RED
        canvas.drawRect(0f, 0f, 100f, 100f, paint)
        paint.color = Color.BLUE
        canvas.drawRect(100f, 0f, 200f, 100f, paint)
        return bitmap
    }
}
