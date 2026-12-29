import SwiftUI
import UIKit
import Shared

// Los puntos del rediseño: círculo de 34 pt (46 elegido) con sombra. Cada clave dice qué pintar. Gemelo de `PinPainters.kt`.

/// Claves de dibujo: puntos iguales comparten bitmap.
enum PinKey {
    fileprivate static let sep: Character = "\u{1}"
    private static func join(_ parts: [String]) -> String { parts.joined(separator: String(sep)) }

    static func school(_ score: Int?, wet: Bool, selected: Bool, label: String? = nil) -> String {
        join(["school", score.map(String.init) ?? "", "\(wet)", "\(selected)", label ?? ""])
    }
    /// Una escuela que alguien propone, entre las que ya hay.
    static func proposed(label: String?) -> String { join(["proposed", label ?? ""]) }
    /// Solo el color, sin número: para mapas muy lejanos.
    static func dot(_ score: Int?, wet: Bool) -> String { join(["dot", score.map(String.init) ?? "", "\(wet)"]) }
    static func lines(_ count: Int, score: Int?, selected: Bool) -> String { join(["lines", "\(count)", score.map(String.init) ?? "", "\(selected)"]) }
    static func gym(_ kind: GymKind, selected: Bool, label: String? = nil) -> String {
        join(["gym", kind == .municipal ? "m" : (kind == .free ? "f" : "g"), "\(selected)", label ?? ""])
    }
    /// Una o varias escuelas del mapa del perfil: cuántos ascensos, el grado más duro y el nombre a un lado.
    static func bubble(_ count: Int, grade: String?, size: Double, side: BubbleLabelSide, label: String) -> String {
        let at: String
        switch side {
        case .below: at = "below"
        case .above: at = "above"
        case .right: at = "right"
        case .left: at = "left"
        default: at = "none"
        }
        return join(["bubble", "\(count)", grade ?? "", "\(size)", at, label])
    }
    static func meetups(_ count: Int, gym: Bool, selected: Bool) -> String { join(["meetups", "\(count)", "\(gym)", "\(selected)"]) }
}

enum PinImages {
    private static let ink = UIColor(rgb: 0x1C1C1A)
    private static let terra = UIColor(rgb: 0xC2410C)
    private static let rain = UIColor(rgb: 0x2563C7)
    /// Sin nota todavía, gris: en rojo parecería que no se puede escalar.
    private static let noScore = UIColor(rgb: 0x8A857A)
    private static let maxLabel = 18

    static func paint(_ key: String) -> UIImage? {
        if key.hasPrefix(PinMapState.clusterPrefix) { return filled(String(key.dropFirst(PinMapState.clusterPrefix.count)), ink, false) }
        let p = key.split(separator: PinKey.sep, omittingEmptySubsequences: false).map(String.init)
        switch p[0] {
        case "school" where p.count == 5: return school(Int(p[1]), wet: p[2] == "true", selected: p[3] == "true", label: p[4].isEmpty ? nil : p[4])
        case "proposed" where p.count == 2: return proposed(p[1].isEmpty ? nil : p[1])
        case "dot" where p.count == 3: return dot(Int(p[1]), wet: p[2] == "true")
        case "lines" where p.count == 4: return filled(p[1], scoreColor(Int(p[2])), p[3] == "true")
        case "gym" where p.count == 4: return gym(p[1], selected: p[2] == "true", label: p[3].isEmpty ? nil : p[3])
        case "meetups" where p.count == 4: return meetups(p[1], gym: p[2] == "true", selected: p[3] == "true")
        case "bubble" where p.count == 6: return bubble(p[1], grade: p[2].isEmpty ? nil : p[2], size: CGFloat(Double(p[3]) ?? 30), side: p[4], name: p[5])
        default: return nil
        }
    }

    /// El lienzo es simétrico: así el centro del dibujo cae siempre en la escuela.
    private static func bubble(_ count: String, grade: String?, size: CGFloat, side: String, name: String) -> UIImage {
        let edge: CGFloat = 6, room: CGFloat = 15, r = size / 2
        let nameWidth = side == "none" ? 0 : (name as NSString).size(withAttributes: [.font: font(11.5)]).width
        let beside = side == "left" || side == "right"
        let halfW = (beside ? r + 3 + nameWidth : max(r, nameWidth / 2)) + edge
        let halfH = r + (beside ? 0 : room) + edge
        let look = GradeColor.style(grade)
        let ring = look.dark ? UIColor(rgb: 0xC9C2AE) : UIColor(look.stroke)
        return UIGraphicsImageRenderer(size: CGSize(width: halfW * 2, height: halfH * 2)).image { ctx in
            let c = CGPoint(x: halfW, y: halfH)
            shadowed(ctx.cgContext) { circle(c, r, ring) }
            circle(c, r - 3, .white)
            text(count, at: c, size: 12.5, color: ink)
            let at: CGPoint
            switch side {
            case "below": at = CGPoint(x: halfW, y: halfH + r + room / 2)
            case "above": at = CGPoint(x: halfW, y: halfH - r - room / 2)
            case "right": at = CGPoint(x: halfW + r + 3 + nameWidth / 2, y: halfH)
            case "left": at = CGPoint(x: halfW - r - 3 - nameWidth / 2, y: halfH)
            default: return
            }
            ctx.cgContext.setShadow(offset: CGSize(width: 0, height: 1), blur: 3, color: UIColor.black.cgColor)
            text(name, at: at, size: 11.5, color: .white)
        }
    }

    private static func scoreColor(_ s: Int?) -> UIColor {
        s.map { UIColor(Cumbre.score($0)).resolvedColor(with: UITraitCollection(userInterfaceStyle: .light)) } ?? noScore
    }

    private static func school(_ score: Int?, wet: Bool, selected: Bool, label: String?) -> UIImage {
        disc(selected ? 46 : 34, label: label) { c, r in
            let color = wet ? rain : scoreColor(score)
            circle(c, r, selected ? .white : color)
            circle(c, r - 3, selected ? color : .white)
            text(score.map(String.init) ?? "·", at: c, size: selected ? 16 : 12.5, color: selected ? .white : ink)
            if wet { drop(CGPoint(x: c.x + r * 0.78, y: c.y - r * 0.78)) }
        }
    }

    private static func proposed(_ label: String?) -> UIImage {
        disc(46, label: label) { c, r in
            circle(c, r, .white)
            circle(c, r - 3, terra)
            text("·", at: c, size: 16, color: .white)
        }
    }

    private static func dot(_ score: Int?, wet: Bool) -> UIImage {
        disc(11, label: nil) { c, r in
            circle(c, r, .white)
            circle(c, r - 1.5, wet ? rain : scoreColor(score))
        }
    }

    private static func filled(_ label: String, _ color: UIColor, _ selected: Bool) -> UIImage {
        disc(selected ? 46 : 34, label: nil) { c, r in
            if selected { circle(c, r + 3, terra) }
            circle(c, r, .white)
            circle(c, r - 3, color)
            text(label, at: c, size: label.count > 3 ? 10.5 : 12.5, color: .white)
        }
    }

    private static func gym(_ kind: String, selected: Bool, label: String?) -> UIImage {
        disc(selected ? 46 : 34, label: label) { c, r in
            circle(c, r, .white)
            circle(c, r - 3, kind == "m" ? rain : terra)
            let half = r * 0.56
            UIImage(named: kind == "m" ? "gym_ic_municipal" : (kind == "f" ? "gym_ic_free_wall" : "gym_ic_gym"))?
                .withTintColor(.white, renderingMode: .alwaysOriginal)
                .draw(in: CGRect(x: c.x - half, y: c.y - half, width: half * 2, height: half * 2))
        }
    }

    /// Píldora con el icono y cuántas quedadas hay en ese sitio: roca en terracota, rocódromo en azul.
    private static func meetups(_ count: String, gym: Bool, selected: Bool) -> UIImage {
        let color = gym ? rain : terra
        let icon: CGFloat = 16, h: CGFloat = selected ? 38 : 32, pad: CGFloat = 7
        let label = (count as NSString).size(withAttributes: [.font: font(13)]).width
        let w = max(38, icon + 3 + label + 18)
        return UIGraphicsImageRenderer(size: CGSize(width: w + pad * 2, height: h + pad * 2)).image { ctx in
            let box = CGRect(x: pad, y: pad, width: w, height: h)
            shadowed(ctx.cgContext) {
                (selected ? UIColor.white : color).setFill()
                UIBezierPath(roundedRect: box, cornerRadius: h / 2).fill()
            }
            let inner = box.insetBy(dx: 2.5, dy: 2.5)
            (selected ? color : .white).setFill()
            UIBezierPath(roundedRect: inner, cornerRadius: inner.height / 2).fill()
            let left = pad + (w - icon - 3 - label) / 2
            let glyph = gym ? UIImage(named: "gym_ic_gym") : UIImage(systemName: "person.3.fill")
            glyph?.withTintColor(selected ? .white : color, renderingMode: .alwaysOriginal)
                .draw(in: fitted(glyph?.size ?? .zero, in: CGRect(x: left, y: pad + (h - icon) / 2, width: icon, height: icon)))
            text(count, at: CGPoint(x: left + icon + 3 + label / 2, y: pad + h / 2), size: 13, color: selected ? .white : ink)
        }
    }

    static func userDot() -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: 26, height: 26)).image { _ in
            let c = CGPoint(x: 13, y: 13)
            circle(c, 13, UIColor(rgb: 0x2563EB).withAlphaComponent(0.22))
            circle(c, 8, .white)
            circle(c, 5.5, UIColor(rgb: 0x2563EB))
        }
    }

    // MARK: Pinceles

    /// Lienzo con el círculo centrado y, si hay nombre, su etiqueta debajo (y el mismo hueco arriba, para no mover el centro).
    private static func disc(_ d: CGFloat, label: String?, draw: @escaping (CGPoint, CGFloat) -> Void) -> UIImage {
        let pad: CGFloat = 7
        let name = label.map { $0.count > maxLabel ? $0.prefix(maxLabel - 1).trimmingCharacters(in: .whitespaces) + "…" : $0 }
        let chipH: CGFloat = name == nil ? 0 : 17
        let chipW: CGFloat = name.map { ($0 as NSString).size(withAttributes: [.font: font(10.5)]).width + 14 } ?? 0
        let size = CGSize(width: max(d + pad * 2, chipW + 4), height: d + pad * 2 + chipH * 2)
        return UIGraphicsImageRenderer(size: size).image { ctx in
            let c = CGPoint(x: size.width / 2, y: size.height / 2)
            shadowed(ctx.cgContext) { circle(c, d / 2, .white) }
            draw(c, d / 2)
            if let name {
                let rect = CGRect(x: c.x - chipW / 2, y: c.y + d / 2 + 3, width: chipW, height: chipH - 2)
                UIColor.white.withAlphaComponent(0.94).setFill()
                UIBezierPath(roundedRect: rect, cornerRadius: rect.height / 2).fill()
                text(name, at: CGPoint(x: rect.midX, y: rect.midY), size: 10.5, color: ink)
            }
        }
    }

    private static func shadowed(_ cg: CGContext, _ draw: () -> Void) {
        cg.saveGState()
        cg.setShadow(offset: CGSize(width: 0, height: 1), blur: 4, color: UIColor.black.withAlphaComponent(0.45).cgColor)
        draw()
        cg.restoreGState()
    }

    private static func circle(_ c: CGPoint, _ r: CGFloat, _ color: UIColor) {
        color.setFill()
        UIBezierPath(ovalIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)).fill()
    }

    private static func drop(_ p: CGPoint) {
        circle(p, 7, .white)
        circle(p, 5.4, rain)
        let d = UIBezierPath()
        d.move(to: CGPoint(x: p.x, y: p.y - 3.6))
        d.addCurve(to: CGPoint(x: p.x + 2.4, y: p.y + 1), controlPoint1: CGPoint(x: p.x + 1, y: p.y - 2), controlPoint2: CGPoint(x: p.x + 2.4, y: p.y - 0.4))
        d.addCurve(to: CGPoint(x: p.x - 2.4, y: p.y + 1), controlPoint1: CGPoint(x: p.x + 2.4, y: p.y + 3.2), controlPoint2: CGPoint(x: p.x - 2.4, y: p.y + 3.2))
        d.addCurve(to: CGPoint(x: p.x, y: p.y - 3.6), controlPoint1: CGPoint(x: p.x - 2.4, y: p.y - 0.4), controlPoint2: CGPoint(x: p.x - 1, y: p.y - 2))
        UIColor.white.setFill()
        d.fill()
    }

    private static func font(_ size: CGFloat) -> UIFont { .systemFont(ofSize: size, weight: .bold) }

    private static func text(_ s: String, at c: CGPoint, size: CGFloat, color: UIColor) {
        let attrs: [NSAttributedString.Key: Any] = [.font: font(size), .foregroundColor: color]
        let m = (s as NSString).size(withAttributes: attrs)
        (s as NSString).draw(at: CGPoint(x: c.x - m.width / 2, y: c.y - m.height / 2), withAttributes: attrs)
    }

    private static func fitted(_ s: CGSize, in r: CGRect) -> CGRect {
        guard s.width > 0, s.height > 0 else { return r }
        let k = min(r.width / s.width, r.height / s.height)
        return CGRect(x: r.midX - s.width * k / 2, y: r.midY - s.height * k / 2, width: s.width * k, height: s.height * k)
    }
}
