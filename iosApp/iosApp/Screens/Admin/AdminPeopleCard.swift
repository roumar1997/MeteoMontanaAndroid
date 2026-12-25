import Shared
import SwiftUI

/// Los periodos de la gráfica de gente.
enum AdminSpan: Int32, CaseIterable {
    case today = 1, week = 7, month = 30, quarter = 90

    var label: String {
        switch self {
        case .today: return "Hoy"
        case .week: return "7 días"
        case .month: return "30 días"
        case .quarter: return "3 meses"
        }
    }
    /// «personas hoy», «personas en 7 días».
    var inside: String { self == .today ? "hoy" : "en \(label)" }
}

/// Cuánta gente entra: el número, la línea que se recorre con el dedo y, abajo, quiénes son.
struct AdminPeopleCard: View {
    @State private var span: AdminSpan = .today
    @StateObject private var model = AdminPeopleSeries()

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            FloatingSegmented(segments: AdminSpan.allCases.map { FloatingSegment($0, $0.label) }, selected: span) { span = $0 }
            AdminLoaded(model.loader(span), rows: 3) { AdminPeopleBody(span: span, series: $0) }.id(span)
        }
        .padding(14).floatingCard()
        .guideTarget("admin.people")
        .task(id: span) { await model.loader(span).load() }
    }
}

/// Una lectura por periodo: la de 3 meses son muchas peticiones y solo se hace si se pide.
@MainActor
private final class AdminPeopleSeries: ObservableObject {
    private var loaders: [AdminSpan: AdminLoader<PeopleSeries>] = [:]

    func loader(_ span: AdminSpan) -> AdminLoader<PeopleSeries> {
        if let l = loaders[span] { return l }
        let l = AdminLoader<PeopleSeries> { try await AppDependencies.shared.container.getPeopleSeries.invoke(days: span.rawValue) }
        loaders[span] = l
        return l
    }
}

private struct AdminPeopleBody: View {
    let span: AdminSpan
    let series: PeopleSeries
    /// nil = el último, hasta que se toca la línea.
    @State private var chosen: Int?

    private var selected: Int { min(chosen ?? series.points.count - 1, series.points.count - 1) }

    var body: some View {
        let people = Int(series.people)
        VStack(alignment: .leading, spacing: 10) {
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .firstTextBaseline, spacing: 8) { number(people); trend }
                VStack(alignment: .leading, spacing: 4) { number(people); trend }
            }
            if !series.points.isEmpty {
                AdminPeopleChart(points: series.points, span: span, selected: Binding(get: { selected }, set: { chosen = $0 }))
                Text(note).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true)
                let point = series.points[selected]
                WeightedRow(spacing: 8) {
                    link(point.title(span), adminCount(Int(point.people), "persona", "personas")) { AdminWhoView(point: point) }.rowWeight(1)
                    link(span == .today ? "En todo el día" : "En \(span.label)", people == 1 ? "Ver quién" : "Ver las \(people)") {
                        AdminUsersView(start: .active(span))
                    }
                    .rowWeight(1)
                }
            }
        }
    }

    private func number(_ people: Int) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            Text("\(people)").font(Cumbre.serif(40, .bold)).foregroundStyle(Cumbre.ink)
            Text("\(people == 1 ? "persona" : "personas") \(span.inside)").font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2)
        }
    }

    /// Comparado con ayer; de los demás periodos el servidor no da el anterior y no se inventa.
    @ViewBuilder private var trend: some View {
        if let before = series.previous?.intValue {
            let diff = Int(series.people) - before
            HStack(spacing: 4) {
                Image(systemName: diff > 0 ? "chart.line.uptrend.xyaxis" : (diff < 0 ? "chart.line.downtrend.xyaxis" : "equal")).font(.system(size: 11, weight: .semibold))
                Text(diff == 0 ? "como ayer" : "\(diff > 0 ? "+" : "−")\(abs(diff)) que ayer").font(.system(size: 12, weight: .semibold))
            }
            .foregroundStyle(diff >= 0 ? Cumbre.ok : Cumbre.ink2).padding(.horizontal, 9).padding(.vertical, 4)
            .background(diff >= 0 ? Cumbre.ok.opacity(0.16) : Cumbre.paper, in: Capsule())
        }
    }

    private var note: String {
        let top = series.points[min(Int(series.peak), series.points.count - 1)]
        guard top.people > 0 else { return "Todavía no ha entrado nadie." }
        if span == .today { return "La hora con más gente, \(top.hourName). Cada persona cuenta en la hora de su última entrada." }
        let when = top.title(span)
        return "Media de \(series.average) \(span == .quarter ? "por semana" : "al día") · Máximo \(top.people), \(when.prefix(1).lowercased() + when.dropFirst())"
    }

    private func link<Page: View>(_ small: String, _ big: String, @ViewBuilder page: @escaping () -> Page) -> some View {
        NavigationLink(destination: page) {
            HStack(spacing: 6) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(small).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
                    Text(big).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink)
                }
                .lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                AdminChevron()
            }
            .padding(.horizontal, 12).padding(.vertical, 10).frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

extension PeoplePoint {
    var day: Date { adminDate(from) ?? Date() }

    /// «las 11», «la 1».
    var hourName: String { hour.map { $0.intValue == 1 ? "la 1" : "las \($0.intValue)" } ?? "" }

    /// «A las 11», «El 23 de diciembre», «La semana del 19/12».
    func title(_ span: AdminSpan) -> String {
        if hour != nil { return "A \(hourName)" }
        return span == .quarter ? "La semana del \(adminFormat(day, "d/M"))" : "El \(adminDay(day))"
    }

    /// Lo que va debajo de la línea.
    func axis(_ span: AdminSpan) -> String {
        if let hour { return "\(hour.intValue) h" }
        switch span {
        case .week:
            let letter = ["D", "L", "M", "X", "J", "V", "S"][Calendar(identifier: .gregorian).component(.weekday, from: day) - 1]
            return "\(letter) \(adminFormat(day, "d"))"
        case .quarter: return adminFormat(day, "d/M")
        default: return adminFormat(day, "d")
        }
    }
}

/// La línea: suave, con su degradado, y un punto que se mueve con el dedo.
private struct AdminPeopleChart: View {
    let points: [PeoplePoint]
    let span: AdminSpan
    @Binding var selected: Int

    private let side: CGFloat = 16
    private let top: CGFloat = 32
    private let bottom: CGFloat = 22

    var body: some View {
        GeometryReader { geo in
            let spots = points.indices.map { spot($0, geo.size) }
            ZStack(alignment: .topLeading) {
                grid(geo.size)
                area(spots, floor: geo.size.height - bottom)
                    .fill(LinearGradient(colors: [Cumbre.terra.opacity(0.28), Cumbre.terra.opacity(0.02)], startPoint: .top, endPoint: .bottom))
                line(spots).stroke(Cumbre.terra, style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
                labels(spots, geo.size)
                marker(spots[selected], geo.size)
            }
            .contentShape(Rectangle())
            .onTapGesture(coordinateSpace: .local) { pick($0.x, spots) }
            // A la vez que el gesto de la página: hacia arriba y abajo sigue deslizando la pantalla.
            .simultaneousGesture(DragGesture(minimumDistance: 6).onChanged { g in
                if abs(g.translation.width) > abs(g.translation.height) { pick(g.location.x, spots) }
            })
        }
        .aspectRatio(1.9, contentMode: .fit)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Gente en la app")
        .accessibilityValue("\(points[selected].title(span)): \(adminCount(Int(points[selected].people), "persona", "personas"))")
        .accessibilityAdjustableAction { dir in selected = min(points.count - 1, max(0, selected + (dir == .increment ? 1 : -1))) }
    }

    private var most: CGFloat { CGFloat(max(points.map { Int($0.people) }.max() ?? 0, 1)) }

    private func spot(_ i: Int, _ size: CGSize) -> CGPoint {
        let x = points.count < 2 ? size.width / 2 : side + (size.width - 2 * side) * CGFloat(i) / CGFloat(points.count - 1)
        let room = size.height - top - bottom
        return CGPoint(x: x, y: top + room * (1 - CGFloat(points[i].people) / most))
    }

    private func pick(_ x: CGFloat, _ spots: [CGPoint]) {
        guard let near = spots.indices.min(by: { abs(spots[$0].x - x) < abs(spots[$1].x - x) }), near != selected else { return }
        selected = near
    }

    private func line(_ spots: [CGPoint]) -> Path {
        Path { p in
            guard let first = spots.first else { return }
            p.move(to: first)
            for (a, b) in zip(spots, spots.dropFirst()) {
                let middle = (a.x + b.x) / 2
                p.addCurve(to: b, control1: CGPoint(x: middle, y: a.y), control2: CGPoint(x: middle, y: b.y))
            }
        }
    }

    private func area(_ spots: [CGPoint], floor: CGFloat) -> Path {
        var p = line(spots)
        guard let first = spots.first, let last = spots.last else { return p }
        p.addLine(to: CGPoint(x: last.x, y: floor))
        p.addLine(to: CGPoint(x: first.x, y: floor))
        p.closeSubpath()
        return p
    }

    private func grid(_ size: CGSize) -> some View {
        Path { p in
            for i in 0..<3 {
                let y = top + (size.height - top - bottom) * CGFloat(i) / 2
                p.move(to: CGPoint(x: 0, y: y))
                p.addLine(to: CGPoint(x: size.width, y: y))
            }
        }
        .stroke(Cumbre.rule, lineWidth: 1)
    }

    /// No caben todas: una de cada cinco o de cada dos, contando desde la última.
    private func labels(_ spots: [CGPoint], _ size: CGSize) -> some View {
        let step = points.count > 20 ? 5 : (points.count > 8 ? 2 : 1)
        let shown = points.indices.filter { (points.count - 1 - $0) % step == 0 }
        return ForEach(shown, id: \.self) { i in
            Text(points[i].axis(span)).font(.system(size: 11, weight: i == selected ? .bold : .regular)).foregroundStyle(i == selected ? Cumbre.ink : Cumbre.ink2)
                .fixedSize().position(x: spots[i].x, y: size.height - 8)
        }
    }

    @ViewBuilder private func marker(_ at: CGPoint, _ size: CGSize) -> some View {
        Path { p in
            p.move(to: at)
            p.addLine(to: CGPoint(x: at.x, y: size.height - bottom))
        }
        .stroke(Cumbre.terra.opacity(0.6), style: StrokeStyle(lineWidth: 1.5, dash: [3, 3]))
        Circle().fill(Cumbre.terra).overlay(Circle().stroke(Cumbre.cardBg, lineWidth: 2.5)).frame(width: 13, height: 13).position(at)
        Text("\(points[selected].people)").font(.system(size: 12.5, weight: .bold)).foregroundStyle(Cumbre.bg)
            .padding(.horizontal, 9).padding(.vertical, 3).background(Cumbre.ink, in: Capsule()).fixedSize()
            .position(x: min(max(at.x, 18), size.width - 18), y: at.y - 20)
    }
}
