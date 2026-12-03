package com.freebuff.marcaagua

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns

data class PdfPreview(val bitmap: android.graphics.Bitmap, val pageCount: Int)

/**
 * Lee un PDF: la vista previa usa la primera página y el exportador recorre
 * todas las páginas con [renderPage].
 */
object PdfLoader {

    private const val MAX_SIDE = 2560
    private const val MAX_SCALE = 2.5f

    fun isPdf(context: Context, uri: Uri): Boolean {
        val resolver = context.contentResolver
        val type = try {
            resolver.getType(uri)
        } catch (error: Exception) {
            null
        }

        if (type.equals("application/pdf", ignoreCase = true) ||
            type.equals("application/x-pdf", ignoreCase = true)
        ) {
            return true
        }
        if (type != null && !type.equals("application/octet-stream", ignoreCase = true)) {
            return false
        }

        val name = try {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
        } catch (error: Exception) {
            null
        }
        return looksLikePdf(type, name)
    }

    internal fun looksLikePdf(type: String?, displayName: String?): Boolean {
        if (type.equals("application/pdf", ignoreCase = true) ||
            type.equals("application/x-pdf", ignoreCase = true)
        ) {
            return true
        }
        if (type != null && !type.equals("application/octet-stream", ignoreCase = true)) {
            return false
        }
        return displayName?.endsWith(".pdf", ignoreCase = true) == true
    }

    fun loadPreview(context: Context, uri: Uri): PdfPreview? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount == 0) {
                        null
                    } else {
                        renderer.openPage(0).use { page ->
                            PdfPreview(renderPage(page), pageCount)
                        }
                    }
                }
            }
        } catch (error: Exception) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }
    }

    internal fun renderPage(page: PdfRenderer.Page): Bitmap {
        val maxSide = maxOf(page.width, page.height).coerceAtLeast(1)
        val scale = (MAX_SIDE.toFloat() / maxSide).coerceAtMost(MAX_SCALE)
        val width = (page.width * scale).toInt().coerceAtLeast(1)
        val height = (page.height * scale).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val matrix = Matrix().apply { setScale(scale, scale) }
        page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }
}
