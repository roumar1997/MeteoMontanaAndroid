import Foundation

/// Fechas para guardar, comparar o enviar: siempre en el calendario gregoriano y con cifras corrientes. Con el del móvil, un iPhone en
/// calendario budista apuntaba «2569-12-26». Lo que solo se lee en pantalla va en el idioma de la app, no aquí.
enum FixedDates {
    /// Nuevo cada vez: así lleva la zona horaria de ahora, aunque se viaje con la app abierta.
    static var calendar: Calendar { Calendar(identifier: .gregorian) }

    static func formatter(_ format: String, zone: TimeZone? = nil) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.calendar = calendar
        if let zone { f.timeZone = zone }
        f.dateFormat = format
        return f
    }
}
