package com.freebuff.marcaagua

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageLoaderTest {

    @Test
    fun cargaUnaFotoJpegValida() {
        val context = RuntimeEnvironment.getApplication()
        val file = File(context.cacheDir, "foto.jpg").apply {
            writeBytes(jpegBytes())
        }
        TestImageProvider.file = file
        val info = ProviderInfo().apply {
            authority = TestImageProvider.AUTHORITY
            exported = true
            grantUriPermissions = true
        }
        Robolectric.buildContentProvider(TestImageProvider::class.java).create(info)

        val uri = Uri.parse("content://${TestImageProvider.AUTHORITY}/foto.jpg")
        val bitmap = ImageLoader.load(context, uri)

        assertNotNull("ImageLoader debe devolver la foto", bitmap)
        assertEquals(160, bitmap!!.width)
        assertEquals(100, bitmap.height)
        assertFalse(bitmap.isRecycled)
        assertTrue(bitmap.width in 1..2560)
    }

    private fun jpegBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(160, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
        return out.toByteArray()
    }

    class TestImageProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String = "image/jpeg"

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int = 0

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val source = requireNotNull(file) { "Falta el archivo de prueba" }
            return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        companion object {
            const val AUTHORITY = "com.freebuff.marcaagua.test.images"
            var file: File? = null
        }
    }
}
