import FirebaseAuth
import Shared
import SwiftUI

/// Los comentarios de una línea, los más votados primero, y el campo para escribir siempre a la vista. Gemela de `LineCommentsSheet.kt`.
struct LineCommentsSheet: View {
    let line: BlockLine
    let blockId: String
    let comments: [LineComment]
    @ObservedObject var store: LineCommentsStore
    @State private var draft = ""
    @State private var sending = false
    @State private var deleting: LineComment?
    @State private var reporting: LineComment?

    var body: some View {
        FloatingSheet(title: line.name.isEmpty ? L("fl_unnamed") : line.name) {
            if comments.isEmpty { SheetNote(L("fl_no_comments")).padding(.vertical, 12) }
            ForEach(comments, id: \.id) { c in row(c) }
        } footer: {
            field
        }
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
            AvatarCircle(url: nil, size: 34, uid: c.uid)
            VStack(alignment: .leading, spacing: 2) {
                (Text(c.author).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    + Text("  " + (c.createdAt.map(feedRelativeTime) ?? "")).font(.system(size: 12)).foregroundStyle(Cumbre.ink2))
                Text(c.text).font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
                HStack(spacing: 0) {
                    vote("▲", L("fl_useful"), Int(c.upvotesCount), on: c.myVote == 1) { Task { await store.vote(commentId: c.id, value: 1) } }
                    vote("▼", L("fl_not_useful"), Int(c.downvotesCount), on: c.myVote == -1) { Task { await store.vote(commentId: c.id, value: -1) } }
                }
                .offset(x: -8)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button { if mine { deleting = c } else { reporting = c } } label: {
                Image(systemName: mine ? "trash" : "flag").font(.system(size: 15)).foregroundStyle(Cumbre.ink2.opacity(0.7)).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L(mine ? "line_comments_section_v2_borrar" : "line_comments_section_v2_denunciar"))
        }
        .padding(.vertical, 8)
    }

    private func vote(_ arrow: String, _ label: String, _ count: Int, on: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text("\(arrow) \(count)").font(.system(size: 12.5, weight: on ? .bold : .medium)).foregroundStyle(on ? Cumbre.terra : Cumbre.ink2)
                .padding(.horizontal, 10).padding(.vertical, 8).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(label).accessibilityValue("\(count)")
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
