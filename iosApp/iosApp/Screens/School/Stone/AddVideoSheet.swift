import Shared
import SwiftUI
import UIKit

/// Poner un vídeo: el enlace, a quién le sirve y de quién es.
struct AddVideoSheet: View {
    let of: VideosOf
    let blockId: String
    @ObservedObject var store: BetaLinksStore
    let onAdded: () -> Void
    @State private var url = ""
    @State private var height: String?
    @State private var author = ""
    @State private var sending = false

    private var link: String { url.trimmingCharacters(in: .whitespacesAndNewlines) }
    private var valid: Bool { VideoPlatform.companion.isLink(url: url) }

    var body: some View {
        FloatingSheet(title: L("fl_add_video")) {
            Group { if valid { chosen } else { paste } }
                .frame(maxWidth: .infinity).padding(14).background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 18, style: .continuous)).padding(.top, 8)
            Text(L("fl_video_for_whom")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).padding(.top, 14).padding(.bottom, 8)
            HStack(spacing: 8) {
                heightCard(L("fl_for_everyone"), [18, 24], nil, Cumbre.ink, Cumbre.bg)
                heightCard(L("fl_height_tall"), [30], "TALL", HeightColors.tall, Color(hex: 0x1C1C1A))
                heightCard(L("fl_height_short_people"), [20], "SHORT", HeightColors.short, Color(hex: 0x1C1C1A))
            }
            .fixedSize(horizontal: false, vertical: true)
            SheetField(text: $author, hint: L("fl_video_author"), leading: { Image(systemName: "at").font(.system(size: 16)).foregroundStyle(Cumbre.ink2) }, trailing: { EmptyView() })
                .textInputAutocapitalization(.never).autocorrectionDisabled().padding(.vertical, 12)
        } footer: {
            WideButton(L("fl_add_video_button"), enabled: valid && !sending, action: add)
        }
    }

    private func add() {
        sending = true
        var who = author.trimmingCharacters(in: .whitespaces)
        if who.hasPrefix("@") { who.removeFirst() }
        Task {
            let ok = await store.add(blockId: blockId, lineId: of.line?.id, url: link, heightCategory: height, authorName: who.isEmpty ? nil : "@\(who)")
            sending = false
            if ok { onAdded() }
        }
    }

    /// En cuanto el enlace vale, se enseña qué se va a poner.
    private var chosen: some View {
        let platform = VideoPlatform.companion.of(url: url)
        let bare = link.replacingOccurrences(of: "^https?://(www\\.)?", with: "", options: [.regularExpression, .caseInsensitive])
        return HStack(spacing: 12) {
            LineCover(of: of).frame(width: 78, height: 104).overlay(alignment: .topLeading) { PlatformBadge(platform: platform, size: 24).padding(6) }
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                Text(platform.label).font(Cumbre.serif(19, .bold)).foregroundStyle(Cumbre.ink)
                Text(bare).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).lineLimit(2)
                Button { url = "" } label: {
                    Text(L("fl_change_link")).font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.terra).padding(.vertical, 8).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var paste: some View {
        VStack(spacing: 10) {
            HStack(spacing: 9) { PlatformBadge(platform: .instagram); PlatformBadge(platform: .youtube) }
            Text(L("fl_paste_link")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.center)
            SheetField(text: $url, hint: "https://", onCard: true, leading: { EmptyView() }, trailing: {
                Button { if let text = UIPasteboard.general.string { url = text } } label: {
                    Text(L("fl_paste")).font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.terra).padding(.horizontal, 12).padding(.vertical, 10).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            })
            .textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.URL)
            if !link.isEmpty { Text(L("fl_link_wrong")).font(.system(size: 13)).foregroundStyle(Cumbre.bad).multilineTextAlignment(.center) }
        }
    }

    private func heightCard(_ label: String, _ people: [CGFloat], _ value: String?, _ fill: Color, _ ink: Color) -> some View {
        let on = height == value
        return Button { height = value } label: {
            VStack(spacing: 2) {
                HStack(alignment: .bottom, spacing: 0) {
                    ForEach(people, id: \.self) { size in Image(systemName: "figure.stand").font(.system(size: size)) }
                }
                .foregroundStyle(on ? ink : Cumbre.ink2).frame(height: 42, alignment: .bottom)
                Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(on ? ink : Cumbre.ink).multilineTextAlignment(.center)
            }
            .padding(.horizontal, 4).padding(.vertical, 9).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(on ? fill : Cumbre.paper, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}
