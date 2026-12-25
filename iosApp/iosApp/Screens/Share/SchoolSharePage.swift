import Shared
import SwiftUI

/// Compartir una escuela: dónde está y, si hay previsión, cómo está hoy para escalar. Gemela de `SchoolSharePage.kt`.
struct SchoolSharePage: View {
    let school: School
    let forecast: Forecast?
    let onClose: () -> Void
    @State private var format = ShareFormat.story

    var body: some View {
        SharePage(format: format, content: text, onClose: onClose, options: { ShareFormatChoices(format: $format) }) { SchoolShareCard(school: school, forecast: forecast, format: format) }
    }

    /// El texto que acompaña a la imagen; los *asteriscos* son negrita en WhatsApp.
    private var text: ShareText {
        let link = "\(ShareBase.url)/s/e/\(school.id)"
        var lines = [["🧗 *\(school.name)*", school.region?.nilIfBlank.map { regionLabel($0) }].compactMap { $0 }.joined(separator: " · ")]
        if let f = forecast {
            let c = f.current
            lines.append(L("sh_school_score", Int(c.score), Cumbre.scoreLabel(Int(c.score))))
            if let best = f.bestWindow { lines.append(L("sh_school_best", best.start, best.end)) }
            lines.append(L("sh_school_now", L(c.dryRock ? "schools_card_dry_rock" : "schools_card_wet_rock"), Int(c.temperature.rounded()), Int(c.windSpeed.rounded())))
        }
        lines.append(L("sh_school_link", link))
        return ShareText(text: lines.joined(separator: "\n"), link: link)
    }
}

private struct SchoolShareCard: View {
    let school: School
    let forecast: Forecast?
    let format: ShareFormat

    var body: some View {
        let story = format == .story
        let w = ShareFormat.width, h = format.height
        let pin: CGFloat = forecast == nil ? h / 2 : story ? 250 : 158
        let about = [school.region?.nilIfBlank.map { regionLabel($0) }, school.rockType?.nilIfBlank.map { rockLabel($0) }].compactMap { $0 }.joined(separator: " · ")
        ShareMap(lat: school.lat, lon: school.lon, width: w, height: h, center: CGPoint(x: w / 2, y: pin), zoom: 14)
        ShareShade(top: 0.75, middle: 0.1, bottom: 0.85)
        SharePin().position(x: w / 2, y: pin)
        VStack(spacing: 4) {
            ShareWords(school.name, school.name.count > 16 ? 26 : 34, serif: true).minimumScaleFactor(0.6)
            if !about.isEmpty { ShareWords(about, 13, opacity: 0.9) }
        }
        .padding(.horizontal, 18).padding(.vertical, story ? 28 : 14).frame(width: w)
        VStack(spacing: 14) {
            if let forecast { Conditions(f: forecast) }
            ShareFooter(title: "Cumbre", detail: L("sh_school_footer"))
        }
        .padding(.horizontal, 18).padding(.bottom, 14).shareCorner(.bottom, format)
        ShareMapCredit().shareCorner(.bottomTrailing, format)
    }
}

private struct Conditions: View {
    let f: Forecast
    private let soft = Color(hex: 0x5A574F)

    var body: some View {
        let c = f.current
        let score = Int(c.score)
        VStack(alignment: .leading, spacing: 11) {
            HStack(spacing: 12) {
                ShareWords("\(score)", 32, serif: true).padding(.horizontal, 13).padding(.vertical, 4).background(Cumbre.score(score), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    ShareWords(Cumbre.scoreLabel(score), 17, bold: true, color: Cumbre.score(score))
                    ShareWords(L("sh_school_detail", L(c.dryRock ? "schools_card_dry_rock" : "schools_card_wet_rock"), Int(c.temperature.rounded()), Int(c.windSpeed.rounded())), 12, color: soft)
                    if let best = f.bestWindow { ShareWords(L("detail_best_window", best.start, best.end), 12, color: soft) }
                }
            }
            HStack(spacing: 3) {
                ForEach(ForecastHours.ahead(f.hours, 10), id: \.time) { h in
                    VStack(spacing: 4) {
                        ShareWords("\(h.score)", 11, bold: true).frame(maxWidth: .infinity).frame(height: 26).background(Cumbre.score(Int(h.score)), in: RoundedRectangle(cornerRadius: 5))
                        ShareWords("\(ForecastHours.hour(h.time))", 10, color: soft)
                    }
                }
            }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading).background(.white.opacity(0.9), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}
