package com.freebuff.marcaagua

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfLoaderTest {

    @Test
    fun `acepta el mime application pdf`() {
        assertTrue(PdfLoader.looksLikePdf("application/pdf", null))
    }

    @Test
    fun `acepta el mime application x-pdf`() {
        assertTrue(PdfLoader.looksLikePdf("application/x-pdf", null))
    }

    @Test
    fun `acepta la extension pdf con mime generico`() {
        assertTrue(PdfLoader.looksLikePdf("application/octet-stream", "Informe.PDF"))
    }

    @Test
    fun `acepta la extension pdf sin mime`() {
        assertTrue(PdfLoader.looksLikePdf(null, "informe.pdf"))
    }

    @Test
    fun `rechaza una imagen aunque el nombre acabe en pdf`() {
        assertFalse(PdfLoader.looksLikePdf("image/jpeg", "foto.pdf"))
    }

    @Test
    fun `rechaza un mime desconocido aunque el nombre acabe en pdf`() {
        assertFalse(PdfLoader.looksLikePdf("text/plain", "informe.pdf"))
    }

    @Test
    fun `rechaza un archivo que no es pdf`() {
        assertFalse(PdfLoader.looksLikePdf(null, "foto.jpg"))
    }
}
