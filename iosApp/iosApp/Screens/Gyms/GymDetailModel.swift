import SwiftUI
import Shared

/// Ficha de un rocódromo: la ficha (de la copia local al instante), el favorito y si hoy ya hay entreno. Gemelo de
/// `GymDetailViewModel.kt`.
@MainActor
final class GymDetailModel: ObservableObject {
    @Published private(set) var gym: Gym?
    @Published private(set) var loadFailed = false
    @Published private(set) var favorite = false
    /// Ya hay entreno apuntado hoy en este rocódromo.
    @Published private(set) var trainedToday = false
    /// Algo que no se ha podido guardar, ya en palabras de la persona.
    @Published var failure: String?

    /// Ya ha tocado la estrella: lo que llegue tarde del servidor no la cambia.
    private var favoriteTouched = false
    private let gymId: Int64
    private let c = AppDependencies.shared.container.gyms

    init(gymId: Int64) {
        self.gymId = gymId
        gym = c.getCachedGyms.invoke().first { $0.id == gymId }
        trainedToday = c.recordGymSession.hasSessionToday(gymId: gymId)
    }

    /// La copia local ya pinta la ficha; el servidor la refresca (precio, horario, verificación).
    func load() async {
        loadFailed = false
        do { gym = try await c.getGym.execute(id: gymId) } catch { loadFailed = gym == nil }
        if let ids = try? await c.getGymFavorites.execute(), !favoriteTouched { favorite = ids.contains { $0.int64Value == gymId } }
    }

    /// Marcar «Aquí» ya apunta el entreno en el servidor: se relee para que la ficha lo refleje.
    func hereMarked() async {
        try? await c.recordGymSession.refresh()
        refreshTrained()
    }

    func refreshTrained() { trainedToday = c.recordGymSession.hasSessionToday(gymId: gymId) }

    /// Quita el entreno de hoy con todo lo que tenga apuntado. Funciona sin red.
    func removeTodaysSession() {
        Task {
            do { try await c.recordGymSession.undo(gymId: gymId) } catch { failure = L("gp_train_failed") }
            refreshTrained()
        }
    }

    func toggleFavorite() {
        let now = !favorite
        favoriteTouched = true
        favorite = now
        Task {
            do { _ = try await c.setGymFavorite.execute(gymId: gymId, favorite: now) } catch {
                favorite = !now
                failure = L("gp_favorite_failed")
            }
        }
    }
}
