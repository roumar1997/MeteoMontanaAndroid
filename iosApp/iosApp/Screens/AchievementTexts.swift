import SwiftUI
import Shared

/// Color de cada dificultad: gris, verde, azul, morado y dorado.
func tierColor(_ t: AchievementTier) -> Color {
    switch t {
    case .common: return Cumbre.ink2
    case .uncommon: return Cumbre.ok
    case .rare: return Color(red: 0.15, green: 0.39, blue: 0.78)
    case .epic: return Color(red: 0.55, green: 0.36, blue: 0.96)
    default: return Cumbre.warn
    }
}

/// Orden de dificultad (el enum de Kotlin llega a Swift sin `ordinal`).
func tierRank(_ t: AchievementTier) -> Int {
    switch t {
    case .common: return 0
    case .uncommon: return 1
    case .rare: return 2
    case .epic: return 3
    default: return 4
    }
}

func tierName(_ t: AchievementTier) -> String {
    switch t {
    case .common: return L("Común")
    case .uncommon: return L("Poco común")
    case .rare: return L("Raro")
    case .epic: return L("Épico")
    default: return L("Legendario")
    }
}

func achievementText(_ a: Achievement) -> String {
    let route = a.discipline == "ROUTE"
    switch a.kind {
    case .grade: return route ? L("Primer %@ de vía", a.param) : L("Primer %@ de bloque", a.param)
    case .dayGrade: return route ? L("%@ vías de %@ o más en un día", a.count, a.param) : L("%@ bloques de %@ o más en un día", a.count, a.param)
    case .totalGrade: return route ? L("%@ vías de %@ o más", a.count, a.param) : L("%@ bloques de %@ o más", a.count, a.param)
    case .volume: return L("%@ ascensiones", a.param)
    case .flashes: return L("%@ al flash", a.param)
    case .onsights: return L("%@ a vista", a.param)
    case .flashMax: return L("Flash de tu grado máximo")
    case .onsightMax: return L("A vista de tu grado máximo")
    case .schools: return L("%@ escuelas distintas", a.param)
    case .regions: return L("%@ comunidades distintas", a.param)
    case .abroad: return L("Una escuela fuera de España")
    case .weekends: return L("%@ fines de semana seguidos", a.param)
    case .weekStreak: return L("%@ semanas seguidas saliendo", a.param)
    case .monthStreak: return L("%@ meses seguidos saliendo", a.param)
    case .daysInYear: return L("%@ días de roca en un año", a.param)
    case .everyMonth: return L("Un año entero saliendo cada mes")
    case .projects: return a.param == "1" ? L("Cerrar un proyecto") : L("Cerrar %@ proyectos", a.param)
    default: return a.id
    }
}
