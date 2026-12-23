package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.meteomontana.android.domain.util.MapTiles
import com.meteomontana.android.ui.theme.Terra

/** Foto aérea centrada en un punto, del tamaño de su hueco: teselas sueltas, sin montar un mapa. */
@Composable
fun AerialPhoto(lat: Double, lon: Double, modifier: Modifier = Modifier, zoom: Int = 16) {
    BoxWithConstraints(modifier.clipToBounds().background(Color(0xFF5B5140))) {
        val tiles = remember(lat, lon, zoom, maxWidth, maxHeight) {
            MapTiles.around(lat, lon, zoom, (maxWidth / TILE).toDouble(), (maxHeight / TILE).toDouble())
        }
        tiles.forEach { t ->
            AsyncImage(
                model = MapTiles.satelliteUrl(t.x, t.y, zoom), contentDescription = null,
                modifier = Modifier.align(Alignment.TopStart)
                    .offset(x = maxWidth / 2 + TILE * t.dx.toFloat(), y = maxHeight / 2 + TILE * t.dy.toFloat())
                    // Sin límites: si no, una tesela más grande que el recorte se centra sola y el mapa sale corrido.
                    .wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(TILE)
            )
        }
    }
}

private val TILE = 128.dp

/** Recorte cuadrado de satélite con su punto en el centro (miniatura de un sector). */
@Composable
fun MiniSatellite(lat: Double, lon: Double, modifier: Modifier = Modifier, side: Dp = 48.dp, zoom: Int = 16) {
    Box(modifier.size(side).clip(RoundedCornerShape(12.dp))) {
        AerialPhoto(lat, lon, Modifier.size(side), zoom)
        Box(Modifier.align(Alignment.Center).size(12.dp).clip(CircleShape).background(Color.White).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Terra))
        }
    }
}
