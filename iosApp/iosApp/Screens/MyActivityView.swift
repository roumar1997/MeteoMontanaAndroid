import SwiftUI
import Shared

// Listas de "mi actividad" accesibles desde el perfil:
// mis propuestas de escuela, mis contribuciones de mejora y solicitudes de
// seguimiento. Espejo de MySubmissionsScreen.kt / contributions / FollowRequests.

// MARK: - Badge de estado compartido

private func statusColor(_ status: String) -> Color {
    switch status.uppercased() {
    case "APPROVED", "ACCEPTED": return Cumbre.ok
    case "REJECTED":             return Cumbre.bad
    default:                     return Cumbre.warn   // PENDING
    }
}

private func statusLabel(_ status: String) -> String {
    switch status.uppercased() {
    case "APPROVED", "ACCEPTED": return L("APROBADA")
    case "REJECTED":             return L("RECHAZADA")
    default:                     return L("PENDIENTE")
    }
}

private struct StatusBadge: View {
    let status: String
    var body: some View {
        let c = statusColor(status)
        Text(statusLabel(status))
            .font(Cumbre.mono(10, .bold)).tracking(0.8)
            .foregroundStyle(c)
            .padding(.horizontal, 8).padding(.vertical, 3)
            .overlay(Rectangle().stroke(c, lineWidth: 1))
    }
}

// MARK: - Mis contribuciones (pantalla unificada)

/// Entrada única del menú del perfil: segmented PROPUESTAS ⇄ CONTRIBUCIONES
/// (patrón del toggle TIEMPO ⇄ RADAR) con las listas existentes debajo.
/// PROPUESTAS = escuelas nuevas (submissions); CONTRIBUCIONES = mejoras de
/// escuelas (contributions). Espejo de MySubmissionsScreen.kt.
struct MyContributionsUnifiedView: View {
    @State private var showContributions = false

    var body: some View {
        VStack(spacing: 0) {
            MyContributionsToggle(showContributions: showContributions) {
                showContributions = $0
            }
            .padding(.vertical, 8)
            if showContributions {
                MyContributionsView()
            } else {
                MySubmissionsView()
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
    }
}

/// Cápsula segmented PROPUESTAS ⇄ CONTRIBUCIONES — mismo estilo que
/// WeatherRadarToggle (MainTabView.swift).
private struct MyContributionsToggle: View {
    let showContributions: Bool
    let onSelect: (_ contributions: Bool) -> Void

    var body: some View {
        HStack(spacing: 0) {
            segment(L("PROPUESTAS"), active: !showContributions) { onSelect(false) }
            segment(L("CONTRIBUCIONES"), active: showContributions) { onSelect(true) }
        }
        .background(Cumbre.paper)
        .clipShape(RoundedRectangle(cornerRadius: 2))
        .overlay(RoundedRectangle(cornerRadius: 2).stroke(Cumbre.rule, lineWidth: 1))
    }

    private func segment(_ label: String, active: Bool,
                         action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(Cumbre.mono(10, .bold)).tracking(1.8)
                .foregroundStyle(active ? .white : Cumbre.ink3)
                .padding(.horizontal, 18).padding(.vertical, 9)
                .background(active ? Cumbre.terra : Color.clear)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Mis propuestas de escuela

@MainActor
final class MySubmissionsViewModel: ObservableObject {
    @Published var items: [Submission] = []
    @Published var loading = true
    private let getMySubmissions: GetMySubmissionsUseCase
    init(getMySubmissions: GetMySubmissionsUseCase = AppDependencies.shared.container.getMySubmissions) {
        self.getMySubmissions = getMySubmissions
    }
    func load() async {
        loading = true
        if let l = try? await getMySubmissions.invoke() { items = l }
        loading = false
    }
}

struct MySubmissionsView: View {
    @StateObject private var vm = MySubmissionsViewModel()
    var body: some View {
        // Título "Mis contribuciones" (la pantalla unificada engloba las dos listas).
        listScaffold(title: L("Mis contribuciones"), loading: vm.loading, empty: vm.items.isEmpty,
                     emptyText: L("Sin propuestas todavía"), emptyIcon: "mappin.and.ellipse",
                     emptyHint: L("Desde el mapa de una escuela (+ PROPONER) o con \"+ Enviar escuela\" puedes proponer parkings, piedras, sectores o escuelas nuevas. Aquí verás su estado.")) {
            ForEach(vm.items, id: \.id) { s in
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text(s.proposedName).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                        Spacer()
                        StatusBadge(status: s.status)
                    }
                    if !subtitle(s).isEmpty {
                        Text(subtitle(s)).font(Cumbre.mono(12)).foregroundStyle(Cumbre.ink3)
                    }
                    if let n = s.notes, !n.isEmpty {
                        Text(n).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                    }
                    if let reason = s.reviewReason, !reason.isEmpty {
                        Text(L("Motivo: %@", reason)).font(.system(size: 13)).foregroundStyle(Cumbre.bad)
                    }
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
                Divider().overlay(Cumbre.rule)
            }
        }
        .task { await vm.load() }
    }

    // Tipo de roca (mayúsculas) · región — como en Android.
    private func subtitle(_ s: Submission) -> String {
        var parts: [String] = []
        if let r = s.proposedRockType, !r.isEmpty { parts.append(r.uppercased()) }
        if let reg = s.proposedRegion, !reg.isEmpty { parts.append(reg) }
        return parts.joined(separator: "  ·  ")
    }
}

// MARK: - Mis contribuciones de mejora

@MainActor
final class MyContributionsViewModel: ObservableObject {
    @Published var items: [Contribution] = []
    @Published var loading = true
    private let getMyContributions: GetMyContributionsUseCase
    init(getMyContributions: GetMyContributionsUseCase = AppDependencies.shared.container.getMyContributions) {
        self.getMyContributions = getMyContributions
    }
    func load() async {
        loading = true
        if let l = try? await getMyContributions.invoke() { items = l }
        loading = false
    }
}

struct MyContributionsView: View {
    @StateObject private var vm = MyContributionsViewModel()
    var body: some View {
        listScaffold(title: L("Mis contribuciones"), loading: vm.loading, empty: vm.items.isEmpty,
                     emptyText: L("Sin contribuciones todavía"), emptyIcon: "mappin.and.ellipse",
                     emptyHint: L("Desde el mapa de una escuela (+ PROPONER) o con \"+ Enviar escuela\" puedes proponer parkings, piedras, sectores o escuelas nuevas. Aquí verás su estado.")) {
            ForEach(vm.items, id: \.id) { c in
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text(typeLabel(c.type)).font(Cumbre.mono(11, .bold)).tracking(0.8)
                            .foregroundStyle(Cumbre.terra)
                        Spacer()
                        StatusBadge(status: c.status)
                    }
                    Text(c.schoolName).font(Cumbre.serif(16, .semibold)).foregroundStyle(Cumbre.ink)
                    if let n = c.notes, !n.isEmpty {
                        Text(n).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                    }
                    if let reason = c.reviewReason, !reason.isEmpty {
                        Text(L("Motivo: %@", reason)).font(.system(size: 13)).foregroundStyle(Cumbre.bad)
                    }
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
                Divider().overlay(Cumbre.rule)
            }
        }
        .task { await vm.load() }
    }

    private func typeLabel(_ t: String) -> String {
        switch t.uppercased() {
        case "PARKING": return "PARKING"
        case "BOULDER": return L("PIEDRA")
        case "SECTOR":  return "SECTOR"
        case "POSITION_CORRECTION": return L("CORREGIR POSICIÓN")
        case "ASSIGN_SECTOR": return L("ASIGNAR SECTOR")
        default: return t.uppercased()
        }
    }
}

// MARK: - Scaffold compartido de lista

@ViewBuilder
private func listScaffold<Content: View>(
    title: String, loading: Bool, empty: Bool, emptyText: String,
    emptyIcon: String = "tray", emptyHint: String = "",
    @ViewBuilder content: () -> Content
) -> some View {
    Group {
        if loading {
            SkeletonList(count: 6) { SkeletonGradeRow() }.frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        } else if empty {
            EmptyStateView(icon: emptyIcon, title: emptyText,
                           message: emptyHint.isEmpty ? " " : emptyHint)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView { LazyVStack(spacing: 0) { content() } }
        }
    }
    .background(Cumbre.bg.ignoresSafeArea())
    .navigationTitle(title)
    .navigationBarTitleDisplayMode(.inline)
}
