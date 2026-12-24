package com.meteomontana.android.ui.components.pinmap

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.ImageSource

private const val RASTER_SOURCE = "raster-source"
private const val RASTER_LAYER = "raster-layer"

/** Una imagen estirada sobre un trozo de mapa. Sin [image] no se ve nada, pero el sitio queda preparado. */
data class MapRaster(
    val north: Double, val south: Double, val east: Double, val west: Double,
    val image: Bitmap?, val opacity: Float = 1f
)

/** La capa se crea una vez por estilo; pasar de imagen o cambiar la opacidad solo actualiza, y así la película va fluida. */
@Composable
internal fun RasterEffects(style: Style?, raster: MapRaster?) {
    val ready = style?.takeIf { it.isFullyLoaded }
    LaunchedEffect(ready, raster?.image) {
        ready ?: return@LaunchedEffect
        val image = raster?.image
        val source = ready.getSourceAs<ImageSource>(RASTER_SOURCE)
        if (image == null) return@LaunchedEffect
        if (source != null) source.setImage(image) else install(ready, raster, image)
    }
    LaunchedEffect(ready, raster?.opacity, raster?.image == null) {
        ready?.getLayer(RASTER_LAYER)?.setProperties(PropertyFactory.rasterOpacity(if (raster?.image == null) 0f else raster.opacity))
    }
}

private fun install(style: Style, raster: MapRaster, image: Bitmap) {
    val corners = LatLngQuad(
        LatLng(raster.north, raster.west), LatLng(raster.north, raster.east),
        LatLng(raster.south, raster.east), LatLng(raster.south, raster.west)
    )
    style.addSource(ImageSource(RASTER_SOURCE, corners, image))
    val layer = RasterLayer(RASTER_LAYER, RASTER_SOURCE).withProperties(
        PropertyFactory.rasterOpacity(raster.opacity),
        // El radar da unos 2 km por punto: suavizado al ampliar.
        PropertyFactory.rasterResampling("linear")
    )
    style.addLayerBelow(layer, USER_LAYER)
}
