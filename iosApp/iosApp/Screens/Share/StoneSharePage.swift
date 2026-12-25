import Shared
import SwiftUI

/// Los tres aspectos de la imagen.
enum ShareLook: Hashable {
    case map, photo, classic

    var icon: String {
        switch self {
        case .map: return "map"
        case .photo: return "photo"
        case .classic: return "rectangle.portrait"
        }
    }
}

/// De quién es el encadene que se comparte.
enum ShareSender {
    /// Mío, si es una de las líneas que tengo hechas.
    case me(lines: Set<String>)
    /// De otra persona; nil si su perfil es privado: fuera de la app no se dice quién es.
    case other(SharePerson?)

    var isMe: Bool { if case .me = self { return true } else { return false } }
}

/// La piedra que se comparte y, si es solo una línea, cuál.
struct StoneToShare: Identifiable {
    let block: Block
    let line: BlockLine?
    let school: String
    let sector: String?
    let sender: ShareSender
    var id: String { "\(block.id)/\(line?.id ?? "")" }
}

/// Mi nombre y mi foto, y la nota de hoy de la escuela. Si no llegan (sin conexión), la imagen sale sin ellos.
@MainActor
final class StoneShareModel: ObservableObject {
    @Published private(set) var me: SharePerson?
    @Published private(set) var score: Int?

    func load(schoolId: String, needsMe: Bool) async {
        let c = AppDependencies.shared.container
        async let scores = try? c.getTodayScores.invoke(ids: [schoolId])
        if needsMe, let p = try? await c.getMyProfile.invoke(), let name = p.username?.nilIfBlank.map({ "@\($0)" }) ?? p.displayName?.nilIfBlank {
            me = SharePerson(name: name, photo: p.photoUrl, uid: p.uid)
        }
        score = await scores?.first.map { Int($0.todayScore) }
    }
}

/// Compartir una línea o la piedra entera. Gemela de `StoneSharePage.kt`.
struct StoneSharePage: View {
    let item: StoneToShare
    let onClose: () -> Void
    @StateObject private var model = StoneShareModel()
    @State private var look: ShareLook
    @State private var format = ShareFormat.story
    @State private var whole: Bool
    @State private var face: Int?
    @State private var named = true
    private let faces: [StoneFace]
    private let chosen: StoneLine?

    init(_ item: StoneToShare, look: ShareLook = .map, onClose: @escaping () -> Void) {
        self.item = item
        self.onClose = onClose
        faces = item.block.stoneFaces
        chosen = item.line.flatMap { l in item.block.stoneFaces.flatMap(\.lines).first { $0.line.id == l.id } }
        _look = State(initialValue: look)
        _whole = State(initialValue: chosen == nil)
    }

    private var photos: Int { faces.filter { $0.photo?.nilIfBlank != nil }.count }

    /// Quién se puede poner: solo en su línea, no en la piedra entera.
    private var person: SharePerson? {
        guard let chosen, !whole else { return nil }
        switch item.sender {
        case .me(let lines): return lines.contains(chosen.line.id) ? model.me : nil
        case .other(let p): return p
        }
    }

    private var shot: StoneCardData {
        StoneCardData(block: item.block, faces: faces, school: item.school, sector: item.sector, score: model.score, line: whole ? nil : chosen, face: whole ? face : nil,
                      person: named && look != .classic ? person : nil)
    }

    var body: some View {
        let shot = shot
        SharePage(format: format, content: text(shot), onClose: onClose, options: { options }) {
            switch look {
            case .map: MapStoneCard(shot: shot, format: format)
            case .photo: PhotoStoneCard(shot: shot, format: format)
            case .classic: ClassicStoneCard(shot: shot, format: format)
            }
        }
        .task { await model.load(schoolId: item.block.schoolId, needsMe: item.sender.isMe) }
    }

    private var looks: [(ShareLook, String)] {
        let map = (ShareLook.map, L("fl_share_map")), classic = (ShareLook.classic, L("fl_share_classic"))
        return photos > 0 ? [map, (ShareLook.photo, L("fl_share_photo")), classic] : [map, classic]
    }

    @ViewBuilder private var options: some View {
        ShareChoices(options: looks, selected: look, icon: { $0.icon }) { look = $0 }
        ShareFormatChoices(format: $format)
        if chosen != nil {
            ShareChoices(options: [(false, L(item.block.discipline.uppercased() == "ROUTE" ? "fl_share_this_route" : "fl_share_this_boulder")), (true, L("fl_whole_stone"))], selected: whole) { whole = $0 }
        }
        if whole && photos > 1 {
            ShareChoices(options: photoOptions, selected: face) { face = $0 }
        }
        if person != nil && look != .classic {
            ShareChip(label: L(item.sender.isMe ? "fl_share_my_name" : "fd_share_their_name"), on: named, icon: named ? "checkmark" : "person") { named.toggle() }
        }
    }

    /// Todas, o una sola.
    private var photoOptions: [(Int?, String)] {
        var all: [(Int?, String)] = [(nil, L("fl_share_all_photos"))]
        for i in 0..<photos { all.append((i, L("fl_photo_number", i + 1))) }
        return all
    }

    /// El texto con el enlace que abre esa línea en la app (o la primera, si va la piedra entera).
    private func text(_ shot: StoneCardData) -> ShareText {
        let line = shot.line?.line
        let all = faces.flatMap(\.lines)
        let link = "\(ShareBase.url)/s/v/\(item.block.schoolId)/\(line?.id ?? all.first?.line.id ?? item.block.id)"
        let stone = stoneName(item.block.name)
        let parts: [String?] = [line == nil ? nil : stone, item.school, item.sector]
        let place = parts.compactMap { $0?.nilIfBlank }.joined(separator: " · ")
        var what = "\(stone) (\(lineCount(all.count, item.block.discipline)))"
        if let line { what = (line.name.nilIfBlank ?? L("fl_unnamed")) + (line.grade.map { " " + $0.uppercased() } ?? "") }
        return ShareText(text: L("fl_share_text", what, place, link), link: link)
    }
}
