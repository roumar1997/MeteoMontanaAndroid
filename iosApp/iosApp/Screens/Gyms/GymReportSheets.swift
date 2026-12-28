import SwiftUI
import Shared

private let gymIssueLabels: [(code: String, key: String)] = [
    ("IS_FREE", "gym_issue_free"), ("IS_PAID", "gym_issue_paid"), ("CLOSED", "gym_issue_closed"),
    ("IS_BOULDER", "gym_issue_boulder"), ("IS_ROPE", "gym_issue_rope"), ("WRONG_LOCATION", "gym_issue_location"),
    ("SCALE", "gym_issue_scale"), ("OTHER", "gym_issue_other")
]

/// «Corregir datos»: qué falla, comentario y foto si se quiere. Lo recibe un admin. Con «Escala» se abre el editor de
/// colores o grados. Gemela de `GymReportSheet` de Android.
struct GymReportSheet: View {
    let gym: Gym
    @StateObject private var vm = GymReportViewModel()
    @State private var issues = Set<String>()
    @State private var comment = ""
    @State private var scaleGrades = false
    @State private var picked = [String]()

    private var wantsScale: Bool { issues.contains(GymReportIssue.scale.code) }
    private var proposal: GymScale? { GymScalePresets.shared.proposal(type: scaleGrades ? .grades : .colors, pickedNames: picked) }

    var body: some View {
        FloatingSheet(title: L("gym_fix_title"), subtitle: gym.name) {
            VStack(alignment: .leading, spacing: 4) {
                FieldLabel(L("gym_fix_what"))
                FlowLayoutView(spacing: 6) {
                    ForEach(gymIssueLabels, id: \.code) { issue in ChoicePill(L(issue.key), issues.contains(issue.code)) { issues.formSymmetricDifference([issue.code]) } }
                }
                if wantsScale { GymScaleEditor(grades: $scaleGrades, picked: $picked) }
                FieldLabel(L("gym_comment"))
                SheetField(L("gym_comment_hint"), text: $comment, maxLines: 6)
                GymPhotoRow(vm: vm)
            }
        } footer: {
            GymSendBlock(vm: vm, enabled: (!issues.isEmpty || comment.nilIfBlank != nil) && (!wantsScale || proposal != nil)) {
                vm.sendCorrection(gymId: gym.id, issueCodes: issues, comment: comment, photo: vm.photo, scale: wantsScale ? proposal : nil)
            }
        }
        .modifier(CloseWhenSent(vm: vm))
    }
}

/// «Añadir un muro que falta»: nombre, tipo, modalidad y el punto del mapa. Se publica tras revisión.
struct GymNewSheet: View {
    let lat: Double
    let lon: Double
    @StateObject private var vm = GymReportViewModel()
    @State private var name = ""
    @State private var kind = GymKind.free
    @State private var boulder = false
    @State private var rope = false

    var body: some View {
        FloatingSheet(title: L("gym_new_title")) {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 12) {
                    MiniSatellite(lat: lat, lon: lon, side: 60)
                    SheetNote(L("gym_new_place_note"))
                }
                .padding(.vertical, 4)
                FieldLabel(L("gym_new_name"))
                SheetField(L("gym_new_name_hint"), text: $name).autocorrectionDisabled()
                FieldLabel(L("sb_gym_kind"))
                FlowLayoutView(spacing: 6) {
                    ChoicePill(L("gym_new_kind_free"), kind == .free) { kind = .free }
                    ChoicePill(L("gym_new_kind_municipal"), kind == .municipal) { kind = .municipal }
                    ChoicePill(L("gym_new_kind_commercial"), kind == .commercial) { kind = .commercial }
                }
                FieldLabel(L("sb_gym_climb"))
                FlowLayoutView(spacing: 6) {
                    ChoicePill(L("gym_disc_boulder"), boulder) { boulder.toggle() }
                    ChoicePill(L("gym_disc_rope"), rope) { rope.toggle() }
                }
                GymPhotoRow(vm: vm)
            }
        } footer: {
            GymSendBlock(vm: vm, enabled: name.nilIfBlank != nil) {
                vm.sendNewGym(name: name, lat: lat, lon: lon, kind: kind, boulder: boulder, rope: rope, photo: vm.photo)
            }
        }
        .modifier(CloseWhenSent(vm: vm))
    }
}

/// La foto elegida, a la vista, para no mandar otra sin querer.
private struct GymPhotoRow: View {
    @ObservedObject var vm: GymReportViewModel
    var body: some View {
        HStack(spacing: 10) {
            if let photo = vm.photo {
                Image(uiImage: photo).resizable().scaledToFill().allowsHitTesting(false).frame(width: 56, height: 56).clipShape(RoundedRectangle(cornerRadius: 12)).accessibilityHidden(true)
            }
            ChoicePill(L(vm.photo == nil ? "gym_add_photo" : "gym_change_photo"), false) { presentSystemPhotoPicker(context: "gym-report") { [vm] in vm.photo = $0 } }
            if vm.photo == nil { Text(L("gym_optional")).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
        }
        .padding(.top, 14)
    }
}

/// «Enviar», quién lo mira y cómo ha ido.
private struct GymSendBlock: View {
    @ObservedObject var vm: GymReportViewModel
    let enabled: Bool
    let onSend: () -> Void

    var body: some View {
        VStack(spacing: 6) {
            WideButton(L(vm.state == .sending ? "pr_sending" : "gym_send"), enabled: enabled && vm.state != .sending && vm.state != .sent, action: onSend)
            Text(L(vm.state == .sent ? "gym_sent" : (vm.state == .failed ? "gym_send_error" : "gym_review_note")))
                .font(.system(size: 13)).multilineTextAlignment(.center).foregroundStyle(vm.state == .failed ? Cumbre.bad : Cumbre.ink2)
        }
        .frame(maxWidth: .infinity)
    }
}

/// Enviado: se enseña la confirmación un momento y la hoja se cierra sola.
private struct CloseWhenSent: ViewModifier {
    @ObservedObject var vm: GymReportViewModel
    @Environment(\.dismiss) private var dismiss
    func body(content: Content) -> some View {
        content.task(id: vm.state) {
            guard vm.state == .sent else { return }
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            if !Task.isCancelled { dismiss() }
        }
    }
}
