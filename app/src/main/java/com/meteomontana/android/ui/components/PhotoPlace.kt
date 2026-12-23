package com.meteomontana.android.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/** Dónde se dibuja la foto y si va entera (con su fondo desenfocado detrás). */
internal data class PhotoPlace(val rect: Rect, val whole: Boolean)

/** Dónde va la foto dentro de su hueco: llenándolo y centrada en lo dibujado, o entera si las líneas no caben. */
internal fun placePhoto(photo: Size, box: Size, clear: Float, points: List<Offset>, whole: Boolean): PhotoPlace {
    val visible = box.height - clear
    val cover = maxOf(box.width / photo.width, box.height / photo.height)
    val w = photo.width * cover
    val h = photo.height * cover
    val xs = points.map { it.x * w }
    val ys = points.map { it.y * h }
    val fits = points.isEmpty() || (xs.max() - xs.min() <= box.width * SAFE && ys.max() - ys.min() <= visible * SAFE)
    if (whole || !fits) {
        val k = minOf(box.width / photo.width, visible / photo.height)
        val left = (box.width - photo.width * k) / 2
        val top = (visible - photo.height * k) / 2
        return PhotoPlace(Rect(left, top, left + photo.width * k, top + photo.height * k), true)
    }
    val cx = if (xs.isEmpty()) w / 2 else (xs.max() + xs.min()) / 2
    val cy = if (ys.isEmpty()) h / 2 else (ys.max() + ys.min()) / 2
    val left = (box.width / 2 - cx).coerceIn(box.width - w, 0f)
    val top = (visible / 2 - cy).coerceIn(box.height - h, 0f)
    return PhotoPlace(Rect(left, top, left + w, top + h), false)
}

private const val SAFE = 0.88f
