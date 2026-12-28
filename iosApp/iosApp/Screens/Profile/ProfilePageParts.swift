import SwiftUI
import Shared

/// Todo lo que pinta el perfil, propio o de otra persona. Gemelo de `ProfilePageModel` (Android).
@MainActor
struct ProfilePageData {
    let person: ProfilePerson
    let journal: ProfileJournalState
    let gym: ProfileClimbModel
    let posts: Int?
    /// Su título, si escala vías o bloque y su logro; nil = aún no se sabe.
    let rewards: UserRewards?
    /// Los rocódromos se pueden apagar desde el servidor.
    let gymsOn: Bool

    var stats: JournalStats? { journal.stats }
    var gymKnown: Bool { gym.loaded && gym.summaryKnown && !person.locked }
    var boards: Int? { gymKnown ? Int(GymBreakdown.shared.boardCount(items: gym.summary.items)) : nil }
    var uid: String? { person.uidOrNil }
}

extension String {
    var nilIfBlank: String? { trimmingCharacters(in: .whitespaces).isEmpty ? nil : self }
}

/// «15 oct», y con el año si no es este.
func shortDay(_ iso: String, today: String = todayIso()) -> String {
    let p = iso.prefix(10).split(separator: "-").compactMap { Int($0) }
    guard p.count == 3, (1...12).contains(p[1]) else { return iso }
    let day = "\(p[2]) \(CalendarLabels.monthInDate(p[1]))"
    return today.hasPrefix("\(p[0])-") ? day : "\(day) \(p[0])"
}

/// «Julio», y con el año si no es `year` (el de ahora).
func monthName(_ key: String, year: String = String(todayIso().prefix(4))) -> String {
    let p = key.split(separator: "-")
    guard p.count == 2, let m = Int(p[1]), (1...12).contains(m) else { return key }
    let low = CalendarLabels.monthsLong()[m - 1].lowercased()
    let name = low.prefix(1).uppercased() + low.dropFirst()
    return p[0] == year ? name : "\(name) \(p[0])"
}

/// Dónde y cuándo: «Albarracín · Piedra 6 · Techos · 15 oct · 3 intentos».
func ascentPlace(_ e: JournalSession, _ info: ViaCatalogInfo?, withSchool: Bool = true, withDate: Bool = true) -> String {
    var parts = [String]()
    if withSchool, let s = e.schoolName { parts.append(s.trimmingCharacters(in: .whitespaces)) }
    if let n = info?.boulderNumber { parts.append(n.contains(where: \.isNumber) && n.count <= 4 ? L("pf_stone", n) : n) }
    if let s = (info?.sector ?? e.sector)?.nilIfBlank { parts.append(s) }
    if withDate { parts.append(shortDay(e.date)) }
    if let n = e.attempts?.intValue, n > 1 { parts.append(L("pf_attempts", n)) }
    if info?.deleted == true { parts.append(L("pf_line_gone")) }
    return parts.joined(separator: " · ")
}

/// Una vía o bloque del diario: foto con su trazo, nombre, dónde y cuándo, y su grado.
struct AscentRow<Trailing: View>: View {
    let e: JournalSession
    let info: ViaCatalogInfo?
    var detail: String?
    var onTap: (() -> Void)?
    @ViewBuilder var trailing: () -> Trailing

    var body: some View {
        let grade = info?.grade ?? e.grade
        HStack(spacing: 10) {
            LineThumb(photoUrl: info?.photoUrl, linePath: info?.linePath, grade: grade, side: 46)
            VStack(alignment: .leading, spacing: 2) {
                Text(e.blockName).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                Text(detail ?? ascentPlace(e, info)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).lineLimit(3)
                if e.alFlash || e.aVista {
                    HStack(spacing: 5) {
                        if e.alFlash { FlashBadge() }
                        if e.aVista { OnsightBadge() }
                    }
                    .padding(.top, 2)
                }
            }
            .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            GradePill(grade: grade)
            trailing()
        }
        .padding(.vertical, 7).opacity(info?.deleted == true ? 0.55 : 1).contentShape(Rectangle())
        .onTapGesture { onTap?() }
        .accessibilityElement(children: .combine).accessibilityAddTraits(onTap == nil ? [] : .isButton)
    }
}

extension AscentRow where Trailing == EmptyView {
    init(_ e: JournalSession, _ info: ViaCatalogInfo?, detail: String? = nil, onTap: (() -> Void)?) {
        self.init(e: e, info: info, detail: detail, onTap: onTap) { EmptyView() }
    }
}

struct TwoLines: View {
    let title: String
    let detail: String
    init(_ title: String, _ detail: String) { self.title = title; self.detail = detail }
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink)
            if !detail.isEmpty { Text(detail).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
        }
        .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct RowRule: View {
    var body: some View { Rectangle().fill(Cumbre.rule).frame(height: 1) }
}

/// Lo que hay en el círculo tocado: una escuela, o la lista si están todas en el mismo sitio.
struct SchoolsHereSheet: View {
    let own: Bool
    let uid: String?
    let schools: [ClimbedSchool]
    let go: (ProfileRoute) -> Void
    @State private var chosen: ClimbedSchool?

    var body: some View {
        if let s = chosen ?? (schools.count == 1 ? schools.first : nil) { one(s) } else { list }
    }

    private var list: some View {
        FloatingSheet(title: L("pf_schools_here", schools.count)) {
            ForEach(Array(schools.enumerated()), id: \.element.id) { i, s in
                if i > 0 { RowRule() }
                Button { chosen = s } label: {
                    HStack(spacing: 10) {
                        TwoLines(s.name, LP("pf_ascents_count", Int(s.ascents)))
                        GradePill(grade: s.maxGrade)
                    }
                    .padding(.vertical, 8).frame(minHeight: 54).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        } footer: { EmptyView() }
    }

    private func one(_ s: ClimbedSchool) -> some View {
        FloatingSheet(title: s.name) {
            HStack(spacing: 12) {
                GradePill(grade: s.maxGrade, large: true)
                TwoLines(LP("pf_ascents_count", Int(s.ascents)), s.maxGrade.map { L(own ? "pf_max_here_own" : "pf_max_here_other", $0.uppercased()) } ?? "")
            }
            .padding(.bottom, 8)
            SheetAction(icon: "list.bullet", label: L(own ? "pf_ascents_here_own" : "pf_ascents_here_other")) { go(.sectors(school: s.name, uid: uid)) }
            SheetAction(icon: "mountain.2", label: L("pf_open_school")) { go(.school(id: s.id, via: nil, viaId: nil)) }
        } footer: { EmptyView() }
    }
}

/// Perfil privado de alguien a quien no se sigue.
struct LockedCard: View {
    /// Le tengo bloqueado.
    var blocked = false

    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: "lock").font(.system(size: 26)).foregroundStyle(Cumbre.ink2)
            Text(L(blocked ? "pf_blocked" : "pf_private")).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
            Text(L(blocked ? "pf_blocked_note" : "pf_private_note")).font(.system(size: 14)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity).padding(.horizontal, 18).padding(.vertical, 24).floatingCard()
    }
}

/// No se pudo cargar: qué ha pasado y volver a intentarlo.
struct LoadErrorView: View {
    let message: String
    let onRetry: () -> Void
    var body: some View {
        VStack(spacing: 14) {
            Text(message).font(.system(size: 16)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
            WideButton(L("pf_retry"), action: onRetry)
        }
        .padding(.horizontal, 28).frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
