import Shared
import SwiftUI

/// El viento sobre el mapa: estelas blancas que serpentean HACIA donde sopla y giran con el mapa. No capturan toques. Las
/// partículas son las de `WindField` (shared), las mismas que en Android. Gemelo de `MapWind.kt`.
struct WindStreaks: UIViewRepresentable {
    let fromDegrees: Int
    let speedKmh: Double
    let mapBearing: Double
    /// Con algo abierto encima no se mueven: seguir pintando frenaba lo que se abre (Álvaro, 2026-12-20).
    var paused = false

    func makeUIView(context: Context) -> WindStreaksView { WindStreaksView() }

    func updateUIView(_ view: WindStreaksView, context: Context) {
        view.apply(from: Double(fromDegrees) - mapBearing, speedKmh: speedKmh, paused: paused)
    }

    static func dismantleUIView(_ view: WindStreaksView, coordinator: ()) { view.stop() }
}

final class WindStreaksView: UIView {
    /// Cada intensidad es una capa con un solo trazo: cinco dibujos por paso, sin importar cuántas estelas haya.
    private static let shades = 5
    private let layers: [CAShapeLayer] = (0..<shades).map { s in
        let part = CGFloat(s) / CGFloat(shades - 1)
        let l = CAShapeLayer()
        l.fillColor = nil
        l.strokeColor = UIColor.white.withAlphaComponent((40 + 200 * part) / 255).cgColor
        l.lineWidth = 1.1 + 1.1 * part
        l.lineCap = .round
        l.actions = ["path": NSNull(), "bounds": NSNull(), "position": NSNull()]
        return l
    }
    private var field: WindField?
    private var made: (size: CGSize, speed: Double)?
    private var from: Double = 0
    private var speed: Double = 0
    private var paused = false
    private var link: CADisplayLink?
    private var last: CFTimeInterval = 0

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        clipsToBounds = true
        layers.forEach { layer.addSublayer($0) }
    }

    required init?(coder: NSCoder) { nil }

    func apply(from: Double, speedKmh: Double, paused: Bool) {
        self.from = from
        speed = speedKmh
        self.paused = paused
        prepare()
        run()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        layers.forEach { $0.frame = bounds }
        prepare()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        run()
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    private func prepare() {
        guard bounds.width > 1, bounds.height > 1, made?.size != bounds.size || made?.speed != speed else { return }
        made = (bounds.size, speed)
        field = WindField(width: Float(bounds.width), height: Float(bounds.height), speedKmh: speed, seed: 7)
    }

    private func run() {
        guard window != nil, !paused else { return stop() }
        guard link == nil else { return }
        last = 0
        let link = CADisplayLink(target: WeakTick(self), selector: #selector(WeakTick.tick(_:)))
        // El mismo ritmo que Android: las estelas van suaves y el mapa conserva los fotogramas.
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 24, maximum: 36, preferred: 30)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    fileprivate func tick(_ link: CADisplayLink) {
        guard let field else { return }
        let now = link.timestamp * 1000
        let dt = last == 0 ? 33 : min(80, now - last)
        last = now
        // Todo el paso en una llamada y de vuelta un solo paquete: pedir cada punto a Kotlin eran miles de saltos por paso.
        let data = field.frame(dtMs: Float(dt), fromDegrees: from, timeMs: now, shades: Int32(Self.shades))
        draw(data)
    }

    /// `data`: cuántos tramos hay de cada intensidad y, detrás, los tramos en ese mismo orden (x0, y0, x1, y1).
    private func draw(_ data: KotlinFloatArray) {
        var at = Int32(Self.shades)
        for (s, layer) in layers.enumerated() {
            let path = CGMutablePath()
            for _ in 0..<Int(data.get(index: Int32(s))) {
                path.move(to: CGPoint(x: CGFloat(data.get(index: at)), y: CGFloat(data.get(index: at + 1))))
                path.addLine(to: CGPoint(x: CGFloat(data.get(index: at + 2)), y: CGFloat(data.get(index: at + 3))))
                at += 4
            }
            layer.path = path
        }
    }
}

/// El reloj de pantalla retiene a quien avisa: con esto la vista se puede ir.
private final class WeakTick {
    private weak var view: WindStreaksView?
    init(_ view: WindStreaksView) { self.view = view }
    @objc func tick(_ link: CADisplayLink) { if let view { view.tick(link) } else { link.invalidate() } }
}
