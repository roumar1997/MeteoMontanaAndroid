package com.meteomontana.android.ui.components.floating

/**
 * Reparto vertical de una pantalla «mapa detrás + tarjetas encima», en píxeles y sin Compose (se prueba en la JVM).
 *
 * Arriba van la cabecera y los controles ([controls]), que no se mueven; debajo, una ventana de mapa de [window]; y a
 * partir de ahí la lista. Al deslizarla, la ventana de mapa se encoge hasta [shrink] menos: a partir de ese punto las
 * tarjetas pasan por debajo del borde del mapa.
 */
data class MapTrayGeometry(
    val controls: Float,
    val window: Float,
    val shrink: Float,
    /** Lo que ocupa la píldora del contador, que monta sobre el borde inferior del mapa. */
    val pill: Float,
    /** Con el teclado puesto no queda sitio para el mapa y los resultados: la lista sube hasta los controles (Álvaro, 2026-12-26). */
    val typing: Boolean = false
) {
    private val typingGap: Float get() = pill / 4f

    /** Recorrido de la lista que se gasta en plegar el mapa. */
    val travel: Float get() = if (typing) 0f else shrink

    /** Hueco transparente antes del primer elemento de la lista. */
    val listTop: Float get() = controls + if (typing) typingGap else window - pill

    /** 0 = todo desplegado, 1 = plegado del todo. */
    fun progress(scrolled: Float): Float = if (travel <= 0f) 1f else (scrolled / travel).coerceIn(0f, 1f)

    /** Por encima de esta línea no se pinta ninguna tarjeta. */
    val clipTop: Float get() = controls + if (typing) typingGap else window - shrink

    /**
     * Desde dónde responde la lista al dedo: el primer elemento o el borde de recorte, lo que quede más abajo. Por encima
     * los toques son del mapa.
     */
    fun touchTop(scrolled: Float): Float = maxOf(clipTop, listTop - scrolled)

    /** Borde inferior de la parte de mapa que queda a la vista. */
    fun mapBottom(scrolled: Float): Float = maxOf(clipTop, listTop - scrolled)

    /** Cuánto se sube el mapa al plegar, para que lo que estaba centrado siga centrado en la ventana que queda. */
    fun mapShift(progress: Float): Float = -shrink / 2f * progress

    /**
     * Lo que tapan arriba y abajo, en una pantalla de alto [full], con la bandeja plegada: la ventana es [shrink] más baja y el mapa
     * ya ha subido la mitad. Encuadrando para la ventana entera, lo buscado quedaba debajo del buscador (Álvaro, 2026-12-26).
     */
    fun foldedInsets(full: Float): Pair<Float, Float> =
        controls + shrink / 2f to (full - controls - window + shrink / 2f).coerceAtLeast(0f)

    /**
     * Dónde empieza la tarjeta del punto tocado, de alto [card]: apoyada en el borde de abajo de la ventana de mapa, pero
     * dejando siempre [minMap] de mapa encima para que se vea el punto; si no cabe, monta sobre la lista. Nunca por debajo de [limit].
     */
    fun cardTop(card: Float, minMap: Float, limit: Float): Float =
        (controls + maxOf(window - card, minMap)).coerceAtMost(maxOf(controls, limit - card))
}
