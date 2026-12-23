package com.meteomontana.android.ui.components.floating

/**
 * Reparto vertical de una pantalla «mapa detrás + tarjetas encima», en píxeles y sin Compose (se prueba en la JVM).
 *
 * Arriba van los controles ([controls], con la cabecera de [header] incluida); debajo, una ventana de mapa de [window]; y
 * a partir de ahí la lista. Al deslizar la lista, la cabecera se esconde y la ventana de mapa se encoge hasta [shrink]
 * menos: a partir de ese punto las tarjetas pasan por debajo del borde del mapa.
 */
data class MapTrayGeometry(
    val controls: Float,
    val header: Float,
    val window: Float,
    val shrink: Float,
    /** Lo que ocupa la píldora del contador, que monta sobre el borde inferior del mapa. */
    val pill: Float
) {
    /** Recorrido de la lista que se gasta en plegar cabecera y mapa. */
    val travel: Float get() = header + shrink

    /** Hueco transparente antes del primer elemento de la lista. */
    val listTop: Float get() = controls + window - pill

    /** 0 = todo desplegado, 1 = plegado del todo. */
    fun progress(scrolled: Float): Float = if (travel <= 0f) 1f else (scrolled / travel).coerceIn(0f, 1f)

    /** Dónde acaban los controles con ese pliegue. */
    fun controlsBottom(progress: Float): Float = controls - header * progress

    /** Por encima de esta línea no se pinta ninguna tarjeta. */
    fun clipTop(progress: Float): Float = controlsBottom(progress) + window - shrink

    /**
     * Desde dónde responde la lista al dedo: el primer elemento o el borde de recorte, lo que quede más abajo. Por encima
     * los toques son del mapa.
     */
    fun touchTop(scrolled: Float): Float = maxOf(clipTop(progress(scrolled)), listTop - scrolled)

    /** Borde inferior de la parte de mapa que queda a la vista. */
    fun mapBottom(scrolled: Float): Float = maxOf(clipTop(progress(scrolled)), listTop - scrolled)

    /** Cuánto se sube el mapa al plegar, para que lo que estaba centrado siga centrado en la ventana que queda. */
    fun mapShift(progress: Float): Float = -(header + shrink) / 2f * progress
}
