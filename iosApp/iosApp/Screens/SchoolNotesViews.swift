import Shared
import SwiftUI

extension Note: Identifiable {}

/// Notas de quien escala en una escuela: escribir la tuya, ordenarlas, darles «me gusta» y denunciarlas. Gemela de `NotesSection.kt`.
struct NotesSectionView: View {
    let notes: [Note]
    let publishing: Bool
    /// Devuelve si ha salido; si no, lo escrito se queda en la caja.
    let onPublish: (String, UIImage?) async -> Bool
    var onVote: (Note, Int) -> Void = { _, _ in }
    var schoolName: String?
    /// No se han podido pedir: «sin notas» sería mentira.
    var failed = false
    var onRetry: () -> Void = {}

    @State private var draft = ""
    @State private var image: UIImage?
    @State private var mostLikedFirst = true
    /// La que acabo de escribir sale la primera, para ver que se ha guardado, hasta que se cambie el orden.
    @State private var justWritten: String?
    @FocusState private var writing: Bool
    @State private var opened: Note?
    @State private var reporting: Note?
    // Las denunciadas por ti se ocultan al instante.
    @ObservedObject private var moderation = ModerationStore.shared
    private let me = AppDependencies.shared.authBridge.currentUid()

    private var ordered: [Note] {
        NoteOrdering.shared.byLikes(notes: notes.filter { !moderation.hiddenIds.contains("NOTE:\($0.id)") }, mostLikedFirst: mostLikedFirst, justWritten: justWritten)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            composer.guideTarget("detail_notes.write")
            if notes.count > 1 {
                Button { mostLikedFirst.toggle(); justWritten = nil } label: {
                    HStack(spacing: 6) {
                        Text(L(mostLikedFirst ? "notes_order_most_liked" : "notes_order_least_liked")).font(.system(size: 13, weight: .semibold))
                        Image(systemName: "arrow.up.arrow.down").font(.system(size: 12))
                    }
                    .foregroundStyle(Cumbre.ink).padding(.horizontal, 14).frame(minHeight: 36).background(Cumbre.cardBg, in: Capsule()).contentShape(Capsule())
                }
                .buttonStyle(.plain).guideTarget("detail_notes.order")
            }
            if notes.isEmpty && failed {
                VStack(spacing: 0) {
                    Text(L("notes_failed")).font(.system(size: 15)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center).padding(.vertical, 10)
                    FloatingTextButton(L("common_retry")) { onRetry() }
                }
                .frame(maxWidth: .infinity)
            } else if notes.isEmpty {
                Text(L("notes_section_v2_sin_notas_aun_se_el")).font(.system(size: 15)).foregroundStyle(Cumbre.ink2)
                    .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.vertical, 10)
            }
            ForEach(ordered, id: \.id) { n in
                NoteCard(note: n, onPhoto: { opened = n }, onVote: { onVote(n, $0) }, onReport: me == nil || me == n.uid ? nil : { reporting = n })
            }
        }
        .padding(.horizontal, Floating.side)
        .onChange(of: notes.map(\.id)) { before, now in
            if let id = JustAdded.shared.of(before: before, now: now), notes.contains(where: { $0.id == id && $0.uid == me }) { justWritten = id }
        }
        .fullScreenCover(item: $opened) { n in NotePhotoPage(note: n) }
        .sheet(item: $reporting) { n in
            ReportSheet(title: L("notes_section_v2_denunciar_nota"), authorLabel: n.author) { reason, alsoBlock, details in
                await moderation.report(targetType: "NOTE", targetId: n.id, reason: reason, details: details, alsoBlockUid: alsoBlock ? n.uid : nil)
            }
        }
    }

    /// El texto arriba y, abajo, la foto y «Guardar nota».
    private var composer: some View {
        VStack(alignment: .leading, spacing: 10) {
            TextField("", text: $draft, prompt: Text(schoolName.map { L("notes_write_hint", $0) } ?? L("notes_section_comparte_algo_util_orientacion")).foregroundStyle(Cumbre.ink2), axis: .vertical)
                .lineLimit(3...8).focused($writing).font(.system(size: 15)).foregroundStyle(Cumbre.ink)
            if let image {
                Color.clear.frame(height: 120).overlay { Image(uiImage: image).resizable().scaledToFill().allowsHitTesting(false) }.clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(alignment: .topTrailing) {
                        Button { self.image = nil } label: {
                            Image(systemName: "xmark").font(.system(size: 12, weight: .bold)).foregroundStyle(.white).frame(width: 28, height: 28).background(.black.opacity(0.6), in: Circle())
                        }
                        .buttonStyle(.plain).padding(6).accessibilityLabel(L("sguide_clear"))
                    }
            }
            HStack {
                FloatingHeaderIcon(icon: "camera", label: L("notes_add_photo")) { presentSystemPhotoPicker(context: "note") { image = $0 } }.frame(width: 40)
                Spacer()
                FloatingTextButton(L("fl_save_note"), enabled: !publishing && draft.nilIfBlank != nil) {
                    let text = draft.trimmingCharacters(in: .whitespacesAndNewlines), photo = image
                    Task { if await onPublish(text, photo) { draft = ""; image = nil; writing = false } }
                }
            }
        }
        .padding(14).floatingCard()
    }
}

/// Una nota con el aspecto de una publicación del feed: autor, texto, foto y «me gusta».
private struct NoteCard: View {
    let note: Note
    let onPhoto: () -> Void
    let onVote: (Int) -> Void
    /// nil si la nota es mía.
    let onReport: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                AvatarCircle(url: note.authorPhotoUrl, size: 36, uid: note.uid, name: note.author)
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 4) {
                        Text(note.author ?? L("notes_section_anonimo")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                        VerifiedCheck(uid: note.uid, size: 13)
                    }
                    Text((note.authorUsername.map { "@\($0) · " } ?? "") + feedRelativeTime(note.createdAt)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                }
                Spacer(minLength: 0)
                if let onReport {
                    Button(action: onReport) { Image(systemName: "flag").font(.system(size: 14)).foregroundStyle(Cumbre.ink3).frame(width: 40, height: 40).contentShape(Rectangle()) }
                        .buttonStyle(.plain).accessibilityLabel(L("notes_section_v2_denunciar"))
                }
            }
            Text(note.text).font(.system(size: 15)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
            if let photo = note.photoUrl?.nilIfBlank {
                Button(action: onPhoto) {
                    Color.clear.frame(height: 180).overlay { PhotoFill(path: photo, maxPixel: 900) }.clipShape(RoundedRectangle(cornerRadius: 12)).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L("notes_section_v2_foto_de_la_nota_tocar"))
            }
            like
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }

    /// «Me gusta» de una nota; tocarlo otra vez lo quita.
    private var like: some View {
        let liked = note.myVote == 1
        return Button { onVote(1) } label: {
            HStack(spacing: 6) {
                Image(systemName: liked ? "heart.fill" : "heart").font(.system(size: 20))
                if note.upvotesCount > 0 { Text("\(note.upvotesCount)").font(.system(size: 14, weight: .medium)) }
            }
            .foregroundStyle(liked ? Cumbre.terra : Cumbre.ink2).frame(minHeight: 40).padding(.trailing, 12).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(L("feed_like"))
    }
}

/// La foto de una nota a pantalla completa, con lo que dice debajo.
private struct NotePhotoPage: View {
    let note: Note
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if let url = note.photoUrl.flatMap(URL.init(string:)) {
                        CachedImage(url: url) { $0.resizable().scaledToFit() } placeholder: { Bone(height: 220).shimmer() }.frame(maxWidth: .infinity)
                    }
                    VStack(alignment: .leading, spacing: 6) {
                        Text(note.text).font(.system(size: 16)).foregroundStyle(.white)
                        Text(note.author ?? L("notes_section_anonimo")).font(.system(size: 14)).foregroundStyle(.white.opacity(0.7))
                    }
                    .padding(.horizontal, 16)
                }
                .frame(minHeight: geo.size.height)
            }
        }
        .background(Color.black.ignoresSafeArea())
        .overlay(alignment: .topTrailing) {
            Button { dismiss() } label: {
                Image(systemName: "xmark").font(.system(size: 16, weight: .semibold)).foregroundStyle(.white).frame(width: 44, height: 44).background(.black.opacity(0.5), in: Circle())
            }
            .buttonStyle(.plain).padding(12).accessibilityLabel(L("common_close"))
        }
    }
}
