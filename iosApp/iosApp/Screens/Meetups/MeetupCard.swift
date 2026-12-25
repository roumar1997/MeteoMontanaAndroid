import Shared
import SwiftUI

/// Más días que estos en la tarjeta la harían larguísima; el resto se ve dentro.
private let daysOnCard = 3

/// Una quedada en la lista: quién la hace, dónde y qué días con su nota, y qué material hay o falta. Gemela de `MeetupCard.kt`.
struct MeetupCard: View {
    let meetup: Meetup
    let distanceKm: Double?
    let highlighted: Bool
    let score: (String) -> Int?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 9) {
                HStack(spacing: 11) {
                    MeetupCover(meetup: meetup, size: 46)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(meetup.name).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        if let user = meetup.creatorUsername { MutedText("@\(user)") }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    status
                }
                place
                tags
            }
            .multilineTextAlignment(.leading).padding(12).contentShape(Rectangle())
        }
        .buttonStyle(.plain).floatingCard()
        .overlay { if highlighted { RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous).strokeBorder(Cumbre.terraFill, lineWidth: 2) } }
    }

    /// «Apuntado» o «Llena», y cuánta gente va.
    private var status: some View {
        VStack(alignment: .trailing, spacing: 3) {
            if meetup.joined { MeetupTag(L("meetups_joined"), color: .white, fill: Cumbre.terraFill) } else if meetup.isFull { MeetupTag(L("meetups_full")) }
            HStack(spacing: 3) {
                Image(systemName: "person").font(.system(size: 11)).foregroundStyle(Cumbre.ink2)
                MutedText(meetup.memberLimit.map { "\(meetup.memberCount)/\($0.intValue)" } ?? "\(meetup.memberCount)")
            }
        }
        .fixedSize()
    }

    /// El sitio, con la nota del primer día que la tenga, y los días a la derecha.
    private var place: some View {
        let more = meetup.days.count - daysOnCard
        return HStack(spacing: 10) {
            MeetupPlaceIcon(gym: meetup.isGymMeetup, score: meetup.days.lazy.compactMap(score).first, size: 38)
            VStack(alignment: .leading, spacing: 1) {
                if let name = meetup.placeName ?? meetup.schoolName, !name.isEmpty {
                    Text(name).font(Cumbre.serif(15, .bold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                }
                if let distanceKm { MutedText("\(Int(distanceKm)) km") }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            VStack(alignment: .trailing, spacing: 4) {
                ForEach(meetup.days.prefix(daysOnCard), id: \.self) { MeetupDay(iso: $0, score: score($0)) }
                if more > 0 { MutedText(LP("fl_meetups_more_days", more)) }
            }
            .fixedSize()
        }
        .padding(.horizontal, 9).padding(.vertical, 8).background(Cumbre.bg, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }

    /// Modalidad, nivel, cordada, quién puede ir y el material que ya hay o falta, sin tener que abrirla.
    private var tags: some View {
        FlowLayoutView(spacing: 6) {
            if let d = meetup.discipline { MeetupTag(disciplineLabel(d)) }
            if let range = gradeRange(meetup.gradeMin, meetup.gradeMax) { MeetupTag(range) }
            if meetup.isRopeTeam { MeetupTag(L("fl_meetups_rope"), color: Cumbre.onSoftTerra, fill: Cumbre.softTerra) }
            if meetup.privacy != "OPEN" { MeetupTag(privacyLabel(meetup.privacy)) }
            ForEach(MeetupGearStatus.shared.lines(meetup: meetup), id: \.item) { MeetupGearTag(item: $0.item, ok: $0.ok) }
        }
    }
}

/// Foto de la quedada; sin ella, la cara de quien organiza con su aureola; sin nada, el icono.
struct MeetupCover: View {
    let meetup: Meetup
    let size: CGFloat
    var body: some View {
        if let url = meetup.photoUrl.flatMap({ URL(string: $0) }) {
            CachedImage(url: url) { $0.resizable().scaledToFill() } placeholder: { Cumbre.paper }.frame(width: size, height: size).clipShape(Circle())
        } else if meetup.creatorPhotoUrl != nil {
            AvatarCircle(url: meetup.creatorPhotoUrl, size: size, uid: meetup.creatorUid)
        } else {
            Circle().fill(Cumbre.softTerra).frame(width: size, height: size)
                .overlay { Image(systemName: "person.3").font(.system(size: size * 0.36)).foregroundStyle(Cumbre.onSoftTerra) }
        }
    }
}

/// Anillo con la nota en roca; en rocódromo, su dibujo en azul, como en el mapa.
struct MeetupPlaceIcon: View {
    let gym: Bool
    let score: Int?
    let size: CGFloat
    var body: some View {
        if !gym, let score {
            ScoreRing(score: score, size: size)
        } else {
            Circle().fill(gym ? Color(hex: 0x2563C7) : Cumbre.softTerra).frame(width: size, height: size).overlay {
                if gym {
                    Image("gym_ic_gym").renderingMode(.template).resizable().scaledToFit().foregroundStyle(.white).frame(width: size * 0.52, height: size * 0.52)
                } else {
                    Image(systemName: "mountain.2").font(.system(size: size * 0.4)).foregroundStyle(Cumbre.onSoftTerra)
                }
            }
        }
    }
}

/// «Jue 24» con su nota al lado.
struct MeetupDay: View {
    let iso: String
    let score: Int?
    var body: some View {
        HStack(spacing: 5) {
            Text(MeetupDays.label(iso)).font(.system(size: 11.5)).foregroundStyle(Cumbre.ink2)
            if let score {
                Text("\(score)").font(.system(size: 11.5, weight: .bold)).foregroundStyle(.white).padding(.horizontal, 6).background(Cumbre.score(score), in: Capsule())
            }
        }
        .lineLimit(1).padding(.leading, 8).padding(.trailing, score == nil ? 8 : 3).padding(.vertical, 2).background(Cumbre.paper, in: Capsule())
    }
}

/// «✓ Cuerda» en verde o «Falta gri-gri» en rojo.
struct MeetupGearTag: View {
    let item: String
    let ok: Bool
    var detail = ""
    var body: some View {
        let color = ok ? Cumbre.ok : Cumbre.bad
        let label = gearItemLabel(item)
        MeetupTag((ok ? "✓ \(label)" : L("meetup_list_gear_missing", label.lowercased())) + detail, color: color, fill: color.opacity(0.15))
    }
}

struct MeetupTag: View {
    let text: String
    let color: Color
    let fill: Color
    init(_ text: String, color: Color = Cumbre.ink2, fill: Color = Cumbre.paper) { self.text = text; self.color = color; self.fill = fill }
    var body: some View {
        Text(text).font(.system(size: 11.5, weight: .semibold)).foregroundStyle(color).padding(.horizontal, 9).padding(.vertical, 3).background(fill, in: Capsule())
    }
}
