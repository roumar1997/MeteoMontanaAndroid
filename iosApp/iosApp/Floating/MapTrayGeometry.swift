import CoreGraphics

/// Reparto vertical de una pantalla «mapa detrás + tarjetas encima», sin vistas (se prueba en un test). Espejo de
/// `MapTrayGeometry.kt`: arriba van los controles (con la cabecera incluida); debajo, una ventana de mapa, y a partir de
/// ahí la lista. Al deslizar, la cabecera se esconde y la ventana se encoge hasta `shrink` menos.
struct MapTrayGeometry: Equatable {
    var controls: CGFloat
    var header: CGFloat
    var window: CGFloat
    var shrink: CGFloat
    /// Lo que ocupa la píldora del contador, que monta sobre el borde inferior del mapa.
    var pill: CGFloat

    /// En un móvil de 844 de alto la ventana mide 226: la misma proporción en cualquier otro, con topes.
    static func fitting(height: CGFloat, controls: CGFloat) -> MapTrayGeometry {
        let window = min(280, max(150, height * 0.268))
        return MapTrayGeometry(controls: controls, header: Floating.headerHeight + Floating.gap, window: window, shrink: window * 0.425, pill: 34)
    }

    /// Recorrido de la lista que se gasta en plegar cabecera y mapa.
    var travel: CGFloat { header + shrink }
    /// Hueco transparente antes del primer elemento de la lista.
    var listTop: CGFloat { controls + window - pill }
    /// 0 = todo desplegado, 1 = plegado del todo.
    func progress(_ scrolled: CGFloat) -> CGFloat { travel <= 0 ? 1 : min(1, max(0, scrolled / travel)) }
    func controlsBottom(_ progress: CGFloat) -> CGFloat { controls - header * progress }
    /// Por encima de esta línea no se pinta ninguna tarjeta.
    func clipTop(_ progress: CGFloat) -> CGFloat { controlsBottom(progress) + window - shrink }
    /// Desde dónde responde la lista al dedo; por encima, los toques son del mapa.
    func touchTop(_ scrolled: CGFloat) -> CGFloat { max(clipTop(progress(scrolled)), listTop - scrolled) }
    /// Cuánto se sube el mapa al plegar, para que lo centrado siga centrado en la ventana que queda.
    func mapShift(_ progress: CGFloat) -> CGFloat { -(header + shrink) / 2 * progress }
}
