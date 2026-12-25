import Foundation

/// Lo que acompaña a la imagen: el texto (con su enlace dentro) y el enlace solo.
struct ShareText {
    let text: String
    let link: String
}

/// Base de los enlaces compartidos según la versión: de pruebas, el servidor de pruebas; publicada, el de verdad.
/// Abrir la app directamente con el enlace solo funciona con el dominio de verdad.
enum ShareBase {
    static var url: String {
        #if DEBUG
        return "https://meteomontanaapi-staging.up.railway.app"
        #else
        return BuildFlags.ciStaging ? "https://meteomontanaapi-staging.up.railway.app" : "https://api.climbingteams.com"
        #endif
    }
}
