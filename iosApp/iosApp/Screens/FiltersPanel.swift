import SwiftUI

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
