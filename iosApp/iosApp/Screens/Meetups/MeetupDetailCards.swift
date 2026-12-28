import Shared
import SwiftUI

// Las tarjetas de la ficha de una quedada. Gemelas de `MeetupDetailBody.kt`.

/// Rótulo de la tarjeta con algo a la derecha.
private struct CardHeader<Trailing: View>: View {
    let label: String
    @ViewBuilder let trailing: () -> Trailing
    var body: some View {
        HStack(spacing: 8) {
            Text(label).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityAddTraits(.isHeader)
            trailing()
        }
    }
}

/// Píldora de papel dentro de una tarjeta.
private struct SmallAction: View {
    let label: String
    let icon: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 14))
                Text(label).font(.system(size: 12.5, weight: .semibold))
            }
            .foregroundStyle(Cumbre.ink2).padding(.leading, 10).padding(.trailing, 13).padding(.vertical, 8)
            .background(Cumbre.paper, in: Capsule()).contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// Dónde es: tocarlo abre la escuela o el rocódromo. Debajo, de qué va la quedada.
struct MeetupPlaceCard: View {
    let meetup: Meetup
    let distanceKm: Double?
    let score: Int?
    let spot: MeetupSpot?
    let onOpen: () -> Void

    var body: some View {
        PageCard {
            Button(action: onOpen) {
                HStack(spacing: 12) {
                    MeetupPlaceIcon(gym: meetup.isGymMeetup, score: score, size: 46)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(meetup.placeName ?? meetup.schoolName ?? "").font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        if let distanceKm { MutedText("\(Int(distanceKm)) km") }
                    }
                    .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            FlowLayoutView(spacing: 6) {
                if let d = meetup.discipline { MeetupTag(disciplineLabel(d)) }
                MeetupTag(privacyLabel(meetup.privacy))
                if let range = gradeRange(meetup.gradeMin, meetup.gradeMax) { MeetupTag(L("meetup_facts_level", range)) }
                if meetup.isRopeTeam { MeetupTag(L("fl_meetups_rope"), color: Cumbre.onSoftTerra, fill: Cumbre.softTerra) }
                else if let n = meetup.partnersWanted?.intValue { MeetupTag(LP("meetup_facts_partners", n)) }
            }
            if let spot { SmallAction(label: L("fl_menu_directions"), icon: "arrow.triangle.turn.up.right.diamond") { openDirections(lat: spot.lat, lon: spot.lon) } }
        }
    }
}

struct MeetupWhenCard: View {
    let days: [String]
    let scores: [String: Int]
    var body: some View {
        PageCard(L("fl_meetup_when")) {
            ForEach(days, id: \.self) { day in
                HStack(spacing: 12) {
                    tile(day)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(MeetupDays.full(day)).font(.system(size: 16, weight: .semibold)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
                        if let left = MeetupDays.left(day) { MutedText(left) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    if let score = scores[day] {
                        Text(L("fl_meetup_day_score", score)).font(.system(size: 12, weight: .bold)).foregroundStyle(.white)
                            .padding(.horizontal, 10).padding(.vertical, 3).background(Cumbre.score(score), in: Capsule())
                    }
                }
            }
        }
    }

    /// El recuadro de calendario: el número grande y su mes.
    private func tile(_ day: String) -> some View {
        VStack(spacing: 0) {
            Text(String(Int(day.suffix(2)) ?? 0)).font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.ink)
            Text(MeetupDays.month(day)).font(.system(size: 10.5, weight: .bold)).foregroundStyle(Cumbre.onSoftTerra)
        }
        .padding(.horizontal, 10).padding(.vertical, 7).frame(minWidth: 52).background(Cumbre.softTerra, in: RoundedRectangle(cornerRadius: 14))
    }
}

/// Lo que escribió quien organiza; vacío solo lo ve quien puede rellenarlo.
struct MeetupDescriptionCard: View {
    let text: String?
    let editable: Bool
    let onEdit: () -> Void
    var body: some View {
        let written = text?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if editable || !written.isEmpty {
            PageCard {
                CardHeader(label: L("fl_meetup_details")) { if editable { SmallAction(label: L("common_edit"), icon: "pencil", action: onEdit) } }
                if written.isEmpty { MutedText(L("meetup_detail_description_hint"), lines: 6) }
                else { Text(written).font(.system(size: 15)).lineSpacing(3).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true) }
            }
        }
    }
}

/// Lo que pide la quedada, cuánto hay ya, y lo que lleva uno.
struct MeetupGearCard: View {
    let meetup: Meetup
    let canEdit: Bool
    let onEdit: () -> Void
    var body: some View {
        let asked = meetup.gearCoverage
        // En un rocódromo sin vía no hay nada que llevar: la tarjeta solo ofrecía una hoja vacía.
        let nothing = MeetupGearItem.shared.forPlace(discipline: meetup.discipline, gym: meetup.gymId != nil).isEmpty
        if !asked.isEmpty || (canEdit && !nothing) {
            PageCard {
                CardHeader(label: L("fl_meetup_gear")) { if canEdit { SmallAction(label: L("meetup_detail_my_gear"), icon: "backpack", action: onEdit) } }
                if asked.isEmpty { MutedText(L("fl_meetup_gear_none"), lines: 6) } else {
                    FlowLayoutView(spacing: 6) {
                        ForEach(asked, id: \.item) { MeetupGearTag(item: $0.item, ok: $0.ok, detail: $0.required > 1 ? " \($0.provided)/\($0.required)" : "") }
                    }
                    MutedText(L(meetup.gearMissing ? "meetup_gear_missing" : "meetup_gear_ok"), lines: 6)
                }
            }
        }
    }
}

/// Quién va: tocar abre su perfil; quien organiza puede quitar a alguien.
struct MeetupPeopleCard: View {
    let meetup: Meetup
    let myUid: String?
    let onOpen: (String) -> Void
    let onKick: ((MeetupMember) -> Void)?

    var body: some View {
        let going = Int(meetup.memberCount), limit = meetup.memberLimit?.intValue
        let left = limit.map { $0 - going } ?? 0
        PageCard {
            CardHeader(label: limit.map { L("fl_meetup_people_of", going, $0) } ?? LP("meetup_chip_going", going)) {
                if left > 0 { MutedText(LP("meetup_spots_left", left)) }
            }
            // Quien organiza, el primero.
            ForEach(meetup.members.filter { $0.uid == meetup.creatorUid } + meetup.members.filter { $0.uid != meetup.creatorUid }, id: \.uid) { row($0) }
        }
    }

    private func row(_ m: MeetupMember) -> some View {
        let handle = m.username.map { "@\($0)" }
        let gear = gearSummaryText(m.gearJson, discipline: meetup.discipline, gym: meetup.gymId != nil)
        let line = [m.displayName == nil ? nil : handle, gear.isEmpty ? nil : gear].compactMap { $0 }.joined(separator: " · ")
        return HStack(spacing: 4) {
            Button { onOpen(m.uid) } label: {
                HStack(spacing: 12) {
                    AvatarCircle(url: m.photoUrl, size: 42, uid: m.uid, name: m.displayName ?? handle)
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text(m.displayName ?? handle ?? L("fl_meetup_someone")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                            if m.uid == meetup.creatorUid {
                                MeetupTag(L("meetup_detail_organized_by_short"), color: Cumbre.onSoftTerra, fill: Cumbre.softTerra).fixedSize()
                            }
                        }
                        if !line.isEmpty { MutedText(line, lines: 2) }
                    }
                    .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(minHeight: 48).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if let onKick, m.uid != myUid {
                FloatingHeaderIcon(icon: "person.badge.minus", label: L("meetup_detail_kick"), tint: Cumbre.bad) { onKick(m) }.frame(width: 44)
            }
        }
    }
}
