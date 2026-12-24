import SwiftUI
import CoreLocation
import Shared

// Las hojas de «Proponer» en una escuela. Gemelo de `ProposeSheets.kt`.

/// Rótulo de un campo o de un grupo.
struct FieldLabel: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 4).padding(.top, 12).padding(.bottom, 6)
    }
}

/// Qué se quiere proponer: arriba lo que se añade; abajo, lo que está mal.
struct ProposeChooseSheet: View {
    /// Quedó una piedra a medias en este móvil.
    let hasDraft: Bool
    let onPick: (ProposeChoice) -> Void
    var body: some View {
        FloatingSheet(title: L("pr_title"), subtitle: L("pr_subtitle")) {
            VStack(spacing: 8) {
                if hasDraft { option(.resume, "pencil", "pr_resume") }
                FieldLabel(L("pr_group_add")).padding(.bottom, -6)
                option(.photo, "camera", "pr_from_photo")
                option(.stone, "mountain.2", "pr_stone")
                option(.parking, "parkingsign", "pr_parking")
                option(.sector, "signpost.right", "pr_sector")
                FieldLabel(L("pr_group_fix")).padding(.bottom, -6)
                option(.position, "mappin", "pr_fix_position")
                option(.name, "pencil", "pr_fix_name")
                option(.style, "slider.horizontal.3", "pr_fix_style")
            }
            .padding(.top, 6)
        }
    }
    private func option(_ choice: ProposeChoice, _ icon: String, _ key: String) -> some View {
        OptionCard(icon: icon, title: L(key), detail: L(key + "_note")) { onPick(choice) }
    }
}

enum ProposeChoice { case resume, photo, stone, parking, sector, position, name, style }

/// Mandar una propuesta: qué está pasando y, si falla, por qué.
@MainActor
final class ProposalSending: ObservableObject {
    @Published private(set) var busy = false
    /// Por qué ha fallado el último.
    @Published private(set) var error: String?
    private let container = AppDependencies.shared.container

    /// Mientras dura no se repite, y si falla se dice y no se pierde nada de lo escrito. `done(true)` = guardada hasta que haya cobertura.
    func run(_ work: @escaping () async -> SendResult, done: @escaping (Bool) -> Void) {
        guard !busy else { return }
        busy = true
        error = nil
        Task {
            let result = await work()
            busy = false
            switch result {
            case .sent: done(false)
            case .queued: done(true)
            case .failed(let why): error = why
            }
        }
    }

    func send(_ request: ContributionRequest, schoolId: String, done: @escaping (Bool) -> Void) {
        let online = container.networkMonitor.map { $0.isOnlineNow() } ?? true
        guard online else { return saveForLater(request, schoolId: schoolId, done: done) }
        run({ [container] in
            do { _ = try await container.submitContribution.invoke(schoolId: schoolId, req: request); return .sent } catch { return .failed(L("pr_send_error")) }
        }, done: done)
    }

    func saveForLater(_ request: ContributionRequest, schoolId: String, done: @escaping (Bool) -> Void) {
        run({ do { try await self.store(request, schoolId: schoolId); return .queued } catch { return .failed(L("pr_send_error")) } }, done: done)
    }

    /// Las mismas claves que `ContributionRequest`: al volver la cobertura lo lee el envío pendiente.
    private func store(_ r: ContributionRequest, schoolId: String) async throws {
        var body: [String: Any] = ["type": r.type, "lat": r.lat, "lon": r.lon]
        body["name"] = r.name
        body["notes"] = r.notes
        body["discipline"] = r.discipline
        body["targetBlockId"] = r.targetBlockId
        body["sectorBlockId"] = r.sectorBlockId
        body["proposedLat"] = r.proposedLat?.doubleValue
        body["proposedLon"] = r.proposedLon?.doubleValue
        let data = try JSONSerialization.data(withJSONObject: body)
        try await container.enqueueContribution(schoolId: schoolId, requestJson: String(decoding: data, as: UTF8.self))
    }
}

/// Lo que se manda, con lo que no se usa vacío.
func proposal(_ type: String, at: CLLocationCoordinate2D, name: String? = nil, notes: String? = nil, discipline: String? = nil,
              newPlace: CLLocationCoordinate2D? = nil, targetId: String? = nil) -> ContributionRequest {
    func clean(_ s: String?) -> String? {
        let t = s?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return t.isEmpty ? nil : t
    }
    return ContributionRequest(
        type: type, name: clean(name), lat: at.latitude, lon: at.longitude, notes: clean(notes), description: nil,
        proposedLat: newPlace.map { KotlinDouble(double: $0.latitude) }, proposedLon: newPlace.map { KotlinDouble(double: $0.longitude) },
        correctionReason: nil, targetBlockId: targetId, targetLineId: nil, sectorBlockId: nil, photoUrl: nil, bloquesJson: nil,
        topoLinesJson: nil, discipline: discipline, geometry: nil, path: nil, direction: nil, orientationsJson: nil)
}

/// Enviar y, si ha fallado, por qué; con `onSaveOffline`, la salida de guardarlo para cuando haya cobertura.
struct SendFooter<Above: View>: View {
    @ObservedObject var sending: ProposalSending
    let enabled: Bool
    var onSaveOffline: (() -> Void)?
    let onSend: () -> Void
    @ViewBuilder var above: () -> Above

    var body: some View {
        VStack(spacing: 8) {
            above()
            if let error = sending.error {
                Text(error).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad)
                    .frame(maxWidth: .infinity, alignment: .leading).fixedSize(horizontal: false, vertical: true)
                if let onSaveOffline { WideButton(L("pr_save_offline"), look: .soft, enabled: !sending.busy, action: onSaveOffline) }
            }
            WideButton(L(sending.busy ? "pr_sending" : sending.error != nil ? "pr_retry" : "pr_send"), enabled: enabled && !sending.busy, action: onSend)
        }
    }
}

extension SendFooter where Above == EmptyView {
    init(sending: ProposalSending, enabled: Bool, onSaveOffline: (() -> Void)? = nil, onSend: @escaping () -> Void) {
        self.init(sending: sending, enabled: enabled, onSaveOffline: onSaveOffline, onSend: onSend, above: { EmptyView() })
    }
}

/// El sitio elegido, en pequeño, con sus coordenadas y cómo cambiarlo.
struct PlaceRow: View {
    let at: CLLocationCoordinate2D
    let onChange: () -> Void
    var body: some View {
        HStack(spacing: 12) {
            MiniSatellite(lat: at.latitude, lon: at.longitude, side: 60)
            Text(String(format: "%.5f\n%.5f", locale: Locale(identifier: "en_US_POSIX"), at.latitude, at.longitude))
                .font(Cumbre.mono(12.5)).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .leading)
            ChoicePill(L("pr_change_place"), false, action: onChange)
        }
        .padding(.vertical, 4)
    }
}

/// Nombre y notas de un parking o de un sector, con el sitio a la vista.
struct PlaceDetailsSheet: View {
    let kind: SchoolPlacing.Kind
    let at: CLLocationCoordinate2D
    let schoolId: String
    @Binding var name: String
    @Binding var notes: String
    let onChangePlace: () -> Void
    let onSent: (Bool) -> Void
    @StateObject private var sending = ProposalSending()

    var body: some View {
        let parking = kind == .parking
        FloatingSheet(title: L(parking ? "pr_new_parking" : "pr_new_sector"), subtitle: parking ? nil : L("pr_sector_hint")) {
            PlaceRow(at: at, onChange: onChangePlace)
            FieldLabel(L(parking ? "pr_name_optional" : "pr_name"))
            SheetField(L(parking ? "pr_parking_example" : "pr_sector_example"), text: $name)
            FieldLabel(L("pr_notes"))
            SheetField(L(parking ? "pr_parking_notes_example" : "pr_sector_notes_example"), text: $notes, maxLines: 5)
        } footer: {
            SendFooter(sending: sending, enabled: parking || !name.trimmingCharacters(in: .whitespaces).isEmpty,
                       onSaveOffline: { sending.saveForLater(request, schoolId: schoolId, done: onSent) }) {
                sending.send(request, schoolId: schoolId, done: onSent)
            }
        }
    }

    private var request: ContributionRequest { proposal(kind.rawValue, at: at, name: name, notes: notes) }
}

/// El nombre de la escuela está mal: lo que pone hoy y, debajo, lo que se propone.
struct SchoolNameSheet: View {
    let school: School
    let onSent: (Bool) -> Void
    @State private var name: String
    @StateObject private var sending = ProposalSending()

    init(school: School, onSent: @escaping (Bool) -> Void) {
        self.school = school
        self.onSent = onSent
        _name = State(initialValue: school.name)
    }

    var body: some View {
        let clean = name.trimmingCharacters(in: .whitespaces)
        FloatingSheet(title: L("pr_fix_name")) {
            NowText(school.name)
            FieldLabel(L("pr_proposed"))
            SheetField(L("pr_name"), text: $name)
        } footer: {
            SendFooter(sending: sending, enabled: !clean.isEmpty && clean != school.name.trimmingCharacters(in: .whitespaces)) {
                sending.send(proposal("SCHOOL_NAME_CORRECTION", at: school.coordinate, name: name), schoolId: school.id, done: onSent)
            }
        }
    }
}

/// Bloque, vía o las dos. Sale marcado lo que la escuela ya tiene, para no borrar sin querer un estilo que estaba bien.
struct SchoolStyleSheet: View {
    let school: School
    let onSent: (Bool) -> Void
    private let before: Set<String>
    @State private var chosen: Set<String>
    @StateObject private var sending = ProposalSending()

    init(school: School, onSent: @escaping (Bool) -> Void) {
        self.school = school
        self.onSent = onSent
        before = Set((school.style ?? "").split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty })
        _chosen = State(initialValue: before)
    }

    var body: some View {
        FloatingSheet(title: L("pr_fix_style")) {
            SheetNote(L("pr_style_note"))
            NowText(before.isEmpty ? L("pr_unknown") : before.sorted().map(label).joined(separator: " · "))
            FieldLabel(L("pr_proposed"))
            HStack(spacing: 6) {
                // Lo que se manda es siempre el valor del catálogo, no el texto en el idioma del móvil.
                ForEach(before.union(["Bloque", "Vía"]).sorted(), id: \.self) { s in
                    ChoicePill(label(s), chosen.contains(s)) { chosen.formSymmetricDifference([s]) }
                }
                Spacer(minLength: 0)
            }
        } footer: {
            SendFooter(sending: sending, enabled: !chosen.isEmpty && chosen != before) {
                sending.send(proposal("SCHOOL_STYLE_CORRECTION", at: school.coordinate, discipline: chosen.sorted().joined(separator: ",")), schoolId: school.id, done: onSent)
            }
        }
    }

    private func label(_ s: String) -> String {
        switch s { case "Bloque": return L("pr_style_boulder"); case "Vía": return L("pr_style_route"); default: return s }
    }
}

private struct NowText: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            FieldLabel(L("pr_now"))
            Text(text).font(.system(size: 15.5, weight: .semibold)).foregroundStyle(Cumbre.ink).padding(.horizontal, 4)
        }
    }
}

/// Enviada, publicada (personas de confianza) o guardada hasta que haya cobertura.
struct ProposalSentSheet: View {
    let queued: Bool
    let onClose: () -> Void
    var body: some View {
        let key = queued ? "pr_queued" : ContributionOutcome.shared.publishedDirectly ? "pr_published" : "pr_sent"
        FloatingSheet(title: L(key)) { SheetNote(L(key + "_note")) } footer: { WideButton(L("pr_ok"), action: onClose) }
    }
}
