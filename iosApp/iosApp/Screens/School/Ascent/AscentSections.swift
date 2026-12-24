import Shared
import SwiftUI

/// Pregunta de la página «Hecho», con su «opcional» al lado si se puede dejar sin contestar.
struct AscentTitle: View {
    let text: String
    var optional = false
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            Text(text).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
            if optional { Text(L("fl_optional")).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
        }
        .accessibilityElement(children: .combine)
    }
}

/// Hoy, ayer u otro día.
struct AscentWhen: View {
    @Binding var day: Date
    @State private var picking = false

    var body: some View {
        let calendar = Calendar.current
        let today = calendar.isDateInToday(day), yesterday = calendar.isDateInYesterday(day)
        VStack(alignment: .leading, spacing: 8) {
            AscentTitle(text: L("fl_when"))
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("w_today"), today) { day = Date() }
                ChoicePill(L("w_yesterday"), yesterday) { day = calendar.date(byAdding: .day, value: -1, to: Date()) ?? Date() }
                ChoicePill(today || yesterday ? L("fl_other_day") : IsoDay.short(day), !today && !yesterday) { picking = true }
            }
        }
        .sheet(isPresented: $picking) {
            FloatingSheet(title: L("fl_when")) {
                DatePicker("", selection: $day, in: ...Date(), displayedComponents: .date)
                    .datePickerStyle(.graphical).labelsHidden().tint(Cumbre.terraFill)
                    .environment(\.locale, Locale(identifier: LanguageManager.shared.effectiveCode))
            } footer: {
                WideButton(L("common_ok")) { picking = false }
            }
        }
    }
}

/// A vista, flash o cuántos intentos: una sola elección. Los números van sueltos porque son lo que más se toca.
struct AscentHow: View {
    @Binding var value: StyleAttempts
    var withOnsight = true
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            AscentTitle(text: L("fl_how"), optional: true)
            if typeSize > .xxLarge {
                WeightedRow(spacing: 6) { firstTry }
                WeightedRow(spacing: 6) { numbers }
            } else {
                WeightedRow(spacing: 6) { firstTry; numbers }
            }
            MutedText(hint, lines: 2)
        }
        .guideTarget("ascent.how")
    }

    private var attempts: Int? { value.attempts?.intValue }

    private var hint: String {
        if value.onsight { return L("fl_how_onsight") }
        if value.flash { return L("fl_how_flash") }
        return attempts.map { LP("fl_attempts", $0) } ?? L("fl_how_numbers")
    }

    @ViewBuilder private var firstTry: some View {
        if withOnsight {
            cell(L("ascent_onsight"), icon: "eye", on: value.onsight, fill: AnyShapeStyle(StyleBadgeColors.onsight), ink: StyleBadgeColors.onsightNavy) {
                value = AttemptsStyleLink.shared.setOnsight(current: value, on: !value.onsight)
            }
            .rowWeight(1.7)
        }
        cell(L("fl_flash"), icon: "bolt.fill", on: value.flash && !value.onsight, fill: AnyShapeStyle(StyleBadgeColors.flash), ink: StyleBadgeColors.flashBrown) {
            value = AttemptsStyleLink.shared.setFlash(current: value, on: !value.flash || value.onsight)
        }
        .rowWeight(1.55)
    }

    @ViewBuilder private var numbers: some View {
        ForEach([2, 3, 4], id: \.self) { n in
            cell("\(n)", on: attempts == n) { pick(attempts == n ? nil : n) }.rowWeight(1)
        }
        let many = AttemptsBridge.isFivePlus(attempts)
        Menu {
            if many { Button(L("fl_clear"), role: .destructive) { pick(nil) } }
            ForEach(AttemptsBridge.more, id: \.self) { n in Button("\(n)") { pick(n) } }
        } label: {
            cellBody(many ? "\(attempts ?? 5)" : "5+", icon: nil, on: many, fill: AnyShapeStyle(Cumbre.terraFill), ink: .white)
        }
        .accessibilityLabel(L("fl_five_or_more")).rowWeight(1)
    }

    private func pick(_ n: Int?) { value = AttemptsStyleLink.shared.pick(current: value, picked: AttemptsBridge.kotlin(n)) }

    private func cell(_ label: String, icon: String? = nil, on: Bool, fill: AnyShapeStyle = AnyShapeStyle(Cumbre.terraFill), ink: Color = .white,
                      action: @escaping () -> Void) -> some View {
        Button(action: action) { cellBody(label, icon: icon, on: on, fill: fill, ink: ink) }
            .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }

    private func cellBody(_ label: String, icon: String?, on: Bool, fill: AnyShapeStyle, ink: Color) -> some View {
        HStack(spacing: 4) {
            if let icon { Image(systemName: icon).font(.system(size: 13, weight: .semibold)) }
            Text(label).font(.system(size: 14, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7)
        }
        .foregroundStyle(on ? ink : Cumbre.ink).padding(.horizontal, 4)
        .frame(maxWidth: .infinity, minHeight: 44)
        .background(on ? fill : AnyShapeStyle(Cumbre.paper), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
        .contentShape(Rectangle())
    }
}

/// Los grados cercanos al suyo y, si hace falta, todos.
struct AscentGrades: View {
    let grade: String?
    let vote: String?
    let onPick: (String) -> Void
    @State private var showAll = false

    var body: some View {
        let near = GradeVotes.shared.near(grade: grade)
        // Si mi voto no está entre los cercanos, se enseñan todos para que se vea.
        let votedFar = vote.map { v in !GradeVotes.shared.parts(grade: v).allSatisfy { near.contains($0) } } ?? false
        let all = showAll || near.isEmpty || votedFar
        VStack(alignment: .leading, spacing: 8) {
            AscentTitle(text: L("fl_grade_you_give"), optional: true)
            if all {
                GradeCells(grades: GradeVotes.shared.ALL, vote: vote, onPick: onPick)
                if !near.isEmpty, !votedFar { toggle("fl_less") }
            } else {
                HStack(spacing: 6) {
                    ForEach(near, id: \.self) { g in GradeCell(grade: g, on: GradeCells.isOn(g, vote)) { onPick(g) } }
                    toggle("fl_other_grade")
                }
            }
        }
        .guideTarget("ascent.grade")
    }

    private func toggle(_ label: String) -> some View {
        Button { withAnimation(.easeInOut(duration: 0.2)) { showAll.toggle() } } label: {
            Text(L(label)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.terra).lineLimit(1).minimumScaleFactor(0.8)
                .padding(.horizontal, 6).frame(minHeight: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Todos los grados, en filas de seis (4a … 4c+).
struct GradeCells: View {
    let grades: [String]
    let vote: String?
    let onPick: (String) -> Void

    static func isOn(_ g: String, _ vote: String?) -> Bool { vote.map { GradeVotes.shared.parts(grade: $0).contains(g) } ?? false }

    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: GradeVotes.shared.SUFFIXES.count), spacing: 6) {
            ForEach(grades, id: \.self) { g in GradeCell(grade: g, on: Self.isOn(g, vote)) { onPick(g) } }
        }
    }
}

/// Un grado con su color: contorno si no está elegido, relleno si lo está.
struct GradeCell: View {
    let grade: String
    let on: Bool
    let action: () -> Void
    var body: some View {
        let easy = GradeColor.style(grade).dark
        let color = easy ? GradePill.easy : GradeColor.chip(grade)
        let shape = RoundedRectangle(cornerRadius: 13, style: .continuous)
        Button(action: action) {
            Text(grade.uppercased()).font(.system(size: 14, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                .foregroundStyle(!on ? Cumbre.ink : easy ? Color(hex: 0x1C1C1A) : .white)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(on ? color : .clear, in: shape).overlay(shape.strokeBorder(color.opacity(on ? 1 : 0.6), lineWidth: 2)).contentShape(shape)
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}
