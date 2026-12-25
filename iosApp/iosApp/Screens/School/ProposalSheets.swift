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

/// Qué se quiere proponer: añadir una de tres cosas o corregir lo que esté mal, que se elige después en el mapa.
struct ProposeChooseSheet: View {
    /// Quedó una piedra a medias en este móvil.
    let hasDraft: Bool
    let onPick: (ProposeChoice) -> Void
    var body: some View {
        FloatingSheet(title: L("pr_title"), subtitle: L("pr_subtitle")) {
            VStack(spacing: 8) {
                if hasDraft { OptionCard(icon: "pencil", title: L("pr_resume"), detail: L("pr_resume_note")) { onPick(.resume) } }
                HStack(spacing: 8) {
                    tile("mountain.2", "pr_stone") { onPick(.stone) }
                    tile("parkingsign", "pr_parking") { onPick(.parking) }
                    tile("signpost.right", "pr_sector") { onPick(.sector) }
                }
                .fixedSize(horizontal: false, vertical: true)
                OptionCard(icon: "pencil", title: L("pr_correct"), detail: L("pr_correct_note")) { onPick(.correct) }
            }
            .padding(.top, 10)
        }
    }

    private func tile(_ icon: String, _ key: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: icon).font(.system(size: 20)).foregroundStyle(Cumbre.onSoftTerra).frame(width: 46, height: 46).background(Cumbre.softTerra, in: Circle())
                Text(L(key)).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.center)
            }
            .padding(.horizontal, 6).padding(.vertical, 16).frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous)).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

enum ProposeChoice { case resume, stone, parking, sector, correct }

/// La foto, lo primero: coloca la piedra y encima se dibujan sus líneas. También se puede sin ella.
struct StonePhotoSheet: View {
    let onCamera: () -> Void
    let onGallery: () -> Void
    /// nil = ya hay alguna foto: esta es otra más.
    let onWithout: (() -> Void)?
    var body: some View {
        FloatingSheet(title: L(onWithout == nil ? "pr_add_photo" : "pr_photo_first"), subtitle: L("pr_photo_first_note")) {
            VStack(spacing: 8) {
                OptionCard(icon: "camera", title: L("photo_source_camera"), action: onCamera)
                OptionCard(icon: "photo.on.rectangle", title: L("photo_source_gallery"), action: onGallery)
                if let onWithout { WideButton(L("pr_without_photo"), look: .soft, action: onWithout) }
            }
            .padding(.top, 10)
        }
    }
}

/// Las fotos elegidas: se ponen todas y luego se va foto a foto. Con una, es solo decir «empezar».
struct StonePhotosSheet: View {
    let photos: [UIImage]
    let onRemove: (Int) -> Void
    let onAnother: () -> Void
    let onStart: () -> Void
    var body: some View {
        FloatingSheet(title: L("pr_photos_ready"), subtitle: L("pr_photos_ready_note")) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) { ForEach(photos.indices, id: \.self) { i in thumb(i) } }
            }
            .padding(.vertical, 10)
        } footer: {
            VStack(spacing: 8) {
                WideButton(L("pr_start_lines"), action: onStart)
                WideButton(L("pr_add_photo"), look: .soft, icon: "plus", action: onAnother)
            }
        }
    }

    private func thumb(_ i: Int) -> some View {
        Color.clear.frame(width: 104, height: 104)
            .overlay { if photos.indices.contains(i) { Image(uiImage: photos[i]).resizable().scaledToFill() } }
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .accessibilityElement().accessibilityLabel(L("fl_photo_number", i + 1)).accessibilityAddTraits(.isImage)
            .overlay(alignment: .topTrailing) {
                Button { onRemove(i) } label: {
                    Image(systemName: "xmark").font(.system(size: 11, weight: .bold)).foregroundStyle(.white).frame(width: 26, height: 26)
                        .background(Color.black.opacity(0.62), in: Circle()).frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(L("pr_photo_remove"))
            }
    }
}

/// Ya hay piedras ahí mismo. Solo pregunta: se puede seguir igual.
struct SameStoneSheet: View {
    let at: CLLocationCoordinate2D
    let stones: [Block]
    let onThis: (Block) -> Void
    let onAnother: () -> Void
    var body: some View {
        FloatingSheet(title: L("pr_same"), subtitle: L("pr_same_note")) {
            VStack(spacing: 8) {
                ForEach(stones, id: \.id) { s in
                    let m = Int(StonePlace.shared.meters(fromLat: at.latitude, fromLon: at.longitude, lat: s.lat, lon: s.lon))
                    OptionCard(icon: "mountain.2", title: stoneName(s.name), detail: L("pr_same_at", m, LP("pr_lines_count", s.lines.count))) { onThis(s) }
                }
            }
            .padding(.top, 10)
        } footer: { WideButton(L("pr_same_no"), action: onAnother) }
    }
}

/// Qué le pasa a lo que se ha tocado. Una piedra se llama por su número, así que lo que se corrige son sus líneas.
struct FixSheet: View {
    let block: Block
    let onMove: () -> Void
    let onLines: () -> Void
    let onName: () -> Void
    var body: some View {
        FloatingSheet(title: block.placeName, subtitle: L("pr_whats_wrong")) {
            VStack(spacing: 8) {
                OptionCard(icon: "mappin", title: L("pr_fix_place"), detail: L("pr_fix_place_note"), action: onMove)
                if block.isStone { OptionCard(icon: "pencil", title: L("pr_fix_lines"), detail: L("pr_fix_lines_note"), action: onLines) }
                else { OptionCard(icon: "pencil", title: L("pr_fix_place_name"), detail: L("pr_fix_name_note"), action: onName) }
            }
            .padding(.top, 10)
        }
    }
}

/// Lo que puede estar mal de la escuela entera.
struct FixSchoolSheet: View {
    let name: String
    let onMove: () -> Void
    let onName: () -> Void
    let onStyle: () -> Void
    var body: some View {
        FloatingSheet(title: name, subtitle: L("pr_whats_wrong")) {
            VStack(spacing: 8) {
                OptionCard(icon: "pencil", title: L("pr_fix_name"), detail: L("pr_fix_name_note"), action: onName)
                OptionCard(icon: "slider.horizontal.3", title: L("pr_fix_style"), detail: L("pr_fix_style_note"), action: onStyle)
                OptionCard(icon: "mappin", title: L("pr_fix_place"), detail: L("pr_fix_place_note"), action: onMove)
            }
            .padding(.top, 10)
        }
    }
}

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

/// Un nombre está mal: lo que pone hoy y, debajo, lo que se propone. `block` nil = el de la escuela.
struct NameSheet: View {
    let school: School
    let block: Block?
    let onSent: (Bool) -> Void
    @State private var name: String
    @StateObject private var sending = ProposalSending()
    private let current: String

    init(school: School, block: Block? = nil, onSent: @escaping (Bool) -> Void) {
        self.school = school
        self.block = block
        self.onSent = onSent
        current = (block?.name ?? school.name).trimmingCharacters(in: .whitespaces)
        _name = State(initialValue: current)
    }

    var body: some View {
        let clean = name.trimmingCharacters(in: .whitespaces)
        FloatingSheet(title: L(block == nil ? "pr_fix_name" : "pr_fix_place_name")) {
            NowText(current.isEmpty ? L("pr_unknown") : current)
            FieldLabel(L("pr_proposed"))
            SheetField(L("pr_name"), text: $name)
        } footer: {
            SendFooter(sending: sending, enabled: !clean.isEmpty && clean != current) {
                let request = block.map { proposal("BLOCK_NAME_CORRECTION", at: .init(latitude: $0.lat, longitude: $0.lon), name: name, targetId: $0.id) }
                    ?? proposal("SCHOOL_NAME_CORRECTION", at: school.coordinate, name: name)
                sending.send(request, schoolId: school.id, done: onSent)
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
    /// Lo de quien es de confianza sale sin revisar; una escuela nueva, nunca.
    var direct = ContributionOutcome.shared.publishedDirectly
    /// Era una piedra nueva: se ofrece poner otra al lado.
    var onAnother: (() -> Void)?
    let onMyProposals: () -> Void
    let onClose: () -> Void
    var body: some View {
        let key = queued ? "pr_queued" : direct ? "pr_published" : "pr_sent"
        FloatingSheet(title: L(key)) { SheetNote(L(key + "_note")) } footer: {
            VStack(spacing: 8) {
                if let onAnother { WideButton(L("pr_another"), icon: "plus", action: onAnother) }
                WeightedRow(spacing: 8) {
                    WideButton(L("pr_my_proposals"), look: .soft, action: onMyProposals).rowWeight(1.3)
                    WideButton(L("pr_ok"), look: onAnother == nil ? .primary : .soft, action: onClose).rowWeight(1)
                }
            }
        }
    }
}
