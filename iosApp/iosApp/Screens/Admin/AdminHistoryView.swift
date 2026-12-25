import Shared
import SwiftUI

/// Todo lo que ha cambiado en las piedras y sus líneas; con `actorUid`, solo lo de esa persona.
struct AdminHistoryView: View {
    var actorUid: String?
    var name: String?
    @State private var source = ""
    @StateObject private var model = AdminHistoryModel()
    @ObservedObject private var schools = AdminSchools.shared

    private static let sources: [(key: String, label: String)] =
        [("", "Todo"), ("TRUSTED", "Sin revisión"), ("CONTRIBUTION", "Propuesta"), ("ADMIN", "Admin"), ("RESTORE", "Restaurado")]

    var body: some View {
        let loader = model.loader(actorUid, source)
        AdminScreen(title: name ?? "Historial", refresh: { await loader.load() }) {
            AdminLead("Todo lo que ha cambiado. Ábrelo para verlo antes y después.")
            if actorUid == nil { AdminChips(options: Self.sources, selected: source) { source = $0 } }
            AdminLoaded(loader, rows: 7) { page in
                if page.items.isEmpty { AdminEmpty(actorUid == nil ? "Nada en este filtro" : "Todavía no ha cambiado nada") } else {
                    AdminList(page.items, id: \.id) { c in
                        NavigationLink { AdminChangePage(change: c) { Task { await loader.load() } } } label: { row(c) }.buttonStyle(.plain)
                    }
                    if page.more { AdminMoreButton { await model.more(actorUid, source) } }
                }
            }
            .id(source)
        }
        .task(id: source) { await loader.load() }
        .task { await schools.load() }
    }

    private func row(_ c: ContentChangeItem) -> some View {
        HStack(spacing: 12) {
            Image(systemName: c.isDeletion ? "trash" : (c.isCreation ? "plus" : "pencil")).font(.system(size: 16)).foregroundStyle(c.isDeletion ? Cumbre.bad : Cumbre.terra)
                .frame(width: 40, height: 40).background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                TwoLines(c.placeTitle, adminJoin(schools.name(c.schoolId), c.summary))
                Text(adminJoin(actorUid == nil ? c.actorName ?? "Automático" : nil, adminAgo(c.createdAt))).font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
            }
            AdminSourceTag(source: c.source)
            AdminChevron()
        }
        .padding(.vertical, 10).contentShape(Rectangle())
    }
}

private struct AdminMoreButton: View {
    let action: () async -> Void
    @State private var busy = false
    var body: some View {
        WideButton(busy ? "Cargando…" : "Cargar más", look: .soft, enabled: !busy) {
            busy = true
            Task { await action(); busy = false }
        }
    }
}

struct AdminHistoryPage { var items: [ContentChangeItem]; var more: Bool }

/// Una lectura por filtro; el servidor da los cambios de 50 en 50.
@MainActor
private final class AdminHistoryModel: ObservableObject {
    private var loaders: [String: AdminLoader<AdminHistoryPage>] = [:]

    func loader(_ actor: String?, _ source: String) -> AdminLoader<AdminHistoryPage> {
        if let l = loaders[source] { return l }
        let l = AdminLoader<AdminHistoryPage> { try await AdminHistoryModel.read(actor, source, before: nil) }
        loaders[source] = l
        return l
    }

    func more(_ actor: String?, _ source: String) async {
        let l = loader(actor, source)
        guard let shown = l.value, let last = shown.items.last?.createdAt else { return }
        guard let next = await adminTry({ try await AdminHistoryModel.read(actor, source, before: last) }) else { return }
        let known = Set(shown.items.map(\.id))
        l.set(AdminHistoryPage(items: shown.items + next.items.filter { !known.contains($0.id) }, more: next.more))
    }

    private static func read(_ actor: String?, _ source: String, before: String?) async throws -> AdminHistoryPage {
        let items = try await AppDependencies.shared.container.getContentHistory.invoke(
            schoolId: nil, blockId: nil, actorUid: actor, source: source.isEmpty ? nil : source, before: before)
        return AdminHistoryPage(items: items, more: items.count >= 50)
    }
}

/// De dónde viene el cambio.
struct AdminSourceTag: View {
    let source: String
    var body: some View {
        switch source {
        case "TRUSTED": AdminTag("Sin revisión", .warn)
        case "CONTRIBUTION": AdminTag("Propuesta", .ok)
        case "ADMIN": AdminTag("Admin", .hot)
        case "RESTORE": AdminTag("Restaurado")
        case "USER": AdminTag("Usuario")
        default: AdminTag("Automático")
        }
    }
}

extension ContentChangeItem {
    var isLine: Bool { entityType.uppercased() == "LINE" }

    /// «Piedra 4» o el nombre de la línea. Si no tiene, el servidor manda su identificador: no se enseña.
    var placeTitle: String {
        let shown = title == entityId ? "" : title
        if isLine { return shown.nilIfBlank ?? "Línea sin nombre" }
        guard let shown = shown.nilIfBlank else { return "Piedra sin nombre" }
        return Int(shown) == nil ? shown : "Piedra \(shown)"
    }

    var summary: String {
        if isCreation { return "Se creó" }
        if isDeletion { return "Se borró" }
        var seen: [String] = []
        for label in changedFields.map(adminFieldLabel) where !seen.contains(label) { seen.append(label) }
        return "Cambia " + seen.joined(separator: ", ")
    }
}

/// Nombre legible de cada campo del estado guardado.
func adminFieldLabel(_ key: String) -> String {
    let labels = [
        "name": "el nombre", "grade": "el grado", "setterGrade": "el grado del equipador", "lat": "la posición", "lon": "la posición", "photoPath": "la foto",
        "linePath": "el dibujo", "description": "la descripción", "sectorBlockId": "el sector", "startType": "el inicio", "sortOrder": "el orden",
        "faceOrder": "la cara", "variant": "la variante", "discipline": "cómo se escala", "path": "la forma del muro", "geometry": "la forma del muro",
        "direction": "la forma del muro"
    ]
    return labels[key] ?? key
}

/// Un cambio, antes y después, y volver a como estaba.
private struct AdminChangePage: View {
    let change: ContentChangeItem
    let onRestored: () -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var schools = AdminSchools.shared
    /// La piedra del cambio: de ahí salen la foto donde se dibuja la línea y los nombres de los sectores. nil si ya no existe.
    @State private var block: Block?
    @State private var sectors: [String: String] = [:]
    @State private var confirm = false
    @State private var busy = false

    var body: some View {
        AdminScreen(title: change.placeTitle) {
            HStack(spacing: 8) {
                AdminSourceTag(source: change.source)
                Text(adminJoin(change.actorName ?? "Automático", adminAgo(change.createdAt))).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .padding(.leading, 4)
            photo
            facts
            if let uid = change.actorUid?.nilIfBlank, !uid.lowercased().hasPrefix("system") {
                AdminRows { AdminPersonRow(uid: uid, name: change.actorName ?? "Alguien", photo: AdminPeople.shared.photo(uid), detail: "Quien lo cambió") }
            }
            if !change.isCreation {
                WideButton(busy ? "Restaurando…" : "Volver a como estaba", enabled: !busy, icon: "arrow.uturn.backward") { confirm = true }
                AdminLead("La deja como antes de este cambio. Queda apuntado aquí, así que también se puede deshacer.")
            }
        }
        .task { await load() }
        .sheet(isPresented: $confirm) {
            ConfirmSheet(title: "Volver a como estaba", text: "«\(change.placeTitle)» queda como antes de este cambio.", confirm: "Restaurar") { Task { await restore() } }
        }
    }

    private func load() async {
        let c = AppDependencies.shared.container
        block = try? await c.getBlock.invoke(blockId: change.blockId ?? change.entityId)
        if change.changedFields.contains("sectorBlockId"), let school = change.schoolId, let all = try? await c.getBlocks.invoke(schoolId: school) {
            sectors = Dictionary(all.map { ($0.id, $0.placeName) }, uniquingKeysWith: { a, _ in a })
        }
    }

    private func restore() async {
        busy = true
        defer { busy = false }
        if await adminDo({ _ = try await AppDependencies.shared.container.restoreContentChange.invoke(changeId: change.id) }) {
            ErrorPresenter.shared.show("Restaurada", error: false)
            onRestored()
            dismiss()
        }
    }

    /// La del cambio, o la de la cara de la piedra donde está la línea.
    private var photoUrl: String? {
        if let p = (change.after["photoPath"] ?? change.before["photoPath"])?.nilIfBlank { return p }
        guard let b = block else { return nil }
        let face = b.faces.first { f in f.lines.contains { $0.id == change.entityId } } ?? b.faces.first
        return face?.photoPath?.nilIfBlank ?? b.photoPath
    }

    @ViewBuilder private var photo: some View {
        if let url = photoUrl {
            let before = line(change.before), after = line(change.after)
            if change.isLine, before != nil || after != nil {
                AdminZoomPhoto(photo: url, lines: [after ?? before].compactMap { $0 }, old: after == nil ? [] : [before].compactMap { $0 })
                if after == nil { AdminLead("Así estaba dibujada antes de borrarla.") } else if before != nil { AdminLead("Con trazos sueltos, como estaba; con línea seguida, como queda.") }
            } else {
                AdminZoomPhoto(photo: url, lines: currentLines(url))
            }
        }
    }

    private func line(_ state: [String: String]) -> TopoLineVM? {
        let points = TopoParse.points(state["linePath"])
        if points.isEmpty { return nil }
        return TopoLineVM(id: "change", name: state["name"], grade: state["grade"], startType: state["startType"], points: points)
    }

    private func currentLines(_ url: String) -> [TopoLineVM] {
        guard let b = block else { return [] }
        return (b.faces.first { $0.photoPath == url }?.lines ?? b.lines).map { TopoLineVM($0) }
    }

    private var facts: some View {
        PageCard {
            Text(change.summary).font(.system(size: 16, weight: .bold)).foregroundStyle(Cumbre.ink)
            if let id = change.schoolId?.nilIfBlank {
                NavigationLink { SchoolDetailLoaderView(schoolId: id) } label: {
                    HStack(spacing: 4) { Text(adminJoin(schools.name(id), change.isLine ? block?.placeName : nil)); Image(systemName: "chevron.right").font(.system(size: 10, weight: .bold)) }
                        .font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.terra).frame(minHeight: 34).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            ForEach(rows.indices, id: \.self) { i in
                RowRule()
                AdminChangeRow(change: rows[i])
            }
        }
    }

    /// La foto, el dibujo y la forma se ven arriba: aquí solo se dice que cambian. Una coordenada, igual.
    private var rows: [AdminChange] {
        let drawn = ["linePath", "photoPath", "path", "geometry", "direction", "lat", "lon"]
        let keys = change.isCreation || change.isDeletion ? Set(change.before.keys).union(change.after.keys).sorted() : change.changedFields
        return keys.filter { !drawn.contains($0) }.compactMap { key in
            let old = shown(key, change.before[key]), new = shown(key, change.after[key])
            if old == nil && new == nil { return nil }
            let label = adminFieldLabel(key)
            return AdminChange(label: label.prefix(1).uppercased() + label.dropFirst(), old: old, new: new ?? "Sin poner")
        }
    }

    private func shown(_ key: String, _ value: String?) -> String? {
        guard let value = value?.nilIfBlank else { return nil }
        switch key {
        case "startType": return startTypeLabel(value) ?? value
        case "sectorBlockId": return sectors[value] ?? "Otro sector"
        case "discipline": return value == "ROUTE" ? L("Vía") : L("Bloque")
        default: return value
        }
    }
}

/// Quién aporta y quién publica sin revisión. Tocar a alguien enseña lo que ha cambiado.
struct AdminTrustView: View {
    @StateObject private var loader = AdminLoader<[ContributorItem]> { try await AppDependencies.shared.container.getContributors.invoke(uid: nil) }
    @ObservedObject private var people = AdminPeople.shared
    private let needed = 20

    var body: some View {
        AdminScreen(title: "Aportaciones y confianza", refresh: { await loader.load() }) {
            AdminLead("Llega sola con \(needed) aprobadas. Lo que proponen se publica sin revisión.")
            AdminLoaded(loader, rows: 7) { items in
                if items.isEmpty { AdminEmpty("Nadie ha aportado todavía") } else { AdminList(items, id: \.uid) { row($0) } }
            }
        }
        .task { await loader.load() }
        .task { await people.load() }
    }

    private func row(_ c: ContributorItem) -> some View {
        HStack(spacing: 12) {
            NavigationLink { AdminHistoryView(actorUid: c.uid, name: name(c)) } label: {
                HStack(spacing: 12) {
                    AvatarCircle(url: people.photo(c.uid), size: 42, uid: c.uid)
                    VStack(alignment: .leading, spacing: 5) {
                        TwoLines(name(c), adminJoin(adminCount(Int(c.approved), "aprobada", "aprobadas"), c.rejected > 0 ? adminCount(Int(c.rejected), "rechazada", "rechazadas") : nil,
                                                    c.pending > 0 ? adminCount(Int(c.pending), "pendiente", "pendientes") : nil))
                        AdminBar(part: Double(c.approved) / Double(needed), tint: Int(c.approved) >= needed ? Cumbre.ok : Cumbre.terra)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            CumbreSwitch(on: Binding(get: { c.trusted }, set: { on in Task { await setTrust(c, on) } })).accessibilityLabel("De confianza: \(name(c))")
        }
        .padding(.vertical, 10)
    }

    private func name(_ c: ContributorItem) -> String { people.name(c.uid, fallback: c.name) }

    /// Se mueve al tocarlo; si falla, vuelve a su sitio y se dice.
    private func setTrust(_ c: ContributorItem, _ on: Bool) async {
        put(c, on)
        if await !adminDo({ _ = try await AppDependencies.shared.container.setUserTrust.invoke(uid: c.uid, trusted: on) }) { put(c, !on) }
    }

    private func put(_ c: ContributorItem, _ on: Bool) {
        let changed = c.doCopy(uid: c.uid, name: c.name, approved: c.approved, rejected: c.rejected, pending: c.pending, lastAt: c.lastAt, trusted: on)
        loader.set((loader.value ?? []).map { $0.uid == c.uid ? changed : $0 })
    }
}

/// Barra de progreso fina.
struct AdminBar: View {
    let part: Double
    var tint: Color = Cumbre.terra
    var body: some View {
        Capsule().fill(Cumbre.rule).frame(height: 6)
            .overlay(alignment: .leading) {
                GeometryReader { geo in Capsule().fill(tint).frame(width: geo.size.width * min(max(part, 0), 1)) }
            }
            .accessibilityHidden(true)
    }
}
