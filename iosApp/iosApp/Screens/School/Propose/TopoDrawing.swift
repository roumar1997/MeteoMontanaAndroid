import Shared
import SwiftUI

/// `LineSketch` (shared) para SwiftUI: qué hace cada gesto, cuándo se unen las líneas y el deshacer. Gemelo de `TopoDrawing.kt`.
@MainActor
final class TopoDrawing: ObservableObject {
    private let sketch: LineSketch
    @Published private(set) var lines: [[CGPoint]]
    /// Enseñar solo la elegida. Las demás siguen contando para unirse a ellas.
    @Published var onlySelected = false

    init(_ lines: [[CGPoint]], first: Int) {
        self.lines = lines
        sketch = LineSketch(initial: lines.map(TopoShared.kpoints), first: Int32(first))
    }

    var selected: Int { get { Int(sketch.selected) } set { objectWillChange.send(); sketch.selected = Int32(newValue) } }
    var joins: Bool { get { sketch.joins } set { objectWillChange.send(); sketch.joins = newValue } }
    var canUndo: Bool { sketch.canUndo }
    var hasOthers: Bool { sketch.hasOthers }
    var joined: Set<Int> { Set(sketch.joined.map(\.intValue)) }
    /// La elegida ya tiene línea.
    var drawn: Bool { sketch.isDrawn(line: sketch.selected) }
    /// La siguiente sin dibujar.
    var next: Int? { sketch.nextUndrawn()?.intValue }
    var current: [CGPoint] { lines.indices.contains(selected) ? lines[selected] : [] }

    /// Ampliación (1 = foto entera; 0,25 = x4) y tamaño de la foto en pantalla: de ellos sale la puntería del dedo.
    func zoomed(_ factor: CGFloat) { sketch.zoom = Float(factor) }
    func sized(_ size: CGSize) { sketch.sized(width: Float(size.width), height: Float(size.height)) }

    func strokeStart(_ x: CGFloat, _ y: CGFloat) -> [CGPoint] { sketch.strokeStart(x: Float(x), y: Float(y)); return live() }
    func strokePoint(_ x: CGFloat, _ y: CGFloat) -> [CGPoint] { sketch.strokePoint(x: Float(x), y: Float(y)); return live() }
    func strokeCancel() { sketch.strokeCancel(); sync() }
    func strokeEnd() { sketch.strokeEnd(); sync() }
    func tap(_ x: CGFloat, _ y: CGFloat) { sketch.tap(x: Float(x), y: Float(y)); sync() }
    func clear() { sketch.clear(); sync() }
    func undo() { sketch.undo(); sync() }

    /// Con el dedo encima solo se convierte la línea que cambia: la pinta el lienzo.
    private func live() -> [CGPoint] { TopoShared.cgpoints(sketch.current) }
    private func sync() { lines = sketch.lines.map(TopoShared.cgpoints) }
}
