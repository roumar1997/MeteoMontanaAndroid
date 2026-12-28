import Shared
import SwiftUI

/// Lo que se abre encima de una quedada: como mucho una cosa.
private enum DetailSheet: Identifiable {
    case gear, description, report, leave, delete, kick(MeetupMember)
    var id: String {
        switch self {
        case .gear: return "gear"
        case .description: return "description"
        case .report: return "report"
        case .leave: return "leave"
        case .delete: return "delete"
        case .kick(let m): return "kick_\(m.uid)"
        }
    }
}

/// A dónde se sale desde una quedada.
private enum DetailExit: Hashable {
    case chat(String, String), school(String), gym(Int64), person(String)
}

/// Una quedada por dentro: dónde, cuándo, qué material hay o falta y quién va. Gemela de `MeetupDetailScreen.kt`.
struct MeetupDetailView: View {
    let meetupId: String
    @StateObject private var vm = MeetupDetailViewModel()
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @State private var sheet: DetailSheet?
    @State private var exit: DetailExit?

    var body: some View {
        Group {
            if let meetup = vm.shown { page(meetup) } else { empty }
        }
        .toolbar(.hidden, for: .navigationBar)
        .task { if vm.meetup == nil { await vm.load(id: meetupId) } else { await vm.refresh() } }
        .onChange(of: scenePhase) { _, phase in if phase == .active { Task { await vm.refresh() } } }
        .onChange(of: vm.gone) { _, gone in if gone { dismiss() } }
        .navigationDestination(item: $exit) { exit in
            switch exit {
            case .chat(let id, let name): GroupChatView(convId: id, groupName: name)
            case .school(let id): SchoolDetailLoaderView(schoolId: id)
            case .gym(let id): GymDetailView(gymId: id)
            case .person(let uid): PublicProfileView(uid: uid)
            }
        }
        .sheet(isPresented: $vm.womenOnly, onDismiss: { Task { await vm.refreshMe() } }) { GenderGateSheet() }
    }

    private var empty: some View {
        FullPage(title: L("meetup_detail_title"), onClose: { dismiss() }) { EmptyView() } content: {
            if vm.loading {
                ForEach(0..<3, id: \.self) { _ in SkeletonCard().shimmer().floatingCard() }
            } else {
                MessageCard(title: L("meetup_detail_screen_v2_no_se_pudo_cargar_la"), text: vm.failure, action: L("common_retry")) { Task { await vm.load(id: meetupId) } }
            }
        } footer: { EmptyView() }
    }

    private func page(_ meetup: Meetup) -> some View {
        let kick: ((MeetupMember) -> Void)? = vm.mine ? { sheet = .kick($0) } : nil
        return FullPage(title: MeetupTitle.shared.own(name: meetup.name, place: meetup.placeName ?? meetup.schoolName) ?? L("meetup_detail_title"), onClose: { dismiss() }) {
            FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("common_share")) {
                shareItems([MeetupShareText.shared.of(name: meetup.name, place: meetup.placeName ?? meetup.schoolName, days: meetup.days, link: vm.inviteLink,
                                                      lang: LanguageManager.shared.effectiveCode)])
            }
            .frame(width: 44)
            if !vm.mine { FloatingHeaderIcon(icon: "flag", label: L("common_report")) { sheet = .report }.frame(width: 44) }
        } content: {
            if let url = meetup.photoUrl.flatMap({ URL(string: $0) }) {
                Color.clear.aspectRatio(16 / 9, contentMode: .fit).overlay {
                    CachedImage(url: url) { $0.resizable().scaledToFill().allowsHitTesting(false) } placeholder: { Cumbre.paper }
                }
                .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
            }
            MeetupPlaceCard(meetup: meetup, distanceKm: vm.distanceKm, score: meetup.days.lazy.compactMap { vm.scores[$0] }.first, spot: vm.spot) {
                exit = meetup.gymId.map { DetailExit.gym($0.int64Value) } ?? .school(meetup.schoolId)
            }
            MeetupWhenCard(days: meetup.days.sorted(), scores: vm.scores)
            MeetupDescriptionCard(text: meetup.descriptionText, editable: vm.mine) { sheet = .description }
            MeetupGearCard(meetup: meetup, canEdit: vm.inside) { sheet = .gear }
            MeetupPeopleCard(meetup: meetup, myUid: vm.myUid, onOpen: { exit = .person($0) }, onKick: kick)
            if vm.mine {
                Button { sheet = .delete } label: {
                    Text(L("meetup_detail_delete")).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.bad)
                        .frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        } footer: {
            VStack(spacing: 8) {
                if let failure = vm.failure { said(failure, Cumbre.bad) } else if let notice = vm.notice { said(notice, Cumbre.ok) }
                footer(meetup)
            }
        }
        .sheet(item: $sheet) { sheetView($0, meetup) }
    }

    private func said(_ text: String, _ color: Color) -> some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(color).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
    }

    /// Apuntarse, o el chat y salir si ya se está dentro.
    @ViewBuilder private func footer(_ meetup: Meetup) -> some View {
        if vm.inside {
            HStack(spacing: 8) {
                if !vm.mine { WideButton(L("fl_meetup_leave"), look: .soft, enabled: !vm.busy) { sheet = .leave } }
                if !meetup.conversationId.isEmpty {
                    WideButton(L("fl_meetup_chat"), icon: "bubble.left.and.bubble.right") { exit = .chat(meetup.conversationId, meetup.name) }
                }
            }
        } else if meetup.isFull {
            WideButton(L("fl_meetup_is_full"), look: .soft, enabled: false) {}
        } else if meetup.privacy == "WOMEN" && !vm.isWoman {
            SheetNote(L("meetup_detail_screen_solo_pueden_unirse_personas"))
        } else {
            WideButton(L(vm.busy ? "fl_meetup_joining" : "fl_meetup_join"), enabled: !vm.busy, icon: "plus", action: vm.join)
        }
    }

    @ViewBuilder private func sheetView(_ s: DetailSheet, _ meetup: Meetup) -> some View {
        switch s {
        case .gear:
            EditGearSheet(discipline: meetup.discipline, currentGearJson: meetup.members.first { $0.uid == vm.myUid }?.gearJson, gym: meetup.isGymMeetup,
                          placeName: meetup.placeName ?? meetup.schoolName, members: meetup.members, myUid: vm.myUid, onSave: vm.saveGear)
        case .description:
            EditMeetupDescriptionSheet(vm: vm, text: meetup.descriptionText ?? "")
        case .report:
            FloatingSheet(title: L("meetup_detail_screen_v2_denunciar_quedada")) {
                SheetNote(L("meetup_detail_screen_v2_selecciona_el_motivo"))
                ForEach([("SPAM", "report_dialog_v3_spam_o_publicidad"), ("INAPPROPRIATE", "meetup_detail_report_reason_inappropriate"),
                         ("HARASSMENT", "meetup_detail_report_reason_harassment"), ("OTHER", "report_dialog_v3_otro_motivo")], id: \.0) { code, key in
                    SheetAction(icon: "flag", label: L(key)) { sheet = nil; vm.report(code) }
                }
            } footer: { EmptyView() }
        case .leave:
            ConfirmSheet(title: L("meetup_detail_screen_v2_salir_de_la_quedada"), text: L("meetup_detail_screen_seguro_que_quieres_salir"),
                         confirm: L("fl_meetup_leave"), onConfirm: vm.leave)
        case .delete:
            ConfirmSheet(title: L("meetup_detail_delete"), text: L("meetup_detail_delete_confirm"), confirm: L("meetup_detail_screen_v2_eliminar"), onConfirm: vm.delete)
        case .kick(let m):
            ConfirmSheet(title: L("meetup_detail_screen_v2_expulsar_participante"), text: L("meetup_detail_screen_v2_expulsar_a_1_s", m.displayName ?? m.username ?? ""),
                         confirm: L("meetup_detail_kick")) { vm.kick(m.uid) }
        }
    }
}

/// Escribir los detalles: hora, punto de encuentro, nivel… Se cierra cuando se ha guardado.
private struct EditMeetupDescriptionSheet: View {
    @ObservedObject var vm: MeetupDetailViewModel
    @State var text: String
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        FloatingSheet(title: L("meetup_detail_screen_v2_detalles_de_la_quedada")) {
            SheetField(L("meetup_detail_screen_v2_material_nivel_punto_de_encuentro"), text: $text, maxLines: 8)
            if let failure = vm.failure { Text(failure).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).padding(.top, 8) }
        } footer: {
            WideButton(L(vm.busy ? "ac_saving" : "fl_save"), enabled: !vm.busy) {
                vm.saveDescription(text.trimmingCharacters(in: .whitespacesAndNewlines)) { dismiss() }
            }
        }
    }
}
