package com.freebuff.marcaagua

/**
 * Estilo y transformación de la marca de agua, desacoplados de la vista para
 * poder dibujarla en cada página del PDF.
 */
data class WatermarkSpec(
    val text: String,
    val color: Int,
    val opacity: Float,
    val zoom: Float,
    val rotation: Float,
    val offsetXRatio: Float,
    val offsetYRatio: Float,
    val grayscale: Boolean = false,
)
