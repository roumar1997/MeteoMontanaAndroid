import SwiftUI
import Shared

// «Aquí» en una escuela o un rocódromo: quién hay, marcarse y quitarse. Gemelo de `PlacePresenceViewModel.kt` y
// `PresenceUi.kt`. Marcarse pide estar cerca (5 km en una escuela, 2 km en un rocódromo): lo comprueba el servidor.

@MainActor
final class PlacePresenceModel: ObservableObject {
    @Published private(set) var people: [SchoolPresence] = []
    @Published private(set) var here = false
    @Published private(set) var busy = false
    /// false hasta la primera respuesta.
    @Published private(set) var loaded = false
    /// El aviso de privacidad sale la primera vez que alguien se marca.
    @Published var askingPrivacy = false

    let place: PresencePlace
    private let name: String
    private let presence = AppDependencies.shared.container.presence
    var myUid: String? { AppDependencies.shared.authBridge.currentUid() }

    private static let privacySeen = "presence.privacy_seen"

    init(place: PresencePlace, name: String) {
        self.place = place
        self.name = name
    }

    func load(quiet: Bool = false) async {
        do {
            let list = try await presence.get.execute(place: place)
            people = list
            here = list.contains { $0.uid == myUid }
            loaded = true
        } catch is CancellationError {
        } catch {
            if !quiet { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("here_error_load"))) }
        }
    }

    /// Botón «Aquí»: quitarse, o marcarse tras leer una vez quién lo va a ver.
    func tap() {
        guard !busy else { return }
        if here { Task { await leave() } }
        else if UserDefaults.standard.bool(forKey: Self.privacySeen) { Task { await arrive() } }
        else { askingPrivacy = true }
    }

    func acceptPrivacy() {
        UserDefaults.standard.set(true, forKey: Self.privacySeen)
        askingPrivacy = false
        Task { await arrive() }
    }

    private func arrive() async {
        busy = true
        defer { busy = false }
        guard let at = await currentPlace() else { ErrorPresenter.shared.show(L("here_no_location")); return }
        do {
            _ = try await presence.mark.execute(place: place, lat: at.lat, lon: at.lon)
            here = true
            presence.chatLog?.join(place: place, name: name, now: Int64(Date().timeIntervalSince1970 * 1000))
            ErrorPresenter.shared.show(L("here_on"), error: false)
            await refreshKeeping(here: true)
        } catch {
            if let far = (error as NSError).userInfo["KotlinException"] as? TooFarFromPlaceException {
                ErrorPresenter.shared.show(L("here_too_far", Int(far.place.radiusKm)))
            } else {
                ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("here_error_mark")))
            }
        }
    }

    private func leave() async {
        busy = true
        defer { busy = false }
        do {
            try await presence.clear.execute(place: place)
            here = false
            ErrorPresenter.shared.show(L("here_off"), error: false)
            await refreshKeeping(here: false)
        } catch {
            ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: L("here_error_clear")))
        }
    }

    /// Tras marcarse manda lo que se acaba de hacer: la lista puede llegar un momento antes que el cambio.
    private func refreshKeeping(here mine: Bool) async {
        await load(quiet: true)
        here = mine
        if !mine { people.removeAll { $0.uid == myUid } }
    }

    private func currentPlace() async -> UserLocation? {
        let bridge = AppDependencies.shared.locationBridge
        if !bridge.hasPermission() {
            bridge.requestPermission()
            for _ in 0..<60 where !bridge.hasPermission() && !bridge.isDeniedOrRestricted() {
                try? await Task.sleep(nanoseconds: 500_000_000)
            }
        }
        guard bridge.hasPermission() else { return nil }
        return await withCheckedContinuation { done in
            var answered = false
            bridge.current { at in
                guard !answered else { return }
                answered = true
                done.resume(returning: at)
            }
        }
    }
}

/// «Aquí»: verde cuando ya estás marcado.
struct HereButton: View {
    @ObservedObject var model: PlacePresenceModel
    var body: some View {
        Button { model.tap() } label: {
            HStack(spacing: 5) {
                Image(systemName: model.here ? "checkmark" : "mappin").font(.system(size: 13, weight: .bold))
                Text(L("here_button")).font(.system(size: 13.5, weight: .bold)).lineLimit(1)
            }
            .fixedSize().foregroundStyle(.white).padding(.horizontal, 14).frame(minHeight: 38)
            .background(model.here ? Color(red: 0.18, green: 0.545, blue: 0.29) : Cumbre.terraFill, in: Capsule())
            .opacity(model.busy ? 0.5 : 1)
        }
        .buttonStyle(.plain).disabled(model.busy).accessibilityAddTraits(model.here ? .isSelected : [])
    }
}

/// Quién verá que estás aquí. Sale la primera vez.
struct HerePrivacySheet: View {
    let onAccept: () -> Void
    var body: some View {
        FloatingSheet(title: L("here_privacy_title")) { SheetNote(L("here_privacy_body")) } footer: {
            WideButton(L("here_privacy_ok"), action: onAccept)
        }
    }
}

/// Quién está aquí; tocar a alguien abre su chat.
struct PresencePeopleSheet: View {
    let people: [SchoolPresence]
    let myUid: String?
    let onOpenChat: (SchoolPresence) -> Void
    var body: some View {
        FloatingSheet(title: L("here_sheet_title")) {
            if people.isEmpty { SheetNote(L("here_sheet_empty")) }
            ForEach(people, id: \.uid) { p in
                let me = p.uid == myUid
                Button { onOpenChat(p) } label: {
                    HStack(spacing: 12) {
                        AvatarCircle(url: p.photoUrl, size: 40, uid: p.uid, name: p.shownName)
                        Text(me ? L("here_me") : p.shownName).font(.system(size: 15.5, weight: .medium)).foregroundStyle(Cumbre.ink)
                            .lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
                        if !me { Image(systemName: "bubble.left").font(.system(size: 18)).foregroundStyle(Cumbre.ink2) }
                    }
                    .frame(minHeight: 56).contentShape(Rectangle())
                }
                .buttonStyle(.plain).disabled(me)
            }
        }
    }
}

extension SchoolPresence {
    var shownName: String { username.map { "@\($0)" } ?? displayName ?? "" }
}
