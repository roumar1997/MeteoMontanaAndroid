import SwiftUI
import Shared

/// La vía que se está apuntando.
struct RouteDraft {
    var grades = [String]()
    var partner = true
    var project = false
    /// Su clave; nil sin grado.
    var key: String? {
        GymAscentKeys.shared.gradeOf(selected: grades).map { GymAscentKeys.shared.route(style: partner ? .partner : .solo, project: project, grade: $0) }
    }
}

/// El bloque de board que se está apuntando o editando.
struct BoardDraft {
    /// La última inclinación elegida en cada tablero, para no tener que elegirla otra vez.
    private static let angles = BoardAngleMemory(store: UserDefaultsKeyValueStore(defaults: UserDefaults(suiteName: "cumbre_board_prefs") ?? .standard))
    private(set) var board: BoardKind
    private(set) var angle: Int?
    var grades = [String]()
    var name = ""
    var reps = 1
    var attempts: Int?

    init(_ kind: BoardKind) {
        board = kind
        angle = Self.angles.initial(board: kind)?.intValue
    }

    /// Lo que hay puesto; nil sin grado.
    var input: BoardInput? {
        GymAscentKeys.shared.gradeOf(selected: grades).map { BoardInput(board: board, grade: $0, angle: angle, name: name, reps: reps, attempts: attempts) }
    }
    var tilts: [Int] { BoardAngles.shared.anglesFor(board: board).map { $0.intValue } }

    mutating func choose(_ kind: BoardKind) {
        board = kind
        angle = Self.angles.initial(board: kind)?.intValue
    }
    mutating func tilt(_ a: Int) { angle = angle == a ? nil : a }
    mutating func use(_ s: BoardProblemSuggestion) {
        name = s.name
        grades = Array(s.grade.components(separatedBy: "/").filter { GymAscentKeys.shared.GRID_GRADES.contains($0) }.prefix(2))
        if let a = s.angle?.intValue, tilts.contains(a) { angle = a }
    }
    mutating func fill(_ e: BoardEntry) {
        board = e.board
        angle = e.angle?.intValue
        grades = e.gridGrades
        name = e.name ?? ""
        reps = Int(BoardProblemRepeats.shared.clampReps(n: e.reps))
        attempts = e.attempts?.intValue
    }
    /// Listo para el siguiente: se queda el tablero y la inclinación, que se recuerda.
    mutating func next() {
        Self.angles.remember(board: board, angle: AttemptsBridge.kotlin(angle))
        grades = []
        name = ""
        reps = 1
        attempts = nil
    }
}

/// Los bloques, cada color o grado de la sala con cuántos.
struct BlockFields: View {
    let gym: Gym
    let ascents: [GymAscent]
    let adjust: (String, Int) -> Void

    private struct Block { let key: String; let label: String; var detail = ""; let color: Color }

    var body: some View {
        let levels = gym.scale.flatMap { $0.isColors ? $0.levels : nil }
        let rows: [Block] = levels?.map { Block(key: $0.name, label: holdColorLabel($0.name), detail: GymPresentation.gradeRange($0.gradeFrom, $0.gradeTo) ?? "", color: GymPresentation.color(hex: $0.hex)) }
            ?? GymAscentKeys.shared.GRID_GRADES.map { Block(key: $0, label: $0.uppercased(), color: gradeBarColor($0)) }
        let known = Set(rows.map { $0.key.lowercased() })
        // Lo apuntado con otra escala (la sala la cambió) también se ve y se puede quitar.
        let others = GymAscentKeys.shared.blocks(list: ascents).filter { !known.contains($0.key.lowercased()) }
            .map { Block(key: $0.key, label: holdColorLabel($0.key), color: Cumbre.ink2) }
        card(rows)
        if !others.isEmpty { card(others) }
    }

    private func card(_ rows: [Block]) -> some View {
        MenuCard {
            ForEach(Array(rows.enumerated()), id: \.element.key) { i, b in
                if i > 0 { RowRule() }
                HStack(spacing: 12) {
                    Circle().fill(b.color).overlay(Circle().strokeBorder(Cumbre.rule, lineWidth: 1)).frame(width: 24, height: 24)
                    TwoLines(b.label, b.detail)
                    CountStepper(value: Int(GymTraining.shared.countOf(ascents: ascents, key: b.key)), range: 0...999, name: b.label) { n in
                        adjust(b.key, n - Int(GymTraining.shared.countOf(ascents: ascents, key: b.key)))
                    }
                }
                .frame(minHeight: 52)
            }
        }
    }
}

struct RouteFields: View {
    @Binding var d: RouteDraft
    var body: some View {
        FieldTitle(L("bd_grade"))
        WorkoutGradeGrid(selected: $d.grades)
        FieldTitle(L("wk_how"))
        Choices {
            ChoicePill(L("gym_style_partner"), d.partner) { d.partner = true }
            ChoicePill(L("gym_style_solo"), !d.partner) { d.partner = false }
        }
        Choices {
            ChoicePill(L("gym_flow_sent"), !d.project) { d.project = false }
            ChoicePill(L("gym_flow_project"), d.project) { d.project = true }
        }
    }
}

/// Todo lo de un bloque de board. `fixed` = el tablero no se elige (se viene de él).
struct BoardFields: View {
    @Binding var d: BoardDraft
    @ObservedObject var vm: WorkoutModel
    var fixed = false

    var body: some View {
        if !fixed {
            WeightedRow(spacing: 8) {
                ForEach(Array(BoardStyle.all.enumerated()), id: \.offset) { _, b in choice(b).rowWeight(1) }
            }
        }
        SheetField(L("wk_board_name"), text: name, onCard: true).autocorrectionDisabled()
        if !d.name.trimmingCharacters(in: .whitespaces).isEmpty && !vm.suggestions.isEmpty { suggestions }
        if !d.tilts.isEmpty {
            FieldTitle(L("bd_angle"))
            Choices { ForEach(d.tilts, id: \.self) { a in ChoicePill("\(a)°", d.angle == a) { d.tilt(a) } } }
        }
        FieldTitle(L("bd_grade"))
        WorkoutGradeGrid(selected: $d.grades)
        AscentHow(value: how, withOnsight: false).padding(.top, 6)
        MenuCard {
            HStack(spacing: 10) {
                TwoLines(L("wk_reps"), "")
                CountStepper(value: d.reps, range: 1...Int(BoardProblemRepeats.shared.MAX_REPS), prefix: "×", name: L("wk_reps")) { d.reps = $0 }
            }
            .frame(minHeight: 52)
        }
    }

    private var name: Binding<String> {
        Binding(get: { d.name }, set: { typed in
            let clean = String(typed.prefix(Int(BoardProblems.shared.MAX_NAME)))
            guard clean != d.name else { return }
            d.name = clean
            vm.nameChanged(d.board, clean)
        })
    }

    private var how: Binding<StyleAttempts> {
        Binding(get: { StyleAttempts(flash: AttemptsBridge.isFlash(d.attempts), attempts: AttemptsBridge.kotlin(d.attempts), onsight: false) },
                set: { d.attempts = $0.flash ? AttemptsBridge.flash : $0.attempts?.intValue })
    }

    private func choice(_ b: BoardKind) -> some View {
        Button { d.choose(b); vm.nameChanged(b, d.name) } label: {
            VStack(spacing: 6) {
                BoardLogo(board: b, size: 36)
                Text(BoardStyle.name(b)).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.7)
            }
            .padding(.vertical, 10).padding(.horizontal, 4).frame(maxWidth: .infinity)
            .background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(b == d.board ? Cumbre.terra : .clear, lineWidth: 2))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityAddTraits(b == d.board ? .isSelected : [])
    }

    private var suggestions: some View {
        MenuCard {
            ForEach(Array(vm.suggestions.enumerated()), id: \.offset) { i, s in
                if i > 0 { RowRule() }
                Button { d.use(s); vm.clearSuggestions(); hideKeyboard() } label: {
                    HStack(spacing: 10) {
                        GradePill(grade: s.grade)
                        TwoLines(s.name, [s.angle.map { "\($0)°" }, L("gym_board_suggest_people", Int(s.count))].compactMap { $0 }.joined(separator: " · "))
                    }
                    .frame(minHeight: 50).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// Buscador dentro de una página: lupa y campo.
struct GymSearchInput: View {
    let hint: String
    @Binding var text: String
    var body: some View {
        SheetField(text: $text, hint: hint, onCard: true, leading: { Image(systemName: "magnifyingglass").font(.system(size: 16)).foregroundStyle(Cumbre.ink2) }, trailing: {
            if !text.isEmpty {
                Button { text = "" } label: { Image(systemName: "xmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 32, height: 32) }
                    .buttonStyle(.plain).accessibilityLabel(L("common_close"))
            }
        })
        .autocorrectionDisabled().submitLabel(.search)
    }
}

struct FieldTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 6)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct Choices<Content: View>: View {
    @ViewBuilder let content: () -> Content
    var body: some View { FlowLayoutView(spacing: 6) { content() }.frame(maxWidth: .infinity, alignment: .leading) }
}

/// Todos los grados en su color; se elige uno, o dos seguidos para un grado doble (6b+/6c).
private struct WorkoutGradeGrid: View {
    @Binding var selected: [String]
    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
            ForEach(GymAscentKeys.shared.GRID_GRADES, id: \.self) { g in cell(g, selected.contains(g)) }
        }
    }

    private func cell(_ g: String, _ on: Bool) -> some View {
        Button { selected = GymAscentKeys.shared.toggleGrade(selected: selected, tapped: g) } label: {
            Text(g.uppercased()).font(.system(size: 13, weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
                .foregroundStyle(GradeColor.chipStyle(g).dark ? Color(hex: 0x1C1C1A) : .white)
                .padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 40)
                .background(gradeBarColor(g), in: RoundedRectangle(cornerRadius: 12))
                .overlay {
                    if on {
                        RoundedRectangle(cornerRadius: 9).strokeBorder(Cumbre.bg, lineWidth: 2).padding(3)
                        RoundedRectangle(cornerRadius: 12).strokeBorder(Cumbre.ink, lineWidth: 3)
                    }
                }
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Lo apuntado de vías o de boards; la papelera lo quita.
struct AddedCard: View {
    let items: [GymAscent]
    let log: BoardLog
    let adjust: (String, Int) -> Void

    var body: some View {
        if !items.isEmpty {
            let names = BoardProblems.shared.namesByKey(items: items, problems: log.problems)
            VStack(spacing: 6) {
                MenuTitle(LP("wk_added", items.reduce(0) { $0 + Int($1.count) }))
                MenuCard {
                    ForEach(Array(items.enumerated()), id: \.element.key) { i, a in
                        if i > 0 { RowRule() }
                        row(a, names[a.key] ?? [])
                    }
                }
            }
        }
    }

    private func row(_ a: GymAscent, _ names: [String]) -> some View {
        let what = describe(a.key)
        let named: [String] = BoardProblemRepeats.shared.groupNames(names: names).map { p in
            let name = (p.first as String?) ?? "", n = p.second?.intValue ?? 1
            return n > 1 ? "\(name) ×\(n)" : name
        }
        return HStack(spacing: 10) {
            GradePill(grade: what.grade)
            TwoLines(a.count > 1 ? "\(what.title) ×\(a.count)" : what.title, ([what.detail] + named).filter { !$0.isEmpty }.joined(separator: " · "))
            Button { adjust(a.key, -Int(a.count)) } label: {
                Image(systemName: "trash").font(.system(size: 17)).foregroundStyle(Cumbre.ink2).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel(L("wk_remove", what.title))
        }
        .frame(minHeight: 52)
    }

    private func describe(_ key: String) -> (grade: String?, title: String, detail: String) {
        let k = GymAscentKeys.shared.parse(key: key)
        if let b = k as? AscentKeyBoard { return (b.grade, BoardStyle.name(b.board), b.angle.map { "\($0)°" } ?? L("gym_board_no_angle")) }
        if let r = k as? AscentKeyRoute {
            return (r.grade, L("wk_route"), "\(L(r.project ? "gym_flow_project" : "gym_flow_sent")) · \(L(r.style == .partner ? "gym_style_partner" : "gym_style_solo"))")
        }
        return (nil, holdColorLabel(key), "")
    }
}
