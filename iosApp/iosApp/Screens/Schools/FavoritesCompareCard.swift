import SwiftUI
import Shared

@MainActor
final class FavoritesCompareModel: ObservableObject {
    @Published private(set) var grid: FavoritesGrid?
    @Published private(set) var loading = true
    @Published private(set) var error: String?

    func load() async {
        loading = grid == nil
        error = nil
        do { grid = try await AppDependencies.shared.container.getFavoritesGrid.invoke() } catch {
            if !Task.isCancelled { self.error = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
        }
        loading = false
    }
}

/// Tus favoritas, día a día: la nota de hoy, una barra por día y el mejor. Al marcar o quitar una estrella se pone al día.
/// Gemelo de `FavoritesCompareCard.kt`.
struct FavoritesCompareCard: View {
    let favorites: Set<String>
    /// Toca una escuela de la comparación → su ficha.
    let onOpen: (String) -> Void
    @StateObject private var model = FavoritesCompareModel()

    var body: some View {
        let days = model.grid?.days ?? []
        let rows = (model.grid?.rows ?? []).filter { favorites.contains($0.schoolId) }
        VStack(alignment: .leading, spacing: 12) {
            Text(L("favs_card_title", model.grid == nil ? 7 : days.count)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            ForEach(Array(rows.enumerated()), id: \.element.schoolId) { i, row in
                if i > 0 { Divider().overlay(Cumbre.rule) }
                FavoriteCompareRow(row: row, days: days).contentShape(Rectangle()).onTapGesture { onOpen(row.schoolId) }
            }
            if rows.isEmpty { notice }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
        .task(id: favorites) {
            // La estrella se marca al momento y se guarda justo después: hay que darle ese rato.
            if model.grid != nil { try? await Task.sleep(nanoseconds: 900_000_000) }
            if !Task.isCancelled { await model.load() }
        }
    }

    @ViewBuilder private var notice: some View {
        if model.loading {
            ProgressView().tint(Cumbre.terra)
        } else {
            Text(model.error ?? L("favs_card_empty")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
            if model.error != nil { FloatingTextButton(L("common_retry")) { Task { await model.load() } } }
        }
    }
}

/// Una favorita: anillo con la nota de hoy, nombre, barras por día (la de hoy en negrita) y su mejor día.
private struct FavoriteCompareRow: View {
    let row: FavoriteRow
    let days: [String]

    var body: some View {
        let scores = row.cells.map { Int($0.avgScore) }
        let best = scores.indices.max { scores[$0] < scores[$1] } ?? 0
        HStack(alignment: .center, spacing: 12) {
            ScoreRing(score: scores.first)
            VStack(alignment: .leading, spacing: 6) {
                Text(row.schoolName)
                    .font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                    .lineLimit(1).minimumScaleFactor(0.8)
                HStack(alignment: .bottom, spacing: 4) {
                    ForEach(Array(scores.enumerated()), id: \.offset) { i, v in
                        RoundedRectangle(cornerRadius: 3)
                            .fill(Cumbre.score(v))
                            .frame(height: max(6, 26 * CGFloat(max(12, v)) / 100))
                            .overlay(i == best ? RoundedRectangle(cornerRadius: 3).stroke(Cumbre.ink, lineWidth: 1.5).padding(-2) : nil)
                    }
                }
                .frame(height: 26, alignment: .bottom)
                HStack(spacing: 4) {
                    ForEach(scores.indices, id: \.self) { i in
                        Text(i == 0 ? L("cmp_today") : dayShort(i < days.count ? days[i] : ""))
                            .font(.system(size: 11, weight: i == 0 ? .bold : .regular))
                            .foregroundStyle(i == 0 ? Cumbre.ink : Cumbre.ink2)
                            .minimumScaleFactor(0.6).lineLimit(1)
                            .frame(maxWidth: .infinity)
                    }
                }
                if !scores.isEmpty {
                    Text(best == 0 ? L("favs_card_best_today", scores[best])
                                   : L("favs_card_best_day", dayLong(best < days.count ? days[best] : ""), scores[best]))
                        .font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
        }
        .accessibilityElement(children: .combine)
    }

    private func date(_ day: String) -> Date? {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        f.locale = Locale(identifier: "en_US_POSIX")
        return f.date(from: day)
    }

    /// "2026-10-30" → «vie».
    private func dayShort(_ day: String) -> String {
        guard let d = date(day) else { return "" }
        let weekday = Calendar(identifier: .gregorian).component(.weekday, from: d)
        return CalendarLabels.weekdaysShortSunFirst()[(weekday - 1) % 7]
    }

    /// "2026-10-30" → "viernes" en el idioma de la app.
    private func dayLong(_ day: String) -> String {
        guard let d = date(day) else { return day }
        let f = DateFormatter()
        f.locale = Locale(identifier: LanguageManager.shared.effectiveCode)
        f.dateFormat = "EEEE"
        return f.string(from: d)
    }
}
