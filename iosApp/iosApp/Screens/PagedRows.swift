import SwiftUI
import Shared

/// Lista por tandas dentro de un VStack normal (LazyVStack daba cierres por watchdog, jul-2026). Crear las ~210
/// tarjetas de «Todas» de golpe dejaba la app sin responder: se crean 25 y el resto según te acercas al final.
struct PagedRows<Row: View>: View {
    let items: [School]
    let resetKey: String
    @ViewBuilder let row: (School, Bool) -> Row
    @State private var limit = 25

    var body: some View {
        ForEach(Array(items.prefix(limit).enumerated()), id: \.element.id) { idx, school in
            row(school, idx == 0)
        }
        .onChange(of: resetKey) { _, _ in limit = 25 }
        if limit < items.count {
            ProgressView().frame(maxWidth: .infinity, minHeight: 60)
                .background(GeometryReader { g in
                    Color.clear
                        .onAppear { grow(g.frame(in: .global).minY) }
                        .onChange(of: g.frame(in: .global).minY) { _, y in grow(y) }
                })
        }
    }

    /// Cerca (a menos de dos pantallas) → otra tanda.
    private func grow(_ y: CGFloat) {
        if y < UIScreen.main.bounds.height * 2 { limit += 25 }
    }
}
