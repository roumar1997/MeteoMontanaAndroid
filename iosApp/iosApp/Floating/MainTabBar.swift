import SwiftUI

/// Las cinco pestañas de la app, en el orden de la barra.
enum MainTab: Int, CaseIterable, Identifiable {
    case weather, feed, schools, meetups, profile
    var id: Int { rawValue }

    var label: String {
        switch self {
        case .weather: return L("tab_radar")
        case .feed: return L("tab_feed")
        case .schools: return L("tab_schools")
        case .meetups: return L("tab_meetups")
        case .profile: return L("tab_profile")
        }
    }

    var icon: String {
        switch self {
        case .weather: return "dot.radiowaves.left.and.right"
        case .feed: return "square.stack"
        case .schools: return "list.bullet"
        case .meetups: return "person.3"
        case .profile: return "person.crop.circle"
        }
    }
}

/// Cápsula de pestañas que flota abajo: los cinco rótulos siempre, repartidos a partes iguales. Gemela de `MainTabBar.kt`.
struct MainTabBar: View {
    let selected: MainTab
    /// Alto de la cápsula con su margen, sin contar la barra del sistema.
    static let height: CGFloat = 66
    let onSelect: (MainTab) -> Void

    var body: some View {
        HStack(spacing: 2) {
            ForEach(MainTab.allCases) { tab in
                let on = tab == selected
                Button { onSelect(tab) } label: {
                    VStack(spacing: 2) {
                        Image(systemName: tab.icon).font(.system(size: 17)).frame(height: 20)
                        Text(tab.label).font(.system(size: 11, weight: .medium)).lineLimit(1).minimumScaleFactor(0.6)
                    }
                    .foregroundStyle(on ? Cumbre.terra : Cumbre.ink2)
                    .padding(.horizontal, 2).padding(.vertical, 6).frame(maxWidth: .infinity)
                    .background(on ? Cumbre.softTerra : .clear, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(tab.label).accessibilityAddTraits(on ? [.isSelected, .isButton] : .isButton)
                .accessibilityIdentifier("tab_\(tab)")
            }
        }
        .padding(6)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 30, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 30, style: .continuous).stroke(Cumbre.rule, lineWidth: 1))
        .padding(.horizontal, Floating.side)
    }
}
