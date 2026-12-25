import Shared
import SwiftUI

/// Rocódromos: lo que propone la gente (altas y correcciones) y las fichas para editarlas. Solo con `gyms_enabled`.
struct AdminGymsView: View {
    let model: AdminModel
    let loader: AdminLoader<[GymReport]>
    @StateObject private var gyms = AdminLoader<[Gym]> { try await AppDependencies.shared.container.gyms.getGyms.execute() }
    @State private var query = ""
    @State private var editing: GymEditTarget?

    var body: some View {
        AdminScreen(title: "Rocódromos", refresh: { await loader.load(); await gyms.load() }) {
            AdminLoaded(loader, rows: 2) { reports in
                if reports.isEmpty { AdminEmpty("Sin cambios pendientes") }
                ForEach(reports, id: \.id) { AdminGymReportCard(model: model, report: $0) }
            }
            AdminHeading("Fichas")
            AdminSearch(hint: "Nombre o ciudad", text: $query)
            AdminLoaded(gyms, rows: 6) { all in
                let shown = matches(all)
                if shown.isEmpty { AdminEmpty("Ninguno se llama así") } else { AdminList(shown, id: \.id) { row($0) } }
            }
        }
        .task { await loader.load() }
        .task { await AdminPeople.shared.load() }
        .task {
            // Lo guardado en el móvil sale al momento; luego, lo del servidor.
            let saved = AppDependencies.shared.container.gyms.getCachedGyms.invoke()
            if gyms.value == nil && !saved.isEmpty { gyms.set(saved) }
            await gyms.load()
        }
        .sheet(item: $editing) { target in GymAdminEditSheet(gym: target.gym) { edit in await save(target.gym.id, edit) } }
    }

    private func matches(_ all: [Gym]) -> [Gym] {
        let q = query.trimmingCharacters(in: .whitespaces)
        return q.isEmpty ? all : all.filter { $0.name.localizedStandardContains(q) || $0.city.localizedStandardContains(q) }
    }

    private func row(_ gym: Gym) -> some View {
        Button { editing = GymEditTarget(gym: gym) } label: {
            AdminLine(title: gym.name, detail: gym.city) { GymKindBadge(kind: gym.kind, size: 34) } trail: {
                if gym.hidden { AdminTag("Oculto", .bad) }
                Image(systemName: "pencil").font(.system(size: 15)).foregroundStyle(Cumbre.ink2)
            }
        }
        .buttonStyle(.plain)
    }

    private func save(_ id: Int64, _ edit: GymAdminEdit) async -> Bool {
        guard let updated = await adminTry({ try await AppDependencies.shared.container.gyms.adminEditGym.execute(id: id, edit: edit) }) else { return false }
        gyms.set((gyms.value ?? []).map { $0.id == id ? updated : $0 })
        return true
    }
}

/// Ficha elegida para editar (`Gym` es una clase de Kotlin: no es `Identifiable` por sí sola).
struct GymEditTarget: Identifiable {
    let gym: Gym
    var id: Int64 { gym.id }
}

/// Lo que propone alguien de un rocódromo: rechazarlo o aplicarlo a su ficha.
private struct AdminGymReportCard: View {
    @ObservedObject var model: AdminModel
    let report: GymReport
    @ObservedObject private var people = AdminPeople.shared

    private var isNew: Bool { report.kind == .newGym }
    private var busy: Bool { model.working.contains("gym-\(report.id)") }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 8) {
                TwoLines(report.gymName ?? report.proposed?.name ?? "Sin nombre", "\(people.name(report.authorUid)) propone · \(adminAgo(report.createdAt))")
                if isNew { AdminTag("Nuevo", .ok) }
            }
            if !report.issues.isEmpty { FlowLayoutView(spacing: 6) { ForEach(report.issues, id: \.self) { AdminTag(issue($0), .warn) } } }
            if let p = report.proposed {
                Text(adminJoin(GymPresentation.kindLabel(p.kind), discipline(p.discipline), p.outdoor ? "Al aire libre" : nil)).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2)
                AerialPhoto(lat: p.lat, lon: p.lon, zoom: 17).overlay { Image("ic_map_pin").resizable().scaledToFit().frame(width: 30, height: 30) }
                    .aspectRatio(2, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .onTapGesture { openDirections(lat: p.lat, lon: p.lon) }.accessibilityLabel("Dónde está")
            }
            if let s = report.scale { scale(s) }
            if let comment = report.comment?.nilIfBlank { AdminQuote(text: comment) }
            if let photo = report.photoUrl { AdminZoomPhoto(photo: photo) }
            HStack(spacing: 8) {
                WideButton("Rechazar", look: .danger, enabled: !busy) { Task { await model.resolveGym(report, apply: false) } }
                WideButton("Aplicar", enabled: !busy) { Task { await model.resolveGym(report, apply: true) } }
            }
        }
        .padding(14).floatingCard()
    }

    private func scale(_ s: GymScale) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Escala nueva, de fácil a difícil").font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            if s.isColors {
                FlowLayoutView(spacing: 6) {
                    ForEach(s.levels.indices, id: \.self) { i in
                        let l = s.levels[i]
                        HStack(spacing: 5) {
                            Circle().fill(colorFromHex(l.hex) ?? .gray).overlay(Circle().stroke(Cumbre.rule, lineWidth: 1)).frame(width: 16, height: 16)
                            Text([l.name.capitalized, [l.gradeFrom, l.gradeTo].compactMap { $0 }.joined(separator: "–")].filter { !$0.isEmpty }.joined(separator: " "))
                                .font(.system(size: 12.5)).foregroundStyle(Cumbre.ink)
                        }
                    }
                }
            } else { Text("Por grados").font(.system(size: 13.5)).foregroundStyle(Cumbre.ink) }
        }
    }

    private func discipline(_ d: GymDiscipline) -> String? {
        if d == .boulder { return "Bloque" }
        if d == .rope { return "Cuerda" }
        return d == .both ? "Bloque y cuerda" : nil
    }

    private func issue(_ code: String) -> String {
        let keys = ["IS_FREE": "gym_issue_free", "IS_PAID": "gym_issue_paid", "CLOSED": "gym_issue_closed", "IS_BOULDER": "gym_issue_boulder",
                    "IS_ROPE": "gym_issue_rope", "WRONG_LOCATION": "gym_issue_location", "SCALE": "gym_issue_scale", "OTHER": "gym_issue_other"]
        return keys[code].map { L($0) } ?? code.replacingOccurrences(of: "_", with: " ").capitalized
    }
}
