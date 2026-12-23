package com.meteomontana.android.ui.components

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
import com.meteomontana.android.data.map.MapStyles
import com.meteomontana.android.domain.util.MapTiles
import com.meteomontana.android.ui.theme.Terra

/** Recorte cuadrado de satélite centrado en un punto (miniatura de un sector): teselas sueltas, sin montar un mapa. */
@Composable
fun MiniSatellite(lat: Double, lon: Double, modifier: Modifier = Modifier, side: Dp = 48.dp, zoom: Int = 16) {
    val tileSide = 128.dp
    val tiles = remember(lat, lon, zoom, side) { MapTiles.around(lat, lon, zoom, (side / tileSide).toDouble()) }
    Box(modifier.size(side).clip(RoundedCornerShape(12.dp)).background(Color(0xFF5B5140))) {
        tiles.forEach { t ->
            AsyncImage(
                model = MapStyles.SATELLITE.first().replace("{z}", "$zoom").replace("{x}", "${t.x}").replace("{y}", "${t.y}"),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopStart)
                    .offset(x = side / 2 + tileSide * t.dx.toFloat(), y = side / 2 + tileSide * t.dy.toFloat())
                    // Sin límites: si no, una tesela más grande que el recorte se centra sola y el mapa sale corrido.
                    .wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(tileSide)
            )
        }
        Box(Modifier.align(Alignment.Center).size(12.dp).clip(CircleShape).background(Color.White).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Terra))
        }
    }
}
