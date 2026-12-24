import SwiftUI
import Shared

/// Escala de la sala, horario, precio orientativo con su fecha y servicios.
struct GymInfoSections: View {
    let gym: Gym

    var body: some View {
        let price = GymPresentation.priceInfo(gym)
        GymScaleCard(scale: gym.scale)
        PageCard(L("gp_hours")) { lines(GymPresentation.hoursLines(gym.openingHours), "gym_hours_unknown") }
        PageCard(L("gp_price")) {
            lines(price.lines, "gym_price_unknown")
            if let note = price.note { SheetNote(note) }
        }
        PageCard(L("gp_services")) {
            VStack(spacing: 0) {
                service("gym_ic_autobelay", "gym_service_autobelay", gym.hasAutobelay)
                RowRule()
                service("gym_ic_gear_rental", "gym_service_gear", gym.hasGearRental)
                RowRule()
                service("gym_ic_kids", "gym_service_kids", gym.kidsFriendly)
                RowRule()
                service("gym_ic_beginner", "gym_service_beginner", gym.beginnerFriendly)
            }
        }
    }

    @ViewBuilder private func lines(_ all: [String], _ unknown: String) -> some View {
        if all.isEmpty { SheetNote(L(unknown)) } else {
            ForEach(all, id: \.self) { Text($0).font(.system(size: 15)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true) }
        }
    }

    /// Un servicio: lo hay, no lo hay o no se sabe.
    private func service(_ icon: String, _ label: String, _ value: KotlinBoolean?) -> some View {
        let yes = value?.boolValue == true
        return HStack(spacing: 12) {
            Image(icon).renderingMode(.template).resizable().scaledToFit().frame(width: 20, height: 20).foregroundStyle(yes ? Cumbre.terra : Cumbre.ink2)
            Text(L(label)).font(.system(size: 15)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
            Text(GymPresentation.serviceValue(value)).font(.system(size: 14, weight: value == nil ? .regular : .semibold)).foregroundStyle(yes ? Cumbre.ok : Cumbre.ink2)
        }
        .frame(minHeight: 46).accessibilityElement(children: .combine)
    }
}

/// Cómo se mide aquí: los colores de la sala, de fácil a difícil, con su rango de grado si se conoce; o por grado.
private struct GymScaleCard: View {
    let scale: GymScale?
    var body: some View {
        PageCard(L("gp_scale")) {
            if let scale, scale.isColors {
                FlowLayoutView(spacing: 12) {
                    ForEach(scale.levels, id: \.name) { level in
                        VStack(spacing: 4) {
                            Circle().fill(GymPresentation.color(hex: level.hex)).overlay(Circle().strokeBorder(Cumbre.rule, lineWidth: 1)).frame(width: 30, height: 30)
                            Text(GymPresentation.gradeRange(level.gradeFrom, level.gradeTo) ?? holdColorLabel(level.name)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
                        }
                    }
                }
                SheetNote(L("gym_scale_easy_hard"))
            } else { SheetNote(L(scale == nil ? "gym_unknown" : "gym_train_by_grade")) }
        }
    }
}

/// Lo último de la ficha: si alguien la ha confirmado y el crédito de OpenStreetMap (ODbL).
struct GymFooterNotes: View {
    let gym: Gym
    var body: some View {
        VStack(spacing: 0) {
            Text(GymPresentation.verificationText(gym.verification))
            Text(L("gym_osm_credit"))
        }
        .font(.system(size: 12)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.top, 4)
    }
}

/// Mejorar la ficha: mandar una foto o corregir un dato. Las dos cosas las revisa un admin antes de verse.
struct GymImproveCard: View {
    let gym: Gym
    let onFix: () -> Void
    @StateObject private var vm = GymReportViewModel()

    var body: some View {
        MenuCard {
            MenuRow(icon: "camera", label: L("gym_photo_add"), detail: L(note)) {
                guard vm.state != .sending else { return }
                presentSystemPhotoPicker(context: "gym-photo") { [vm] in
                    vm.sendCorrection(gymId: gym.id, issueCodes: [GymReportIssue.other.code], comment: "Foto de la comunidad", photo: $0)
                }
            }
            RowRule()
            MenuRow(icon: "pencil", label: L("gym_fix_cta"), action: onFix)
        }
    }

    private var note: String {
        switch vm.state {
        case .sent: return "gym_sent"
        case .failed: return "gym_send_error"
        case .sending: return "pr_sending"
        case .idle: return "gym_photo_own_only"
        }
    }
}

/// Editor de «Escala de colores o grados»: Colores | Grados y, con colores, tocarlos de fácil a difícil.
struct GymScaleEditor: View {
    @Binding var grades: Bool
    @Binding var picked: [String]

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            FieldLabel(L("gym_scale_title"))
            HStack(spacing: 6) {
                ChoicePill(L("gym_scale_colors"), !grades) { grades = false }
                ChoicePill(L("gym_scale_grades"), grades) { grades = true }
            }
            if !grades {
                SheetNote(L("gym_scale_pick"))
                FlowLayoutView(spacing: 10) { ForEach(GymScalePresets.shared.colors, id: \.name) { lv in swatch(lv) } }
                if picked.count < Int(GymScalePresets.shared.MIN_LEVELS) { SheetNote(L("gym_scale_need")) }
            }
        }
    }

    private func swatch(_ lv: GymScaleLevel) -> some View {
        let order = (picked.firstIndex(of: lv.name) ?? -1) + 1
        let light = lv.name == "blanco" || lv.name == "amarillo"
        return Button {
            if order > 0 { picked.removeAll { $0 == lv.name } } else { picked.append(lv.name) }
        } label: {
            Circle().fill(GymPresentation.color(hex: lv.hex)).frame(width: 40, height: 40)
                .overlay(Circle().stroke(order > 0 ? Cumbre.terraFill : Cumbre.rule, lineWidth: order > 0 ? 3 : 1))
                .overlay {
                    if order > 0 {
                        Text("\(order)").font(.system(size: 15, weight: .bold)).foregroundStyle(light ? Color.black : .white)
                    }
                }
        }
        .buttonStyle(.plain).accessibilityLabel(holdColorLabel(lv.name)).accessibilityAddTraits(order > 0 ? .isSelected : [])
    }
}
