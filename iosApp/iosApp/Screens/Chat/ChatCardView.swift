import SwiftUI
import Shared

/// Las tarjetas de lo que se ha mandado en un chat: cada una se busca una vez, cuando su mensaje aparece.
@MainActor
final class ChatCardsModel: ObservableObject {
    enum State {
        case found(ChatCard)
        /// Ya no existe o no se ha podido cargar: se enseña su texto.
        case missing
    }

    @Published private(set) var cards: [String: State] = [:]
    private var asked = Set<String>()

    static func key(_ link: ChatLink) -> String { link.url(base: ShareBase.url) }

    /// Por su cuenta y no atada a la burbuja: la de un mensaje recién enviado se cambia por la definitiva, y al cancelarse con
    /// ella salía «Abrir enlace» en todo lo que se mandaba.
    func want(_ link: ChatLink) {
        let key = Self.key(link)
        guard asked.insert(key).inserted else { return }
        Task { [weak self] in
            var found = false
            for await card in AppDependencies.shared.container.resolveChatCard.watch(link: link) {
                guard let self else { return }
                found = card != nil
                self.cards[key] = card.map { .found($0) } ?? .missing
            }
            if !found { self?.asked.remove(key) } // Pudo fallar por la red: se vuelve a probar la próxima vez que se vea.
        }
    }
}

enum ChatArt {
    static let gym = LinearGradient(colors: [Color(hex: 0xC2410C), Color(hex: 0x7A2A0A)], startPoint: .topLeading, endPoint: .bottomTrailing)
    static let board = LinearGradient(colors: [Color(hex: 0x2A2F4A), Color(hex: 0x14162A)], startPoint: .topLeading, endPoint: .bottomTrailing)
    static let ground = LinearGradient(colors: [Color(hex: 0x5B5140), Color(hex: 0x3B352A)], startPoint: .top, endPoint: .bottom)
    /// Para que el texto blanco se lea encima de una foto.
    static let shade = LinearGradient(colors: [Color(hex: 0x12110E).opacity(0.15), Color(hex: 0x12110E).opacity(0.75)], startPoint: .top, endPoint: .bottom)
}

/// Lo que alguien ha mandado al chat, como tarjeta. Tocarla lo abre. `ink` es el color del texto de su burbuja; `caption`, su
/// pie. Gemela de `ChatCardView.kt`.
struct ChatCardView: View {
    let link: ChatLink
    let caption: String?
    @ObservedObject var cards: ChatCardsModel
    let ink: Color
    let onOpen: () -> Void

    private static let width: CGFloat = 210
    private static let photoHeight: CGFloat = 130

    var body: some View {
        Group {
            switch cards.cards[ChatCardsModel.key(link)] {
            case nil: RoundedRectangle(cornerRadius: 12).fill(ink.opacity(0.09)).frame(width: Self.width, height: Self.photoHeight).shimmer()
            case .missing: fallback
            case .found(let card): found(card)
            }
        }
        .onAppear { cards.want(link) }
    }

    @ViewBuilder private func found(_ card: ChatCard) -> some View {
        switch onEnum(of: card) {
        case .line(let c):
            panel(Self.photoHeight, tappable: true) {
                if let photo = c.photo?.nilIfBlank { ChatTopo(photo: photo, line: c.line, number: Int(c.number), size: CGSize(width: Self.width, height: Self.photoHeight)) } else { icon("mountain.2") }
            } text: {
                title(c.line.displayName) { SplitGradePill(grade: c.line.grade, lineId: c.line.id) }
                small([c.school, c.sector ?? ""].filter { !$0.isEmpty }.joined(separator: " · "))
            }
        case .school(let c):
            panel(Self.photoHeight, tappable: true) { AerialPhoto(lat: c.lat, lon: c.lon) } text: {
                title(c.name) { if let s = c.score { ScoreTag(score: s.intValue) } }
                small(L(c.dryRock.map { $0.boolValue ? "chat_today_dry" : "chat_today_wet" } ?? "chat_card_school"))
            }
        case .meetup(let c):
            let m = c.meetup
            panel(84, tappable: true) {
                if !m.isGymMeetup, let lat = m.schoolLat, let lon = m.schoolLon { AerialPhoto(lat: lat.doubleValue, lon: lon.doubleValue) } else { ChatArt.gym }
                icon("person.2")
            } text: {
                title(m.name) { EmptyView() }
                small(([m.placeName ?? m.schoolName].compactMap { $0 } + m.days.prefix(2).map { MeetupDays.label($0) }).joined(separator: " · "))
            }
        case .board(let c):
            panel(84, tappable: false) {
                ChatArt.board
                Image(systemName: "square.grid.2x2").font(.system(size: 48)).foregroundStyle(.white.opacity(0.35)).frame(maxWidth: .infinity, alignment: .trailing).padding(.trailing, 12)
                Text([ChatCaptions.shared.boardName(wire: c.board), c.angle.map { "\($0.intValue)°" }].compactMap { $0 }.joined(separator: " · "))
                    .font(.system(size: 15, weight: .bold)).foregroundStyle(.white).lineLimit(1)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading).padding(.leading, 12).padding(.bottom, 10)
            } text: {
                title(c.name) { GradePill(grade: c.grade) }
                small(L("chat_card_board"))
            }
        }
    }

    private func panel<Cover: View, Texts: View>(_ height: CGFloat, tappable: Bool, @ViewBuilder cover: () -> Cover, @ViewBuilder text: () -> Texts) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            ZStack { Color(hex: 0x26241D); cover() }.frame(width: Self.width, height: height).clipShape(RoundedRectangle(cornerRadius: 12))
            text()
        }
        .frame(width: Self.width, alignment: .leading).padding(.top, 3).contentShape(Rectangle())
        .highPriorityGesture(TapGesture().onEnded { onOpen() }, including: tappable ? .all : .none)
        .accessibilityAction { if tappable { onOpen() } }
    }

    private func title<T: View>(_ text: String, @ViewBuilder trailing: () -> T) -> some View {
        HStack(spacing: 6) {
            Text(text).font(.system(size: 14.5, weight: .bold)).foregroundStyle(ink).lineLimit(2)
            trailing()
        }
        .padding(.top, 4)
    }

    @ViewBuilder private func small(_ text: String) -> some View {
        if !text.isEmpty { Text(text).font(.system(size: 12)).foregroundStyle(ink.opacity(0.75)).lineLimit(2) }
    }

    private func icon(_ name: String) -> some View { Image(systemName: name).font(.system(size: 30)).foregroundStyle(.white.opacity(0.85)) }

    private var fallback: some View {
        Button(action: onOpen) {
            HStack(spacing: 8) {
                Image(systemName: "link").font(.system(size: 17))
                Text(caption ?? L("chat_card_open_link")).font(.system(size: 14, weight: .semibold)).multilineTextAlignment(.leading)
            }
            .foregroundStyle(ink).padding(.vertical, 6).frame(width: Self.width, alignment: .leading).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// La foto llena la tarjeta con la línea a la vista.
private struct ChatTopo: View {
    let photo: String
    let line: BlockLine
    let number: Int
    let size: CGSize
    @State private var ratio: CGFloat = 1

    var body: some View {
        let points = TopoParse.points(line.linePath)
        let width = max(size.width, size.height * ratio)
        let height = width / max(ratio, 0.1)
        let mid = middle(points)
        TopoFill(photo: photo, vias: [TopoVia(number: number, grade: line.grade, startType: line.startType, points: points)]) { ratio = $0 }
            .frame(width: width, height: height)
            .offset(x: shift(mid.x, width, size.width), y: shift(mid.y, height, size.height))
            .frame(width: size.width, height: size.height).clipped().allowsHitTesting(false)
    }

    private func middle(_ points: [CGPoint]) -> CGPoint {
        guard let x0 = points.map(\.x).min(), let x1 = points.map(\.x).max(), let y0 = points.map(\.y).min(), let y1 = points.map(\.y).max() else { return CGPoint(x: 0.5, y: 0.5) }
        return CGPoint(x: (x0 + x1) / 2, y: (y0 + y1) / 2)
    }

    /// Lleva el centro de la línea al centro del hueco, sin enseñar los bordes.
    private func shift(_ mid: CGFloat, _ full: CGFloat, _ room: CGFloat) -> CGFloat {
        let limit = max(0, (full - room) / 2)
        return min(limit, max(-limit, (0.5 - mid) * full))
    }
}

struct ScoreTag: View {
    let score: Int
    var body: some View {
        Text("\(score)").font(.system(size: 13, weight: .bold)).foregroundStyle(.white).lineLimit(1)
            .padding(.horizontal, 8).padding(.vertical, 2).background(Cumbre.score(score), in: RoundedRectangle(cornerRadius: 8))
    }
}
