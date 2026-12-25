import Shared
import SwiftUI

/// Compartir un perfil, el mío o el de otra persona: quién es, su mapa y sus números. Gemela de `ProfileSharePage.kt`.
struct ProfileSharePage: View {
    let person: ProfilePerson
    let journal: ProfileJournalState
    let rewards: UserRewards?
    @Environment(\.dismiss) private var dismiss
    @State private var format = ShareFormat.story

    var body: some View {
        // Con el diario a medias la imagen saldría sin mapa y con ceros.
        if !person.locked && (journal.loading || journal.failed) {
            FullPage(L("pf_share"), onClose: { dismiss() }) { PageNote(L(journal.failed ? "pf_action_failed" : "pf_loading")).padding(.top, 40) }
        } else {
            let link = "\(ShareBase.url)/s/u/\(person.handle)"
            let text = L(person.own ? "pf_share_text_own" : "pf_share_text_other", person.name, link)
            SharePage(format: format, content: ShareText(text: text, link: link), title: L("pf_share"), onClose: { dismiss() }, options: { ShareFormatChoices(format: $format) }) {
                ProfileShareCard(person: person, journal: journal, rewards: rewards, format: format)
            }
        }
    }
}

private struct ProfileShareCard: View {
    let person: ProfilePerson
    let journal: ProfileJournalState
    let rewards: UserRewards?
    let format: ShareFormat

    var body: some View {
        let story = format == .story
        let name = person.name.nilIfBlank ?? person.handle
        // El hueco del mapa entre el nombre y los números.
        ShareSchoolsMap(schools: person.locked ? [] : journal.climbed, height: format.height, top: story ? 304 : 200, bottom: story ? 436 : 300, circles: story)
        VStack(spacing: 6) {
            ShareFace(name: name, photo: person.photoUrl, size: story ? 72 : 60).padding(3).background(Color(hex: 0xC2410C), in: Circle()).padding(3)
            ShareWords(name, name.count > 16 ? 24 : 30, serif: true).minimumScaleFactor(0.6)
            ShareWords("@\(person.handle)", 13, opacity: 0.85)
            if let rewards, !rewards.titleHidden { title(rewards) }
        }
        .padding(.horizontal, 18).padding(.top, story ? 18 : 8).frame(width: ShareFormat.width)
        VStack(spacing: 18) {
            if !person.locked { numbers }
            ShareFooter(title: "Cumbre", detail: L("pf_climb_with_me"))
        }
        .padding(.horizontal, 18).padding(.bottom, 14).shareCorner(.bottom, format)
        ShareMapCredit().shareCorner(.bottomTrailing, format)
    }

    private func title(_ r: UserRewards) -> some View {
        let special = r.specialTitle?.nilIfBlank
        let shines = special != nil || r.titleLevel >= 50
        let gold = Color(hex: 0xF1C644)
        let border = special.flatMap { _ in colorFromHex(r.specialColor) } ?? (shines ? gold : .white.opacity(0.7))
        let name = special ?? rewardTitle(Int(r.titleLevel))
        return Text(shines ? "✦ \(name) ✦" : name).font(.system(size: 12.5, weight: .bold)).lineLimit(1).foregroundStyle(special == nil && shines ? gold : .white)
            .padding(.horizontal, 12).padding(.vertical, 5).background(Color(hex: 0x141412).opacity(0.4), in: Capsule()).overlay(Capsule().strokeBorder(border, lineWidth: 1))
    }

    private var numbers: some View {
        let s = journal.stats
        return HStack(alignment: .top, spacing: 26) {
            number(Int(s?.boulderCount ?? 0), L("pf_boulders"), s?.maxBoulderGrade)
            number(Int(s?.routeCount ?? 0), L("pf_routes"), s?.maxRouteGrade)
            number(journal.climbed.count, L("pf_schools"), nil)
        }
    }

    private func number(_ count: Int, _ label: String, _ best: String?) -> some View {
        VStack(spacing: 3) {
            ShareWords("\(count)", 30, serif: true)
            ShareWords(label.lowercased(), 12)
            if count > 0 { ShareGrade(grade: best, size: 11) }
        }
    }
}

/// El satélite, oscurecido para que se lea lo de encima, con sus escuelas dentro del hueco `top`–`bottom`.
private struct ShareSchoolsMap: View {
    let schools: [ClimbedSchool]
    let height: CGFloat
    let top: CGFloat
    let bottom: CGFloat
    let circles: Bool

    private struct Look { let lat: Double; let lon: Double; let zoom: Int; let side: Double }

    /// Lado de tesela más grande que se pinta, y el de un mapa normal: de ahí sale el zoom equivalente.
    private static let tile = 128.0
    private static let mapTile = 512.0
    private static let labelWidth: CGFloat = 180

    var body: some View {
        let middle = CGPoint(x: ShareFormat.width / 2, y: (top + bottom) / 2)
        let look = look
        ShareMap(lat: look.lat, lon: look.lon, width: ShareFormat.width, height: height, center: middle, zoom: look.zoom, side: look.side)
        LinearGradient(stops: [.init(color: dark(0.72), location: 0), .init(color: dark(0.25), location: 0.42), .init(color: dark(0.2), location: 0.62), .init(color: dark(0.88), location: 1)],
                       startPoint: .top, endPoint: .bottom)
        if circles && !schools.isEmpty {
            let c = Self.position(look.lat, look.lon, look.zoom)
            let bubbles = SchoolBubbles.shared.group(schools: schools, zoom: Double(look.zoom) + log2(look.side / Self.mapTile)) { ProfileMap.label($0) }
            ForEach(bubbles, id: \.main.id) { b in
                let p = Self.position(b.main.lat, b.main.lon, look.zoom)
                bubble(b, CGPoint(x: middle.x + look.side * (p.x - c.x), y: middle.y + look.side * (p.y - c.y)))
            }
        }
    }

    private func dark(_ opacity: Double) -> Color { Color(hex: 0x141412).opacity(opacity) }

    private static func position(_ lat: Double, _ lon: Double, _ zoom: Int) -> CGPoint {
        let p = MapTiles.shared.position(lat: lat, lon: lon, zoom: Int32(zoom))
        return CGPoint(x: p.first?.doubleValue ?? 0, y: p.second?.doubleValue ?? 0)
    }

    /// Sin escuelas, la península. Con ellas, el zoom más cercano en el que caben; las teselas se encogen lo justo para llenar el hueco.
    private var look: Look {
        guard let f = SchoolBubbles.shared.frame(schools: schools) else { return Look(lat: 40.4, lon: -3.7, zoom: 7, side: Self.tile) }
        let lat = (f.north + f.south) / 2, lon = (f.west + f.east) / 2
        for z in stride(from: 12, through: 2, by: -1) {
            let a = Self.position(f.north, f.west, z), b = Self.position(f.south, f.east, z)
            let side = min(250 / (b.x - a.x), (bottom - top) / (b.y - a.y))
            if side >= Self.tile / 2 { return Look(lat: lat, lon: lon, zoom: z, side: min(side, Self.tile)) }
        }
        return Look(lat: lat, lon: lon, zoom: 2, side: Self.tile)
    }

    @ViewBuilder private func bubble(_ b: SchoolBubble, _ at: CGPoint) -> some View {
        let size = CGFloat(b.size)
        Text("\(b.ascents)").font(.system(size: 12, weight: .bold)).foregroundStyle(Color(hex: 0x1C1C1A)).frame(width: size, height: size)
            .background(Circle().fill(.white).padding(3).background(Circle().fill(shareLineColor(b.maxGrade)))).position(at)
        if let (offset, align) = labelPlace(b.side, size / 2) {
            Text(ProfileMap.label(b.schools)).font(.system(size: 11, weight: .bold)).foregroundStyle(.white).lineLimit(1).shadow(color: .black, radius: 2)
                .frame(width: Self.labelWidth, alignment: align).position(x: at.x + offset.x, y: at.y + offset.y)
        }
    }

    private func labelPlace(_ side: BubbleLabelSide, _ r: CGFloat) -> (CGPoint, Alignment)? {
        let half = Self.labelWidth / 2
        switch side {
        case .none: return nil
        case .above: return (CGPoint(x: 0, y: -r - 9), .center)
        case .right: return (CGPoint(x: r + 3 + half, y: 0), .leading)
        case .left: return (CGPoint(x: -r - 3 - half, y: 0), .trailing)
        default: return (CGPoint(x: 0, y: r + 9), .center)
        }
    }
}
