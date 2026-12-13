import SwiftUI
import Shared

// Filtros de Escuelas en un panel inferior que NO bloquea lo de detrás: el mapa sigue a la vista, sus puntos cambian
// al filtrar y MAPA / FILTROS se siguen pudiendo pulsar. Espejo de SchoolFiltersPanel.kt + FiltersSheet.
struct SchoolFiltersSheet: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    let onDismiss: () -> Void

    var body: some View {
        FiltersPanel(resultLabel: explore.tab == .schools && !vm.loading ? L("VER %@ ESCUELAS", vm.filtered.count) : L("VER RESULTADOS"),
                     onClear: { resetSchoolFilters(vm, explore) }, onDismiss: onDismiss) {
            FilterSections(vm: vm, explore: explore)
        }
    }
}

/// El panel inferior en sí, para Escuelas y Quedadas.
struct FiltersPanel<Content: View>: View {
    let resultLabel: String
    let onClear: () -> Void
    let onDismiss: () -> Void
    @ViewBuilder let content: () -> Content
    @State private var contentHeight: CGFloat = 320

    /// En móviles bajos se encoge más (el resto se desliza dentro) para que quede mapa a la vista.
    private var maxBody: CGFloat {
        let screen = UIScreen.main.bounds.height
        return max(180, min(screen * 0.42, screen - 440))
    }

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                Capsule().fill(Cumbre.rule).frame(width: 32, height: 4)
                HStack {
                    Spacer()
                    Button(action: onDismiss) {
                        Image(systemName: "xmark").font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(Cumbre.ink3).frame(width: 44, height: 40)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(L("Cerrar filtros"))
                }
                .padding(.trailing, 4)
            }
            .frame(height: 40)
            .contentShape(Rectangle())
            .gesture(DragGesture().onEnded { if $0.translation.height > 40 { onDismiss() } })

            ScrollView {
                content()
                    .padding(.bottom, 4)
                    .background(GeometryReader { g in
                        Color.clear
                            .onAppear { contentHeight = g.size.height }
                            .onChange(of: g.size.height) { _, h in contentHeight = h }
                    })
            }
            .frame(height: min(contentHeight, maxBody))

            HStack(spacing: 10) {
                Button(action: onDismiss) {
                    Text(resultLabel)
                        .font(Cumbre.mono(12, .bold)).tracking(0.8).foregroundStyle(.white)
                        .lineLimit(1).minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(Cumbre.terraFill, in: Capsule())
                }
                .buttonStyle(.plain)
                Button(action: onClear) {
                    Text(L("LIMPIAR")).font(Cumbre.mono(12, .bold)).tracking(0.8).foregroundStyle(Cumbre.ink2)
                        .padding(.horizontal, 18).frame(minHeight: 44)
                        .overlay(Capsule().stroke(Cumbre.rule, lineWidth: 1))
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12).padding(.vertical, 8)
        }
        .background(
            UnevenRoundedRectangle(topLeadingRadius: 24, topTrailingRadius: 24)
                .fill(Cumbre.bg)
                .shadow(color: .black.opacity(0.18), radius: 10, y: -2)
                .ignoresSafeArea(edges: .bottom)
        )
    }
}

/// Todo como de base: 50 km, cualquier estilo y roca, todas las escuelas, sin grado ni orientación, por cercanía.
@MainActor func resetSchoolFilters(_ vm: SchoolListViewModel, _ explore: ExploreLinesViewModel) {
    vm.maxDistanceKm = 50
    vm.style = nil
    vm.rock = nil
    vm.showMode = .all
    explore.clearAll()
}

private struct FilterSections: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            section(L("DISTANCIA")) {
                chipRow(SchoolListViewModel.distanceOptions, id: { $0.map { String(Int($0)) } ?? "all" },
                        isSel: { $0 == vm.maxDistanceKm },
                        label: { $0 == nil ? NSLocalizedString("schools_filter_all", comment: "") : "\(Int($0!)) km" }) { vm.maxDistanceKm = $0 }
            }
            // (el aviso de ubicación vive en locationWarning, siempre visible)
            // desde aquí — el mapa de Escuelas no pintaba el punto azul ni
            // aplicaba "cercanía" en silencio, para siempre (Álvaro, 2026-10-01).
            // Por PERMISO, no por "aún sin coordenadas": al abrir la app la
            // ubicación tarda un momento y el aviso salía y desaparecía en cada
            // arranque (Álvaro, 2026-10-02).
            if explore.tab == .blocks {
                section(L("GRADO")) { gradeRangeSection }
                section(L("ORIENTACIÓN")) { orientationChips }
            }
            // En VÍAS/BLOQUES se ve todo: el filtro Vía/Bloque sobraba (Álvaro, 2026-10-18). Solo en ESCUELAS.
            if explore.tab != .blocks {
                section(L("ESTILO")) {
                    chipRow([String?.none] + vm.styles.map { Optional($0) }, id: { $0 ?? "all" },
                            isSel: { $0 == vm.style },
                            label: { $0.map(styleLabel) ?? NSLocalizedString("schools_filter_all", comment: "") }, fill: true) { vm.style = $0 }
                }
            } else {
                Color.clear.frame(height: 0).onAppear { if vm.style != nil { vm.style = nil } }
            }
            section(L("TIPO DE ROCA")) {
                chipRow([String?.none] + vm.rocks.map { Optional($0) }, id: { $0 ?? "all" },
                        isSel: { $0 == vm.rock },
                        label: { $0.map(rockLabel) ?? NSLocalizedString("schools_filter_all", comment: "") }) { vm.rock = $0 }
            }
            if explore.tab == .schools {
                section(L("QUÉ ESCUELAS")) {
                    chipRow(SchoolListViewModel.ShowMode.allCases, id: { $0.rawValue },
                            isSel: { $0 == vm.showMode },
                            label: { $0.label }, fill: true) { vm.showMode = $0 }
                }
            }
            if explore.tab == .blocks { heightSection }
            section(L("ORDENAR POR")) {
                if explore.tab == .blocks {
                    chipRow(ExploreLinesViewModel.Sort.allCases, id: { $0.rawValue },
                            isSel: { $0 == explore.sortBy },
                            label: { $0.label }, fill: true) { explore.sortBy = $0 }
                } else {
                    chipRow(SchoolListViewModel.SortMode.allCases, id: { $0.rawValue },
                            isSel: { $0 == vm.sortBy },
                            label: { $0.label }, fill: true) { vm.sortBy = $0 }
                }
            }
        }
    }

    /// +1,70 / −1,70: con vídeo de beta o hechas por gente de esa altura (la que dijo en su perfil). Aparte del panel
    /// para que Swift no tarde demasiado en comprobar los tipos de todo el bloque de filtros.
    private var heightSection: some View {
        let options: [String?] = [nil, "TALL", "SHORT"]
        return VStack(alignment: .leading, spacing: 12) {
            section(L("ALTURA")) {
                chipRow(options, id: { (h: String?) -> String in h ?? "all" },
                        isSel: { (h: String?) -> Bool in h == explore.height },
                        label: { (h: String?) -> String in Self.heightLabel(h) }) { (h: String?) in explore.height = h }
            }
            if explore.height != nil { sourceSection }
        }
    }

    /// QUÉ BUSCAS (solo con una altura elegida): vídeo o encadenes / solo vídeo / solo encadenes.
    private var sourceSection: some View {
        let sources: [String] = ["", "_VIDEO", "_SENDS"]
        return section(L("QUÉ BUSCAS")) {
            chipRow(sources, id: { (s: String) -> String in s.isEmpty ? "any" : s },
                    isSel: { (s: String) -> Bool in s == explore.heightSource },
                    label: { (s: String) -> String in SchoolBlocksExplorerModel.sourceLabel(s) }) { (s: String) in
                explore.heightSource = s
            }
        }
    }

    private static func heightLabel(_ h: String?) -> String {
        switch h {
        case nil: return NSLocalizedString("schools_filter_all", comment: "")
        case "TALL": return "+1,70"
        default: return "−1,70"
        }
    }

    /// Dos campos MÍN/MÁX, cada uno con su desplegable de grados — Álvaro,
    /// 2026-10-01 (2ª vuelta): en vez de dos filas de chips, "uno mínimo...
    /// abres y se te abre un desplegable... y al lado máximo". El último
    /// grado usado se recuerda entre sesiones (UserDefaults, vía el VM).
    private var gradeRangeSection: some View {
        HStack(spacing: 10) {
            gradeDropdown(L("MÍN"), selected: explore.gradeMin) { explore.gradeMin = $0 }
            gradeDropdown(L("MÁX"), selected: explore.gradeMax) { explore.gradeMax = $0 }
        }
        .padding(.horizontal, 12)
    }

    private func gradeDropdown(_ label: String, selected: String?, onPick: @escaping (String?) -> Void) -> some View {
        Menu {
            Button(L("Sin filtro")) { onPick(nil) }
            ForEach(EXPLORE_GRADE_LADDER, id: \.self) { g in
                Button(g) { onPick(g) }
            }
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).font(Cumbre.mono(9, .bold)).foregroundStyle(Cumbre.ink3)
                HStack {
                    Text(selected ?? L("—")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    Spacer()
                    Image(systemName: "chevron.up.chevron.down").font(.system(size: 11)).foregroundStyle(Cumbre.ink3)
                }
            }
            .padding(.horizontal, 10).padding(.vertical, 8)
            .frame(maxWidth: .infinity)
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
            .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius).stroke(Cumbre.rule, lineWidth: 1))
        }
    }

    private var orientationChips: some View {
        chipRow(["N", "NE", "E", "SE", "S", "SO", "O", "NO"], id: { $0 },
                isSel: { explore.orientations.contains($0) },
                label: { $0 }) { o in
            if explore.orientations.contains(o) { explore.orientations.remove(o) } else { explore.orientations.insert(o) }
        }
    }

    private func section<C: View>(_ title: String, @ViewBuilder _ content: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).eyebrow().padding(.horizontal, 12)
            content()
        }
    }

    /// Con [fill] las opciones se reparten el ancho (más ancha la de texto más largo); sin él, fila deslizable.
    @ViewBuilder private func chipRow<T>(_ items: [T], id: @escaping (T) -> String,
                            isSel: @escaping (T) -> Bool, label: @escaping (T) -> String,
                            fill: Bool = false, onPick: @escaping (T) -> Void) -> some View {
        if fill {
            WeightedRow(spacing: 8) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    Button { onPick(item) } label: { chip(label(item), active: isSel(item), fill: true) }
                        .buttonStyle(.plain)
                        .layoutValue(key: RowWeight.self, value: CGFloat(max(label(item).count, 7)))
                }
            }
            .padding(.horizontal, 12)
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                        Button { onPick(item) } label: { chip(label(item), active: isSel(item)) }
                            .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 12)
            }
        }
    }

    private func chip(_ t: String, active: Bool, fill: Bool = false) -> some View {
        Text(t)
            .font(Cumbre.mono(11, .bold))
            .tracking(0.8)
            .lineLimit(1).minimumScaleFactor(0.7)
            .foregroundStyle(active ? .white : Cumbre.ink2)
            .padding(.horizontal, fill ? 4 : 12).padding(.vertical, 7)
            .frame(maxWidth: fill ? .infinity : nil)
            .background(active ? Cumbre.terra : Cumbre.paper,
                        in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
            .overlay(RoundedRectangle(cornerRadius: Cumbre.pillRadius).stroke(Cumbre.rule, lineWidth: 1))
    }
}

/// Peso de cada elemento de una [WeightedRow].
struct RowWeight: LayoutValueKey {
    static let defaultValue: CGFloat = 1
}

/// Fila que reparte TODO el ancho entre sus elementos según su peso (el `weight` de Android).
struct WeightedRow: Layout {
    var spacing: CGFloat = 6

    private func widths(_ total: CGFloat, _ subviews: Subviews) -> [CGFloat] {
        let free = max(0, total - spacing * CGFloat(max(0, subviews.count - 1)))
        let sum = subviews.reduce(CGFloat(0)) { $0 + $1[RowWeight.self] }
        return subviews.map { free * $0[RowWeight.self] / max(sum, 1) }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let total = proposal.replacingUnspecifiedDimensions().width
        let heights = zip(subviews, widths(total, subviews)).map { view, w in
            view.sizeThatFits(ProposedViewSize(width: w, height: nil)).height
        }
        return CGSize(width: total, height: heights.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX
        for (view, w) in zip(subviews, widths(bounds.width, subviews)) {
            view.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: w, height: bounds.height))
            x += w + spacing
        }
    }
}
