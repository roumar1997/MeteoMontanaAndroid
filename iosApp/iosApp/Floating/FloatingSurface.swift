import SwiftUI

// Piezas del rediseño «flotante»: todo lo que va suelto encima de un mapa. Un solo sitio para fondo, sombra y formas;
// las pantallas piden la pieza y no repiten medidas. Gemelo de `core/designsystem/.../floating/FloatingSurface.kt`.

/// Medidas comunes del rediseño.
enum Floating {
    /// Margen lateral de barras y tarjetas.
    static let side: CGFloat = 12
    static let gap: CGFloat = 8
    static let headerHeight: CGFloat = 48
    static let controlHeight: CGFloat = 40
    static let headerRadius: CGFloat = 24
    static let cardRadius: CGFloat = 20
    /// Hueco al final de lo que se desliza: la última fila puede subir por encima de la burbuja del asistente.
    static let bubbleRoom: CGFloat = 72
}

extension View {
    /// Barra suelta: el papel de la app al 93 % (se intuye el mapa sin perder lectura) y sombra corta.
    func floatingBar(radius: CGFloat = 999) -> some View {
        background(RoundedRectangle(cornerRadius: radius, style: .continuous).fill(Cumbre.bg.opacity(0.93))
            .shadow(color: .black.opacity(0.22), radius: 3, y: 1.5))
    }

    /// Tarjeta suelta sobre el mapa: opaca, redondeada y con más sombra que una barra.
    func floatingCard(radius: CGFloat = Floating.cardRadius) -> some View {
        background(RoundedRectangle(cornerRadius: radius, style: .continuous).fill(Cumbre.cardBg)
            .shadow(color: .black.opacity(0.16), radius: 5, y: 2))
    }

    /// Lo que se toca aquí, fuera de sus botones, no llega a lo que haya debajo.
    func stopsTaps(radius: CGFloat = Floating.headerRadius) -> some View {
        contentShape(RoundedRectangle(cornerRadius: radius, style: .continuous)).onTapGesture {}
    }

    /// Botón redondo o píldora encendida: terracota con la misma sombra que las barras.
    fileprivate func floatingFill(active: Bool) -> some View {
        background(Capsule().fill(active ? Cumbre.terraFill : Cumbre.bg.opacity(0.93))
            .shadow(color: .black.opacity(0.22), radius: 3, y: 1.5))
    }
}

/// Fila de cabecera: una sola cápsula con los iconos a la izquierda y la acción principal a la derecha.
struct FloatingHeader<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        HStack(spacing: 0) { content }
            .frame(maxWidth: .infinity, minHeight: Floating.headerHeight)
            .padding(.leading, 3).padding(.trailing, 5)
            .floatingBar(radius: Floating.headerRadius).stopsTaps()
    }
}

/// Icono de la cabecera, con su número de pendientes si lo hay.
struct FloatingHeaderIcon: View {
    let icon: String
    let label: String
    var badge = 0
    var tint: Color = Cumbre.ink2
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 19)).foregroundStyle(tint)
                .frame(minWidth: 34, maxWidth: .infinity, minHeight: 44)
                .overlay(alignment: .center) {
                    if badge > 0 {
                        CountBadge(text: badge > 9 ? "9+" : "\(badge)", fill: Cumbre.terra, ink: .white).offset(x: 12, y: -11)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
        .accessibilityValue(badge > 0 ? "\(badge)" : "")
    }
}

struct CountBadge: View {
    let text: String
    let fill: Color
    let ink: Color
    var body: some View {
        Text(text).font(.system(size: 10, weight: .bold)).foregroundStyle(ink)
            .padding(.horizontal, 4).frame(minWidth: 17, minHeight: 17).background(fill, in: Capsule())
    }
}

/// Botón de texto en terracota: «Guardar nota», «Enviar»…
struct FloatingTextButton: View {
    let label: String
    var enabled = true
    let action: () -> Void
    init(_ label: String, enabled: Bool = true, action: @escaping () -> Void) {
        self.label = label; self.enabled = enabled; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Text(label).font(.system(size: 14, weight: .semibold)).foregroundStyle(enabled ? .white : Cumbre.ink2).multilineTextAlignment(.center)
                .padding(.horizontal, 18).padding(.vertical, 9).frame(minHeight: 38)
                .background(enabled ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
        }
        .buttonStyle(WideButtonStyle()).disabled(!enabled)
    }
}

/// Botón relleno de la cabecera («Aportar», «Crear», «Entreno»).
struct FloatingAction: View {
    let label: String
    let icon: String
    var mono = false
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 14, weight: .semibold))
                Text(label).font(mono ? Cumbre.mono(12.5, .bold) : .system(size: 12.5, weight: .bold)).lineLimit(1)
            }
            .fixedSize().foregroundStyle(.white)
            .padding(.horizontal, 14).padding(.vertical, 8).frame(minHeight: 38)
            .background(Cumbre.terraFill, in: Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// Una opción de `FloatingSegmented`: con texto o, si `icon` no es nil, solo con el icono (el texto queda de descripción).
struct FloatingSegment<Key: Hashable>: Identifiable {
    let key: Key
    let label: String
    var icon: String?
    var guide: String?
    var id: Key { key }
    init(_ key: Key, _ label: String, icon: String? = nil, guide: String? = nil) {
        self.key = key; self.label = label; self.icon = icon; self.guide = guide
    }
}

/// Selector de 2 a 5 opciones en una cápsula; la elegida, en terracota.
struct FloatingSegmented<Key: Hashable>: View {
    let segments: [FloatingSegment<Key>]
    let selected: Key
    let onSelect: (Key) -> Void

    var body: some View {
        WeightedRow(spacing: 0) {
            ForEach(segments) { s in
                let on = s.key == selected
                Button { onSelect(s.key) } label: {
                    Group {
                        if let icon = s.icon { Image(systemName: icon).font(.system(size: 16)) }
                        else { Text(s.label).font(.system(size: 12.5, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7) }
                    }
                    .foregroundStyle(on ? .white : Cumbre.ink2)
                    .padding(.horizontal, 4).frame(maxWidth: .infinity, minHeight: 34)
                    .background(on ? Cumbre.terraFill : .clear, in: Capsule()).contentShape(Capsule())
                }
                .buttonStyle(.plain).accessibilityLabel(s.label).accessibilityAddTraits(on ? .isSelected : [])
                .guideTarget(s.guide ?? "", when: s.guide != nil)
                .rowWeight(s.icon == nil ? 1 : 0.7)
            }
        }
        .padding(3).floatingBar()
    }
}

/// Botón redondo suelto (favoritos, filtros…). `count` pinta cuántos filtros hay puestos.
struct FloatingRoundButton: View {
    let icon: String
    let label: String
    var active = false
    var count = 0
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 17)).foregroundStyle(active ? .white : Cumbre.ink2)
                .frame(width: Floating.controlHeight, height: Floating.controlHeight).floatingFill(active: active)
        }
        .buttonStyle(.plain).accessibilityLabel(label)
        .overlay(alignment: .topTrailing) {
            if count > 0 { CountBadge(text: "\(count)", fill: Cumbre.ink, ink: Cumbre.bg).offset(x: 3, y: -3).allowsHitTesting(false) }
        }
    }
}

/// Píldora suelta con texto y, si procede, icono (chip de días, «Mostrar todo», «Para tu altura»…).
struct FloatingPill<Badge: View>: View {
    let label: String
    var active = false
    var leading: String?
    var trailing: String?
    var mono = false
    var minHeight: CGFloat = Floating.controlHeight
    /// Solo el icono; el texto queda para el lector de pantalla.
    var iconOnly = false
    let action: () -> Void
    /// En vez de `leading`: una insignia propia (la S de un sector, la flecha del viento).
    @ViewBuilder var badge: () -> Badge

    var body: some View {
        let hasBadge = Badge.self != EmptyView.self
        Button(action: action) {
            HStack(spacing: hasBadge ? 6 : 4) {
                badge()
                if let leading { Image(systemName: leading).font(.system(size: 14, weight: .medium)) }
                if !iconOnly {
                    Text(label).font(mono ? Cumbre.mono(11, .bold) : .system(size: 12.5, weight: .semibold)).tracking(mono ? 0.6 : 0)
                        .lineLimit(1).fixedSize()
                }
                if let trailing { Image(systemName: trailing).font(.system(size: 11, weight: .semibold)) }
            }
            .foregroundStyle(active ? .white : Cumbre.ink2)
            .padding(.leading, hasBadge ? 6 : (leading != nil ? 10 : 13)).padding(.trailing, trailing != nil || iconOnly ? 10 : 13)
            .frame(minWidth: iconOnly ? minHeight : nil, minHeight: minHeight).floatingFill(active: active).contentShape(Capsule())
        }
        .buttonStyle(.plain).accessibilityLabel(label)
    }
}

extension FloatingPill where Badge == EmptyView {
    init(_ label: String, active: Bool = false, leading: String? = nil, trailing: String? = nil, mono: Bool = false,
         minHeight: CGFloat = Floating.controlHeight, iconOnly: Bool = false, action: @escaping () -> Void) {
        self.init(label: label, active: active, leading: leading, trailing: trailing, mono: mono, minHeight: minHeight, iconOnly: iconOnly,
                  action: action, badge: { EmptyView() })
    }
}

/// Un botón de la columna de controles del mapa.
struct MapControl: Identifiable {
    let icon: String
    let label: String
    var tint: Color = Cumbre.ink
    let action: () -> Void
    var id: String { label }
}

/// Columna de controles del mapa: ampliar, capas, dónde estoy…
struct FloatingMapControls: View {
    let controls: [MapControl]
    var body: some View {
        VStack(spacing: 0) {
            ForEach(Array(controls.enumerated()), id: \.element.id) { i, c in
                if i > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1) }
                Button(action: c.action) {
                    Image(systemName: c.icon).font(.system(size: 17)).foregroundStyle(c.tint)
                        .frame(width: 42, height: 42).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel(c.label)
            }
        }
        .frame(width: 42)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Cumbre.bg)
            .shadow(color: .black.opacity(0.25), radius: 4, y: 2))
    }
}

/// Con el mapa a pantalla completa, la lista se queda en esta barra: el título, un resumen y tocar para volver.
struct FloatingMiniBar: View {
    let title: String
    let subtitle: String
    var icon = "chevron.up"
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(Cumbre.serif(16, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1)
                    Text(subtitle).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).lineLimit(1)
                }
                Spacer(minLength: 0)
                Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    .frame(width: 36, height: 36).background(Cumbre.paper, in: Circle())
            }
            .padding(.leading, 16).padding(.trailing, 10).padding(.vertical, 6)
            .frame(minHeight: 56).floatingCard()
        }
        .buttonStyle(.plain)
    }
}

/// Píldora centrada sobre el arranque de la lista: «16 escuelas ⌄» o, en terracota, «3 debajo de la lista ⌄».
struct FloatingCountPill: View {
    let label: String
    let highlighted: Bool
    var icon = "chevron.down"
    var leading: String?
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if let leading { Image(systemName: leading).font(.system(size: 12)).foregroundStyle(Cumbre.terra) }
                Text(label).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(highlighted ? Cumbre.terra : Cumbre.ink)
                    .lineLimit(1)
                Image(systemName: icon).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            }
            .padding(.leading, 14).padding(.trailing, 12).frame(minHeight: 34)
            .background(Capsule().fill(Cumbre.bg).shadow(color: .black.opacity(0.25), radius: 4, y: 2))
        }
        .buttonStyle(.plain)
    }
}
