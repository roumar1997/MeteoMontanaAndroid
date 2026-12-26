import Foundation
import Shared

/// Las vías marcadas en este iPhone (clave «escuelaId|nombreVía»), para que el ✓ se vea sin conexión y no se apunte dos veces.
/// Cada cuenta tiene las suyas; el guardado vive en shared (`JournalMarks`).
enum JournalDoneStore {
    static var shared: JournalMarks { AppDependencies.shared.container.account.done }
}

/// Las que se están probando.
enum JournalProjectStore {
    static var shared: JournalMarks { AppDependencies.shared.container.account.projects }
}
