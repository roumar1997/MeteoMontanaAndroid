package com.meteomontana.android.data.map

import android.content.Context
import android.graphics.Color
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView

/**
 * Arranque perezoso de MapLibre: ya no se hace en `Application.onCreate` (frenaba el arranque en frío).
 * Se llama en un hueco libre del hilo principal tras arrancar y, por si acaso, justo antes de crear cada MapView.
 */
object MapLibreInit {
    @Volatile private var done = false

    fun ensure(context: Context) {
        if (done) return
        synchronized(this) {
            if (done) return
            MapLibre.getInstance(context.applicationContext)
            done = true
        }
    }
}

/** Contexto con MapLibre ya arrancado, para crear un MapView. */
fun Context.withMapLibre(): Context = also { MapLibreInit.ensure(it) }

/** Un mapa nuevo. [background] es lo que se ve hasta que carga el estilo (el de fábrica es crema). */
fun newMapView(context: Context, background: String = MapStyles.SATELLITE_BG): MapView = MapView(
    context.withMapLibre(),
    MapLibreMapOptions.createFromAttributes(context).textureMode(true).foregroundLoadColor(Color.parseColor(background))
)
