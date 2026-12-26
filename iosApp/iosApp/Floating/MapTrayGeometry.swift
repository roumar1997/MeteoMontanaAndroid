import CoreGraphics

/// Reparto vertical de una pantalla «mapa detrás + tarjetas encima», sin vistas (se prueba en un test). Espejo de
/// `MapTrayGeometry.kt`: arriba van la cabecera y los controles, que no se mueven; debajo, una ventana de mapa, y a partir
/// de ahí la lista. Al deslizar, la ventana se encoge hasta `shrink` menos.
struct MapTrayGeometry: Equatable {
    var controls: CGFloat
    var window: CGFloat
    var shrink: CGFloat
    /// Lo que ocupa la píldora del contador, que monta sobre el borde inferior del mapa.
    var pill: CGFloat
    /// Con el teclado puesto no queda sitio para el mapa y los resultados: la lista sube hasta los controles (Álvaro, 2026-12-26).
    var typing = false
    private var typingGap: CGFloat { pill / 4 }

    /// En un móvil de 844 de alto la ventana mide 226: la misma proporción en cualquier otro, con topes.
    static func fitting(height: CGFloat, controls: CGFloat) -> MapTrayGeometry {
        let window = min(280, max(150, height * 0.268))
        return MapTrayGeometry(controls: controls, window: window, shrink: window * 0.425, pill: 34)
    }

    /// Recorrido de la lista que se gasta en plegar el mapa.
    var travel: CGFloat { typing ? 0 : shrink }
    /// Hueco transparente antes del primer elemento de la lista.
    var listTop: CGFloat { controls + (typing ? typingGap : window - pill) }
    /// 0 = todo desplegado, 1 = plegado del todo.
    func progress(_ scrolled: CGFloat) -> CGFloat { travel <= 0 ? 1 : min(1, max(0, scrolled / travel)) }
    /// Por encima de esta línea no se pinta ninguna tarjeta.
    var clipTop: CGFloat { controls + (typing ? typingGap : window - shrink) }
    /// Desde dónde responde la lista al dedo; por encima, los toques son del mapa.
    func touchTop(_ scrolled: CGFloat) -> CGFloat { max(clipTop, listTop - scrolled) }
    /// Cuánto se sube el mapa al plegar, para que lo centrado siga centrado en la ventana que queda.
    func mapShift(_ progress: CGFloat) -> CGFloat { -shrink / 2 * progress }
    /// Lo que tapan arriba y abajo, en una pantalla de alto `full`, con la bandeja plegada: la ventana es `shrink` más baja y el mapa
    /// ya ha subido la mitad. Encuadrando para la ventana entera, lo buscado quedaba debajo del buscador (Álvaro, 2026-12-26).
    func foldedInsets(full: CGFloat) -> (top: CGFloat, bottom: CGFloat) {
        (controls + shrink / 2, max(0, full - controls - window + shrink / 2))
    }
    /// Dónde empieza la tarjeta del punto tocado, de alto `card`: apoyada en el borde de abajo de la ventana de mapa, pero dejando
    /// siempre `minMap` de mapa encima para que se vea el punto; si no cabe, monta sobre la lista. Nunca por debajo de `limit`.
    func cardTop(_ card: CGFloat, minMap: CGFloat, limit: CGFloat) -> CGFloat {
        min(controls + max(window - card, minMap), max(controls, limit - card))
    }
}
