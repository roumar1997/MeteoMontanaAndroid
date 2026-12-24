import SwiftUI

/// Las líneas de una foto mientras se dibujan: qué significa cada gesto, el imán que las une y el deshacer. Los puntos van de
/// 0 a 1 sobre la foto. No sabe nada de pantallas. Gemelo de `TopoDrawing.kt`.
@MainActor
final class TopoDrawing: ObservableObject {
    @Published private(set) var lines: [[CGPoint]]
    @Published var selected: Int
    /// Unir a las otras líneas al pasar cerca. Se puede apagar a mitad para compartir solo un tramo.
    @Published var magnet = true
    /// Enseñar solo la elegida. El imán sigue viendo las demás.
    @Published var onlySelected = false
    @Published private var history: [(line: Int, points: [CGPoint])] = []
    /// 1 = foto entera; 0,25 = ampliada x4. El imán y el paso del trazo miden siempre lo mismo en pantalla.
    var zoom: CGFloat = 1
    private var grabbed: Int?
    private var drawing = false

    init(_ lines: [[CGPoint]], first: Int) {
        self.lines = lines
        selected = min(max(first, 0), max(lines.count - 1, 0))
    }

    var canUndo: Bool { !history.isEmpty }
    var current: [CGPoint] { lines.indices.contains(selected) ? lines[selected] : [] }
    /// Los puntos de la elegida que están unidos a otra línea.
    var joined: Set<Int> { TopoShared.joinedIndices(current, others: others) }

    /// Solo las ya trazadas: un punto suelto haría de imán y se llevaría el trazo a donde no es.
    private var others: [[CGPoint]] { lines.enumerated().filter { $0.offset != selected && $0.element.count >= 2 }.map(\.element) }

    private func remember() {
        history.append((selected, current))
        if history.count > 40 { history.removeFirst() }
    }

    func strokeStart(_ x: CGFloat, _ y: CGFloat) -> [CGPoint] {
        guard lines.indices.contains(selected) else { return [] }
        remember()
        drawing = true
        // Con cientos de puntos (líneas antiguas), mover uno solo haría un pico en vez de mover la línea.
        if current.count > 40 { lines[selected] = TopoShared.simplifyStroke(current) }
        // Sobre un punto de una línea ya trazada, se agarra ese punto. Con dos aún se está dibujando y estorbaría.
        grabbed = current.count >= 3 ? TopoShared.nearestVertexIndex(current, x: x, y: y) : nil
        if let grabbed { lines[selected][grabbed] = CGPoint(x: x, y: y) } else { lines[selected] = [CGPoint(x: x, y: y)] }
        return current
    }

    func strokePoint(_ x: CGFloat, _ y: CGFloat) -> [CGPoint] {
        guard lines.indices.contains(selected) else { return [] }
        if let grabbed, current.indices.contains(grabbed) {
            lines[selected][grabbed] = CGPoint(x: x, y: y)
        } else {
            // Con el dedo casi quieto llegan decenas de puntos iguales por segundo, y la limpieza borraría la línea.
            let step: CGFloat = 0.003 * zoom
            let far = current.last.map { abs(x - $0.x) + abs(y - $0.y) > step } ?? true
            if far { lines[selected].append(CGPoint(x: x, y: y)) }
        }
        return current
    }

    /// Ha entrado un segundo dedo para ampliar, o era un toque: todo como estaba.
    func strokeCancel() {
        guard drawing else { return }
        if let before = history.popLast() { lines[before.line] = before.points }
        grabbed = nil
        drawing = false
    }

    func strokeEnd() {
        let fixing = grabbed != nil
        grabbed = nil
        drawing = false
        guard current.count >= 2 else { return }
        // Al corregir un punto no se suaviza: borraría justo el que se acaba de colocar.
        let clean = fixing ? current : TopoShared.simplifyStroke(current)
        lines[selected] = TopoShared.applyMagnet(clean, others: others, threshold: 0.04 * zoom, enabled: magnet)
    }

    /// Punto a punto: más preciso que a mano alzada.
    func tap(_ x: CGFloat, _ y: CGFloat) {
        guard lines.indices.contains(selected) else { return }
        remember()
        lines[selected] = TopoShared.appendPoint(current, CGPoint(x: x, y: y), others: others, threshold: 0.04 * zoom, enabled: magnet)
    }

    func clear() {
        guard !current.isEmpty else { return }
        remember()
        lines[selected] = []
    }

    func undo() {
        guard let before = history.popLast() else { return }
        lines[before.line] = before.points
        selected = before.line
    }
}
