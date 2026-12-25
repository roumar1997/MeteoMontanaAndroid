import Shared
import SwiftUI

/// Panel de administración (solo iOS): lo que hay por revisar, cuánta gente entra y las herramientas.
struct AdminView: View {
    /// true = se abre en las denuncias (desde su aviso).
    var openDenuncias = false
    @StateObject private var model = AdminModel()
    @State private var reports = false
    @State private var openedFromPush = false

    var body: some View {
        AdminScreen(title: "Admin", help: "admin", refresh: { await model.loadHome() }) {
            AdminToReview(model: model, pending: model.pending, reports: model.reports, suggestions: model.suggestions, gyms: model.gyms)
            AdminHeading("Gente en la app")
            AdminPeopleCard()
            AdminHomeMenu(stats: model.stats, health: model.health)
        }
        .navigationDestination(isPresented: $reports) { AdminReportsView(loader: model.reports) }
        .onAppear {
            // Una sola vez: al volver de una pantalla se vuelve a pasar por aquí.
            if openDenuncias && !openedFromPush { openedFromPush = true; reports = true }
        }
        .task { await model.loadHome() }
    }
}

/// Cuántas cosas esperan, la tira de propuestas y las otras tres colas.
private struct AdminToReview: View {
    let model: AdminModel
    @ObservedObject var pending: AdminLoader<[AdminProposal]>
    @ObservedObject var reports: AdminLoader<[AdminReport]>
    @ObservedObject var suggestions: AdminLoader<[AdminSuggestionRow]>
    @ObservedObject var gyms: AdminLoader<[GymReport]>
    @ObservedObject private var features = FeatureFlagsModel.shared

    private var waiting: Int? { suggestions.value.map { $0.filter { !$0.resolved }.count } }

    /// nil hasta que se ha leído todo: «Todo revisado» solo se dice sabiéndolo.
    private var total: Int? {
        guard let a = pending.value?.count, let b = reports.value?.count, let c = waiting else { return nil }
        if features.flags.isGymsEnabled {
            guard let d = gyms.value?.count else { return nil }
            return a + b + c + d
        }
        return a + b + c
    }

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) { title; Spacer(minLength: 0); all }
            VStack(alignment: .leading, spacing: 2) { title; all }
        }
        .padding(.horizontal, 4)
        strip.guideTarget("admin.strip")
        WeightedRow(spacing: 8) {
            tile("flag", reports.value?.count, "Denuncias") { AdminReportsView(loader: reports) }.rowWeight(1)
            tile("lightbulb", waiting, "Sugerencias") { AdminSuggestionsView(model: model, loader: suggestions) }.rowWeight(1)
            if features.flags.isGymsEnabled {
                tile("dumbbell", gyms.value?.count, "Rocódromos") { AdminGymsView(model: model, loader: gyms) }.rowWeight(1)
            }
        }
        .guideTarget("admin.tiles")
    }

    private var title: some View {
        Text(total.map { $0 == 0 ? "Todo revisado" : adminCount($0, "cosa por revisar", "cosas por revisar") } ?? "Por revisar")
            .font(.system(size: 20, weight: .bold)).foregroundStyle(Cumbre.ink).accessibilityAddTraits(.isHeader)
    }

    private var all: some View {
        NavigationLink { AdminProposalsView(model: model) } label: {
            HStack(spacing: 4) { Text("Ver propuestas"); Image(systemName: "chevron.right").font(.system(size: 11, weight: .bold)) }
                .font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.terra).frame(minHeight: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder private var strip: some View {
        switch pending.state {
        case .loading:
            HStack(spacing: 10) { ForEach(0..<3, id: \.self) { _ in Bone(width: AdminStripCard.width, height: AdminStripCard.photo) } }
                .frame(maxWidth: .infinity, alignment: .leading).clipped()
        case .failed(let text):
            MessageCard(title: "No se han podido leer las propuestas", text: text, action: L("pf_retry")) { Task { await pending.load() } }
        case .ready(let items):
            if !items.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 10) {
                        ForEach(items) { p in
                            NavigationLink { AdminProposalPage(model: model, loader: pending, start: p.id) } label: { AdminStripCard(proposal: p) }.buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, Floating.side)
                }
                .padding(.horizontal, -Floating.side)
            }
        }
    }

    /// Una cola: su icono y cuántas tiene (una raya si aún no se sabe).
    private func tile<Page: View>(_ icon: String, _ count: Int?, _ label: String, @ViewBuilder page: @escaping () -> Page) -> some View {
        let hot = (count ?? 0) > 0
        return NavigationLink(destination: page) {
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Image(systemName: icon).font(.system(size: 17)).foregroundStyle(hot ? Cumbre.onSoftTerra : Cumbre.ink2)
                    Spacer(minLength: 0)
                    Text(count.map { "\($0)" } ?? "–").font(Cumbre.serif(20, .bold)).foregroundStyle(hot ? Cumbre.onSoftTerra : Cumbre.ink)
                }
                Text(label).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(hot ? Cumbre.onSoftTerra : Cumbre.ink).lineLimit(1).minimumScaleFactor(0.7)
            }
            .padding(12).frame(maxWidth: .infinity, alignment: .leading)
            .background(hot ? Cumbre.softTerra : Cumbre.paper, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
        }
        .buttonStyle(.plain)
    }
}

/// Una propuesta en la tira: su foto con la línea, o dónde cae en el mapa.
struct AdminStripCard: View {
    let proposal: AdminProposal
    static let width: CGFloat = 140
    static let photo: CGFloat = 104

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            picture
                .frame(width: Self.width, height: Self.photo).clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(alignment: .topLeading) {
                    Image(systemName: proposal.icon).font(.system(size: 13, weight: .semibold)).foregroundStyle(Color(hex: 0x1C1C1A))
                        .frame(width: 28, height: 28).background(.white, in: Circle()).padding(7)
                }
                .padding(.bottom, 4)
            Text(proposal.kind).font(.system(size: 13.5, weight: .bold)).foregroundStyle(Cumbre.ink)
            Text(proposal.name).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
        }
        .lineLimit(1).frame(width: Self.width, alignment: .leading).contentShape(Rectangle())
    }

    @ViewBuilder private var picture: some View {
        if let t = proposal.thumb {
            LineThumb(photoUrl: t.photo, linePath: t.line, grade: t.grade, side: Self.width)
        } else {
            AdminPlacePhoto(proposal: proposal)
        }
    }
}

/// El trozo de satélite donde cae lo que se propone, con su chincheta.
struct AdminPlacePhoto: View {
    let proposal: AdminProposal
    var pin: CGFloat = 34
    var body: some View {
        AerialPhoto(lat: proposal.place.latitude, lon: proposal.place.longitude, zoom: proposal.newSchool == nil ? 16 : 14)
            .overlay { Image(asset).resizable().scaledToFit().frame(width: pin, height: pin) }
            .accessibilityHidden(true)
    }
    private var asset: String {
        switch proposal.filter {
        case .parkings: return "ic_map_parking"
        case .sectors: return "ic_map_sector"
        case .schools: return "ic_map_school"
        default: return "kind_boulder"
        }
    }
}

/// Las herramientas, agrupadas por para qué sirven.
private struct AdminHomeMenu: View {
    @ObservedObject var stats: AdminLoader<AdminStats>
    @ObservedObject var health: AdminLoader<AdminHealth>

    var body: some View {
        AdminHeading("Contenido")
        AdminRows {
            row("map", "Escuelas", "editar, avisos") { AdminSchoolsView() }
            RowRule()
            row("note.text", "Notas", stats.value.map { "\($0.totalNotes)" } ?? "") { AdminNotesView() }
            RowRule()
            row("clock.arrow.circlepath", "Historial de cambios", "restaurar") { AdminHistoryView() }
            RowRule()
            row("person.2", "Aportaciones y confianza", "") { AdminTrustView() }
        }
        AdminHeading("Comunicar")
        AdminRows {
            row("bell", "Enviar una notificación", "") { AdminPushView() }
            RowRule()
            row("sparkles", "Mi título y efecto", "") { AdminTitleView(uid: nil) }
        }
        AdminHeading("Servidor")
        AdminRows {
            NavigationLink { AdminHealthView(loader: health) } label: {
                AdminMenuLabel(icon: "heart", label: "Salud", value: health.value.map { adminCount(Int($0.errors24h), "error", "errores") } ?? "",
                               valueColor: (health.value?.errors24h ?? 0) > 0 ? Cumbre.bad : Cumbre.ok)
            }
            .buttonStyle(.plain)
            RowRule()
            row("wrench.and.screwdriver", "Mantenimiento", "") { AdminMaintenanceView() }
            RowRule()
            row("list.bullet", "Actividad de admins", "") { AdminLogsView() }
        }
    }

    private func row<Page: View>(_ icon: String, _ label: String, _ value: String, @ViewBuilder page: @escaping () -> Page) -> some View {
        NavigationLink(destination: page) { AdminMenuLabel(icon: icon, label: label, value: value) }.buttonStyle(.plain)
    }
}
