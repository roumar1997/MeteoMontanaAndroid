import SwiftUI

/// Lo usa "Volver a ver las pistas" del perfil.
enum Hints {
    static func resetAll() {
        // El "?" vuelve a parpadear y la guía de Escuelas vuelve a salir sola una vez.
        GuideStore.resetAll()
    }
}
