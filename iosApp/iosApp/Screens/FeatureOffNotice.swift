import SwiftUI
import Shared

/// «En pausa»: una función apagada desde el servidor. Usa su mensaje si lo hay (ya viene traducido); si no, el de siempre.
struct FeatureOffNotice: View {
    let message: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(L("feature_off_eyebrow")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.terra)
            Text(FeatureOff.text(message)).font(.system(size: 15)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).floatingCard()
    }
}

/// Aviso de función en pausa sacado de un error (el 503 FEATURE_DISABLED del servidor). `message` puede ser nil.
struct FeatureNotice {
    let message: String?
}

enum FeatureOff {
    /// El texto a enseñar: el del servidor si lo hay, y si no el de siempre.
    static func text(_ serverMessage: String?) -> String {
        if let m = serverMessage, !m.isEmpty { return m }
        return L("feature_off_message")
    }

    /// Si el error es `FeatureDisabledException` (503 FEATURE_DISABLED de un POST), devuelve su aviso.
    /// Una excepción de Kotlin lanzada a Swift llega como NSError con la excepción original en `userInfo`.
    nonisolated static func notice(from error: Error) -> FeatureNotice? {
        if let e = (error as NSError).userInfo["KotlinException"] as? FeatureDisabledException {
            return FeatureNotice(message: e.message)
        }
        if let e = error as? FeatureDisabledException {
            return FeatureNotice(message: e.message)
        }
        return nil
    }
}
