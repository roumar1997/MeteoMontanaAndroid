import Shared
import SwiftUI

// Las caras de cada piedra de la guía y lo que comparten la guía, su PDF y la ficha de la piedra.

/// Una cara de la piedra: una foto y las vías dibujadas sobre ELLA (numeradas 1, 2, 3… como en la ficha).
struct GuideFace: Identifiable {
    let blockId: String
    let photo: String?
    let lines: [LineSearchHit]
    var id: String { "\(blockId)|\(photo ?? "")" }
}

extension GuideBlock {
    /// Las vías agrupadas por la foto en la que están dibujadas, en el orden en que aparecen.
    var faces: [GuideFace] {
        var order: [String] = []
        var byPhoto: [String: [LineSearchHit]] = [:]
        for h in lines {
            let k = h.photoPath ?? ""
            if byPhoto[k] == nil { order.append(k) }
            byPhoto[k, default: []].append(h)
        }
        return order.map { GuideFace(blockId: blockId, photo: $0.isEmpty ? nil : $0, lines: byPhoto[$0] ?? []) }
    }
}

extension GuideFace {
    /// Las líneas como las pinta la ficha de la piedra. Los números siguen de una foto a la siguiente (`first`).
    func topoVias(from first: Int = 1) -> [TopoVia] {
        lines.enumerated().map { i, h in
            TopoVia(number: first + i, grade: h.grade, startType: h.startType, points: TopoParse.points(h.linePath))
        }
    }
}

/// El número de la línea en la foto, con el color de su grado.
struct LineNumber: View {
    let number: Int
    let grade: String?
    var body: some View {
        let easy = GradeColor.style(grade).dark
        Text("\(number)").font(.system(size: 12, weight: .bold)).foregroundStyle(easy ? Color(hex: 0x1C1C1A) : .white)
            .frame(width: 24, height: 24).background(easy ? GradePill.easy : GradeColor.chip(grade), in: Circle())
    }
}

/// Una vía en el listado del inicio de sector (con su piedra, para saltar a ella).
struct GuideChip: Identifiable {
    let block: GuideBlock
    let hit: LineSearchHit
    var id: String { hit.lineId ?? "\(block.blockId)|\(hit.lineName ?? "")" }
}

/// Orden de dificultad de un grado francés (3 … 9c+); lo que no se entiende ("?", proyecto), al final.
enum GradeOrder {
    static func score(_ g: String) -> Int {
        let chars = Array((GradeRangeUI.base(g) ?? g).uppercased())
        guard let first = chars.first, let num = first.wholeNumberValue else { return 10_000 }
        var score = num * 100
        if chars.count > 1, let l = "ABCD".firstIndex(of: chars[1]) {
            score += "ABCD".distance(from: "ABCD".startIndex, to: l) * 10
        }
        if chars.last == "+" { score += 1 }
        return score
    }
}

/// Coloca las etiquetas en filas, pasando a la siguiente cuando no caben (como un texto).
struct GuideFlowLayout: Layout {
    var spacing: CGFloat = 6

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxW = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0, widest: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > maxW { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing
            rowH = max(rowH, s.height)
            widest = max(widest, x - spacing)
        }
        return CGSize(width: min(widest, maxW), height: y + rowH)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += rowH + spacing; rowH = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(width: min(s.width, bounds.width), height: s.height))
            x += s.width + spacing
            rowH = max(rowH, s.height)
        }
    }
}
