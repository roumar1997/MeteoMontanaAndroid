import Shared
import SwiftUI

/// Los comentarios de una publicación en una hoja, con el campo para escribir siempre a la vista. Gemela de `FeedComments.kt`.
struct FeedCommentsSheet: View {
    let post: FeedPost
    let onOpenUser: (String) -> Void
    let onCount: (Int32) -> Void
    @StateObject private var model: FeedCommentsModel
    @FocusState private var focused: Bool

    init(post: FeedPost, onOpenUser: @escaping (String) -> Void, onCount: @escaping (Int32) -> Void) {
        self.post = post; self.onOpenUser = onOpenUser; self.onCount = onCount
        _model = StateObject(wrappedValue: FeedCommentsModel(postId: post.id))
    }

    var body: some View {
        FloatingSheet(title: post.title) {
            FeedCommentList(model: model, focused: $focused, onOpenUser: onOpenUser, onCount: onCount)
        } footer: {
            FeedCommentField(model: model, focused: $focused)
        }
        .revealsNew(model.comments.map(\.id))
        .task { await model.load() }
    }
}

/// La lista, en hilos: cada respuesta va debajo de aquello a lo que contesta.
struct FeedCommentList: View {
    @ObservedObject var model: FeedCommentsModel
    var focused: FocusState<Bool>.Binding
    let onOpenUser: (String) -> Void
    let onCount: (Int32) -> Void
    @ObservedObject private var moderation = ModerationStore.shared
    @State private var reporting: FeedComment?
    @State private var deleting: FeedComment?

    var body: some View {
        let thread = FeedThreads.shared.order(list: model.comments.filter { !moderation.hiddenIds.contains("FEED_COMMENT:\($0.id)") })
        VStack(alignment: .leading, spacing: 0) {
            if model.loading && thread.isEmpty {
                ProgressView().frame(maxWidth: .infinity).padding(24)
            } else if model.failed {
                SheetNote(L("fd_comments_failed")).padding(.top, 12)
                ChoicePill(L("sb_retry"), false) { Task { await model.load() } }.padding(.bottom, 12)
            } else if thread.isEmpty {
                SheetNote(L("fd_no_comments")).padding(.vertical, 12)
            } else {
                ForEach(thread) { row($0).id($0.id) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onChange(of: model.total, initial: true) { _, total in if let total { onCount(Int32(total)) } }
        .sheet(item: $deleting) { c in
            ConfirmSheet(title: L("line_comment_delete_title"), text: c.text, confirm: L("line_comments_section_v2_borrar")) {
                Task { await model.delete(c) }
            }
        }
        .sheet(item: $reporting) { c in
            ReportSheet(title: L("feed_report_comment"), authorLabel: c.author?.shownName) { reason, alsoBlock, details in
                await moderation.report(targetType: "FEED_COMMENT", targetId: c.id, reason: reason, details: details,
                                        alsoBlockUid: alsoBlock ? (c.author?.uid ?? c.uid) : nil)
            }
        }
    }

    private func row(_ c: FeedComment) -> some View {
        let uid = c.author?.uid ?? c.uid
        let open = { if let uid { onOpenUser(uid) } }
        return HStack(alignment: .top, spacing: 10) {
            Button(action: open) { AvatarCircle(url: c.author?.photoUrl, size: 34, uid: uid, name: c.author?.shownName) }.buttonStyle(.plain)
            VStack(alignment: .leading, spacing: 2) {
                Button(action: open) {
                    (Text(c.author?.shownName ?? L("fd_someone")).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                        + Text("  " + feedRelativeTime(c.createdAt)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2))
                        .multilineTextAlignment(.leading)
                }
                .buttonStyle(.plain).disabled(uid == nil)
                MentionText(text: c.text, font: .system(size: 14.5), onOpenUser: onOpenUser).fixedSize(horizontal: false, vertical: true)
                HStack(spacing: 0) {
                    let tint = c.likedByMe ? Cumbre.terra : Cumbre.ink2
                    action(tint) { model.toggleLike(c) } label: {
                        Image(systemName: c.likedByMe ? "heart.fill" : "heart").font(.system(size: 14))
                        if c.likeCount > 0 { Text("\(c.likeCount)") }
                    }
                    .accessibilityLabel(L("feed_comment_like")).accessibilityValue("\(c.likeCount)")
                    action(Cumbre.ink2) { model.reply(to: c); focused.wrappedValue = true } label: { Text(L("fd_reply")) }
                }
                .offset(x: -8)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button { if c.mine { deleting = c } else { reporting = c } } label: {
                Image(systemName: c.mine ? "trash" : "flag").font(.system(size: 15)).foregroundStyle(Cumbre.ink2.opacity(0.7))
                    .frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L(c.mine ? "common_delete" : "feed_report"))
        }
        .padding(.leading, c.parentId != nil ? 34 : 0).padding(.vertical, 8)
    }

    private func action(_ tint: Color, _ action: @escaping () -> Void, @ViewBuilder label: () -> some View) -> some View {
        Button(action: action) {
            HStack(spacing: 4) { label() }.font(.system(size: 12.5, weight: .semibold)).foregroundStyle(tint)
                .padding(.horizontal, 8).frame(minHeight: 36).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Escribir un comentario. Si no se puede enviar, lo escrito se queda.
struct FeedCommentField: View {
    @ObservedObject var model: FeedCommentsModel
    var focused: FocusState<Bool>.Binding

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let target = model.replyTo {
                HStack {
                    Text(L("fd_replying_to", target.author?.shownName ?? L("fd_someone"))).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).padding(.leading, 4)
                    Spacer(minLength: 0)
                    Button { model.cancelReply() } label: {
                        Image(systemName: "xmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 36).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain).accessibilityLabel(L("fd_cancel_reply"))
                }
            }
            MentionSuggestionsView(text: $model.text)
            SheetField(text: $model.text, hint: L("fl_write_comment"), maxLines: 4, leading: { EmptyView() }, trailing: {
                Button { Task { _ = await model.send() } } label: {
                    Image(systemName: "paperplane.fill").font(.system(size: 18)).foregroundStyle(model.ready ? Cumbre.terra : Cumbre.ink2)
                        .frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain).disabled(!model.ready).accessibilityLabel(L("line_comments_section_v2_enviar"))
            })
            .focused(focused)
        }
    }
}
