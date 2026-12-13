package com.meteomontana.android.ui.screens.schools.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pin del mapa a partir de su dibujo. El mapa centra el icono en la coordenada, así que va en la mitad de arriba
 * de un lienzo doble y la PUNTA cae justo en el sitio.
 */
internal fun pinBitmap(ctx: Context, @DrawableRes res: Int, heightDp: Int): Bitmap {
    val src = BitmapFactory.decodeResource(ctx.resources, res)
    val h = (heightDp * ctx.resources.displayMetrics.density).toInt()
    val pin = Bitmap.createScaledBitmap(src, src.width * h / src.height, h, true)
    val out = Bitmap.createBitmap(pin.width, h * 2, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(pin, 0f, 0f, null)
    return out
}

/** Icono de un botón del mapa, teñido. */
@Composable
internal fun MapButtonIcon(
    @DrawableRes res: Int,
    contentDescription: String?,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 20.dp
) = Icon(painterResource(res), contentDescription, Modifier.size(size), tint = tint)
