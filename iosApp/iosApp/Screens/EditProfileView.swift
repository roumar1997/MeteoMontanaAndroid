import SwiftUI
import Shared

/// Mi perfil para cambiarlo. Los campos y sus reglas viven en `ProfileForm` (shared).
@MainActor
final class EditProfileViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var error: String?
    @Published private(set) var profile: PrivateProfile?
    @Published var name = ""
    @Published var username = ""
    @Published var bio = ""
    @Published var isPrivate = false
    @Published var gender = Gender.unspecified
    @Published private(set) var saving = false
    @Published private(set) var saved = false
    /// No se ha podido guardar: lo escrito sigue ahí.
    @Published var failure: String?
    private let c = AppDependencies.shared.container

    func load() async {
        loading = true
        error = nil
        defer { loading = false }
        do {
            let p = try await c.getMyProfile.invoke()
            let f = ProfileForm.companion.of(p: p)
            profile = p
            (name, username, bio, isPrivate, gender) = (f.name, f.username, f.bio, f.isPrivate, f.gender)
        } catch { self.error = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
    }

    private var form: ProfileForm { ProfileForm(name: name, username: username, bio: bio, isPrivate: isPrivate, gender: gender) }
    /// Hay algo escrito sin guardar. La foto no cuenta: se guarda sola.
    var changed: Bool { profile.map { !saved && form != ProfileForm.companion.of(p: $0) } ?? false }

    func save() async {
        guard !saving else { return }
        saving = true
        failure = nil
        defer { saving = false }
        do {
            _ = try await c.updateMyProfile.invoke(req: form.request())
            saved = true
        } catch { failure = ErrorPresenter.friendly(error, fallback: L("error_unknown")) }
    }

    /// La foto se guarda aparte: solo se vuelve a leer su dirección, sin tocar lo que se esté escribiendo.
    func photoChanged() async { if let p = try? await c.getMyProfile.invoke() { profile = p } }
}

/// Editar perfil: foto, nombre, usuario, sobre ti, si es privado y el género (que no ve nadie). Gemela de `EditProfileScreen.kt`.
struct EditProfileView: View {
    @StateObject private var vm = EditProfileViewModel()
    @State private var gear = false
    @State private var asking = false
    @Environment(\.dismiss) private var dismiss
    private let maxBio = Int(ProfileForm.companion.MAX_BIO)

    var body: some View {
        FullPage(title: L("profile_edit"), onClose: { if vm.changed { asking = true } else { dismiss() } }) { EmptyView() } content: {
            if let p = vm.profile {
                photo(p)
                texts
                PageCard { SwitchRow(L("ac_private"), L("ac_private_note"), vm.isPrivate) { vm.isPrivate = $0 } }
                genderCard
                MenuCard { MenuRow(icon: "backpack", label: L("pf_gear")) { gear = true } }
                PageNote(L("ac_grade_note"))
            } else { LoadNotice(loading: vm.loading, error: vm.error) { await vm.load() } }
        } footer: {
            if vm.profile != nil { WideButton(L(vm.saving ? "ac_saving" : "ac_save"), enabled: !vm.saving) { Task { await vm.save() } } }
        }
        .toolbar(.hidden, for: .navigationBar)
        .confirmsDiscard(vm.changed, asking: $asking) { dismiss() }
        .navigationDestination(isPresented: $gear) { MyGearPage() }
        .task { if vm.profile == nil { await vm.load() } }
        .onChange(of: vm.saved) { _, saved in if saved { dismiss() } }
        .failureSheet($vm.failure)
    }

    private func photo(_ p: PrivateProfile) -> some View {
        PageCard {
            ProfilePhoto(person: ProfilePerson(uid: p.uid, own: true, name: p.displayName ?? "", handle: p.username ?? "",
                                               photoUrl: p.photoUrl?.nilIfBlank ?? AppDependencies.shared.authBridge.currentPhotoUrl()),
                         size: 112, asButton: true) { Task { await vm.photoChanged() } }
                .frame(maxWidth: .infinity)
        }
    }

    private var texts: some View {
        PageCard {
            FieldLabel(L("ac_name"))
            SheetField(L("ac_name_hint"), text: $vm.name)
            FieldLabel(L("ac_username"))
            SheetField(L("edit_profile_screen_v2_ej_ana_escaladora"), text: Binding(get: { vm.username }, set: { vm.username = ProfileForm.companion.cleanUsername(typed: $0) }))
                .textInputAutocapitalization(.never).autocorrectionDisabled()
            FieldLabel("\(L("ac_about")) · \(vm.bio.count)/\(maxBio)")
            SheetField(L("edit_profile_screen_cuentate_en_una_linea"), text: Binding(get: { vm.bio }, set: { vm.bio = String($0.prefix(maxBio)) }), maxLines: 4)
        }
    }

    private var genderCard: some View {
        PageCard(L("ac_gender")) {
            FlowLayoutView(spacing: 6) {
                ForEach([(Gender.woman, "ac_woman"), (.man, "ac_man"), (.other, "ac_other"), (.unspecified, "pf_rather_not")], id: \.1) { g, label in
                    ChoicePill(L(label), vm.gender == g) { vm.gender = g }
                }
            }
            SheetNote(L("ac_gender_note"))
        }
    }
}

/// Cargando una página o, si ha fallado, el motivo con «Reintentar».
struct LoadNotice: View {
    let loading: Bool
    let error: String?
    let onRetry: () async -> Void
    var body: some View {
        if let error, !loading {
            EmptyNotice(icon: "arrow.clockwise", title: L("dy_failed"), note: error)
            WideButton(L("dy_retry"), look: .soft) { Task { await onRetry() } }.frame(maxWidth: 240)
        } else { ProgressView().tint(Cumbre.terra).frame(maxWidth: .infinity).padding(.top, 60) }
    }
}

extension View {
    /// Lo que no se ha podido hacer, con su porqué.
    func failureSheet(_ message: Binding<String?>) -> some View {
        sheet(isPresented: Binding(get: { message.wrappedValue != nil }, set: { if !$0 { message.wrappedValue = nil } })) {
            FloatingSheet(title: L("ac_failed")) { SheetNote(message.wrappedValue ?? "") }
        }
    }
}
