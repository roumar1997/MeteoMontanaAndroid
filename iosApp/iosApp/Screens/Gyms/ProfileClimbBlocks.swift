import SwiftUI
import Shared

// Apuntar un entreno desde el perfil y la píldora del grado máximo.

/// Grado con el color de la paleta de grados de la app, en píldora; sin grado, una raya.
struct MaxGradePill: View {
    let grade: String?
    var body: some View {
        if let grade, !grade.trimmingCharacters(in: .whitespaces).isEmpty {
            let st = GradeColor.chipStyle(grade)
            Text(grade.uppercased()).font(.system(size: 14, weight: .bold)).lineLimit(1)
                .foregroundStyle(st.dark ? Color(hex: 0x1B1B1B) : .white)
                .padding(.horizontal, 10).padding(.vertical, 3)
                .background(st.stroke, in: RoundedRectangle(cornerRadius: 10))
        } else {
            Text("—").font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
        }
    }
}

/// Cuadradito redondeado con un icono del color dado, sobre su propio tinte.
struct TintedSymbol: View {
    let symbol: String
    let tint: Color
    var size: CGFloat = 36
    var body: some View {
        RoundedRectangle(cornerRadius: size / 3).fill(tint.opacity(0.14)).frame(width: size, height: size)
            .overlay(Image(systemName: symbol).font(.system(size: size / 2.4, weight: .semibold)).foregroundStyle(tint))
    }
}

enum ProfileTint {
    static let purple = Color(hex: 0x7B3FB0)
    static let blue = Cumbre.dyn(0x2563C7, 0x7BA3EE)
}

extension View {
    /// Papel con borde y radio de tarjeta de estadística.
    func cardChrome(_ radius: CGFloat = Cumbre.statCardRadius) -> some View {
        self.background(Cumbre.paper, in: RoundedRectangle(cornerRadius: radius))
            .overlay(RoundedRectangle(cornerRadius: radius).stroke(Cumbre.rule, lineWidth: 1))
    }
}

/// Botón pequeño «+ Entreno»: abre el selector de rocódromo (Hoy, Ayer u otro día) y después la hoja de ese día.
struct LogWorkoutPill: View {
    var onSaved: () -> Void = {}
    @State private var picking = false
    @State private var target: GymTrainTarget?
    @State private var soloDay: SoloDay?

    var body: some View {
        FloatingAction(label: L("pf_workout"), icon: "plus") { picking = true }
        .sheet(isPresented: $picking) {
            GymPickerSheet(onPick: { gym, day in
                picking = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { target = GymTrainTarget(gym: gym, day: day) }
            }, onSoloBoard: { day in
                picking = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { soloDay = SoloDay(day: day) }
            })
        }
        .sheet(item: $target) { t in
            GymTrainSheet(gym: t.gym, dateLabel: GymDates.long(t.day), date: GymDates.local(t.day), onSaved: onSaved)
        }
        .sheet(item: $soloDay) { s in
            SoloBoardSheet(dateLabel: GymDates.long(s.day), date: GymDates.local(s.day), onSaved: onSaved)
        }
    }
}

struct SoloDay: Identifiable {
    let day: Date
    var id: Double { day.timeIntervalSince1970 }
}

struct GymTrainTarget: Identifiable {
    let gym: Gym
    let day: Date
    var id: String { "\(gym.id)-\(day.timeIntervalSince1970)" }
}
