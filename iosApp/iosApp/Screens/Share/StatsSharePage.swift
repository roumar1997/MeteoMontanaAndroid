import Shared
import SwiftUI

/// Lo que cuenta la imagen: de quién es, de qué («Mis bloques» o «Mis vías») y de cuándo (`year` nil = siempre).
struct StatsShot {
    let handle: String
    let title: String
    let year: String?
    let ascents: Int
    let stats: JournalStatsCalculator.Summary
}

/// Mis números en una imagen. Gemela de `StatsSharePage.kt`.
struct StatsSharePage: View {
    let shot: StatsShot
    let onClose: () -> Void
    @State private var format = ShareFormat.story

    var body: some View {
        let link = "\(ShareBase.url)/s/u/\(shot.handle)"
        SharePage(format: format, content: ShareText(text: L("sh_stats_text", link), link: link), onClose: onClose, options: { ShareFormatChoices(format: $format) }) {
            StatsShareCard(shot: shot, format: format)
        }
    }
}

private struct StatsShareCard: View {
    let shot: StatsShot
    let format: ShareFormat

    private var pyramid: [(grade: String, count: Int)] {
        shot.stats.pyramid.compactMap { p in (p.first as String?).map { (grade: $0, count: p.second?.intValue ?? 0) } }
    }

    var body: some View {
        let story = format == .story
        VStack(spacing: story ? 20 : 12) {
            VStack(spacing: 3) {
                ShareWords(shot.title, story ? 34 : 26, serif: true)
                ShareWords("@\(shot.handle) · \(shot.year ?? L("sh_stats_always"))", 13, opacity: 0.85)
            }
            HStack(spacing: 8) {
                figure("\(shot.ascents)", L("goal_ascents"))
                figure("\(shot.stats.daysOut)", L("goal_days"))
                // Un cero no se presume: si no ha caído ningún proyecto, el grado máximo.
                if shot.stats.projectsFallen > 0 || pyramid.isEmpty { figure("\(shot.stats.projectsFallen)", L("sh_stats_projects")) }
                else { figure(pyramid[0].grade.uppercased(), L("sh_stats_max")) }
            }
            bars(Array(pyramid.prefix(story ? 9 : 5)))
            Spacer(minLength: 0)
            ShareFooter(title: "Cumbre", detail: L("pf_climb_with_me"))
        }
        .padding(.horizontal, 22).padding(.top, story ? 36 : 18).padding(.bottom, 14).shareCorner(.top, format)
        .background(LinearGradient(colors: [Color(hex: 0x2B2820), Color(hex: 0x15140F)], startPoint: .top, endPoint: .bottom))
    }

    private func figure(_ value: String, _ label: String) -> some View {
        VStack(spacing: 3) {
            ShareWords(value, 28, serif: true)
            ShareWords(label, 11, opacity: 0.85).minimumScaleFactor(0.7)
        }
        .padding(.vertical, 11).padding(.horizontal, 4).frame(maxWidth: .infinity).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    /// De más duro a más fácil: el color del grado y cuántos.
    private func bars(_ grades: [(grade: String, count: Int)]) -> some View {
        let top = max(grades.map(\.count).max() ?? 1, 1)
        return VStack(spacing: 9) {
            ForEach(grades, id: \.grade) { g in
                HStack(spacing: 10) {
                    ShareGrade(grade: g.grade, size: 14).frame(width: 52, alignment: .leading)
                    GeometryReader { geo in Capsule().fill(shareLineColor(g.grade)).frame(width: geo.size.width * max(CGFloat(g.count) / CGFloat(top), 0.05)) }.frame(height: 14)
                    ShareWords("\(g.count)", 15, bold: true).frame(width: 30, alignment: .trailing)
                }
            }
        }
    }
}
