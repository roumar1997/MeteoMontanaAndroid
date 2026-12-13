import SwiftUI
import Shared
import CoreLocation

// Filtros de Escuelas (distancia, roca, estilo, días, Vías/Bloques con grado, altura y orden).

/// Escalera REAL de grados — la MISMA lista que usa el editor de vías
/// (`BOULDER_GRADES` en ProposeFlow.swift), sin inventar nada. "PROY" (proyecto,
/// sin grado) no es un punto de la escalera, así que se excluye del rango.
let EXPLORE_GRADE_LADDER: [String] = BOULDER_GRADES.filter { $0 != "PROY" }

/// Barra de filtros — réplica de SchoolFiltersBar.kt, con el selector
/// Escuelas/Bloques arriba (Álvaro, 2026-10-01: la versión sin pestaña no
/// convencía en uso real — vuelta al mockup con pestaña + selector de
/// escuelas + slider de grado + orientación, docs/BLOCK_SEARCH_DESIGN.md §4/§8).
struct FilterChips: View {
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    /// El panel de filtros lo pinta la pantalla (SchoolListView), por encima de la lista.
    @Binding var filtersOpen: Bool
    /// Estrella «FAVS»: enseña la comparación de tus favoritas encima de la lista (se recuerda).
    @AppStorage(favoritesCompareKey) private var favoritesCompare = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            tabSwitcher
            toolbarRow
            locationWarning
            if vm.daysOpen { DaySelectorRow(vm: vm) }
        }
        .padding(.vertical, 8)
    }

    /// Cuántos filtros se han movido respecto a lo de siempre (50 km, todo, todo).
    private var activeCount: Int {
        var n = 0
        if vm.maxDistanceKm != 50 { n += 1 }
        if vm.style != nil { n += 1 }
        if vm.rock != nil { n += 1 }
        if explore.tab == .schools {
            if vm.showMode != .all { n += 1 }
        } else {
            if explore.gradeMin != nil || explore.gradeMax != nil { n += 1 }
            if !explore.orientations.isEmpty { n += 1 }
            if explore.height != nil { n += 1 }
            if explore.sortBy != .distance { n += 1 }
        }
        return n
    }

    /// Una sola fila: MAPA (sí o no), FILTROS (n), FAVS y los días. Espejo de SchoolsToolbar.kt.
    private var toolbarRow: some View {
        WeightedRow(spacing: 6) {
            Button { withAnimation { vm.showMap.toggle() } } label: {
                pill(on: vm.showMap) { pillText(L("MAPA")) }
            }
            .buttonStyle(.plain)
            .guideTarget("schools.map")
            .accessibilityAddTraits(vm.showMap ? .isSelected : [])

            // Con algún filtro puesto lleva su ✕ (quita los filtros sin abrir el panel) y necesita más sitio.
            pill(on: filtersOpen || activeCount > 0) {
                pillText(activeCount > 0 ? L("FILTROS · %@", activeCount) : L("FILTROS"))
                if activeCount > 0 {
                    Button { resetSchoolFilters(vm, explore) } label: {
                        Image(systemName: "xmark").font(.system(size: 10, weight: .bold))
                            .frame(width: 24, height: 24)
                            .background(Color.white.opacity(0.22), in: Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(L("LIMPIAR"))
                }
            }
            .onTapGesture { withAnimation(.easeInOut(duration: 0.2)) { filtersOpen.toggle() } }
            .accessibilityAddTraits(.isButton)
            .guideTarget("schools.filters")
            .layoutValue(key: RowWeight.self, value: activeCount > 0 ? 1.9 : 1.4)

            if explore.tab == .schools {
                Button { withAnimation(.easeInOut(duration: 0.2)) { favoritesCompare.toggle() } } label: {
                    pill(on: favoritesCompare) {
                        Image(systemName: favoritesCompare ? "star.fill" : "star").font(.system(size: 10, weight: .bold))
                        pillText(L("FAVS"))
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L("Comparar tus favoritas"))
                .accessibilityAddTraits(favoritesCompare ? .isSelected : [])
            }

            Button { withAnimation(.easeInOut(duration: 0.2)) { vm.daysOpen.toggle() } } label: {
                pill(on: true) {
                    pillText(DaySelectorRow.rangeLabel(vm.selectedDates.sorted()))
                    Image(systemName: vm.daysOpen ? "chevron.up" : "chevron.down").font(.system(size: 9, weight: .bold))
                }
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 12)
    }

    private func pill<C: View>(on: Bool, @ViewBuilder _ content: () -> C) -> some View {
        HStack(spacing: 3) { content() }
            .foregroundStyle(on ? Color.white : Cumbre.ink2)
            .padding(.horizontal, 6)
            .frame(maxWidth: .infinity, minHeight: 40)
            .background(on ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
            .overlay(Capsule().stroke(on ? Cumbre.terraFill : Cumbre.rule, lineWidth: 1))
            .contentShape(Capsule())
    }

    private func pillText(_ t: String) -> some View {
        Text(t).font(Cumbre.mono(11, .bold)).tracking(0.8).lineLimit(1).minimumScaleFactor(0.7)
    }

    // Sin esto, un permiso denegado se quedaba sin forma de arreglarse
    // desde aquí — el mapa de Escuelas no pintaba el punto azul ni
    // aplicaba "cercanía" en silencio, para siempre (Álvaro, 2026-10-01).
    // Por PERMISO, no por "aún sin coordenadas": al abrir la app la
    // ubicación tarda un momento y el aviso salía y desaparecía en cada
    // arranque (Álvaro, 2026-10-02). Siempre a la vista, aunque los filtros estén plegados.
    @ViewBuilder private var locationWarning: some View {
        if vm.needsLocationPermission {
            Button { vm.requestLocation() } label: {
                HStack(spacing: 8) {
                    Image(systemName: "location.slash").foregroundStyle(Cumbre.terra)
                    Text(L("Sin ubicación — toca para activarla"))
                        .font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
                    Spacer()
                    Text(L("ACTIVAR")).font(Cumbre.mono(10, .bold)).foregroundStyle(Cumbre.terra)
                }
                .padding(10)
                .background(Cumbre.terraBg).overlay(Rectangle().stroke(Cumbre.terra.opacity(0.4), lineWidth: 1))
            }.buttonStyle(.plain)
        }
    }

    /// Segmented control Escuelas / Bloques — cambia la MISMA lista de abajo
    /// entre escuelas y vías, sin pantalla nueva.
    private var tabSwitcher: some View {
        HStack(spacing: 2) {
            tabButton(L("Escuelas"), active: explore.tab == .schools) { explore.tab = .schools }
            tabButton(L("Vías/Bloques"), active: explore.tab == .blocks) { explore.tab = .blocks }
        }
        .padding(3)
        .background(Cumbre.rule.opacity(0.18), in: RoundedRectangle(cornerRadius: Cumbre.pillRadius))
        .padding(.horizontal, 12)
    }

    private func tabButton(_ t: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(t).font(Cumbre.mono(12, .bold))
                .foregroundStyle(active ? .white : Cumbre.ink2)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(active ? Cumbre.terra : Color.clear, in: RoundedRectangle(cornerRadius: Cumbre.pillRadius - 2))
        }
        .buttonStyle(.plain)
    }
}
