package com.meteomontana.android.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.meteomontana.android.domain.util.PhotoFill

/** Dónde se dibuja la foto y si va entera (con su fondo desenfocado detrás). */
data class PhotoPlace(val rect: Rect, val whole: Boolean)

/** Dónde va la foto dentro de su hueco: llenándolo y centrada en lo dibujado, o entera si las líneas no caben. */
fun placePhoto(photo: Size, box: Size, clear: Float, points: List<Offset>, whole: Boolean): PhotoPlace {
    val spot = PhotoFill.place(
        photo.width.toDouble(), photo.height.toDouble(), box.width.toDouble(), box.height.toDouble(), clear.toDouble(),
        points.map { it.x.toDouble() }, points.map { it.y.toDouble() }, whole
    )
    val left = spot.left.toFloat()
    val top = spot.top.toFloat()
    return PhotoPlace(Rect(left, top, left + spot.width.toFloat(), top + spot.height.toFloat()), spot.whole)
}
