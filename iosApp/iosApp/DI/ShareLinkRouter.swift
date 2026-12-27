import Foundation
import SwiftUI
import Shared

/// Router de enlaces compartidos (Universal Links).
/// Rutas: /s/e/{escuela} (abre la escuela) y /s/v/{escuela}/{lineId}
/// (abre la escuela con la piedra/vía desplegada, como el deep-link del diario).
/// `target` es lo pedido y aún sin abrir: lo abre `opensLinks()` cuando la app está dentro, con la sesión iniciada.
@MainActor
final class ShareLinkRouter: ObservableObject {
    static let shared = ShareLinkRouter()

    /// Pantallas de la app a las que lleva un aviso y que no son de nadie ni de una escuela en concreto.
    enum Page: Hashable {
        case inbox, followRequests, proposals, myProfile
        case compare([String])

        init?(targetType: String?, targetId: String?) {
            switch targetType {
            // Mensajes del equipo, avisos y denuncias revisadas: se leen en la bandeja.
            case "notifications", "team", "warning", "report": self = .inbox
            case "follow_request": self = .followRequests
            case "submission", "contribution": self = .proposals
            case "profile": self = .myProfile
            case "compare":
                let ids = (targetId ?? "").split(separator: ",").map(String.init)
                guard !ids.isEmpty else { return nil }
                self = .compare(ids)
            default: return nil
            }
        }
    }

    struct Target: Identifiable {
        var page: Page? = nil
        var school: School? = nil
        /// La escuela que se pide; se carga al abrirla.
        var schoolId: String? = nil
        var viaId: String? = nil
        var meetupId: String? = nil
        var userHandle: String? = nil
        var openAdminReports: Bool = false   // push de denuncia → panel DENUNCIAS
        var openAdminContributions: Bool = false // push de propuesta → panel PROPUESTAS
        var feedPostId: String? = nil        // push "feed_post" → detalle del post
        var chatPeerUid: String? = nil       // push "chat"/"message" → conversación 1-a-1
        var chatPeerName: String? = nil      // nombre del remitente (title del push)
        var groupChatId: String? = nil       // push "group" → chat de grupo (convId)
        var groupChatName: String? = nil     // nombre del grupo (title del push)
        var id: String {
            var parts: [String] = []
            parts.append(school?.id ?? schoolId ?? "")
            parts.append(viaId ?? "")
            parts.append(meetupId ?? "")
            parts.append(userHandle ?? "")
            parts.append(openAdminReports ? "admin" : "")
            parts.append(openAdminContributions ? "adminc" : "")
            parts.append(feedPostId ?? "")
            parts.append(chatPeerUid ?? "")
            parts.append(groupChatId ?? "")
            parts.append(page.map { "\($0)" } ?? "")
            return parts.joined(separator: "|")
        }
    }

    @Published var target: Target? = nil

    /// Escuela pedida desde el asistente: se abre DENTRO de la pestaña Escuelas, con la barra de pestañas a la vista
    /// (igual que Android), en vez de a pantalla completa como los enlaces compartidos.
    @Published var tabSchoolRequest: Target? = nil

    func openSchoolInTabs(id: String, viaId: String? = nil) async {
        guard let ready = await withSchool(Target(schoolId: id, viaId: viaId)) else { return }
        // Preguntando desde una escuela abierta por un enlace, la pestaña queda debajo: se abre encima.
        if LinkedScreens.showing { target = ready } else { tabSchoolRequest = ready }
    }

    /// Con su escuela ya cargada, si pide una; nil si no se ha podido cargar, y se dice.
    func withSchool(_ target: Target) async -> Target? {
        guard target.school == nil, let id = target.schoolId else { return target }
        guard let school = await reporting(L("pp_open_failed"), { try await AppDependencies.shared.container.getSchoolById.invoke(id: id) }) else { return nil }
        var ready = target
        ready.school = school
        return ready
    }

    /// True si la URL era nuestra (consumida); false → que la maneje otro.
    func handle(_ url: URL) -> Bool {
        let seg = url.pathComponents.filter { $0 != "/" }
        guard seg.first == "s", seg.count >= 3 else { return false }
        switch seg[1] {
        case "e", "v":
            let schoolId = seg[2]
            let viaId = (seg[1] == "v" && seg.count >= 4) ? seg[3] : nil
            target = Target(schoolId: schoolId, viaId: viaId)
            return true
        case "q":
            // Invitación a quedada: guarda el token para que el join lo use
            // (salta FOLLOWERS; los "no mixto" siguen exigiendo género).
            let meetupId = seg[2]
            let token = URLComponents(url: url, resolvingAgainstBaseURL: false)?
                .queryItems?.first(where: { $0.name == "i" })?.value
            PendingMeetupInvite.shared.set(meetupId: meetupId, token: token)
            target = Target(meetupId: meetupId)
            return true
        case "u":
            // Perfil compartido: /s/u/{username o uid} — el backend acepta ambos.
            target = Target(userHandle: seg[2])
            return true
        case "p":
            // Publicación del feed compartida: /s/p/{postId}.
            target = Target(feedPostId: seg[2])
            return true
        default:
            return false
        }
    }
}
