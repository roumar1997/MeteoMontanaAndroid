import SwiftUI
import Shared

// Lo que flota sobre el mapa de Escuelas: cabecera, buscador y tira de días. Gemelo de `SchoolsTrayChrome.kt` y `SearchRow`.

/// Las tres vistas de Escuelas.
enum SchoolsTab: Hashable { case schools, lines, gyms }

struct SchoolsHeader: View {
    @ObservedObject var vm: SchoolListViewModel
    let tab: SchoolsTab
    let open: (SchoolsSheet) -> Void
    @ObservedObject private var theme = ThemeManager.shared

    var body: some View {
        FloatingHeader {
            FloatingHeaderIcon(icon: "person.2", label: L("search_users_title")) { open(.people) }
            FloatingHeaderIcon(icon: "bubble.left.and.bubble.right", label: L("chat_title"), badge: vm.unreadChats) { open(.chats) }
            FloatingHeaderIcon(icon: theme.mode == .dark ? "sun.max" : "moon", label: L("a11y_toggle_theme")) { theme.cycle() }
            FloatingHeaderIcon(icon: "bell", label: L("notifications_title"), badge: vm.unreadNotifications) { open(.notifications) }
            // La guía señala las tarjetas de las escuelas: en las otras pestañas, la ayuda escrita, que las explica todas.
            FloatingHeaderIcon(icon: "questionmark.circle", label: L("Ayuda")) {
                if tab != .schools || !GuideStore.shared.start("schools") { open(.help) }
            }
            .guidePulse("schools")
            FloatingAction(label: L("bar_contribute"), icon: "camera", mono: true) { open(.contribute) }
        }
    }
}

/// Buscador, favoritas, filtros y, donde cuenta, el día.
struct SchoolsSearchRow: View {
    let tab: SchoolsTab
    @ObservedObject var vm: SchoolListViewModel
    @ObservedObject var explore: ExploreLinesViewModel
    @ObservedObject var gyms: GymsViewModel
    var focused: FocusState<Bool>.Binding
    let filterCount: Int
    let onFilters: () -> Void
    @State private var daysOpen = false

    var body: some View {
        VStack(spacing: Floating.gap) {
            HStack(spacing: 6) {
                switch tab {
                case .schools:
                    FloatingSearchField(text: $vm.query, placeholder: L("fl_search_schools"), focused: focused)
                    star(vm.showMode == .favorites, L("fl_only_favorites")) { vm.showMode = vm.showMode == .favorites ? .all : .favorites }
                case .lines:
                    FloatingSearchField(text: $explore.query, placeholder: L("fl_search_lines"), focused: focused)
                case .gyms:
                    FloatingSearchField(text: $gyms.filter.query, placeholder: L("fl_search_gyms"), focused: focused)
                    star(gyms.filter.onlyFavorites, L("gym_favs_chip_desc")) { gyms.filter.onlyFavorites.toggle() }
                }
                FloatingRoundButton(icon: "slider.horizontal.3", label: L("fl_filters"), count: filterCount, action: onFilters)
                if showsDays {
                    FloatingPill(SchoolDays.label(vm.selectedDates.sorted()), active: true, trailing: daysOpen ? "chevron.up" : "chevron.down", mono: true) {
                        withAnimation(.easeInOut(duration: 0.2)) { daysOpen.toggle() }
                    }
                }
            }
            .guideTarget("schools.filters")
            if showsDays && daysOpen { FloatingDaysRow(vm: vm).transition(.opacity) }
        }
        .padding(.top, Floating.gap)
    }

    /// En «Vías y bloques» el día solo cambia algo si se ordena por nota.
    private var showsDays: Bool {
        switch tab {
        case .schools: return true
        case .lines: return explore.sortBy == .bestConditions || vm.rangeMode
        case .gyms: return false
        }
    }

    private func star(_ on: Bool, _ label: String, _ action: @escaping () -> Void) -> some View {
        FloatingRoundButton(icon: on ? "star.fill" : "star", label: label, active: on, action: action)
    }
}

/// Los siete próximos días, a partes iguales. «Hoy» quita la selección; se pueden juntar hasta cinco.
struct FloatingDaysRow: View {
    @ObservedObject var vm: SchoolListViewModel

    var body: some View {
        HStack(spacing: 2) {
            ForEach(Array(SchoolDays.nextWeek().enumerated()), id: \.offset) { i, day in
                let iso = SchoolDays.iso(day)
                let on = vm.selectedDates.isEmpty ? i == 0 : vm.selectedDates.contains(iso)
                Button {
                    if i == 0 && vm.selectedDates == [iso] { vm.clearDates() } else { vm.toggleDate(iso) }
                } label: {
                    VStack(spacing: 0) {
                        Text(i == 0 ? L("w_today_caps").capitalized : SchoolDays.name(day)).font(.system(size: 11)).minimumScaleFactor(0.7)
                        Text("\(SchoolDays.number(day))").font(Cumbre.mono(14, .bold)).minimumScaleFactor(0.7)
                    }
                    .lineLimit(1).foregroundStyle(on ? .white : Cumbre.ink2)
                    .padding(.vertical, 4).frame(maxWidth: .infinity, minHeight: 44)
                    .background(on ? Cumbre.terraFill : .clear, in: RoundedRectangle(cornerRadius: 12)).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(4).floatingBar(radius: 16)
    }
}

/// Fechas del selector de días.
enum SchoolDays {
    private static let calendar = Calendar(identifier: .gregorian)
    private static let format: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        f.locale = Locale(identifier: "en_US_POSIX")
        return f
    }()

    static func iso(_ d: Date) -> String { format.string(from: d) }
    static func number(_ d: Date) -> Int { calendar.component(.day, from: d) }
    static func name(_ d: Date) -> String { CalendarLabels.weekdaysShortSunFirst()[calendar.component(.weekday, from: d) - 1] }
    static func nextWeek() -> [Date] {
        let today = calendar.startOfDay(for: Date())
        return (0..<7).compactMap { calendar.date(byAdding: .day, value: $0, to: today) }
    }

    /// «HOY» sin días; «VIE» con uno; «VIE–DOM» si son seguidos; «3 DÍAS» si no.
    static func label(_ isos: [String]) -> String {
        let dates = isos.compactMap { format.date(from: $0) }.sorted()
        guard let first = dates.first, let last = dates.last else { return L("w_today_caps") }
        if dates.count == 1 { return name(first).uppercased() }
        let span = calendar.dateComponents([.day], from: first, to: last).day ?? 0
        return span == dates.count - 1 ? "\(name(first))–\(name(last))".uppercased() : L("schools_n_days", dates.count)
    }
}

/// Elegidas para comparar, con su salida. La cabra taparía «Comparar» y se quita.
struct CompareBar: View {
    let count: Int
    let onClear: () -> Void
    let onCompare: () -> Void

    var body: some View {
        HStack(spacing: 6) {
            FloatingHeaderIcon(icon: "xmark", label: L("cmp_cancel"), action: onClear).fixedSize()
            Text(LP("cmp_selected", count)).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
            if count >= 2 { WideButton(L("compare_title"), action: onCompare).fixedSize() }
            else { SheetNote(L("school_list_screen_v2_elige_otra_para_comparar")).padding(.trailing, 6) }
        }
        .padding(.leading, 4).padding(.trailing, 10).padding(.vertical, 6)
        .floatingCard().padding(.horizontal, Floating.side).padding(.vertical, 8)
        .onAppear { AppChrome.shared.hideAssistant = true }
        .onDisappear { AppChrome.shared.hideAssistant = false }
    }
}
