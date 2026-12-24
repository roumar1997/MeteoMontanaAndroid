import SwiftUI
import Shared

/// Votación comunitaria (C2/C5) — espejo de CommunityVoteUi.kt de Android.
/// Regla de diseño (DESIGN.md): todo lo VOTABLE lleva el mismo lenguaje —
/// chip con borde DISCONTINUO terra + ▾. Se aprende una vez.

/// Chip pulsable con borde discontinuo terra + ▾.
struct VotableChip: View {
    let text: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text(text).font(Cumbre.mono(11, .bold)).tracking(0.8)
                Text("▾").font(.system(size: 10))
            }
            .foregroundStyle(Cumbre.terra)
            .padding(.horizontal, 10).padding(.vertical, 4)
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .strokeBorder(Cumbre.terra, style: StrokeStyle(lineWidth: 1.5, dash: [5, 3.5]))
            )
        }
        .buttonStyle(.plain)
    }
}

/// Estado de la votación del bloque abierto. Regla DI: use cases del container.
@MainActor
final class CommunityVoteStore: ObservableObject {
    @Published var orientation: [OrientationSummary] = []
    @Published var sunByPhoto: [Int: SunHours] = [:]   // -1 = bloque entero
    @Published var grade: GradeSummary? = nil
    /// Lo justo de cada vía para pintar su pastilla de grado sin abrir la hoja: nº de votos y si la altura parte la opinión.
    @Published var gradeBadges: [String: GradeBadge] = [:]
    /// Mi altura (más o menos de 1,70 m), privada; nil = todavía no la he elegido.
    @Published var myHeight: HeightGroup? = nil

    private var container: IosDependencyContainer { AppDependencies.shared.container }

    private func key(_ photoIndex: Int?) -> Int { photoIndex.map { Int(truncating: $0 as NSNumber) } ?? -1 }

    func summaryFor(_ photoIndex: Int?) -> OrientationSummary? {
        orientation.first { s in
            if let pi = photoIndex { return s.photoIndex?.intValue == pi }
            return s.photoIndex == nil
        }
    }

    func loadOrientation(blockId: String) async {
        if let list = try? await container.getOrientation.invoke(blockId: blockId) {
            orientation = list
        }
    }

    func loadSun(blockId: String, photoIndex: Int?) async {
        let kotlinIdx: KotlinInt? = photoIndex.map { KotlinInt(int: Int32($0)) }
        if let sun = try? await container.getSunHours.invoke(blockId: blockId, photoIndex: kotlinIdx) {
            sunByPhoto[key(photoIndex)] = sun
        }
    }

    func voteOrientation(blockId: String, photoIndex: Int?, aspect: String) async {
        let kotlinIdx: KotlinInt? = photoIndex.map { KotlinInt(int: Int32($0)) }
        if let list = await reporting(L("No se pudo registrar el voto"), {
            try await self.container.voteOrientation.invoke(
                blockId: blockId, photoIndex: kotlinIdx, aspect: aspect)
        }) {
            orientation = list
            await loadSun(blockId: blockId, photoIndex: photoIndex)
        }
    }

    func loadGrade(lineId: String) async {
        grade = nil
        if let g = try? await container.getGradeVotes.invoke(lineId: lineId) {
            grade = g
            gradeBadges[lineId] = Self.badge(g)
            if let mine = Self.height(from: g.myHeight) { myHeight = mine }
        }
    }

    /// El grupo de altura que manda el servidor (TALL | SHORT | NONE) como valor Swift.
    private static func height(from raw: String?) -> HeightGroup? {
        switch raw {
        case "TALL": return .tall
        case "SHORT": return .short
        case "NONE": return .unspecified
        default: return nil
        }
    }

    nonisolated static func badge(_ g: GradeSummary) -> GradeBadge {
        GradeBadge(
            count: g.votes.values.reduce(0) { $0 + $1.intValue },
            split: g.heightSplit.map { GradeSplitInfo(tall: $0.tallGrade, short: $0.shortGrade) }, mine: g.myVote)
    }

    /// Mi altura guardada (para saber si hay que pedirla al votar).
    func loadMyHeight() async {
        // Primero lo guardado en local (instantáneo, vale sin conexión); luego se refresca con el servidor.
        if let h = try? await container.getMyHeight.cached() { myHeight = h }
        if let h = try? await container.getMyHeight.invoke() { myHeight = h }
    }

    /// La elijo UNA vez (en la hoja de votar o en la mochilita); sus votos ya hechos pasan a contar en su grupo.
    func setMyHeight(_ group: HeightGroup) async {
        if let saved = await reporting(L("No se pudo guardar tu altura"), {
            try await self.container.setMyHeight.invoke(group: group)
        }) {
            myHeight = saved
            if let lineId = grade?.lineId { await loadGrade(lineId: lineId) }
        }
    }

    /// Votos de grado de todas las vías de una piedra, a la vez (una consulta por vía; una piedra tiene pocas).
    func loadGradeCounts(lineIds: [String]) async {
        let container = self.container
        var found: [String: GradeBadge] = [:]
        await withTaskGroup(of: (String, GradeBadge)?.self) { group in
            for id in lineIds {
                group.addTask {
                    guard let g = try? await container.getGradeVotes.invoke(lineId: id) else { return nil }
                    return (id, CommunityVoteStore.badge(g))
                }
            }
            for await r in group { if let r { found[r.0] = r.1 } }
        }
        // Se vuelca FUERA del grupo: así la propiedad (del actor principal) se toca desde el actor principal.
        gradeBadges.merge(found) { _, new in new }
    }

    /// Quita MI voto de grado (y recalcula el resumen).
    func removeGrade(lineId: String) async {
        if let g = await reporting(L("No se pudo quitar el voto"), {
            try await self.container.removeGradeVote.invoke(lineId: lineId)
        }) {
            grade = g
            gradeBadges[lineId] = Self.badge(g)
        }
    }

    /// Guarda el voto. Devuelve true si salió bien (la hoja de votar se cierra solo entonces).
    @discardableResult
    func voteGrade(lineId: String, grade newGrade: String) async -> Bool {
        do {
            let g = try await container.voteGrade.invoke(lineId: lineId, grade: newGrade)
            grade = g
            gradeBadges[lineId] = Self.badge(g)
            return true
        } catch {
            let text = String(describing: error)
            ErrorPresenter.shared.show(
                text.contains("403") || text.contains("GRADE_VOTE")
                    ? L("Solo puede votar el grado quien la tiene en su diario")
                    : ErrorPresenter.friendly(error, fallback: L("No se pudo registrar el voto")))
            return false
        }
    }
}

/// Barras de votos (compartidas por orientación y grado).
struct VoteBars: View {
    let votes: [String: Int]
    let highlight: String?
    let myVote: String?
    /// En los votos de GRADO: cada barra lleva el color de su grado.
    var gradeColored = false

    /// Más votado primero; en empate, por grado o por nombre: lo decide shared (mismo orden en Android).
    private var ordered: [(option: String, count: Int)] {
        VoteOrdering.shared.ordered(votes: votes.mapValues { KotlinInt(int: Int32($0)) })
            .map { (option: $0.option, count: Int($0.count)) }
    }

    var body: some View {
        let maxCount = max(votes.values.max() ?? 1, 1)
        VStack(spacing: 6) {
            ForEach(ordered, id: \.option) { option, count in
                let barColor = gradeColored ? GradeColor.chip(option) : Cumbre.terra
                HStack(spacing: 8) {
                    Text(gradeColored ? option.uppercased() : aspectLabel(option)).font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(option == highlight ? Cumbre.terra : Cumbre.ink)
                        .frame(width: ordered.contains { $0.option.contains("/") } ? 64 : 38, alignment: .leading)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Cumbre.paper2)
                            Capsule()
                                .fill(option == highlight ? barColor : barColor.opacity(0.55))
                                .overlay(Capsule().stroke(gradeColored ? Cumbre.rule : Color.clear, lineWidth: 1))
                                .frame(width: max(geo.size.width * CGFloat(count) / CGFloat(maxCount), 14))
                        }
                    }
                    .frame(height: 14)
                    Text("\(count)" + (option == myVote ? L(" · tú ✓") : ""))
                        .font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                }
            }
        }
    }
}

/// Hacia dónde mira la piedra (o una de sus fotos) y cuándo le da el sol.
struct OrientationVoteSheet: View {
    @ObservedObject var store: CommunityVoteStore
    let blockId: String
    let photoIndex: Int?
    /// Paso fino (2º): aquí se lee el número de grados, no basta con los 15º del cono de dirección del mapa.
    @StateObject private var compass = HeadingProvider(stepDegrees: 2)

    var body: some View {
        let summary = store.summaryFor(photoIndex)
        FloatingSheet(title: L("fl_faces_to"), subtitle: photoIndex.map { L("fl_photo_number", $0 + 1) }) {
            VStack(spacing: 10) {
                if let summary, !summary.votes.isEmpty {
                    VoteBars(votes: summary.votes.mapValues { $0.intValue }, highlight: summary.consensus, myVote: summary.myVote)
                }
                // La brújula informa, no decide: la del móvil se descalibra con facilidad, así que el rumbo lo elige la persona.
                if let heading = compass.heading {
                    VStack(spacing: 4) {
                        CompassDial(headingDegrees: Double(heading)).frame(width: 120, height: 120)
                        Text(L("community_vote_ui_v2_estas_mirando_al", aspectLabel(Aspect.shared.fromDegrees(degrees: Float(heading))),
                               Aspect.shared.degreesLabel(degrees: Float(heading))))
                            .font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                    }
                    .frame(maxWidth: .infinity)
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 4), spacing: 8) {
                    ForEach(Aspect.shared.ALL, id: \.self) { a in
                        ChoicePill(aspectLabel(a), summary?.myVote == a, wide: true) {
                            Task { await store.voteOrientation(blockId: blockId, photoIndex: photoIndex, aspect: a) }
                        }
                    }
                }
            }
            .padding(.top, 8)
            if let sun = store.sunByPhoto[photoIndex ?? -1], !sun.hours.isEmpty { SunStripView(sun: sun).padding(.top, 14) }
        }
        // La brújula solo mientras la hoja está abierta: el sensor gasta batería.
        .onAppear { compass.start() }
        .onDisappear { compass.stop() }
    }
}

/// Tira horaria de sol (amarillo = al sol, azul tinta = sombra).
struct SunStripView: View {
    let sun: SunHours

    private let sunColor = Color(red: 0.91, green: 0.72, blue: 0.29)
    private let shadeColor = Color(red: 0.24, green: 0.29, blue: 0.36)

    var body: some View {
        if !sun.hours.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                // N1: titulo + leyenda en la MISMA fila (aprovechar espacio).
                HStack {
                    Text(L("community_vote_ui_sol_en_esta_pared")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                    Spacer()
                    legend(sunColor, L("w_sun")); legend(shadeColor, L("w_shade"))
                }
                HStack(spacing: 2) {
                    ForEach(Array(sun.hours.enumerated()), id: \.offset) { _, h in
                        VStack(spacing: 2) {
                            RoundedRectangle(cornerRadius: 4)
                                .fill(h.inSun ? sunColor : shadeColor)
                                .frame(height: 18)
                            Text(hourLabel(h.time)).font(.system(size: 10)).lineLimit(1).minimumScaleFactor(0.7)
                                .foregroundStyle(Cumbre.ink3)
                        }
                    }
                }
            }
        }
    }

    private func hourLabel(_ iso: String) -> String {
        let h = iso.split(separator: "T").last.map { String($0.prefix(2)) } ?? ""
        return h.hasPrefix("0") ? String(h.dropFirst()) : h
    }

    private func legend(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 4) {
            RoundedRectangle(cornerRadius: 2).fill(color).frame(width: 9, height: 9)
            Text(label).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
        }
    }
}

/// Qué foto se está votando (nil = la piedra entera).
struct OrientationTarget: Identifiable {
    let id = UUID()
    let photoIndex: Int?
}
