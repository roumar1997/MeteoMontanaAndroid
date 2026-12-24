import SwiftUI
import Shared

// Votar el grado teniendo en cuenta la ALTURA (2026-10-15). Un bloque no se siente igual con 1,60 m que con 1,90 m:
// cada persona elige UNA vez si mide más o menos de 1,70 m (se guarda en la mochilita, privado) y sus votos se agrupan
// con los de su altura. Cuando los dos grupos votan un grado muy distinto, el grado se "parte" en dos colores.

/// ¿Cuadra este grado con los filtros elegidos? Sin filtros, todo. Un grado doble cuadra si CUALQUIERA de sus dos
/// grados está elegido (así "6b+/6c" sale al filtrar por 6b+ y también al filtrar por 6c).
func gradeMatches(_ grade: String?, anyOf filters: Set<String>) -> Bool {
    filters.isEmpty || !Set(GradeVotes.shared.parts(grade: grade)).isDisjoint(with: filters)
}

/// Un reparto de grado por altura: el grado preferido por los de más y por los de menos de 1,70 m.
struct GradeSplitInfo: Equatable {
    let tall: String
    let short: String
}

/// Lo justo para pintar la pastilla del grado sin abrir la hoja: cuántos votos hay y si la altura parte la opinión.
struct GradeBadge: Equatable {
    let count: Int
    let split: GradeSplitInfo?
    /// Mi voto, si lo hay.
    var mine: String?
}

/// Grados partidos por altura de CUALQUIER lista (buscador entre escuelas, diario…). Las filas avisan con `want` de las
/// vías que enseñan y la tienda las pide juntas (una sola consulta cada pocos instantes), sin repetir las ya pedidas.
@MainActor
final class GradeSplitsStore: ObservableObject {
    static let shared = GradeSplitsStore()

    @Published private(set) var splits: [String: GradeSplitInfo] = [:]
    private var asked: Set<String> = []
    private var pending: Set<String> = []
    private var flushing = false

    /// Una fila dice "voy a enseñar esta vía": se junta con las demás y se pide todo de golpe.
    func want(_ lineId: String?) {
        guard let lineId, !lineId.isEmpty, !asked.contains(lineId) else { return }
        pending.insert(lineId)
        guard !flushing else { return }
        flushing = true
        Task {
            try? await Task.sleep(nanoseconds: 250_000_000)
            let ids = Array(pending)
            pending.removeAll()
            flushing = false
            await load(lineIds: ids)
        }
    }

    private func load(lineIds: [String]) async {
        let fresh = lineIds.filter { !asked.contains($0) }
        var start = 0
        while start < fresh.count {
            let chunk = Array(fresh[start..<min(start + 500, fresh.count)])
            start += 500
            asked.formUnion(chunk)
            if let map = try? await AppDependencies.shared.container.getGradeSplits.invoke(lineIds: chunk) {
                for (id, s) in map { splits[id] = GradeSplitInfo(tall: s.tallGrade, short: s.shortGrade) }
            } else {
                asked.subtract(chunk)   // sin red: se volverá a pedir al reaparecer la fila
            }
        }
    }
}

/// Más de 1,70, menos o sin decir.
struct HeightChoiceView: View {
    let selected: HeightGroup?
    let onSelect: (HeightGroup) -> Void

    var body: some View {
        VStack(spacing: 6) {
            HStack(spacing: 6) {
                ChoicePill(heightLabel(.tall), selected == .tall, wide: true) { onSelect(.tall) }
                ChoicePill(heightLabel(.short), selected == .short, wide: true) { onSelect(.short) }
            }
            ChoicePill(L("height_prefer_not"), selected == .unspecified, wide: true) { onSelect(.unspecified) }
        }
    }
}

/// El aviso de la hoja de votar cuando todavía no has dicho tu altura: se pide UNA vez, dentro del propio voto.
struct HeightPromptCard: View {
    let selected: HeightGroup?
    let onSelect: (HeightGroup) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(L("height_prompt_title")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
            Text(L("height_prompt_body")).font(.system(size: 13)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
            HeightChoiceView(selected: selected, onSelect: onSelect)
        }
        .padding(12).background(Cumbre.softTerra, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

/// Texto de una altura ("+ 1,70", "− 1,70" o "sin decir").
func heightLabel(_ group: HeightGroup) -> String {
    switch group {
    case .tall: return "+ 1,70"
    case .short: return "− 1,70"
    default: return L("sin decir")
    }
}

/// Los votos de un grado separados por la altura de quien vota: "MÁS DE 1,70 · 9 VOTOS" + sus barras, etc.
struct HeightVoteGroups: View {
    let summary: GradeSummary

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ForEach([("TALL", "height_group_tall"), ("SHORT", "height_group_short"), ("NONE", "height_group_none")], id: \.0) { key, title in
                let votes = (summary.votesByHeight[key] ?? [:]).mapValues { $0.intValue }
                let total = votes.values.reduce(0, +)
                if total > 0 {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(L(title)) · \(LP("height_votes", total))").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        VoteBars(votes: votes, highlight: summary.displayedGrade, myVote: summary.myVote, gradeColored: true)
                    }
                }
            }
        }
    }

    /// ¿Hay votos separados por altura? Si todos son "sin dato" se enseña la barra única de siempre.
    static func hasHeightData(_ summary: GradeSummary) -> Bool {
        let tall = (summary.votesByHeight["TALL"] ?? [:]).values.reduce(0) { $0 + $1.intValue }
        let short = (summary.votesByHeight["SHORT"] ?? [:]).values.reduce(0) { $0 + $1.intValue }
        return tall + short > 0
    }
}
