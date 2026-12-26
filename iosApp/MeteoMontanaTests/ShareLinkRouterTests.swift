import XCTest
@testable import MeteoMontana

/// Espejo iOS del parseo de deep-links de Android (DeepLinkParserTest.kt).
/// Cubre los casos SÍNCRONOS de `ShareLinkRouter.handle` (q/u/p) y el rechazo
/// de URLs ajenas. En e/v la escuela se carga al abrirla:
/// aquí se comprueba que queda pedida.
@MainActor
final class ShareLinkRouterTests: XCTestCase {

    private func url(_ s: String) -> URL { URL(string: "https://climbingteams.com/\(s)")! }

    func testQuedadaConTokenFijaMeetupTarget() {
        let router = ShareLinkRouter()
        let consumed = router.handle(url("s/q/m123?i=tok-abc"))
        XCTAssertTrue(consumed)
        XCTAssertEqual(router.target?.meetupId, "m123")
    }

    func testPerfilFijaUserHandle() {
        let router = ShareLinkRouter()
        XCTAssertTrue(router.handle(url("s/u/jara")))
        XCTAssertEqual(router.target?.userHandle, "jara")
    }

    func testPublicacionFijaFeedPostId() {
        let router = ShareLinkRouter()
        XCTAssertTrue(router.handle(url("s/p/42")))
        XCTAssertEqual(router.target?.feedPostId, "42")
    }

    /// La escuela queda pedida aunque todavía no se pueda cargar: antes, sin sesión o sin red, el enlace se perdía.
    func testEscuelaYViaQuedanPedidas() {
        let router = ShareLinkRouter()
        XCTAssertTrue(router.handle(url("s/v/pedriza/l7")))
        XCTAssertEqual(router.target?.schoolId, "pedriza")
        XCTAssertEqual(router.target?.viaId, "l7")
    }

    func testUrlAjenaNoSeConsume() {
        XCTAssertFalse(ShareLinkRouter().handle(url("otra/cosa")))
    }

    func testSSinSegmentosSuficientesNoSeConsume() {
        XCTAssertFalse(ShareLinkRouter().handle(url("s/q")))   // faltan segmentos (< 3)
    }
}
