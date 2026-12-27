import Shared
import SwiftUI
import UIKit

/// Lo que piden un aviso o un enlace, abierto encima de lo que haya. Va por UIKit porque iOS descarta sin avisar una pantalla de SwiftUI
/// pedida mientras hay otra puesta (una hoja, la cámara, un formulario); así se abre igual y, al cerrarla, lo de debajo sigue como estaba.
@MainActor
enum LinkedScreens {
    /// Hay una de estas a la vista: lo siguiente que se abra tiene que ir encima, no debajo.
    static var showing: Bool { topPresentedViewController() is LinkedHost }

    static func show(_ target: ShareLinkRouter.Target, assistant: AssistantViewModel) {
        Presenting.whenFree(show: { top in
            // Dos toques en el mismo aviso: ya está abierto.
            if (top as? LinkedHost)?.targetId == target.id { return }
            let before = assistant.contextSchoolId
            let host = LinkedHost(targetId: target.id)
            host.onClosed = { assistant.contextSchoolId = before }
            host.rootView = AnyView(
                LinkedScreen(target: target) { [weak host] in host?.dismiss(animated: true) }
                    .scrollDismissesKeyboard(.interactively)
                    .environmentObject(assistant)
                    .environment(\.locale, LanguageManager.shared.locale)
            )
            assistant.contextSchoolId = target.school?.id
            top.present(host, animated: true)
        })
    }
}

private final class LinkedHost: UIHostingController<AnyView> {
    let targetId: String
    var onClosed: () -> Void = {}

    init(targetId: String) {
        self.targetId = targetId
        super.init(rootView: AnyView(EmptyView()))
        modalPresentationStyle = .fullScreen
    }

    @available(*, unavailable)
    required dynamic init?(coder: NSCoder) { fatalError("init(coder:) no se usa") }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        if isBeingDismissed { onClosed() }
    }
}

private struct LinkedScreen: View {
    let target: ShareLinkRouter.Target
    let close: () -> Void

    var body: some View {
        // Estas dos ya traen su propia navegación y su botón de cerrar.
        switch target.page {
        case .myProfile: AccountView()
        case .compare(let ids): LinkedCompare(ids: ids)
        default: stack
        }
    }

    private var stack: some View {
        NavigationStack {
            screen.toolbar {
                ToolbarItem(placement: .topBarLeading) { Button(L("common_close"), action: close).foregroundStyle(Cumbre.terra) }
            }
        }
        // El asistente también sale sobre la escuela abierta, para seguir preguntando sin perder la conversación.
        .overlay { if target.school != nil { LinkedSchoolBubble() } }
    }

    @ViewBuilder private var screen: some View {
        if let school = target.school {
            SchoolDetailView(school: school, openVia: target.viaId)
        } else if let meetupId = target.meetupId {
            MeetupDetailView(meetupId: meetupId)
        } else if let handle = target.userHandle {
            // El endpoint /api/users/{...} acepta uid o username.
            PublicProfileView(uid: handle)
        } else if target.openAdminReports {
            AdminView(openDenuncias: true)
        } else if target.openAdminContributions {
            AdminView(openDenuncias: false)
        } else if let postId = target.feedPostId {
            FeedPostDetailView(postIdString: postId)
        } else if let peerUid = target.chatPeerUid {
            ChatView(otherUid: peerUid, otherName: target.chatPeerName ?? "")
        } else if let convId = target.groupChatId {
            GroupChatView(convId: convId, groupName: target.groupChatName ?? "")
        } else if target.page == .inbox {
            NotificationsView()
        } else if target.page == .followRequests {
            FollowRequestsView()
        } else if target.page == .proposals {
            MyProposalsView()
        }
    }
}

/// «Este finde»: el aviso trae los ids de las escuelas y hay que traerlas para compararlas.
private struct LinkedCompare: View {
    let ids: [String]
    @Environment(\.dismiss) private var dismiss
    @State private var schools: [School] = []
    @State private var error: String?
    @State private var loading = true

    var body: some View {
        Group {
            if schools.isEmpty {
                FullPage(L("compare_title"), onClose: { dismiss() }) { LoadNotice(loading: loading, error: error) { await load() } }
            } else { CompareView(schools: schools) }
        }
        .task { if schools.isEmpty { await load() } }
    }

    private func load() async {
        loading = true
        error = nil
        var found: [School] = []
        var problem: Error?
        for id in ids {
            do { found.append(try await AppDependencies.shared.container.getSchoolById.invoke(id: id)) } catch { problem = error }
        }
        if found.isEmpty, let problem { error = ErrorPresenter.friendly(problem, fallback: L("error_unknown")) }
        schools = found
        loading = false
    }
}

/// Va en la app ya abierta, con la sesión iniciada: lo que se pida antes (en el acceso o la bienvenida) espera a que se entre.
private struct OpensLinks: ViewModifier {
    @EnvironmentObject private var assistant: AssistantViewModel
    @ObservedObject private var router = ShareLinkRouter.shared

    func body(content: Content) -> some View {
        content
            .onAppear(perform: open)
            .onChange(of: router.target?.id) { _, _ in open() }
    }

    private func open() {
        guard let target = router.target else { return }
        router.target = nil
        Task { if let ready = await router.withSchool(target) { LinkedScreens.show(ready, assistant: assistant) } }
    }
}

extension View {
    func opensLinks() -> some View { modifier(OpensLinks()) }
}
