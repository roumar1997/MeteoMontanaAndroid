import Shared
import SwiftUI

/// En qué orden salen las piedras de cada sector: con las flechas, arrastrándolas o por cercanía al parking.
struct AdminReorderView: View {
    let school: School
    @ObservedObject var loader: AdminLoader<[Block]>
    /// nil = las que no tienen sector.
    @State private var sector: String?
    @State private var ordered: [Block] = []
    @State private var busy = false
    @State private var dirty = false

    private var sectors: [Block] { (loader.value ?? []).filter { $0.type.uppercased() == "ZONE" } }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            AdminLead("El orden en que salen en la guía. Con las flechas, o mantén pulsada una y arrástrala.")
            if !sectors.isEmpty {
                AdminChips(options: [(key: String?.none, label: "Sin sector")] + sectors.map { (key: Optional($0.id), label: $0.placeName) }, selected: sector) { sector = $0; refill() }
            }
            switch loader.state {
            case .ready: list
            default: ScrollView { AdminLoaded(loader, rows: 6) { _ in EmptyView() } }
            }
        }
        .padding(.horizontal, Floating.side)
        .frame(maxHeight: .infinity, alignment: .top)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            HStack(spacing: 8) {
                WideButton("Por cercanía", look: .soft, enabled: !busy && !ordered.isEmpty, icon: "location") { Task { await auto() } }
                WideButton(busy ? "Guardando…" : "Guardar el orden", enabled: !busy && dirty) { Task { await save() } }
            }
            .padding(5).floatingBar().padding(.horizontal, Floating.side).padding(.vertical, 8)
        }
        .adminPage("Ordenar piedras")
        .task {
            await loader.loadIfNeeded()
            // Sin piedras sueltas, se empieza por el primer sector que tenga.
            if stones(nil).isEmpty { sector = sectors.first { !stones($0.id).isEmpty }?.id }
            refill()
        }
    }

    @ViewBuilder private var list: some View {
        if ordered.isEmpty { AdminEmpty("Este sector todavía no tiene piedras") } else {
            List {
                ForEach(Array(ordered.enumerated()), id: \.element.id) { i, b in row(i, b).listRowInsets(EdgeInsets(top: 6, leading: 12, bottom: 6, trailing: 6)) }
                    .onMove { from, to in ordered.move(fromOffsets: from, toOffset: to); dirty = true }
                    .listRowBackground(Cumbre.cardBg).listRowSeparatorTint(Cumbre.rule)
            }
            .listStyle(.plain).scrollContentBackground(.hidden)
            .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
        }
    }

    /// Con su foto, sus líneas y lo lejos que cae de la anterior, para reconocerla.
    private func row(_ i: Int, _ b: Block) -> some View {
        let drawn = b.lines.first { $0.linePath?.nilIfBlank != nil }
        return HStack(spacing: 10) {
            Text("\(i + 1)").font(.system(size: 15, weight: .bold)).foregroundStyle(Cumbre.terra).frame(minWidth: 22, alignment: .leading)
            LineThumb(photoUrl: drawn?.photoPath ?? b.photoPath ?? b.lines.compactMap(\.photoPath).first, linePath: drawn?.linePath, grade: drawn?.grade, side: 48)
            TwoLines(b.placeName, adminJoin(lines(b), i > 0 ? distance(ordered[i - 1], b) : nil))
            arrow("arrow.up", "Subir", enabled: i > 0) { swap(i, i - 1) }
            arrow("arrow.down", "Bajar", enabled: i < ordered.count - 1) { swap(i, i + 1) }
        }
    }

    private func lines(_ b: Block) -> String {
        guard !b.lines.isEmpty else { return "Sin líneas" }
        let named = b.lines.prefix(3).map { l in [l.name, l.grade ?? ""].filter { !$0.isEmpty }.joined(separator: " ") }.joined(separator: ", ")
        return b.lines.count > 3 ? named + "…" : named
    }

    private func distance(_ a: Block, _ b: Block) -> String {
        "a \(Int((Geo.shared.haversineKm(lat1: a.lat, lon1: a.lon, lat2: b.lat, lon2: b.lon) * 1000).rounded())) m de la anterior"
    }

    private func arrow(_ icon: String, _ label: String, enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(width: 34, height: 44).contentShape(Rectangle())
        }
        // Sin estilo propio, dentro de una List se pulsarían las dos a la vez.
        .buttonStyle(.borderless).disabled(!enabled).opacity(enabled ? 1 : 0.3).accessibilityLabel(label)
    }

    private func swap(_ a: Int, _ b: Int) {
        guard ordered.indices.contains(a), ordered.indices.contains(b) else { return }
        withAnimation { ordered.swapAt(a, b) }
        dirty = true
    }

    private func stones(_ sector: String?) -> [Block] {
        (loader.value ?? []).filter { $0.type.uppercased() == "BLOCK" && $0.sectorBlockId == sector }
            .sorted { (Int($0.name) ?? Int.max) < (Int($1.name) ?? Int.max) }
    }

    private func refill() {
        ordered = stones(sector)
        dirty = false
    }

    private func save() async {
        let ids = ordered.map(\.id), into = sector
        await run { try await AppDependencies.shared.container.reorderBlocks.invoke(schoolId: school.id, sectorBlockId: into, orderedBlockIds: ids) }
    }

    private func auto() async {
        let into = sector
        await run { try await AppDependencies.shared.container.autoReorderBlocks.invoke(schoolId: school.id, sectorBlockId: into) }
    }

    /// El servidor devuelve las piedras con su número nuevo: se cambian aquí sin volver a leer la escuela.
    private func run(_ work: @escaping @MainActor () async throws -> [Block]) async {
        busy = true
        defer { busy = false }
        guard let updated = await adminTry(work) else { return }
        let byId = Dictionary(updated.map { ($0.id, $0) }, uniquingKeysWith: { _, b in b })
        loader.set((loader.value ?? []).map { byId[$0.id] ?? $0 })
        refill()
        ErrorPresenter.shared.show("Orden guardado", error: false)
    }
}
