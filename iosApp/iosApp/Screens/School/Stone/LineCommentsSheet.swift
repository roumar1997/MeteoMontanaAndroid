import FirebaseAuth
import Shared
import SwiftUI

/// Los comentarios de una línea, los más votados primero, y el campo para escribir siempre a la vista. Gemela de `LineCommentsSheet.kt`.
struct LineCommentsSheet: View {
    let line: BlockLine
    let title: String
    let blockId: String
    let comments: [LineComment]
    @ObservedObject var store: LineCommentsStore
    @State private var draft = ""
    @State private var sending = false
    @State private var deleting: LineComment?
    @State private var reporting: LineComment?

    var body: some View {
        FloatingSheet(title: title) {
            if comments.isEmpty { SheetNote(L("fl_no_comments")).padding(.vertical, 12) }
            ForEach(comments, id: \.id) { c in row(c).id(c.id) }
        } footer: {
            field
        }
        .revealsNew(comments.map(\.id))
        .sheet(item: $deleting) { c in
            ConfirmSheet(title: L("line_comment_delete_title"), text: c.text, confirm: L("line_comments_section_v2_borrar")) { Task { await store.delete(commentId: c.id) } }
        }
        .sheet(item: $reporting) { c in
            ReportSheet(title: L("line_comments_section_v2_denunciar_comentario"), authorLabel: c.author) { reason, alsoBlock, details in
                await ModerationStore.shared.report(targetType: "COMMENT", targetId: c.id, reason: reason, details: details, alsoBlockUid: alsoBlock ? c.uid : nil)
            }
        }
    }

    private func row(_ c: LineComment) -> some View {
        let mine = c.uid != nil && c.uid == Auth.auth().currentUser?.uid
        return HStack(alignment: .top, spacing: 10) {
            AvatarCircle(url: nil, size: 34, uid: c.uid, name: c.author)
            VStack(alignment: .leading, spacing: 2) {
                (Text(c.author).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    + Text("  " + (c.createdAt.map(feedRelativeTime) ?? "")).font(.system(size: 12)).foregroundStyle(Cumbre.ink2))
                Text(c.text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
                like(c)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button { if mine { deleting = c } else { reporting = c } } label: {
                Image(systemName: mine ? "trash" : "flag").font(.system(size: 15)).foregroundStyle(Cumbre.ink2.opacity(0.7)).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L(mine ? "line_comments_section_v2_borrar" : "line_comments_section_v2_denunciar"))
        }
        .padding(.vertical, 8)
    }

    /// El mismo corazón que en los comentarios del feed.
    private func like(_ c: LineComment) -> some View {
        let on = c.myVote == 1
        return Button { Task { await store.vote(commentId: c.id, value: 1) } } label: {
            HStack(spacing: 4) {
                Image(systemName: on ? "heart.fill" : "heart").font(.system(size: 14))
                if c.upvotesCount > 0 { Text("\(c.upvotesCount)") }
            }
            .font(.system(size: 12.5, weight: .semibold)).foregroundStyle(on ? Cumbre.terra : Cumbre.ink2)
            .padding(.horizontal, 8).frame(minHeight: 36).contentShape(Rectangle())
        }
        .buttonStyle(.plain).offset(x: -8).accessibilityLabel(L("feed_comment_like")).accessibilityValue("\(c.upvotesCount)")
    }

    private var field: some View {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        let ready = !text.isEmpty && !sending
        return SheetField(text: $draft, hint: L("fl_write_comment"), maxLines: 4, leading: { EmptyView() }, trailing: {
            Button {
                sending = true
                Task {
                    // El texto solo se borra cuando ha llegado.
                    if await store.add(blockId: blockId, lineId: line.id, text: text) { draft = "" }
                    sending = false
                }
            } label: {
                Image(systemName: "paperplane.fill").font(.system(size: 18)).foregroundStyle(ready ? Cumbre.terra : Cumbre.ink2).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).disabled(!ready).accessibilityLabel(L("line_comments_section_v2_enviar"))
        })
    }
}

extension LineComment: Identifiable {}
