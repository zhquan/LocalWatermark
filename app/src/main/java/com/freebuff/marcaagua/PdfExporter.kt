package com.freebuff.marcaagua

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.OutputStream

/**
 * Crea un PDF nuevo rasterizando todas las páginas del PDF original y
 * dibujando la marca de agua en cada una. El PDF de origen no se modifica.
 */
object PdfExporter {

    /** Tope de páginas para evitar agotar CPU, memoria o disco con PDFs enormes. */
    const val MAX_PAGES = 200

    private val grayscaleFilter = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(0f) }
    )

    /**
     * Copia la imagen a escala de grises. La marca de agua se dibuja después,
     * así que conserva su color.
     */
    internal fun grayscale(source: android.graphics.Bitmap): android.graphics.Bitmap {
        val output = android.graphics.Bitmap.createBitmap(
            source.width,
            source.height,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = grayscaleFilter
        Canvas(output).drawBitmap(source, 0f, 0f, paint)
        return output
    }

    fun write(
        context: Context,
        sourceUri: Uri,
        watermark: WatermarkSpec,
        output: OutputStream,
    ): Boolean {
        val descriptor = try {
            context.contentResolver.openFileDescriptor(sourceUri, "r")
        } catch (error: Exception) {
            null
        } ?: return false

        return try {
            PdfRenderer(descriptor).use rendererUse@ { renderer ->
                if (renderer.pageCount == 0) return@rendererUse false

                val document = PdfDocument()
                try {
                    for (index in 0 until minOf(renderer.pageCount, MAX_PAGES)) {
                        renderer.openPage(index).use pageUse@ { page ->
                            val pageWidth = page.width
                            val pageHeight = page.height
                            if (pageWidth <= 0 || pageHeight <= 0) return@pageUse

                            val rendered = PdfLoader.renderPage(page)
                            val bitmap = if (watermark.grayscale) grayscale(rendered) else rendered
                            try {
                                WatermarkRenderer.draw(
                                    Canvas(bitmap),
                                    RectF(
                                        0f,
                                        0f,
                                        bitmap.width.toFloat(),
                                        bitmap.height.toFloat(),
                                    ),
                                    watermark,
                                )

                                val pageInfo = PdfDocument.PageInfo
                                    .Builder(pageWidth, pageHeight, index + 1)
                                    .create()
                                val pdfPage = document.startPage(pageInfo)
                                pdfPage.canvas.drawColor(Color.WHITE)
                                pdfPage.canvas.drawBitmap(
                                    bitmap,
                                    null,
                                    RectF(
                                        0f,
                                        0f,
                                        pageWidth.toFloat(),
                                        pageHeight.toFloat(),
                                    ),
                                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                                )
                                document.finishPage(pdfPage)
                            } finally {
                                bitmap.recycle()
                                if (bitmap !== rendered) rendered.recycle()
                            }
                        }
                    }

                    document.writeTo(output)
                    true
                } finally {
                    document.close()
                }
            }
        } catch (error: Exception) {
            false
        } catch (error: OutOfMemoryError) {
            false
        } finally {
            descriptor.close()
        }
    }
}
