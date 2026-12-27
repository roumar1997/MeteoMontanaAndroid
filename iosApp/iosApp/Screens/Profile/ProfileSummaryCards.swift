import SwiftUI
import Shared

/// Las tarjetas del Resumen, encima del mapa: cuánto ha hecho, en qué anda y a dónde seguir. Gemelas de `ProfileSummaryCards.kt`.
struct ProfileSummaryCards: View {
    let m: ProfilePageData
    let go: (ProfileRoute) -> Void

    var body: some View {
        counts
        HStack(spacing: 7) { projects; latest }.fixedSize(horizontal: false, vertical: true)
        links
    }

    // MARK: Cuentas

    private var counts: some View {
        HStack(spacing: 0) {
            cell(m.stats.map { Int($0.boulderCount) }, L("pf_boulders"), .diary(filter: DiaryKey.boulders, uid: m.uid)) { GradePill(grade: m.stats?.maxBoulderGrade) }
            line
            cell(m.stats.map { Int($0.routeCount) }, L("pf_routes"), .diary(filter: DiaryKey.routes, uid: m.uid)) { GradePill(grade: m.stats?.maxRouteGrade) }
            line
            if m.gymsOn {
                cell(m.gymKnown ? Int(m.gym.summary.ascents) : nil, L("pf_gym"), .gymAscents(uid: m.uid)) { GradePill(grade: m.gym.summary.maxGrade) }
                line
            }
            cell(m.stats.map { Int($0.schoolCount) }, L("pf_schools"), .schools(uid: m.uid)) {
                Image(systemName: "mountain.2").font(.system(size: 14)).foregroundStyle(Cumbre.terra)
            }
        }
        .fixedSize(horizontal: false, vertical: true).padding(.vertical, 9).padding(.horizontal, 2).floatingCard().guideTarget("profile.diary")
    }

    private var line: some View { Rectangle().fill(Cumbre.rule).frame(width: 1) }

    private func cell<Under: View>(_ n: Int?, _ label: String, _ route: ProfileRoute, @ViewBuilder under: () -> Under) -> some View {
        Button { go(route) } label: {
            VStack(spacing: 0) {
                Text(n.map { "\($0)" } ?? "—").font(Cumbre.serif(23, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.5)
                under().frame(minHeight: 21)
                CardCaption(label).padding(.top, 4)
            }
            .padding(.horizontal, 3).frame(maxWidth: .infinity).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityElement(children: .combine)
    }

    // MARK: Proyectos y lo último

    private var projects: some View {
        // Sin saberlo todavía no se dice «ninguno».
        let unknown = m.stats == nil && m.journal.projects.isEmpty && (m.journal.loading || m.journal.failed)
        let open = m.stats.map { Int($0.projectCount) } ?? m.journal.projects.count
        let title = unknown ? L(m.journal.loading ? "pf_loading" : "pf_latest_failed") : (open == 0 ? L("pf_projects_none") : LP("pf_projects_open", open))
        return PhotoCard(e: m.journal.projectCover(), journal: m.journal, label: L("pf_projects")) { go(.projects(uid: m.uid)) } content: {
            CardTitle(title)
            // En lo mío, la escuela de mis proyectos con mejor nota hoy; en lo de otra persona, solo dónde los tiene.
            if let best = m.journal.bestProjectSchool() {
                if m.person.own, let score = best.score?.intValue {
                    Text(L("pf_school_today", best.name, score)).font(.system(size: 11.5, weight: .semibold)).foregroundStyle(Cumbre.scoreInk(score)).lineLimit(2)
                } else {
                    Text(best.name).font(.system(size: 11.5)).foregroundStyle(Cumbre.ink2).lineLimit(2)
                }
            }
        }
    }

    private var latest: some View {
        let last = m.journal.done.first
        return PhotoCard(e: last, journal: m.journal, label: L("pf_latest")) { go(.diary(filter: nil, uid: m.uid)) } content: {
            CardTitle(last?.blockName ?? L(m.journal.loading ? "pf_loading" : (m.journal.failed ? "pf_latest_failed" : "pf_latest_none")))
            if let last { GradePill(grade: m.journal.gradeOf(e: last)) }
        }
    }

    // MARK: Enlaces

    private var links: some View {
        HStack(spacing: 0) {
            link("book", L("pf_diary"), nil, .diary(filter: nil, uid: m.uid))
            link("trophy", L("pf_achievements"), m.journal.loading || m.journal.failed ? nil : m.journal.achievements.filter { $0.unlocked }.count, .achievements(uid: m.uid))
            link("photo.on.rectangle", L("pf_photos"), m.posts, .posts(uid: m.uid))
            if m.gymsOn { link("square.grid.2x2", L("pf_boards"), m.boards, .boards(uid: m.uid)) }
        }
        .padding(.horizontal, 2).floatingCard()
    }

    private func link(_ icon: String, _ label: String, _ count: Int?, _ route: ProfileRoute) -> some View {
        Button { go(route) } label: {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 17)).foregroundStyle(Cumbre.terra).frame(height: 20)
                (Text(label.uppercased()) + Text(count.map { " \($0)" } ?? "").fontWeight(.bold).foregroundColor(Cumbre.ink))
                    .font(Cumbre.mono(10.5, .medium)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.65)
            }
            .padding(.horizontal, 2).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 50).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct CardCaption: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text.uppercased()).font(Cumbre.mono(10.5, .medium)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.65)
    }
}

private struct CardTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        // Una palabra sola se encoge: en dos líneas se partiría por la mitad.
        let single = !text.trimmingCharacters(in: .whitespaces).contains(" ")
        Text(text).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink).lineLimit(single ? 1 : 2).minimumScaleFactor(single ? 0.6 : 0.9)
            .multilineTextAlignment(.leading)
    }
}

private struct PhotoCard<Content: View>: View {
    let e: JournalSession?
    let journal: ProfileJournalState
    let label: String
    let onTap: () -> Void
    @ViewBuilder let content: () -> Content

    var body: some View {
        let info = e.flatMap { journal.info[$0.id] }
        Button(action: onTap) {
            HStack(spacing: 8) {
                LineThumb(photoUrl: info?.photoUrl, linePath: info?.linePath, grade: e.flatMap { journal.gradeOf(e: $0) })
                VStack(alignment: .leading, spacing: 3) {
                    CardCaption(label)
                    content()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(6).frame(maxHeight: .infinity).floatingCard().contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
