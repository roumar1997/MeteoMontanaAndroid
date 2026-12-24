import SwiftUI
import Shared

/// A dónde se va desde un perfil. `uid` nil = lo mío. Gemelo de los `Destination` del perfil en Android.
enum ProfileRoute: Hashable {
    case settings, gear, title, goal, homeGym, admin
    case follows(uid: String, mode: FollowListMode)
    /// `filter`: «discipline:BOULDER», «grade-max», «school:X|sector:Y»… nil = todo.
    case diary(filter: String?, uid: String?)
    case sectors(school: String, uid: String?)
    case schools(uid: String?)
    case projects(uid: String?)
    case achievements(uid: String?)
    case posts(uid: String?)
    case gymAscents(uid: String?)
    case boards(uid: String?)
    case board(BoardKind, uid: String?)
    case gymVisit(Int64, uid: String?)
    case gym(Int64)
    case school(id: String, via: String?, viaId: String?)
    case chat(uid: String, name: String)
}

enum DiaryKey {
    static let boulders = "discipline:BOULDER"
    static let routes = "discipline:ROUTE"
    static let hardest = "grade-max"
}

extension ProfileRoute {
    /// La vía apuntada, en su escuela; nil si ya no está en Cumbre.
    static func line(_ e: JournalSession, _ info: ViaCatalogInfo?) -> ProfileRoute? {
        guard let school = e.schoolId, info?.deleted != true else { return nil }
        return .school(id: school, via: e.blockName, viaId: e.lineId)
    }

    @MainActor @ViewBuilder var screen: some View {
        switch self {
        case .settings: ProfileSettingsView()
        case .gear: MyGearPage()
        case .title: ProfileTitlePage()
        case .goal: YearGoalPage()
        case .homeGym: HomeGymPage()
        case .admin: AdminView()
        case .follows(let uid, let mode): FollowListView(uid: uid, mode: mode)
        case .diary(let filter, let uid): DiaryView(uid: uid, filter: filter)
        case .sectors(let school, let uid): DiarySectorsView(uid: uid, school: school)
        case .schools(let uid): DiarySchoolsView(uid: uid)
        case .projects(let uid): ProjectsView(uid: uid)
        case .achievements(let uid): AchievementsPage(uid: uid)
        case .posts(let uid): MyPostsView(uid: uid)
        case .gymAscents(let uid): DiaryView(uid: uid, opening: DiaryOpening(tab: .gym))
        case .boards(let uid): GymBoardsView(uid: uid)
        case .board(let kind, let uid): GymBoardView(kind: kind, uid: uid)
        case .gymVisit(let id, let uid): GymVisitView(uid: uid, gymId: id)
        case .gym(let id): GymDetailView(gymId: id)
        case .school(let id, let via, let viaId): SchoolDetailLoaderView(schoolId: id, openVia: viaId?.nilIfBlank ?? via)
        case .chat(let uid, let name): ChatView(otherUid: uid, otherName: name)
        }
    }
}

extension View {
    /// Cada pantalla del perfil lleva la suya: lo que se abre desde ella se apila encima.
    func profileRoutes(_ route: Binding<ProfileRoute?>) -> some View { navigationDestination(item: route) { $0.screen } }
}

/// «2026-12-24» en la hora del móvil: el día en que se apuntan las cosas.
func todayIso(_ date: Date = Date()) -> String {
    let c = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: date)
    return String(format: "%04d-%02d-%02d", c.year ?? 2026, c.month ?? 1, c.day ?? 1)
}
