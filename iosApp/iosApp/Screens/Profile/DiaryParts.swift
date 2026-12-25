import SwiftUI
import Shared

extension View {
    /// Un trozo de tarjeta dentro de una lista larga: cada fila se pinta sola y juntas parecen una sola tarjeta.
    func listSlice(first: Bool = false, last: Bool = false) -> some View {
        let top: CGFloat = first ? 20 : 0, bottom: CGFloat = last ? 20 : 0
        return frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 14).padding(.top, first ? 10 : 0).padding(.bottom, last ? 8 : 0)
            .background(Cumbre.cardBg, in: UnevenRoundedRectangle(topLeadingRadius: top, bottomLeadingRadius: bottom, bottomTrailingRadius: bottom, topTrailingRadius: top, style: .continuous))
            .padding(.bottom, last ? 10 : 0)
    }
}

/// Quién es cada fila dentro de SU lista. Nunca con `.id(...)` suelto en una lista perezosa: vale para toda ella, y la misma
/// persona en dos tarjetas dejaba huecos y filas cortadas. Si algo sale dos veces en la misma lista, cada vez es otra fila.
struct ListRowKey<Row>: Identifiable {
    struct Key: Hashable { let id: String; let copy: Int }
    let id: Key
    let index: Int
    let row: Row

    static func of(_ rows: [Row], id: (Row) -> String) -> [ListRowKey] {
        var seen: [String: Int] = [:]
        return rows.enumerated().map { i, r in
            let name = id(r)
            let copy = seen[name, default: 0]
            seen[name] = copy + 1
            return ListRowKey(id: Key(id: name, copy: copy), index: i, row: r)
        }
    }
}

/// Una tarjeta de filas en una lista larga, con su cabecera si la tiene.
struct ListCard<Row, Header: View, Content: View>: View {
    let rows: [Row]
    let id: (Row) -> String
    var hasHeader = true
    @ViewBuilder let header: () -> Header
    @ViewBuilder let row: (Row) -> Content

    var body: some View {
        if !rows.isEmpty {
            if hasHeader { header().listSlice(first: true) }
            ForEach(ListRowKey.of(rows, id: id)) { item in
                VStack(spacing: 0) {
                    if item.index > 0 { RowRule() }
                    row(item.row)
                }
                .listSlice(first: item.index == 0 && !hasHeader, last: item.index == rows.count - 1)
            }
        }
    }
}

extension ListCard where Header == EmptyView {
    init(rows: [Row], id: @escaping (Row) -> String, @ViewBuilder row: @escaping (Row) -> Content) {
        self.init(rows: rows, id: id, hasHeader: false, header: { EmptyView() }, row: row)
    }
}

/// «Noviembre 2»: el nombre del grupo y cuánto hay.
struct GroupTitle: View {
    let title: String
    let count: Int
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            Text(title).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
            Text("\(count)").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
        }
        .padding(.top, 2).padding(.bottom, 4).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
    }
}

/// Filtro de grado: el nombre en su color y, elegido, relleno de él.
struct GradeFilterPill: View {
    let grade: String
    let label: String
    let selected: Bool
    let onTap: () -> Void
    var body: some View {
        let easy = GradeColor.style(grade).dark
        let fill = gradeBarColor(grade)
        Button(action: onTap) {
            Text(label).font(.system(size: 13, weight: .bold)).lineLimit(1)
                .foregroundStyle(selected ? (easy ? Color(hex: 0x1C1C1A) : .white) : (easy ? Cumbre.ink : fill))
                .padding(.horizontal, 13).padding(.vertical, 8).frame(minHeight: 36)
                .background(selected ? fill : Cumbre.cardBg, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// Una sola frase, con su dibujo, cuando no hay nada en la lista.
struct EmptyNotice: View {
    let icon: String
    let title: String
    var note: String?
    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: icon).font(.system(size: 26)).foregroundStyle(Cumbre.ink2)
            Text(title).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink)
            if let note { Text(note).font(.system(size: 14)).lineSpacing(3).foregroundStyle(Cumbre.ink2) }
        }
        .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.horizontal, 24).padding(.vertical, 40)
    }
}

/// Lo que se ve mientras llega el diario, si falla (con reintento) o si no hay nada.
struct DiaryNotice: View {
    let state: ProfileJournalState
    let icon: String
    let title: String
    var note: String?
    let onRetry: () async -> Void
    var body: some View {
        if state.loading {
            ProgressView().tint(Cumbre.terra).frame(maxWidth: .infinity).padding(.top, 60)
        } else if state.failed && state.entries.isEmpty {
            EmptyNotice(icon: "arrow.clockwise", title: L("dy_failed"))
            WideButton(L("dy_retry"), look: .soft) { Task { await onRetry() } }.frame(maxWidth: 240)
        } else {
            EmptyNotice(icon: icon, title: title, note: note)
        }
    }
}

/// «Abrir ›» a la derecha del nombre de una escuela.
struct OpenLink: View {
    let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 2) {
                Text(L("dy_open")).font(.system(size: 13, weight: .semibold))
                Image(systemName: "chevron.right").font(.system(size: 11, weight: .semibold))
            }
            .foregroundStyle(Cumbre.terra).padding(8).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Un ascenso o proyecto del diario; en el mío, los tres puntos abren lo que se puede hacer con él.
struct DiaryRow: View {
    let e: JournalSession
    let info: ViaCatalogInfo?
    var withSchool = true
    var withDate = true
    let go: (ProfileRoute) -> Void
    var onMore: ((JournalSession) -> Void)?
    var body: some View {
        AscentRow(e: e, info: info, detail: ascentPlace(e, info, withSchool: withSchool, withDate: withDate), onTap: ProfileRoute.line(e, info).map { r in { go(r) } }) {
            if let onMore {
                Button { onMore(e) } label: {
                    Image(systemName: "ellipsis").font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(width: 32, height: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L("dy_more", e.blockName))
            }
        }
        // Los tres puntos se tienen que poder tocar aparte con el lector de pantalla.
        .accessibilityElement(children: onMore == nil ? .combine : .contain)
    }
}

/// Cuántos en grande, el nombre con su barra frente al que más tiene, y el máximo.
struct CountedRow<Thumb: View>: View {
    let name: String
    let count: Int
    let top: Int
    let maxGrade: String?
    let onTap: () -> Void
    @ViewBuilder var thumb: () -> Thumb
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                thumb()
                Text("\(count)").font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.terra).frame(minWidth: 34)
                VStack(alignment: .leading, spacing: 6) {
                    Text(name).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                    ShareBar(part: count, top: top, color: Cumbre.terraFill)
                }
                GradePill(grade: maxGrade).frame(minWidth: 44, alignment: .trailing)
            }
            .padding(.vertical, 8).frame(minHeight: 50).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

extension View {
    /// Editar o borrar lo apuntado en mi diario.
    func diaryEntryActions(_ entry: Binding<JournalSession?>, _ vm: ProfileJournalModel) -> some View { modifier(DiaryEntryActions(entry: entry, vm: vm)) }
}

private struct DiaryEntryActions: ViewModifier {
    @Binding var entry: JournalSession?
    let vm: ProfileJournalModel
    func body(content: Content) -> some View {
        content.sheet(isPresented: Binding(get: { entry != nil }, set: { if !$0 { entry = nil } })) {
            if let entry { DiaryEntrySheet(e: entry, info: vm.state.info[entry.id], vm: vm) }
        }
    }
}

/// Si falla se dice y la hoja no se cierra.
private struct DiaryEntrySheet: View {
    private enum Step { case menu, edit, delete }
    let e: JournalSession
    let info: ViaCatalogInfo?
    let vm: ProfileJournalModel
    @State private var step = Step.menu
    @State private var day: Date
    @State private var style: StyleAttempts
    @State private var busy = false
    @State private var failed = false
    @Environment(\.dismiss) private var dismiss

    init(e: JournalSession, info: ViaCatalogInfo?, vm: ProfileJournalModel) {
        self.e = e; self.info = info; self.vm = vm
        _day = State(initialValue: IsoDay.date(e.date) ?? Date())
        _style = State(initialValue: e.styleAttempts())
    }

    var body: some View {
        switch step {
        case .menu:
            FloatingSheet(title: e.blockName, subtitle: ascentPlace(e, info)) {
                SheetAction(icon: "pencil", label: L("dy_edit")) { step = .edit }
                SheetAction(icon: "trash", label: L("dy_delete"), tint: Cumbre.bad) { step = .delete }
            }
        case .edit:
            FloatingSheet(title: e.blockName, subtitle: L("dy_edit")) {
                VStack(alignment: .leading, spacing: 16) {
                    AscentWhen(day: $day)
                    AscentHow(value: $style)
                    if failed { SheetNote(L("pf_action_failed")) }
                }
            } footer: {
                WideButton(L(busy ? "dy_saving" : "dy_save"), enabled: !busy) { run { await vm.edit(e, date: IsoDay.text(day), style: style) } }
            }
        case .delete:
            FloatingSheet(title: failed ? L("dy_delete_failed") : L("dy_delete_title", e.blockName)) {
                SheetNote(failed ? L("pf_action_failed") : L("dy_delete_note"))
            } footer: {
                WideButton(L("dy_delete_yes"), look: .danger, enabled: !busy) { run { await vm.delete(e) } }
            }
        }
    }

    private func run(_ action: @escaping () async -> Bool) {
        busy = true
        failed = false
        Task {
            let ok = await action()
            busy = false
            if ok { dismiss() } else { failed = true }
        }
    }
}
