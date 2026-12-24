import Shared
import SwiftUI

/// «Hecho»: cuándo, cómo salió, qué grado le das y si se comparte. También sirve para corregir lo apuntado.
/// Cerrarla no apunta nada. Gemela de `AscentPage.kt`.
struct AscentPage: View {
    let ascent: PendingAscent
    @ObservedObject var flow: AscentFlow
    @StateObject private var votes = CommunityVoteStore()
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @ObservedObject private var photos = CapturedPhotoStore.shared
    @State private var day: Date
    @State private var style: StyleAttempts
    @State private var vote: String?
    @State private var previousVote: String?
    @State private var voteTouched = false
    @State private var share: Bool
    @State private var caption = ""
    @State private var askHeight = false
    @State private var saving = false
    @State private var removing = false
    @Environment(\.dismiss) private var dismiss

    init(ascent: PendingAscent, flow: AscentFlow) {
        self.ascent = ascent
        self.flow = flow
        _day = State(initialValue: ascent.entry.flatMap { IsoDay.date($0.date) } ?? Date())
        _style = State(initialValue: ascent.entry?.styleAttempts() ?? StyleAttempts(flash: false, attempts: nil, onsight: false))
        // Al corregir no se vuelve a compartir si no se pide.
        _share = State(initialValue: ascent.entry == nil && FeedSharePref.enabled)
    }

    private var editing: Bool { ascent.entry != nil }
    private var canPublish: Bool { flags.isEnabled(FeatureKey.shared.FEED_PUBLISH) }
    private var publishes: Bool { share && canPublish }
    /// Un voto de grado cuenta por alturas: sin saberla no se puede mandar.
    private var needsHeight: Bool { vote != nil && vote != previousVote && votes.myHeight == nil }

    var body: some View {
        FullPage(title: L(editing ? "fl_ascent_edit" : "fl_done"), onClose: { dismiss() }) {
            GuideHelpButton(topicKey: "ascent", plain: true).font(.system(size: 19)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 44)
        } content: {
            AscentLineCard(ascent: ascent)
            VStack(alignment: .leading, spacing: 14) {
                AscentWhen(day: $day)
                AscentHow(value: $style)
                AscentGrades(grade: ascent.ref.grade, vote: vote) { g in
                    voteTouched = true
                    vote = GradeVotes.shared.nextOptional(tapped: g, current: vote)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard()
            if askHeight || needsHeight { heightCard }
            AscentFeedCard(photo: photos.image(for: ascent.id), share: $share, caption: $caption, canPublish: canPublish,
                           offMessage: flags.message(FeatureKey.shared.FEED_PUBLISH), photoKey: ascent.id)
            if editing {
                Button { removing = true } label: {
                    Text(L("fl_ascent_remove")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.bad)
                        .padding(.vertical, 12).padding(.horizontal, 20).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        } footer: {
            WideButton(L(publishes ? "fl_ascent_save_share" : "fl_ascent_save"), enabled: !needsHeight && !saving, action: save)
        }
        .guideHost("ascent")
        .interactiveDismissDisabled(saving)
        .task { await load() }
        .onChange(of: photos.image(for: ascent.id)) { old, new in
            // Una foto solo se guarda en el feed: ponerla es querer compartir.
            if old == nil, new != nil, canPublish { share = true }
        }
        .sheet(isPresented: $removing) {
            UnmarkSheet {
                flow.unmark(ascent.ref)
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { dismiss() }
            }
        }
    }

    private func load() async {
        await votes.loadMyHeight()
        askHeight = votes.myHeight == nil
        guard !ascent.ref.lineId.isEmpty else { return }
        await votes.loadGrade(lineId: ascent.ref.lineId)
        previousVote = votes.grade?.myVote
        if !voteTouched { vote = previousVote }
    }

    private var heightCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            AscentTitle(text: L("fl_your_height"))
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("fl_height_tall"), votes.myHeight == .tall) { tell(.tall) }
                ChoicePill(L("fl_height_short_people"), votes.myHeight == .short) { tell(.short) }
                ChoicePill(L("fl_height_none"), votes.myHeight == .unspecified) { tell(.unspecified) }
            }
            MutedText(L(needsHeight ? "fl_height_needed" : "fl_height_why"), lines: 4)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).floatingCard()
    }

    private func tell(_ height: HeightGroup) { Task { await votes.setMyHeight(height) } }

    private func save() {
        guard !saving else { return }
        saving = true
        hideKeyboard()
        let text = caption.trimmingCharacters(in: .whitespacesAndNewlines)
        let choice = AscentChoice(day: IsoDay.text(day), style: style, vote: vote, previousVote: previousVote, publish: publishes,
                                  caption: publishes && !text.isEmpty ? text : nil, photo: publishes ? photos.image(for: ascent.id) : nil)
        Task {
            let ok = await flow.save(ascent, choice)
            saving = false
            guard ok else { ErrorPresenter.shared.show(L("fl_ascent_save_failed")); return }
            if !editing, canPublish { FeedSharePref.enabled = share }
            CapturedPhotoStore.forget()
            dismiss()
        }
    }
}

/// Qué línea es.
private struct AscentLineCard: View {
    let ascent: PendingAscent
    var body: some View {
        HStack(spacing: 12) {
            LineThumb(photoUrl: ascent.photo, linePath: ascent.linePath, grade: ascent.ref.grade, side: 56)
            VStack(alignment: .leading, spacing: 2) {
                Text(ascent.lineName ?? L("fl_unnamed")).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                MutedText([ascent.ref.schoolName, ascent.stoneName].compactMap { $0 }.joined(separator: " · "), lines: 2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            SplitGradePill(grade: ascent.ref.grade, lineId: ascent.ref.lineId)
        }
        .padding(.horizontal, 14).padding(.vertical, 12).floatingCard()
    }
}
