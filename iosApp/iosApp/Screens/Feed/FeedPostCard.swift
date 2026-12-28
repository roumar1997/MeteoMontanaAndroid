import Shared
import SwiftUI

/// Lo que se puede hacer desde una publicación.
struct FeedPostEvents {
    let onOpenStone: (FeedPost) -> Void
    let onOpenUser: (String) -> Void
    let onLike: (FeedPost) -> Void
    let onAsk: (FeedAsk) -> Void
}

/// Una publicación: quién, la foto con sus líneas, qué es y qué se puede hacer. Gemela de `FeedPostCard.kt`.
struct FeedPostCard: View {
    let post: FeedPost
    let events: FeedPostEvents
    /// Con el texto entero (en su propia página).
    var full = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            author
            FeedPostPhoto(post: post) { events.onOpenStone(post) }
            HStack(alignment: .center, spacing: 0) {
                Button { events.onOpenStone(post) } label: { title }.buttonStyle(.plain).disabled(post.schoolId == nil)
                buttons
            }
            .padding(.leading, 13).padding(.trailing, 6).padding(.vertical, 6)
            if let caption = post.caption, !caption.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                MentionText(text: caption, onOpenUser: events.onOpenUser)
                    .lineLimit(full ? nil : 3).fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 16).padding(.bottom, 14)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .floatingCard()
    }

    private var author: some View {
        Button { events.onOpenUser(post.author.uid) } label: {
            HStack(spacing: 9) {
                AvatarCircle(url: post.author.photoUrl, size: 38, uid: post.author.uid, name: post.authorName)
                VStack(alignment: .leading, spacing: 1) {
                    HStack(spacing: 4) {
                        Text(post.authorName).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                        VerifiedCheck(uid: post.author.uid, size: 14)
                    }
                    Text(post.kindLabel).font(Cumbre.mono(10, .bold)).tracking(0.6).foregroundStyle(Cumbre.onSoftTerra)
                }
                Spacer(minLength: 0)
                Text(feedRelativeTime(post.createdAt)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
            }
            .padding(.horizontal, 12).padding(.vertical, 9).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var title: some View {
        VStack(alignment: .leading, spacing: 1) {
            FlowLayoutView(spacing: 6) {
                Text(post.title).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink)
                if post.lineName != nil { GradePill(grade: post.grade, small: true) }
            }
            if !post.place.isEmpty { Text(post.place).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
        }
        .multilineTextAlignment(.leading).padding(.vertical, 4)
        .frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
    }

    @ViewBuilder private var buttons: some View {
        button(post.likedByMe ? "heart.fill" : "heart", "feed_like", post.likeCount, tint: post.likedByMe ? Cumbre.terra : Cumbre.ink2) { events.onLike(post) }
            .accessibilityAddTraits(post.likedByMe ? .isSelected : [])
        button("bubble.right", "feed_comments_title", post.commentCount) { events.onAsk(.comments(post)) }
        if post.schoolId != nil && post.blockId != nil { button("square.and.arrow.up", "feed_share") { events.onAsk(.share(post)) } }
        if post.mine { button("trash", "feed_delete_post") { events.onAsk(.delete(post)) } } else { button("flag", "feed_report") { events.onAsk(.report(post)) } }
    }

    private func button(_ icon: String, _ label: String, _ count: Int64 = 0, tint: Color = Cumbre.ink2, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 17))
                if count > 0 { Text("\(count)").font(.system(size: 12, weight: .semibold)).fixedSize() }
            }
            .foregroundStyle(tint).padding(.horizontal, 6).frame(minWidth: 38, minHeight: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(L(label)).accessibilityValue(count > 0 ? "\(count)" : "")
    }
}

/// La foto a todo el ancho, con su altura. En un encadene se dibuja solo su línea; en una piedra o una vía nueva, todas las
/// de esa foto. Si quien publica puso una foto suya, va en la esquina (o en grande si la piedra no tiene).
struct FeedPostPhoto: View {
    let post: FeedPost
    let onOpenStone: () -> Void
    @State private var ratio: CGFloat = 0.75
    @State private var zoomed = false

    var body: some View {
        let own = post.photoUrl.flatMap { $0.isEmpty ? nil : $0 }
        Group {
            if let stone = post.photoPath, !stone.isEmpty {
                Button(action: onOpenStone) {
                    // Ni una foto altísima llena la pantalla ni una panorámica se queda en una raya. Las líneas van con la foto.
                    Color.clear.aspectRatio(min(max(ratio, 0.66), 2.2), contentMode: .fit)
                        .overlay { TopoFill(photo: stone, vias: post.drawnLines) { ratio = $0 }.aspectRatio(ratio, contentMode: .fill) }
                        .clipped().contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(post.title)
                .overlay(alignment: .bottomLeading) { if post.otherFacesLines > 0 { otherPhotos } }
                .overlay(alignment: .topTrailing) { if let own { corner(own) } }
            } else if let own {
                Button { zoomed = true } label: { RatioPhoto(path: own) }.buttonStyle(.plain).accessibilityLabel(L("feed_celebration_photo"))
            }
        }
        .fullScreenCover(isPresented: $zoomed) { if let own { FullScreenPhotoView(photoUrl: own) { zoomed = false } } }
    }

    private func corner(_ own: String) -> some View {
        let shape = RoundedRectangle(cornerRadius: 14, style: .continuous)
        return Button { zoomed = true } label: {
            PhotoFill(path: own, maxPixel: 400).frame(width: 88, height: 110).clipShape(shape).overlay(shape.strokeBorder(.white, lineWidth: 2))
        }
        .buttonStyle(.plain).padding(10).accessibilityLabel(L("feed_celebration_photo"))
    }

    /// Las líneas que hay en otras fotos no se pueden dibujar en esta: se dice cuántas son.
    private var otherPhotos: some View {
        Text(LP(post.isRoute ? "fd_other_routes" : "fd_other_boulders", Int(post.otherFacesLines)))
            .font(.system(size: 12, weight: .semibold)).foregroundStyle(.white)
            .padding(.horizontal, 10).padding(.vertical, 5).background(.black.opacity(0.62), in: Capsule())
            .padding(10).allowsHitTesting(false)
    }
}

/// Una foto a todo el ancho con su propia altura.
private struct RatioPhoto: View {
    let path: String
    @State private var image: UIImage?
    @State private var attempt = PhotoAttempt()
    var body: some View {
        Group {
            if let image { Image(uiImage: image).resizable().scaledToFit() } else {
                Cumbre.paper.aspectRatio(4 / 3, contentMode: .fit).overlay { if attempt.failed { PhotoRetry { attempt.again() } } }
            }
        }
        .frame(maxWidth: .infinity)
        .task(id: attempt.key(path)) {
            image = await ImageCache.image(path, maxPixel: ImageCache.displayMaxPixel)
            if image == nil { attempt.fail() }
        }
    }
}
