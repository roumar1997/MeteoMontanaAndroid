import SwiftUI
import Shared

// Tramos COMPARTIDOS entre vías — espejo Swift de sharedSegmentLines de TopoRenderer.kt (shared). Igual que GradeColor/TopoParse: iOS pinta nativo,
// así que la lógica se replica aquí. Si se toca la versión Kotlin, tocar esta.

enum TopoShared {
    /// Largo de cada franja del tramo compartido, en px del canvas.
    /// = SHARED_STRIPE_PX. Los canvas escalados (share 1080) lo multiplican.
    static let stripe: CGFloat = 22

    /// Guion de TODAS las líneas (estilo guía: discontinuas para no tapar la
    /// roca) — espejo del dashPx por defecto de renderTopo.
    static let dash: [CGFloat] = [12, 9]

    /// Clave de un punto normalizado, redondeado a 4 decimales (robusto frente
    /// al viaje JSON; al unir se copian los valores exactos).
    private static func pointKey(_ p: CGPoint) -> String {
        "\(Int((p.x * 10000).rounded())),\(Int((p.y * 10000).rounded()))"
    }

    private static func segmentKey(_ a: CGPoint, _ b: CGPoint) -> String {
        let ka = pointKey(a), kb = pointKey(b)
        return ka <= kb ? "\(ka)|\(kb)" : "\(kb)|\(ka)"
    }

    /// Segmento compartido → índices (ordenados) de las vías que lo comparten.
    /// Solo entradas con 2+ vías.
    static func sharedSegmentLines(_ lines: [[CGPoint]]) -> [String: [Int]] {
        var byKey: [String: Set<Int>] = [:]
        for (idx, pts) in lines.enumerated() {
            guard pts.count >= 2 else { continue }
            for i in 0..<(pts.count - 1) {
                byKey[segmentKey(pts[i], pts[i + 1]), default: []].insert(idx)
            }
        }
        return byKey.filter { $0.value.count >= 2 }.mapValues { $0.sorted() }
    }

    /// Una racha de la polilínea: puntos + vías que comparten ese tramo
    /// (vacío = tramo propio).
    struct Run { let pts: [CGPoint]; let sharers: [Int] }

    /// Trocea una polilínea (puntos NORMALIZADOS) en rachas propias/compartidas.
    static func splitRuns(_ points: [CGPoint], shared: [String: [Int]]) -> [Run] {
        guard points.count >= 2 else { return [Run(pts: points, sharers: [])] }
        var runs: [Run] = []
        var runStart = 0
        var runSharers = shared[segmentKey(points[0], points[1])] ?? []
        for i in 1..<(points.count - 1) {
            let s = shared[segmentKey(points[i], points[i + 1])] ?? []
            if s != runSharers {
                runs.append(Run(pts: Array(points[runStart...i]), sharers: runSharers))
                runStart = i
                runSharers = s
            }
        }
        runs.append(Run(pts: Array(points[runStart...]), sharers: runSharers))
        return runs
    }

    /// (dash, phase) de la franja de la vía [lineIdx] en una racha compartida,
    /// escalado por [s]. nil si la racha no es compartida.
    static func stripeStyle(_ run: Run, lineIdx: Int, scale s: CGFloat = 1) -> (dash: [CGFloat], phase: CGFloat)? {
        guard run.sharers.count >= 2 else { return nil }
        let n = CGFloat(run.sharers.count)
        let k = CGFloat(run.sharers.firstIndex(of: lineIdx) ?? 0)
        return ([stripe * s, stripe * s * (n - 1)], k * stripe * s)
    }

    /// QUITA EL SOBRE-TRAZADO de trazos antiguos (espejo de dropRetrace de
    /// TopoRenderer.kt): linePath que recorren la misma línea varias veces
    /// («La ola»: 3 pasadas) rellenan los huecos del guion entre pasadas y la
    /// línea se ve CONTINUA (y el canvas pinta 3×). Si hay varias pasadas y la
    /// más larga cubre ≥80% del ancho, nos quedamos solo con esa.
    static func dropRetrace(_ points: [CGPoint]) -> [CGPoint] {
        guard points.count >= 8 else { return points }
        let xs = points.map { $0.x }, ys = points.map { $0.y }
        let spanX = (xs.max() ?? 0) - (xs.min() ?? 0)
        let spanY = (ys.max() ?? 0) - (ys.min() ?? 0)
        let horizontal = spanX >= spanY
        let span = horizontal ? spanX : spanY
        guard span > 1e-6 else { return points }
        func axis(_ p: CGPoint) -> CGFloat { horizontal ? p.x : p.y }

        var travelled: CGFloat = 0
        for i in 0..<(points.count - 1) { travelled += abs(axis(points[i + 1]) - axis(points[i])) }
        guard travelled >= span * 1.6 else { return points }

        let tol: CGFloat = 0.01
        var runs: [(Int, Int)] = []
        var runStart = 0
        var dir: CGFloat = 0
        var reversal: CGFloat = 0
        var reversalStart = -1
        for i in 0..<(points.count - 1) {
            let step = axis(points[i + 1]) - axis(points[i])
            if dir == 0, abs(step) > 1e-6 {
                dir = step > 0 ? 1 : -1
            } else if dir != 0, step * dir < 0 {
                if reversalStart < 0 { reversalStart = i }
                reversal += abs(step)
                if reversal > tol {
                    runs.append((runStart, reversalStart))
                    runStart = reversalStart
                    dir = -dir
                    reversal = 0; reversalStart = -1
                }
            } else {
                reversal = 0; reversalStart = -1
            }
        }
        runs.append((runStart, points.count - 1))
        guard runs.count >= 2 else { return points }
        let best = runs.max { abs(axis(points[$0.1]) - axis(points[$0.0]))
                            < abs(axis(points[$1.1]) - axis(points[$1.0])) }!
        let bestSpan = abs(axis(points[best.1]) - axis(points[best.0]))
        guard bestSpan >= span * 0.8 else { return points }
        return Array(points[best.0...best.1])
    }

}

// MARK: - Acierto de vía/vértice (puente directo al módulo compartido)

extension TopoShared {

    /// [CGPoint] → la lista de pares que espera el módulo compartido.
    static func kpoints(_ pts: [CGPoint]) -> [KotlinPair<KotlinFloat, KotlinFloat>] {
        pts.map { KotlinPair(first: KotlinFloat(float: Float($0.x)),
                             second: KotlinFloat(float: Float($0.y))) }
    }

    /// Qué vía has tocado. **No se reimplementa aquí**: se llama al código
    /// compartido, que es el que tiene los tests. Lo de arriba en este fichero
    /// son espejos escritos a mano por historia; lo nuevo entra por el puente.
    static func nearestLineIndex(_ lines: [[CGPoint]], x: CGFloat, y: CGFloat,
                                 maxDistance: Float = 0.05) -> Int? {
        TopoHitTestKt.nearestLineIndex(lines: lines.map { kpoints($0) },
                                       px: Float(x), py: Float(y),
                                       maxDistance: maxDistance)?.intValue
    }

    static func cgpoints(_ pts: [KotlinPair<KotlinFloat, KotlinFloat>]) -> [CGPoint] {
        // Al volver de Float salen colas (0,10000000149): sin quitarlas, una línea sin tocar parecería cambiada.
        func clean(_ v: KotlinFloat?) -> CGFloat { CGFloat(((v?.doubleValue ?? 0) * 1_000_000).rounded() / 1_000_000) }
        return pts.map { CGPoint(x: clean($0.first), y: clean($0.second)) }
    }

    /// De arriba abajo: el número va en la primera punta y la salida en la última, aunque se dibujara como se escala.
    static func fromTopToStart(_ points: [CGPoint], startType: String?) -> [CGPoint] {
        points.count < 2 ? points : cgpoints(TopoRendererKt.fromTopToStart(points: kpoints(points), startType: startType))
    }

    /// Cada línea con los vértices de las demás que caen sobre ella: así un camino compartido tiene los mismos tramos en todas.
    static func withSharedVertices(_ lines: [[CGPoint]]) -> [[CGPoint]] {
        lines.count < 2 ? lines : TopoJoinKt.withSharedVertices(lines: lines.map(kpoints)).map(cgpoints)
    }

    /// Dónde van el número y la salida de cada línea para que se lean todos aunque compartan principio o final (`TopoBadges.kt`).
    static func badges(_ lines: [(points: [CGPoint], number: Bool, start: Bool)], size: CGSize, numberSpacing: CGFloat, startSpacing: CGFloat)
        -> [(number: CGPoint?, start: CGPoint?)] {
        func point(_ p: KotlinPair<KotlinFloat, KotlinFloat>?) -> CGPoint? {
            guard let x = p?.first?.doubleValue, let y = p?.second?.doubleValue else { return nil }
            return CGPoint(x: x, y: y)
        }
        let places = TopoBadgesKt.placeBadges(lines: lines.map { BadgeLine(points: kpoints($0.points), number: $0.number, start: $0.start) },
                                              width: Float(size.width), height: Float(size.height),
                                              numberSpacing: Float(numberSpacing), startSpacing: Float(startSpacing))
        return places.map { (number: point($0.number), start: point($0.start)) }
    }
}
