import PhotosUI
import Shared
import SwiftUI

extension MeetupDraft {
    /// Copia con cambios (Swift no ve los parámetros por defecto del `copy` de Kotlin).
    func with(name: String? = nil, description: String?? = nil, privacy: String? = nil, photoUrl: String?? = nil,
              schoolId: String? = nil, gymId: KotlinLong?? = nil, placeName: String? = nil) -> MeetupDraft {
        doCopy(placeIsGym: placeIsGym, schoolId: schoolId ?? self.schoolId, gymId: gymId ?? self.gymId,
               placeName: placeName ?? self.placeName, days: days, discipline: discipline, partners: partners,
               gradeMin: gradeMin, gradeMax: gradeMax, gear: gear, privacy: privacy ?? self.privacy,
               memberLimit: memberLimit, photoUrl: photoUrl ?? self.photoUrl, name: name ?? self.name,
               description: description ?? self.description_)
    }

    static func empty() -> MeetupDraft {
        MeetupDraft(placeIsGym: false, schoolId: "", gymId: nil, placeName: "", days: [], discipline: nil,
                    partners: MeetupDraft.Companion.shared.DEFAULT_PARTNERS, gradeMin: nil, gradeMax: nil, gear: [:], privacy: "OPEN",
                    memberLimit: nil, photoUrl: nil, name: "", description: nil)
    }
}

/// Lo elegido hasta ahora y su envío. Las reglas (qué falta, el grado, el material) viven en `MeetupDraft` de shared.
@MainActor
final class CreateMeetupModel: ObservableObject {
    @Published var draft = MeetupDraft.empty() {
        didSet { if draft.schoolId != oldValue.schoolId || draft.days != oldValue.days { loadScores() } }
    }
    @Published var placeLocked = false
    @Published private(set) var scores: [String: Int] = [:]
    @Published private(set) var sending = false
    @Published private(set) var uploading = false
    @Published var error: String?
    @Published var womenOnly = false
    @Published private(set) var paused: FeatureNotice?
    private var started = false
    /// Como venía al abrir: lo que trae el asistente o la ficha no es algo que se pierda.
    private var start = MeetupDraft.empty()
    var changed: Bool { draft != start }
    private let container = AppDependencies.shared.container

    var defaultName: String { L("gym_meetup_default_name", draft.placeName.isEmpty ? L("create_meetup_title") : draft.placeName) }

    /// Lo que trae el asistente o la ficha se aplica UNA vez: si se cambia, no se vuelve a poner encima.
    func start(prefill: AssistantViewModel.MeetupRequest?, gym: GymPlace?) {
        guard !started else { return }
        started = true
        if let gym {
            placeLocked = true
            draft = draft.withGym(id: gym.id, name: gym.name)
        } else if let p = prefill {
            var d = draft
            if !p.schoolId.isEmpty { placeLocked = true; d = d.withSchool(id: p.schoolId, name: p.schoolName) }
            if let day = p.day { d = d.toggleDay(iso: day) }
            draft = d.with(name: p.name, description: .some(p.description))
        }
        start = draft
    }

    func submit(_ done: @escaping (String) -> Void) {
        guard let createMeetup = container.createMeetup, !sending else { return }
        sending = true
        error = nil
        Task {
            do {
                let meetup = try await createMeetup.execute(req: draft.toRequest(defaultName: defaultName))
                _ = await MeetupGearCopy.copyMyBackpack(meetupId: meetup.id)
                done(meetup.id)
            } catch {
                if let off = FeatureOff.notice(from: error) { paused = off }
                else if error.localizedDescription.contains("GENDER_REQUIRED") { womenOnly = true }
                else { self.error = ErrorPresenter.friendly(error, fallback: L("pr_send_error")) }
            }
            sending = false
        }
    }

    func upload(_ item: PhotosPickerItem) {
        uploading = true
        error = nil
        Task {
            if let data = try? await item.loadTransferable(type: Data.self), let image = UIImage(data: data),
               let url = try? await StorageUploader.uploadMeetupPhoto(image, tempId: "new_\(Int(Date().timeIntervalSince1970))") {
                draft = draft.with(photoUrl: .some(url))
            } else {
                error = L("feed_photo_failed")
            }
            uploading = false
        }
    }

    private func loadScores() {
        let (school, days) = (draft.schoolId, draft.days)
        guard !school.isEmpty, !days.isEmpty else { scores = [:]; return }
        Task {
            guard let found = try? await container.getRangeScores.invoke(ids: [school], dates: days.sorted()), school == draft.schoolId else { return }
            scores = Dictionary((found.first?.days ?? []).map { ($0.date, Int($0.score)) }, uniquingKeysWith: { a, _ in a })
        }
    }
}

/// Crear una quedada desde fuera de la pestaña: al terminar enseña la ficha, donde está el botón de invitar.
struct MeetupCreation: View {
    let prefill: AssistantViewModel.MeetupRequest?
    @State private var created: String?
    var body: some View {
        NavigationStack {
            if let created { MeetupDetailView(meetupId: created) } else { CreateMeetupView(onCreated: { created = $0 }, prefill: prefill) }
        }
    }
}

/// Nueva quedada en tres pasos: dónde y cuándo, qué y con quién, y los detalles. Atrás conserva lo elegido. Gemela de `CreateMeetupScreen.kt`.
struct CreateMeetupView: View {
    let onCreated: (String) -> Void
    /// Lo que trae el asistente: el lugar (y el día) ya puestos.
    var prefill: AssistantViewModel.MeetupRequest?
    /// Desde la ficha de un rocódromo: el lugar va fijado y solo se pregunta cuándo.
    var gym: GymPlace?
    @Environment(\.dismiss) private var dismiss
    @StateObject private var model = CreateMeetupModel()
    @ObservedObject private var flags = FeatureFlagsModel.shared
    @State private var step = 1
    @State private var asking = false

    private var paused: FeatureNotice? {
        flags.isEnabled(FeatureKey.shared.MEETUP_CREATE) ? model.paused : FeatureNotice(message: flags.message(FeatureKey.shared.MEETUP_CREATE))
    }

    var body: some View {
        FullPage(title: L("create_meetup_title"), onClose: { if step > 1 { step -= 1 } else if model.changed { asking = true } else { dismiss() } }) { EmptyView() } content: {
            if let paused { FeatureOffNotice(message: paused.message) } else {
                HStack(spacing: 6) {
                    ForEach(1...3, id: \.self) { i in Capsule().fill(i <= step ? Cumbre.terraFill : Cumbre.rule).frame(height: 5) }
                }
                .padding(.bottom, 4)
                switch step {
                case 1: MeetupPlaceStep(draft: $model.draft, scores: model.scores, locked: model.placeLocked)
                case 2: MeetupDetailsStep(draft: $model.draft)
                default: MeetupFinalStep(model: model)
                }
                if let error = model.error { Text(error).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true) }
            }
        } footer: {
            if paused == nil {
                if step < 3 {
                    WideButton(L("fl_next"), enabled: model.draft.canAdvance(step: Int32(step))) { step += 1 }
                } else {
                    WideButton(L(model.sending ? "fl_meetup_creating" : "meetups_create"), enabled: !model.sending && !model.uploading && model.draft.canAdvance(step: 1)) {
                        model.submit(onCreated)
                    }
                }
            }
        }
        .confirmsDiscard(model.changed, asking: $asking, locked: step > 1 || model.sending) { dismiss() }
        // Cada paso empieza arriba.
        .id(step)
        .toolbar(.hidden, for: .navigationBar)
        .onAppear { model.start(prefill: prefill, gym: gym) }
        .sheet(isPresented: $model.womenOnly) { GenderGateSheet() }
    }
}
