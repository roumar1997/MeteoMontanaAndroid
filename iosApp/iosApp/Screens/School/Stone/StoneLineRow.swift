import Shared
import SwiftUI

/// La nota de una línea: la media y la mía (0 = no la he puesto).
struct LineStars: Equatable {
    let average: Double?
    let mine: Int
}

/// Lo que se sabe de una línea además de lo que es: si la has hecho, sus estrellas, vídeos, comentarios y votos.
struct LineMarks {
    let done: Bool
    let ascent: JournalSession?
    let project: Bool
    let stars: LineStars
    let videos: Int
    let comments: Int
    let badge: GradeBadge?
}

struct LineActions {
    let onSelect: () -> Void
    let onVote: () -> Void
    let onTick: () -> Void
    let onRate: (Int) -> Void
    let onVideos: () -> Void
    let onComments: () -> Void
    let onProject: () -> Void
    let onShare: () -> Void
}

/// Una línea de la ficha: número, nombre, grado que se vota, el ✓ y, debajo, estrellas y herramientas. Gemela de `StoneLineRow.kt`.
struct StoneLineRow: View {
    let item: StoneLine
    let marks: LineMarks
    let selected: Bool
    let dimmed: Bool
    /// La primera lleva las paradas de la guía de la pantalla.
    let guided: Bool
    let actions: LineActions

    var body: some View {
        let line = item.line
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 9) {
                Button(action: actions.onSelect) {
                    HStack(spacing: 10) {
                        LineNumber(number: item.number, grade: line.grade)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(line.name.isEmpty ? L("fl_unnamed") : line.name).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            facts
                        }
                        .multilineTextAlignment(.leading)
                        Spacer(minLength: 0)
                    }
                    .padding(.vertical, 3).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
                HStack(spacing: 9) {
                    gradeToVote
                    TickCircle(done: marks.done, action: actions.onTick)
                }
                .guideTarget("detail_stone.done", when: guided)
            }
            if let text = line.lineDescription, !text.trimmingCharacters(in: .whitespaces).isEmpty {
                Text(text).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true).padding(.leading, 34).padding(.top, 4)
            }
            tools.guideTarget("detail_stone.tools", when: guided)
        }
        .padding(.horizontal, 14).padding(.top, 9).padding(.bottom, 3)
        .opacity(dimmed ? 0.35 : 1)
        .overlay(alignment: .leading) {
            if selected {
                UnevenRoundedRectangle(bottomTrailingRadius: 4, topTrailingRadius: 4).fill(Cumbre.terra).frame(width: 4).padding(.vertical, 9).allowsHitTesting(false)
            }
        }
    }

    /// Variante y salida; si está hecha, lo dice en verde.
    @ViewBuilder private var facts: some View {
        let variant = item.line.variant?.trimmingCharacters(in: .whitespaces)
        let facts = [variant?.isEmpty == false ? variant : nil, startTypeLabel(item.line.startType)].compactMap { $0 }
        if marks.done {
            Text(([ascentSummary(marks.ascent)] + facts).joined(separator: " · ")).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ok)
        } else if !facts.isEmpty {
            Text(facts.joined(separator: " · ")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
        }
    }

    /// El grado; tocarlo es votarlo.
    private var gradeToVote: some View {
        let votes = marks.badge?.count ?? 0
        let grade = item.line.grade ?? ""
        return Button(action: actions.onVote) {
            VStack(spacing: 2) {
                if let split = marks.badge?.split {
                    HStack(spacing: 2) { GradePill(grade: split.tall, small: true); GradePill(grade: split.short, small: true) }
                } else {
                    GradePill(grade: grade.isEmpty ? "?" : grade)
                }
                Text(marks.badge?.mine != nil ? L("fl_voted") : votes > 0 ? LP("fl_votes", votes) : L("fl_vote"))
                    .font(.system(size: 10.5)).foregroundStyle(Cumbre.ink2).lineLimit(1).fixedSize()
            }
            .frame(minWidth: 44, minHeight: 42).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityHint(L("fl_vote_grade"))
    }

    /// La segunda fila. Con letra grande, los iconos bajan a la línea siguiente.
    private var tools: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 0) { stars; Spacer(minLength: 0); icons }
            VStack(alignment: .leading, spacing: 0) { stars; icons }
        }
        .padding(.leading, 29)
    }

    private var stars: some View {
        let mine = marks.stars.mine
        let shown = mine > 0 ? mine : Int((marks.stars.average ?? 0).rounded())
        let gold = Color(hex: 0xC98A12)
        return HStack(spacing: 0) {
            ForEach(1...5, id: \.self) { n in
                Button { actions.onRate(mine == n ? 0 : n) } label: {
                    Image(systemName: n <= shown ? "star.fill" : "star").font(.system(size: 16)).foregroundStyle(gold).frame(width: 23, height: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(LP("fl_n_stars", n)).accessibilityAddTraits(mine == n ? .isSelected : [])
            }
            if let average = marks.stars.average, average > 0 {
                Text(DecimalsKt.oneDecimal(value: average, lang: LanguageManager.shared.effectiveCode))
                    .font(.system(size: 12.5, weight: mine > 0 ? .semibold : .regular)).foregroundStyle(mine > 0 ? gold : Cumbre.ink2).padding(.leading, 4)
            }
        }
        .fixedSize()
    }

    private var icons: some View {
        HStack(spacing: 0) {
            tool(marks.videos > 0 ? "play.circle" : "video.badge.plus", L("fl_videos"), count: marks.videos, on: marks.videos > 0, actions.onVideos)
            tool("bubble.right", L("fl_comments"), count: marks.comments, on: marks.comments > 0, actions.onComments)
            if !marks.done {
                tool(marks.project ? "p.circle.fill" : "p.circle", L(marks.project ? "fl_project_on" : "fl_project"), on: marks.project, actions.onProject)
            }
            tool("square.and.arrow.up", L("fl_share_line"), on: false, actions.onShare)
        }
        .fixedSize()
    }

    private func tool(_ icon: String, _ label: String, count: Int = 0, on: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 3) {
                Image(systemName: icon).font(.system(size: 18))
                if count > 0 { Text("\(count)").font(.system(size: 13, weight: .semibold)) }
            }
            .foregroundStyle(on ? Cumbre.terra : Cumbre.ink2).padding(.horizontal, 4).frame(minWidth: 38, minHeight: 40).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(label).accessibilityValue(count > 0 ? "\(count)" : "")
    }
}

/// El ✓ grande: relleno en verde si está hecha.
struct TickCircle: View {
    let done: Bool
    let action: () -> Void
    var body: some View {
        let green = Color(hex: 0x2E8B4A)
        Button(action: action) {
            Image(systemName: "checkmark").font(.system(size: 17, weight: .bold)).foregroundStyle(done ? .white : Cumbre.ink2.opacity(0.6))
                .frame(width: 42, height: 42).background(done ? green : .clear, in: Circle())
                .overlay(Circle().strokeBorder(done ? green : Cumbre.rule, lineWidth: 2)).contentShape(Circle())
        }
        .buttonStyle(.plain).accessibilityLabel(L(done ? "sguide_done" : "sguide_mark_done"))
    }
}
