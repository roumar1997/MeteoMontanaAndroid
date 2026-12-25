import SwiftUI
import Shared

/// Tarjeta del tiempo del asistente: responde a "¿va a llover donde estoy?", "¿qué tal el viento en
/// Zarzalejo?", "¿cómo ves para escalar hoy en…?". Enseña siempre lo esencial (temperatura, viento,
/// humedad, lluvia próxima y cómo está para escalar) y destaca lo que se preguntó en la frase de arriba.
/// Son los mismos datos y el mismo índice que la pantalla del tiempo: no pueden contradecirse.
struct AssistantWeatherCard: View {
    let weather: AssistantWeather

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            header
            rainBanner
            if !weather.days.isEmpty { dayRows }
            // Con varios días pedidos, las horas de hoy no son lo que se preguntó: se dejan para una sola fecha.
            if !weather.hours.isEmpty && weather.days.count <= 1 { hourStrip }
            climbingRow
        }
        .padding(12)
        .background(Cumbre.paper)
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Cumbre.rule, lineWidth: 1))
    }

    // MARK: Cabecera: sitio + temperatura + viento y humedad

    private var header: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 5) {
                        if weather.myLocation {
                            Image(systemName: "location.fill")
                                .font(.system(size: 10)).foregroundStyle(Cumbre.terra)
                        }
                        Text(AssistantPresenter.weatherTitle(weather))
                            .font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    }
                    Text(L("Ahora"))
                        .font(.system(size: 11.5, weight: .semibold)).foregroundStyle(Cumbre.ink3)
                }
                Spacer(minLength: 8)
                Text("\(Int(weather.now.temperature.rounded()))°")
                    .font(Cumbre.serif(34, .bold)).foregroundStyle(Cumbre.ink)
            }
            HStack(spacing: 8) {
                metric("wind", "\(Int(weather.now.windKmh.rounded())) km/h", highlight: weather.topic == "WIND")
                metric("humidity", "\(Int(weather.now.humidity.rounded())) %", highlight: weather.topic == "HUMIDITY")
                metric("cloud", "\(Int(weather.now.cloudCover)) %", highlight: false)
            }
        }
    }

    private func metric(_ icon: String, _ value: String, highlight: Bool) -> some View {
        let symbol: String = {
            switch icon {
            case "wind": return "wind"
            case "humidity": return "humidity"
            default: return "cloud"
            }
        }()
        return HStack(spacing: 4) {
            Image(systemName: symbol).font(.system(size: 11))
            Text(value).font(.system(size: 13, weight: .semibold))
        }
        .foregroundStyle(highlight ? .white : Cumbre.ink2)
        .padding(.horizontal, 8).padding(.vertical, 4)
        .background(highlight ? Cumbre.terra : Cumbre.bg, in: Capsule())
        .overlay(Capsule().stroke(highlight ? Cumbre.terra : Cumbre.rule, lineWidth: 1))
    }

    // MARK: Lluvia próxima

    private var rainBanner: some View {
        let rain = weather.rain
        let wet = rain.expected
        return HStack(alignment: .top, spacing: 8) {
            Image(systemName: wet ? "cloud.rain.fill" : "sun.max.fill")
                .font(.system(size: 14)).foregroundStyle(wet ? Cumbre.rain : Cumbre.ok)
            Text(AssistantPresenter.rainHeadline(weather))
                .font(.system(size: 13, weight: weather.topic == "RAIN" ? .semibold : .regular))
                .foregroundStyle(Cumbre.ink)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background((wet ? Cumbre.rain : Cumbre.ok).opacity(0.10), in: RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke((wet ? Cumbre.rain : Cumbre.ok).opacity(0.35), lineWidth: 1))
    }

    // MARK: Por días (mínima y máxima de cada día pedido)

    private var dayRows: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(L("Por días"))
                .font(.system(size: 11.5, weight: .semibold)).foregroundStyle(Cumbre.ink3)
            VStack(spacing: 0) {
                ForEach(Array(weather.days.enumerated()), id: \.offset) { index, day in
                    HStack(spacing: 10) {
                        Text(AssistantPresenter.dayLabel(day.date))
                            .font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                            .frame(width: 64, alignment: .leading)
                        Text("\(Int(day.tempMin.rounded()))° – \(Int(day.tempMax.rounded()))°")
                            .font(.system(size: 14, weight: weather.topic == "TEMPERATURE" ? .semibold : .regular))
                            .foregroundStyle(Cumbre.ink)
                        Spacer(minLength: 6)
                        if day.precipitationMm >= 0.2 {
                            HStack(spacing: 3) {
                                Image(systemName: "drop.fill").font(.system(size: 9))
                                Text("\(AssistantPresenter.oneDecimal(day.precipitationMm)) mm")
                                    .font(.system(size: 13, weight: .semibold))
                            }
                            .foregroundStyle(Cumbre.ink2)
                        }
                        Text("\(Int(day.score))")
                            .font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink3)
                            .frame(width: 28, alignment: .trailing)
                    }
                    .padding(.vertical, 6)
                    if index < weather.days.count - 1 { Divider() }
                }
            }
        }
    }

    // MARK: Tira de horas (barras = lluvia prevista)

    private var hourStrip: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(L("Próximas horas"))
                .font(.system(size: 11.5, weight: .semibold)).foregroundStyle(Cumbre.ink3)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .bottom, spacing: 6) {
                    ForEach(Array(weather.hours.enumerated()), id: \.offset) { _, h in
                        VStack(spacing: 3) {
                            Text("\(Int(h.rainProbability))%")
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundStyle(h.rainProbability >= 60 ? Cumbre.rain : Cumbre.ink3)
                            ZStack(alignment: .bottom) {
                                Rectangle().fill(Cumbre.rule.opacity(0.35)).frame(width: 14, height: 34)
                                Rectangle().fill(Cumbre.rain)
                                    .frame(width: 14, height: AssistantPresenter.rainBarHeight(mm: h.precipitationMm, full: 34))
                            }
                            Text("\(Int(h.temperature.rounded()))°")
                                .font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink)
                            Text(AssistantPresenter.hourLabel(h.time))
                                .font(.system(size: 10, weight: .semibold)).foregroundStyle(Cumbre.ink3)
                        }
                        .frame(width: 26)
                    }
                }
            }
        }
    }

    // MARK: Cómo está para escalar

    private var climbingRow: some View {
        let c = weather.climbing
        return HStack(spacing: 10) {
            Text("\(Int(c.score))")
                .font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.score(Int(c.score)))
                .frame(width: 40, height: 34)
                .overlay(Rectangle().stroke(Cumbre.score(Int(c.score)), lineWidth: 1))
            VStack(alignment: .leading, spacing: 2) {
                Text(L("Para escalar: %@", c.label))
                    .font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink)
                if let drying = c.dryingMessage, !drying.isEmpty {
                    Text(drying).font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
                } else {
                    Text(c.rockWet ? L("La roca está húmeda.") : L("La roca está seca."))
                        .font(.system(size: 12)).foregroundStyle(Cumbre.ink2)
                }
                if let a = c.bestWindowStart, let b = c.bestWindowEnd {
                    Text(L("Mejor ventana: %@–%@", AssistantPresenter.hourLabel(a), AssistantPresenter.hourLabel(b)))
                        .font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink3)
                }
            }
            Spacer(minLength: 0)
        }
    }
}
