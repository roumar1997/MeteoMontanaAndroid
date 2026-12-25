import Shared
import SwiftUI

/// Los cierres y avisos de una escuela. Solo se ponen con fechas o como cierre permanente confirmado, y en sectores que existan en
/// Cumbre (Álvaro, 2026-10-17); el servidor lo vuelve a comprobar.
struct AdminRestrictionsView: View {
    let school: School
    @ObservedObject var blocks: AdminLoader<[Block]>
    @ObservedObject var loader: AdminLoader<[Restriction]>
    @State private var editing: Target?
    /// Las que valen hoy; nil si no se ha podido saber.
    @State private var active: Set<String>?

    private struct Target: Identifiable { let restriction: Restriction?; var id: String { restriction?.id ?? "new" } }

    var body: some View {
        AdminScreen(title: "Restricciones", refresh: { await load() }) {
            AdminLead("Cierres y avisos de \(school.name), por sectores y siempre con su fuente oficial.")
            WideButton("Nueva restricción", enabled: blocks.value != nil, icon: "plus") { editing = Target(restriction: nil) }
            AdminLoaded(loader, rows: 3) { items in
                if items.isEmpty { AdminEmpty("Sin restricciones") }
                ForEach(items, id: \.id) { r in Button { editing = Target(restriction: r) } label: { card(r) }.buttonStyle(.plain) }
            }
        }
        .task { await load() }
        .sheet(item: $editing) { t in
            AdminRestrictionSheet(school: school, blocks: blocks.value ?? [], original: t.restriction) { Task { await load() } }
        }
    }

    private func card(_ r: Restriction) -> some View {
        HStack(alignment: .top, spacing: 12) {
            RestrictionMark(kind: r.kind, size: 22)
            VStack(alignment: .leading, spacing: 4) {
                Text(restrictionWhenText(r)).font(.system(size: 14.5, weight: .bold)).foregroundStyle(restrictionColor(r.kind))
                if let place = restrictionPlace(r, blocks: blocks.value ?? []) { Text(place).font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.ink) }
                Text(r.reason).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                if let active { active.contains(r.id) ? AdminTag("En vigor hoy", .bad) : AdminTag("Hoy no aplica") }
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            AdminChevron()
        }
        .padding(14).floatingCard().contentShape(Rectangle())
    }

    private func load() async {
        await blocks.loadIfNeeded()
        await loader.load()
        if let now = try? await AppDependencies.shared.container.getActiveRestrictions.invoke(forceRefresh: true) { active = Set(now.map(\.id)) }
    }
}

/// Poner o cambiar una restricción.
private struct AdminRestrictionSheet: View {
    let school: School
    let blocks: [Block]
    let original: Restriction?
    let onDone: () -> Void
    @Environment(\.dismiss) private var dismiss

    enum When { case always, dates, yearly }
    @State private var kind = "CLOSED"
    @State private var sector: String?
    /// Vacío = todo el sector.
    @State private var stones: Set<String> = []
    @State private var wholeSector = true
    @State private var when: When = .yearly
    @State private var from = Date()
    @State private var to = Date()
    @State private var reason = ""
    @State private var source = ""
    @State private var link = ""
    @State private var checked = Date()
    @State private var busy = false
    @State private var confirmDelete = false

    var body: some View {
        FloatingSheet(title: original == nil ? "Nueva restricción" : "Editar restricción", subtitle: school.name) {
            VStack(alignment: .leading, spacing: 16) {
                AdminChoice(label: "Qué pasa", options: [(key: "CLOSED", label: "Cerrada"), (key: "REGULATED", label: "Regulada"), (key: "NOTICE", label: "Aviso")], selected: $kind)
                    .onChange(of: kind) { _, k in if k != "CLOSED" && when == .always { when = .yearly } }
                place
                dates
                AdminLabeledField(label: "Motivo", hint: "Nidificación de rapaces", text: $reason, maxLines: 4)
                AdminLabeledField(label: "Fuente oficial", hint: "BOCM nº 70, 10 mar 2026", text: $source)
                AdminLabeledField(label: "Enlace (opcional)", hint: "https://", text: $link).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
                date("Comprobado el", $checked)
                if original != nil { SheetAction(icon: "trash", label: "Quitar la restricción", detail: nil, tint: Cumbre.bad) { confirmDelete = true } }
            }
            .padding(.top, 6)
        } footer: {
            WideButton(busy ? "Guardando…" : "Guardar", enabled: !busy && valid) { Task { await save() } }
        }
        .onAppear(perform: fill)
        .sheet(isPresented: $confirmDelete) {
            ConfirmSheet(title: "Quitar la restricción", text: "Deja de salir en la escuela.", confirm: "Quitar") { Task { await remove() } }
        }
    }

    @ViewBuilder private var place: some View {
        let sectors = blocks.filter { $0.type.uppercased() == "ZONE" }.sorted { $0.name < $1.name }
        if sectors.isEmpty { AdminLead("Esta escuela no tiene sectores en Cumbre: hace falta uno para ponerle una restricción.") } else {
            AdminChoice(label: "Dónde", options: sectors.map { (key: Optional($0.id), label: $0.placeName) }, selected: $sector)
                .onChange(of: sector) { old, _ in if old != nil { stones = [] } }
        }
        if let sector {
            let inside = blocks.filter { $0.type.uppercased() == "BLOCK" && $0.sectorBlockId == sector }.sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
            if !inside.isEmpty {
                SwitchRow("Todo el sector", wholeSector ? "Afecta a todas sus piedras" : "Elige a cuáles afecta", wholeSector) { wholeSector = $0 }
                if !wholeSector {
                    FlowLayoutView(spacing: 6) {
                        ForEach(inside, id: \.id) { b in
                            ChoicePill(b.placeName, stones.contains(b.id)) { if stones.contains(b.id) { stones.remove(b.id) } else { stones.insert(b.id) } }
                        }
                    }
                }
            }
        }
    }

    /// «Siempre» solo vale para un cierre.
    @ViewBuilder private var dates: some View {
        AdminChoice(label: "Cuándo", options: (kind == "CLOSED" ? [(key: When.always, label: "Siempre")] : []) + [(key: When.dates, label: "Unas fechas"), (key: When.yearly, label: "Cada año")],
                    selected: $when)
        if when != .always {
            date("Desde", $from)
            date("Hasta", $to)
        }
    }

    private func date(_ label: String, _ value: Binding<Date>) -> some View {
        DatePicker(selection: value, displayedComponents: .date) { Text(label).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink) }
            .environment(\.locale, Locale(identifier: "es_ES")).tint(Cumbre.terra).frame(minHeight: 44)
    }

    private var valid: Bool {
        sector != nil && (wholeSector || !stones.isEmpty) && reason.nilIfBlank != nil && source.nilIfBlank != nil && (when != .dates || to >= from)
    }

    private func fill() {
        guard let r = original else { return }
        kind = restrictionKindCode(r.kind)
        sector = r.sectorBlockId ?? blocks.first { r.blockIds.contains($0.id) }?.sectorBlockId
        wholeSector = r.blockIds.isEmpty
        stones = Set(r.blockIds)
        when = r.permanent ? .always : (r.yearly ? .yearly : .dates)
        from = adminDate(r.startsOn) ?? from
        to = adminDate(r.endsOn) ?? to
        reason = r.reason
        source = r.sourceName
        link = r.sourceUrl ?? ""
        checked = adminDate(r.verifiedOn) ?? checked
    }

    private func save() async {
        busy = true
        defer { busy = false }
        let draft = RestrictionDraft(
            schoolId: school.id, sectorBlockId: sector, blockIds: wholeSector ? [] : Array(stones), kind: kind,
            reason: reason.trimmingCharacters(in: .whitespacesAndNewlines),
            startsOn: when == .always ? nil : todayIso(from), endsOn: when == .always ? nil : todayIso(to),
            yearly: when == .yearly, permanent: when == .always,
            sourceName: source.trimmingCharacters(in: .whitespaces), sourceUrl: link.trimmingCharacters(in: .whitespaces).nilIfBlank,
            verifiedOn: todayIso(checked))
        if await adminDo({ _ = try await AppDependencies.shared.container.saveRestriction.invoke(id: original?.id, draft: draft) }) { dismiss(); onDone() }
    }

    private func remove() async {
        guard let id = original?.id else { return }
        if await adminDo({ _ = try await AppDependencies.shared.container.deleteRestriction.invoke(id: id) }) { dismiss(); onDone() }
    }
}
