import FirebaseAuth
import Shared
import SwiftUI

/// De qué línea son los vídeos (o de la piedra entera, si `line` es nil) y su foto para las portadas.
struct VideosOf {
    let line: BlockLine?
    let title: String
    let photo: String?
}

/// Los vídeos de una línea en portadas, con la altura para la que sirven, y el hueco para poner otro. Gemela de `LineVideosSheet.kt`.
struct LineVideosSheet: View {
    let of: VideosOf
    let links: [BetaLink]
    @ObservedObject var store: BetaLinksStore
    let onAdd: () -> Void
    @State private var height: String?
    @State private var deleting: BetaLink?
    @State private var reporting: BetaLink?
    @Environment(\.openURL) private var openURL

    var body: some View {
        let shown = links.filter { height == nil || $0.heightCategory == height }
        FloatingSheet(title: L("fl_videos_of", of.title)) {
            if links.isEmpty { SheetNote(L("fl_no_videos")) }
            if links.count > 1 {
                HStack(spacing: 6) {
                    ChoicePill(L("fl_all_videos"), height == nil) { height = nil }
                    ChoicePill("+1,70", height == "TALL") { height = "TALL" }
                    ChoicePill("−1,70", height == "SHORT") { height = "SHORT" }
                }
                .padding(.vertical, 8)
            }
            if !links.isEmpty, shown.isEmpty { SheetNote(L("fl_no_videos_height")) }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10, alignment: .top), count: 3), alignment: .leading, spacing: 12) {
                ForEach(shown, id: \.id) { tile($0) }
                addTile
            }
            .padding(.top, 8)
        }
        .sheet(item: $deleting) { l in
            ConfirmSheet(title: L("line_video_delete_title"), text: L("line_video_delete_note"), confirm: L("line_comments_section_v2_borrar")) { Task { await store.delete(linkId: l.id) } }
        }
        .sheet(item: $reporting) { l in
            ReportSheet(title: L("beta_report_title")) { reason, _, details in
                await ModerationStore.shared.report(targetType: "BETA_LINK", targetId: l.id, reason: reason, details: details)
            }
        }
    }

    private func tile(_ link: BetaLink) -> some View {
        let platform = VideoPlatform.companion.of(url: link.url)
        let mine = link.uid != nil && link.uid == Auth.auth().currentUser?.uid
        let author = link.authorName ?? ""
        return VStack(alignment: .leading, spacing: 0) {
            Button { if let url = URL(string: link.url) { openURL(url) } } label: {
                LineCover(of: of)
                    .overlay {
                        Image(systemName: "play.fill").font(.system(size: 17)).foregroundStyle(.white).frame(width: 38, height: 38).background(.black.opacity(0.55), in: Circle())
                    }
                    .overlay(alignment: .topLeading) { PlatformBadge(platform: platform, size: 24).padding(6) }
                    .overlay(alignment: .bottomTrailing) { HeightTag(category: link.heightCategory).padding(6) }
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous)).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L("fl_play_video"))
            HStack(spacing: 0) {
                Text(author.isEmpty ? platform.label : author).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Button { if mine { deleting = link } else { reporting = link } } label: {
                    Image(systemName: mine ? "trash" : "flag").font(.system(size: 13)).foregroundStyle(Cumbre.ink2).frame(width: 34, height: 36).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L(mine ? "common_delete" : "common_report"))
            }
        }
    }

    private var addTile: some View {
        Button(action: onAdd) {
            VStack(alignment: .leading, spacing: 0) {
                let shape = RoundedRectangle(cornerRadius: 14, style: .continuous)
                Cumbre.paper.aspectRatio(0.75, contentMode: .fit)
                    .overlay { Image(systemName: "plus").font(.system(size: 20, weight: .medium)).foregroundStyle(Cumbre.terra) }
                    .clipShape(shape).overlay(shape.strokeBorder(Cumbre.rule, style: StrokeStyle(lineWidth: 1.5, dash: [6, 5])))
                Text(L("fl_add_video")).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading).padding(.vertical, 8)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

extension BetaLink: Identifiable {}

/// La portada de un vídeo: la foto de la piedra recortada sobre su línea, en vertical.
struct LineCover: View {
    let of: VideosOf
    var body: some View {
        Color.clear.aspectRatio(0.75, contentMode: .fit)
            .overlay {
                GeometryReader { geo in
                    LineThumb(photoUrl: of.photo, linePath: of.line?.linePath, grade: of.line?.grade, side: geo.size.height)
                        .frame(width: geo.size.width, height: geo.size.height)
                }
            }
            .background(Cumbre.paper).clipped()
    }
}

extension VideoPlatform {
    var label: String { self == .instagram ? "Instagram" : self == .youtube ? "YouTube" : L("fl_video") }
}

struct PlatformBadge: View {
    let platform: VideoPlatform
    var size: CGFloat = 38
    var body: some View {
        let fill: AnyShapeStyle = platform == .instagram
            ? AnyShapeStyle(LinearGradient(colors: [Color(hex: 0x7B3FC4), Color(hex: 0xD92E7F), Color(hex: 0xF9A13C)], startPoint: .topLeading, endPoint: .bottomTrailing))
            : AnyShapeStyle(platform == .youtube ? Color(hex: 0xE02020) : Color(hex: 0x5A574F))
        Image(systemName: platform == .instagram ? "camera" : platform == .youtube ? "play.fill" : "link")
            .font(.system(size: size * 0.46, weight: .medium)).foregroundStyle(.white).frame(width: size, height: size)
            .background(fill, in: RoundedRectangle(cornerRadius: size * 0.29, style: .continuous)).accessibilityLabel(platform.label)
    }
}

/// Los colores de la altura: amarillo para los de más de 1,70 y turquesa para los de menos.
enum HeightColors {
    static let tall = Color(hex: 0xFFD23F)
    static let short = Color(hex: 0x4FE0D2)
}

/// Para quién sirve un vídeo; nada si sirve a todos.
struct HeightTag: View {
    let category: String?
    var body: some View {
        if category == "TALL" { tag("↑ +1,70", HeightColors.tall) } else if category == "SHORT" { tag("↓ −1,70", HeightColors.short) }
    }
    private func tag(_ text: String, _ color: Color) -> some View {
        Text(text).font(.system(size: 11, weight: .bold)).foregroundStyle(Color(hex: 0x1C1C1A)).lineLimit(1)
            .padding(.horizontal, 8).padding(.vertical, 4).background(color, in: Capsule())
    }
}
