import Shared
import SwiftUI

// Material que lleva cada uno: textos y la hoja «¿Qué llevas tú?». Gemelo de `MeetupGearSheet.kt`.

func parseGear(_ json: String?) -> [String: Int] { GearJson.shared.parse(json: json).mapValues { $0.intValue } }

func buildGearJson(_ gear: [String: Int]) -> String {
    "{" + gear.filter { $0.value > 0 }.sorted { $0.key < $1.key }.map { "\"\($0.key)\":\($0.value)" }.joined(separator: ",") + "}"
}

/// Todo lo que cabe en la mochila del perfil.
func gearItemsForDiscipline(_ discipline: String?) -> [(key: String, label: String)] {
    let crashpads = (key: "crashpads", label: L("gear_crashpads"))
    let rope = [(key: "cintas", label: L("gear_quickdraws")), (key: "cuerda", label: L("gear_ropes")), (key: "grigri", label: L("gear_grigri"))]
    switch discipline {
    case "BOULDER": return [crashpads]
    case "ROUTE": return rope
    default: return [crashpads] + rope
    }
}

/// Cuerda y gri-gri son «sí o no» por persona; cintas y crashpads se cuentan.
func isBooleanGearKey(_ key: String) -> Bool { key == "cuerda" || key == "grigri" }

/// El nombre de lo que pide una quedada («ROPE»).
func gearItemLabel(_ item: String) -> String {
    switch item {
    case "ROPE": return L("gear_rope")
    case "GRIGRI": return L("gear_grigri")
    case "QUICKDRAWS": return L("gear_quickdraws")
    default: return L("gear_crashpad")
    }
}

private func countedGear(_ key: String, _ n: Int) -> String {
    switch key {
    case "crashpads": return L(n == 1 ? "gear_one_crashpad" : "gear_many_crashpads")
    case "cintas": return L(n == 1 ? "gear_one_quickdraw" : "gear_many_quickdraws")
    case "cuerda": return L(n == 1 ? "gear_one_rope" : "gear_many_ropes")
    case "grigri": return L("gear_grigri").lowercased()
    default: return key
    }
}

/// «1 cuerda · 12 cintas»: solo lo que pinta algo en esa quedada.
private func gearText(_ gear: [String: Int], discipline: String?, gym: Bool) -> String {
    let useful = GearJson.shared.forDiscipline(gear: gear.mapValues { KotlinInt(int: Int32($0)) }, discipline: discipline, gym: gym)
    return useful.sorted { $0.key < $1.key }.map { "\($0.value.intValue) \(countedGear($0.key, $0.value.intValue))" }.joined(separator: " · ")
}

func gearSummaryText(_ json: String?, discipline: String?, gym: Bool) -> String { gearText(parseGear(json), discipline: discipline, gym: gym) }

func totalGearSummary(_ members: [MeetupMember], discipline: String?, gym: Bool) -> String {
    var total: [String: Int] = [:]
    for m in members { total.merge(parseGear(m.gearJson), uniquingKeysWith: +) }
    return gearText(total, discipline: discipline, gym: gym)
}

/// Mi mochila pasa a la quedada al crearla o apuntarse. Si falla no pasa nada: se puede poner a mano dentro.
enum MeetupGearCopy {
    static func copyMyBackpack(meetupId: String) async -> Meetup? {
        let c = AppDependencies.shared.container
        guard let mine = try? await c.getMyProfile.invoke().gearJson, !parseGear(mine).isEmpty else { return nil }
        return try? await c.updateMyGear.execute(meetupId: meetupId, gearJson: mine)
    }
}

/// Una fila por material con su interruptor (o contador) y cuántos del grupo lo llevan. Solo lo que tiene sentido en ese sitio.
struct EditGearSheet: View {
    let discipline: String?
    let currentGearJson: String?
    var gym = false
    var placeName: String?
    var members: [MeetupMember] = []
    var myUid: String?
    let onSave: (String) -> Void
    @State private var mine: [String: Int] = [:]
    @Environment(\.dismiss) private var dismiss

    private var keys: [String] { MeetupGearItem.shared.forPlace(discipline: discipline, gym: gym).compactMap { GearJson.shared.keyFor(item: $0) } }

    var body: some View {
        FloatingSheet(title: L("meetup_gear_sheet_title"), subtitle: placeName) {
            if keys.isEmpty { SheetNote(L("meetup_gear_sheet_none")) }
            ForEach(Array(keys.enumerated()), id: \.element) { i, key in
                if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                row(key)
            }
        } footer: {
            if !keys.isEmpty { WideButton(L("common_save")) { onSave(buildGearJson(mine)); dismiss() } }
        }
        .onAppear { mine = parseGear(currentGearJson).filter { keys.contains($0.key) } }
    }

    private func row(_ key: String) -> some View {
        let value = mine[key] ?? 0
        // Lo que llevan los DEMÁS: lo mío cambia con los interruptores.
        let others = members.filter { $0.uid != myUid && (parseGear($0.gearJson)[key] ?? 0) > 0 }.count
        let carriers = others + (value > 0 ? 1 : 0)
        let who = carriers == 0 ? L("meetup_gear_sheet_nobody")
            : (others == 0 ? L("meetup_gear_sheet_only_you") : L("meetup_gear_sheet_group_of", carriers, max(1, members.count)))
        return HStack(spacing: 6) {
            VStack(alignment: .leading, spacing: 1) {
                Text(label(key)).font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink)
                Text(who).font(.system(size: 13)).foregroundStyle(carriers == 0 ? Cumbre.terra : Cumbre.ink2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if isBooleanGearKey(key) {
                CumbreSwitch(on: Binding(get: { value > 0 }, set: { mine[key] = $0 ? 1 : 0 })).accessibilityLabel(label(key))
            } else {
                CountStepper(value: value, range: 0...Int(MeetupGearItem.shared.MAX_QTY)) { mine[key] = $0 }
            }
        }
        .padding(.vertical, 8).frame(minHeight: 60)
    }

    private func label(_ key: String) -> String {
        switch key {
        case "cuerda": return L("gear_rope")
        case "grigri": return L("gear_grigri")
        case "cintas": return L("gear_quickdraws")
        default: return L("gear_crashpad")
        }
    }
}

/// «− 2 +»; en los topes el botón se apaga.
struct CountStepper: View {
    let value: Int
    let range: ClosedRange<Int>
    var prefix = ""
    /// Qué se cuenta, para quien usa el lector de pantalla.
    var name = ""
    let onChange: (Int) -> Void
    var body: some View {
        HStack(spacing: 6) {
            button("minus", "− \(name)", value > range.lowerBound, primary: false) { onChange(value - 1) }
            Text("\(prefix)\(value)").font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).fixedSize().frame(minWidth: 32)
            button("plus", "+ \(name)", value < range.upperBound, primary: true) { onChange(value + 1) }
        }
    }

    private func button(_ icon: String, _ label: String, _ enabled: Bool, primary: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 16, weight: .bold)).foregroundStyle(primary ? .white : Cumbre.ink).frame(width: 40, height: 40)
                .background(primary ? Cumbre.terraFill : Cumbre.paper, in: Circle()).opacity(enabled ? 1 : 0.4).contentShape(Circle())
        }
        .buttonStyle(.plain).disabled(!enabled).accessibilityLabel(label)
    }
}
