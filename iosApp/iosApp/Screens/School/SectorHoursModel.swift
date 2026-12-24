import SwiftUI
import Shared

/// Mejor hora por sector de hoy. Se pide al abrir la tarjeta HOY; sin red o sin sectores orientados, no se muestra.
@MainActor
final class SectorHoursModel: ObservableObject {
    @Published private(set) var sectors: [SectorHours]?
    private var loadedFor: String?

    func load(schoolId: String) async {
        guard loadedFor != schoolId else { return }
        loadedFor = schoolId
        if let s = try? await AppDependencies.shared.container.getSectorHours.invoke(schoolId: schoolId) {
            sectors = s
        } else {
            loadedFor = nil
        }
    }
}

