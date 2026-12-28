import SwiftUI
import Shared

/// Cerrar sesión y borrar la cuenta. Solo se sale si el servidor la ha borrado de verdad.
@MainActor
final class AccountExitModel: ObservableObject {
    @Published private(set) var deleting = false
    @Published var deleteFailed = false
    private let c = AppDependencies.shared.container

    func signOut() async {
        await PushManager.shared.forgetToken()
        c.localCacheCleaner?.clearServerCaches()
        AppDependencies.shared.authBridge.signOut {}
    }

    func deleteAccount() async {
        guard !deleting else { return }
        deleting = true
        defer { deleting = false }
        do {
            _ = try await c.deleteMyAccount.invoke()
            await signOut()
        } catch { deleteFailed = true }
    }
}

/// Ajustes: yo, mi actividad, cómo se comporta la app y la sesión. Gemela de `ProfileSettingsScreen.kt`.
struct ProfileSettingsView: View {
    private enum Page: Hashable { case edit, saved, contributions, requests, weather, homeGym }
    private enum Ask: Identifiable { case signOut, delete, language, suggest; var id: Self { self } }

    @StateObject private var me = ProfileModel()
    @StateObject private var exit = AccountExitModel()
    @ObservedObject private var lang = LanguageManager.shared
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @AppStorage("guides_enabled") private var guides = true
    @State private var page: Page?
    @State private var ask: Ask?
    @State private var hintsBack = false
    @State private var homeGym: String?
    @Environment(\.dismiss) private var dismiss

    private let languages = [("system", "language_system"), ("es", "language_es"), ("en", "language_en")]

    var body: some View {
        FullPage(L("pf_settings"), onClose: { dismiss() }) {
            meCard
            MenuTitle(L("pf_section_activity"))
            MenuCard {
                MenuRow(icon: "arrow.down.circle", label: L("profile_saved_schools")) { page = .saved }
                RowRule()
                MenuRow(icon: "mappin.and.ellipse", label: L("sb_my_proposals")) { page = .contributions }
                if me.profile?.isPublic == false {
                    RowRule()
                    MenuRow(icon: "person.badge.plus", label: L("profile_follow_requests")) { page = .requests }
                }
            }
            MenuTitle(L("pf_section_prefs"))
            MenuCard { preferences }
            PageCard { SwitchRow(L("guides_toggle_title"), L("guides_toggle_hint"), guides) { guides = $0 } }
            MenuCard { MenuRow(icon: "exclamationmark.bubble", label: L("help_sheet_v2_sugerir_algo_reportar_un_fallo")) { ask = .suggest } }
            WideButton(L("pf_sign_out"), look: .soft, enabled: !exit.deleting) { ask = .signOut }.padding(.top, 6)
            WideButton(L(exit.deleting ? "pf_deleting" : "pf_delete_account"), look: .danger, enabled: !exit.deleting) { ask = .delete }
            about
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationDestination(item: $page) { screen($0) }
        .task { await me.load() }
        .onAppear { homeGym = HomeGymModel.savedName() }
        .sheet(item: $ask) { sheet($0) }
        .sheet(isPresented: $exit.deleteFailed) { FloatingSheet(title: L("pf_delete_failed")) { SheetNote(L("pf_delete_failed_note")) } }
    }

    @MainActor @ViewBuilder private func screen(_ page: Page) -> some View {
        switch page {
        case .edit: EditProfileView()
        case .saved: SavedSchoolsView()
        case .contributions: MyProposalsView()
        case .requests: FollowRequestsView()
        case .weather: WeekendAlertView()
        case .homeGym: HomeGymPage()
        }
    }

    /// Quién soy y cambiarlo.
    private var meCard: some View {
        PageCard {
            HStack(spacing: 12) {
                AvatarCircle(url: me.person?.photoUrl, size: 42, uid: me.person?.uid, name: me.person?.name)
                TwoLines(me.person?.name.nilIfBlank ?? L("pf_section_you"), me.person.map { "@\($0.handle)" } ?? "")
                FloatingPill(L("profile_edit")) { page = .edit }
            }
        }
    }

    @ViewBuilder private var preferences: some View {
        MenuRow(icon: "bell", label: L("profile_weather_alert")) { page = .weather }
        RowRule()
        MenuRow(icon: "globe", label: L("settings_language"), detail: languages.first { $0.0 == lang.choice }.map { L($0.1) }) { ask = .language }
        if flags.flags.isGymsEnabled {
            RowRule()
            MenuRow(icon: "house", label: L("pf_home_gym"), detail: homeGym ?? L("pf_home_gym_none")) { page = .homeGym }
        }
        RowRule()
        MenuRow(icon: "questionmark.circle", label: L("profile_show_hints"), detail: hintsBack ? L("profile_screen_v3_pistas_reactivadas") : nil) {
            Hints.resetAll()
            hintsBack = true
        }
    }

    @ViewBuilder private func sheet(_ a: Ask) -> some View {
        switch a {
        case .signOut:
            // Un toque sin querer no debe echar a nadie (Álvaro, 2026-12-25).
            ConfirmSheet(title: L("pf_sign_out_ask"), text: L("pf_sign_out_note"), confirm: L("pf_sign_out")) {
                // Al salir se quita toda la pantalla: antes se tiene que ir la hoja.
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { Task { await exit.signOut(); dismiss() } }
            }
        case .delete:
            ConfirmSheet(title: L("profile_screen_eliminar_tu_cuenta"), text: L("profile_screen_se_borraran_tu_perfil"), confirm: L("pf_delete_account")) {
                Task { await exit.deleteAccount() }
            }
        case .suggest: SuggestionSheet()
        case .language:
            FloatingSheet(title: L("settings_language")) {
                ForEach(languages, id: \.0) { value, label in
                    SheetAction(icon: value == lang.choice ? "checkmark.circle" : "circle", label: L(label)) {
                        ask = nil
                        // Al cambiar se vuelve a pintar toda la app: antes se tiene que ir la hoja.
                        if value != lang.choice { DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { lang.choice = value } }
                    }
                }
            }
        }
    }

    /// Qué versión es (sin esto, «no me ha llegado el arreglo» y «no está arreglado» no se distinguen) y de quién son los datos.
    private var about: some View {
        let info = Bundle.main.infoDictionary
        let version = info?["CFBundleShortVersionString"] as? String ?? "?", build = info?["CFBundleVersion"] as? String ?? "?"
        let staging = AppConfig.apiBaseUrl.contains("staging") ? " · staging" : ""
        return VStack(spacing: 3) {
            Text("Cumbre \(version) (\(build)) · \(BuildFlags.buildStamp)\(staging)")
            Text(L("gym_osm_credit"))
        }
        .font(.system(size: 12)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center).padding(.top, 4)
    }
}
