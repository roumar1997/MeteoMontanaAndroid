package com.meteomontana.android.domain.util

/** Dónde queda la foto dentro de su hueco. [whole] = va entera, con su fondo desenfocado detrás. */
data class PhotoSpot(val left: Double, val top: Double, val width: Double, val height: Double, val whole: Boolean)

/** Cómo llenar un hueco con una foto sin cortar lo dibujado. Cálculo puro, igual en iOS y Android. */
object PhotoFill {
    /** Cuánto del hueco pueden ocupar las líneas para darlas por enteras. */
    private const val SAFE = 0.88
    /** Lo más que ocupa una foto del alto de la pantalla: una vertical de móvil (3:4) cabe entera y aún se ven las líneas de debajo. */
    private const val TALLEST = 0.62

    /**
     * La forma (ancho entre alto) del hueco de una foto a todo el ancho: la suya, salvo que sea tan alta que se coma la pantalla.
     * Entonces va entera en un hueco más bajo, con ella misma desenfocada a los lados.
     */
    fun frameRatio(photoRatio: Double, width: Double, screenHeight: Double): Double =
        if (width <= 0 || screenHeight <= 0) photoRatio else maxOf(photoRatio, width / (screenHeight * TALLEST))

    /**
     * Llena el hueco centrada en lo dibujado o, si las líneas no caben (o se pide [whole]), entera.
     * @param clear lo que tapa el texto por abajo.
     * @param xs,ys puntos dibujados, de 0 a 1 sobre la foto.
     */
    fun place(
        photoWidth: Double, photoHeight: Double, boxWidth: Double, boxHeight: Double, clear: Double, xs: List<Double>, ys: List<Double>, whole: Boolean
    ): PhotoSpot {
        val visible = boxHeight - clear
        val cover = maxOf(boxWidth / photoWidth, boxHeight / photoHeight)
        val w = photoWidth * cover
        val h = photoHeight * cover
        val fits = xs.isEmpty() || ((xs.max() - xs.min()) * w <= boxWidth * SAFE && (ys.max() - ys.min()) * h <= visible * SAFE)
        if (whole || !fits) {
            val k = minOf(boxWidth / photoWidth, visible / photoHeight)
            return PhotoSpot((boxWidth - photoWidth * k) / 2, (visible - photoHeight * k) / 2, photoWidth * k, photoHeight * k, true)
        }
        val cx = if (xs.isEmpty()) w / 2 else (xs.max() + xs.min()) / 2 * w
        val cy = if (ys.isEmpty()) h / 2 else (ys.max() + ys.min()) / 2 * h
        // El redondeo puede dejar el mínimo un pelo por encima de cero.
        return PhotoSpot((boxWidth / 2 - cx).coerceIn(minOf(boxWidth - w, 0.0), 0.0), (visible / 2 - cy).coerceIn(minOf(boxHeight - h, 0.0), 0.0), w, h, false)
    }
}
