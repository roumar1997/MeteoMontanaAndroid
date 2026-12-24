import Shared
import SwiftUI

/// Votar el grado: lo que ha votado la gente, tu altura (una sola vez) y la rejilla. Dudar entre dos = tocar también el de al lado.
struct GradeVoteSheet: View {
    let line: BlockLine
    let canVote: Bool
    @ObservedObject var store: CommunityVoteStore
    @Environment(\.dismiss) private var dismiss
    /// Lo elegido sin guardar; nil = aún no he tocado nada y manda mi voto.
    @State private var draft: String?
    @State private var askHeight = false
    @State private var saving = false

    private var summary: GradeSummary? { store.grade.flatMap { $0.lineId == line.id ? $0 : nil } }
    private var picked: String? { draft ?? summary?.myVote }

    var body: some View {
        let enabled = canVote && store.myHeight != nil
        FloatingSheet(title: L("fl_which_grade")) {
            SheetNote(L(canVote ? "fl_grade_vote_note" : "fl_grade_vote_locked", line.name.isEmpty ? L("fl_unnamed") : line.name,
                        (summary?.displayedGrade ?? line.grade)?.uppercased() ?? "?"))
            if let summary { VotesSoFar(summary: summary) }
            if canVote {
                height
                GradeGrid(picked: picked, enabled: enabled) { draft = GradeVotes.shared.next(tapped: $0, current: picked) }
            }
        } footer: {
            if canVote {
                VStack(spacing: 4) {
                    WideButton(picked.map { L("fl_vote_this", $0.uppercased()) } ?? L("fl_pick_grade"), enabled: enabled && !saving && picked != nil && picked != summary?.myVote, action: vote)
                    if summary?.myVote != nil {
                        textButton(L("fl_remove_vote")) { Task { await store.removeGrade(lineId: line.id); draft = nil } }
                    }
                }
            }
        }
    }

    @ViewBuilder private var height: some View {
        if let mine = store.myHeight, !askHeight {
            HStack(spacing: 0) {
                SheetNote(L("height_yours", heightLabel(mine))).padding(.top, 6)
                textButton(L("height_change")) { askHeight = true }
            }
        } else {
            HeightPromptCard(selected: store.myHeight) { g in
                askHeight = false
                Task { await store.setMyHeight(g) }
            }
            .padding(.vertical, 8)
        }
    }

    private func textButton(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.terra).padding(12).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func vote() {
        guard let picked else { return }
        saving = true
        Task {
            let ok = await store.voteGrade(lineId: line.id, grade: picked)
            saving = false
            if ok { dismiss() }
        }
    }
}

/// Los votos que hay, por altura si se sabe, y el grado de quien lo equipó si no coincide.
private struct VotesSoFar: View {
    let summary: GradeSummary
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if summary.heightSplit != nil { SheetNote(L("grade_split_note")) }
            if HeightVoteGroups.hasHeightData(summary) {
                HeightVoteGroups(summary: summary)
            } else if !summary.votes.isEmpty {
                VoteBars(votes: summary.votes.mapValues { $0.intValue }, highlight: summary.displayedGrade, myVote: summary.myVote, gradeColored: true)
            }
            if let setter = summary.setterGrade, setter != summary.displayedGrade { SheetNote(L("fl_setter_grade", setter.uppercased())) }
        }
        .padding(.vertical, 6)
    }
}

/// Todos los grados con su color; el elegido (o los dos) queda encendido y el resto se apaga.
struct GradeGrid: View {
    let picked: String?
    let enabled: Bool
    let onPick: (String) -> Void

    var body: some View {
        let mine = GradeVotes.shared.parts(grade: picked)
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: GradeVotes.shared.SUFFIXES.count), spacing: 6) {
            ForEach(GradeVotes.shared.ALL, id: \.self) { g in cell(g, on: mine.contains(g), others: !mine.isEmpty) }
        }
        .padding(.top, 6).opacity(enabled ? 1 : 0.38).disabled(!enabled)
    }

    private func cell(_ g: String, on: Bool, others: Bool) -> some View {
        let easy = GradeColor.style(g).dark
        let shape = RoundedRectangle(cornerRadius: 12, style: .continuous)
        return Button { onPick(g) } label: {
            Text(g.uppercased()).font(.system(size: 13, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                .foregroundStyle(easy ? Color(hex: 0x1C1C1A) : .white)
                .frame(maxWidth: .infinity, minHeight: 40)
                .background(easy ? GradePill.easy : GradeColor.chip(g), in: shape)
                .overlay(shape.strokeBorder(on ? Cumbre.ink : Cumbre.rule, lineWidth: on ? 2.5 : 1)).contentShape(shape)
        }
        .buttonStyle(.plain).opacity(on || !others ? 1 : 0.45).accessibilityAddTraits(on ? .isSelected : [])
    }
}
