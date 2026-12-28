import Shared
import SwiftUI

/// De cuándo es la clasificación: de siempre o de un mes.
struct RankingScope: Hashable {
    var year: Int?
    var month: Int?

    var label: String {
        guard let month else { return L("w_total") }
        return CalendarLabels.monthsShort()[month - 1].capitalized
    }

    /// De siempre y los seis últimos meses, el actual primero.
    static func options(now: Date = Date()) -> [RankingScope] {
        let calendar = Calendar(identifier: .gregorian)
        let today = calendar.dateComponents([.year, .month], from: now)
        let first = (today.year ?? 2000) * 12 + (today.month ?? 1) - 1
        return [RankingScope()] + (0..<6).map { RankingScope(year: (first - $0) / 12, month: (first - $0) % 12 + 1) }
    }
}

@MainActor
final class RankingViewModel: ObservableObject {
    let scopes = RankingScope.options()
    @Published private(set) var scope = RankingScope()
    /// nil: aún no se sabe.
    @Published private(set) var people: [TopContributor]?
    @Published private(set) var failure: FeedFailure?

    func select(_ scope: RankingScope) async {
        guard scope != self.scope else { return }
        self.scope = scope
        people = nil
        await load()
    }

    /// Si mientras tanto se ha cambiado de mes, lo que llega ya no es de este.
    func load() async {
        let asked = scope
        failure = nil
        do {
            let list = try await AppDependencies.shared.container.getTopContributors.invoke(
                limit: 20, year: asked.year.map { KotlinInt(int: Int32($0)) }, month: asked.month.map { KotlinInt(int: Int32($0)) })
            if asked == scope { people = list }
        } catch {
            if asked == scope { failure = FeedFailure(error) }
        }
    }
}

/// Quién más aporta: de siempre o de uno de los últimos meses. Gemela de `RankingList.kt`.
struct RankingList: View {
    let visible: Bool
    let onTab: (FeedTab) -> Void
    let onOpenUser: (String) -> Void
    @StateObject private var vm = RankingViewModel()

    var body: some View {
        FeedTray(tab: .ranking, filter: .all, visible: visible, onTab: onTab, onFilter: {}, onRefresh: { await vm.load() }) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(vm.scopes, id: \.self) { s in ChoicePill(s.label, s == vm.scope) { Task { await vm.select(s) } } }
                }
            }
            .scrollClipDisabled().padding(.top, 4)
            if let people = vm.people {
                if people.isEmpty { MessageCard(title: L("fd_ranking_empty_title"), text: L("fd_ranking_empty")) } else { list(people) }
            } else if let failure = vm.failure {
                FeedProblem(failure: failure) { Task { await vm.load() } }
            } else {
                ForEach(0..<6, id: \.self) { _ in SkeletonPersonRow(trailing: true).shimmer() }
            }
        }
        .task { if vm.people == nil { await vm.load() } }
    }

    private func list(_ people: [TopContributor]) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(people.enumerated()), id: \.element.uid) { i, person in
                if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                Button { onOpenUser(person.uid) } label: { row(i + 1, person) }.buttonStyle(.plain)
            }
        }
        .padding(.vertical, 4).floatingCard()
    }

    private func row(_ place: Int, _ person: TopContributor) -> some View {
        let handle = person.username.flatMap { $0.isEmpty ? nil : "@" + $0 }
        let name = person.displayName.flatMap { $0.isEmpty ? nil : $0 } ?? handle ?? L("fd_someone")
        return HStack(spacing: 12) {
            Text("\(place)").font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(minWidth: 22)
            AvatarCircle(url: person.photoUrl, size: 38, uid: person.uid, name: name)
            VStack(alignment: .leading, spacing: 1) {
                Text(name).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                if let handle, handle != name { Text(handle).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).lineLimit(1) }
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            Text(LP("fd_contributions", Int(person.approvedCount))).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra)
        }
        .padding(.horizontal, 14).padding(.vertical, 9).frame(minHeight: 56).contentShape(Rectangle())
    }
}
