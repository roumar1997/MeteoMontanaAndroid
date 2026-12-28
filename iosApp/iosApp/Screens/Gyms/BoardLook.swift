import SwiftUI
import Shared

/// Nombre de cada tablero y cuáles se ofrecen (System ya no se pinta; el servidor sigue aceptando su clave).
enum BoardStyle {
    static func name(_ b: BoardKind) -> String {
        switch b {
        case .kilter: return L("gym_board_kilter")
        case .tension: return L("gym_board_tension")
        case .moonboard: return L("gym_board_moon")
        default: return L("gym_board_system")
        }
    }

    static let all: [BoardKind] = [BoardKind.kilter, .tension, .moonboard, .system].filter { $0.visible }
}

/// La pared de verdad de cada tablero, llenando el hueco (hecha en 3D, `docs/tableros`). Las mismas imágenes que Android.
struct BoardFace: View {
    let board: BoardKind
    var body: some View {
        Color.clear.overlay { Image(photo).resizable().scaledToFill() }.clipped().contentShape(Rectangle()).accessibilityHidden(true)
    }

    private var photo: String {
        switch board {
        case .kilter: return "board_kilter"
        case .tension: return "board_tension"
        case .moonboard: return "board_moon"
        default: return "board_system"
        }
    }
}

/// El tablero en pequeño, para una fila: solo un trozo, que se distingan las presas.
struct BoardLogo: View {
    let board: BoardKind
    var size: CGFloat = 42
    var body: some View {
        BoardFace(board: board).scaleEffect(1.7).frame(width: size, height: size).clipShape(RoundedRectangle(cornerRadius: 11))
    }
}
