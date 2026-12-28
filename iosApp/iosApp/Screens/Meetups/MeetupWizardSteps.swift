import PhotosUI
import Shared
import SwiftUI

// Los tres pasos de «Nueva quedada». Gemelos de `MeetupPlaceStep.kt`, `MeetupDetailsStep.kt` y `MeetupFinalStep.kt`.

/// La pregunta grande de cada paso.
struct WizardQuestion: View {
    let key: String
    init(_ key: String) { self.key = key }
    var body: some View {
        Text(L(key).replacingOccurrences(of: "\n", with: " ")).font(Cumbre.serif(24, .bold)).foregroundStyle(Cumbre.ink)
            .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 4)
    }
}

/// Paso 1: dónde y cuándo. Desde la ficha de un sitio solo se pregunta cuándo.
struct MeetupPlaceStep: View {
    @Binding var draft: MeetupDraft
    let scores: [String: Int]
    let locked: Bool
    @State private var query = ""
    @State private var schools: [School] = []
    @State private var searched = false
    @StateObject private var gyms = GymPickerViewModel()
    @FocusState private var focused: Bool

    var body: some View {
        let fixed = locked && draft.hasPlace
        WizardQuestion(fixed ? "mw_step1_when_only" : "mw_step1_q")
        PageCard(L("mw_where")) {
            if !fixed {
                FloatingSegmented(segments: [FloatingSegment(false, L("create_meetup_place_school")), FloatingSegment(true, L("create_meetup_place_gym"))],
                                  selected: draft.placeIsGym) { gym in clear(); draft = draft.withPlaceKind(gym: gym) }
            }
            if draft.hasPlace {
                place(draft.placeName, L(fixed ? "mw_fixed" : "fl_meetup_change_place"), icon: fixed ? nil : "xmark",
                      action: fixed ? nil : { draft = draft.with(schoolId: "", gymId: .some(nil), placeName: "") })
            } else {
                FloatingSearchField(text: $query, placeholder: L(draft.placeIsGym ? "gym_search_hint" : "mw_place_school_hint"), focused: $focused)
                results
            }
        }
        // Al seguir escribiendo se cancela la búsqueda anterior: una respuesta lenta no puede pisar la de ahora.
        .task(id: "\(draft.placeIsGym)|\(query)") { await search() }
        .task {
            if let here = try? await AppDependencies.shared.container.locationProvider?.current() { gyms.setOrigin(lat: here.lat, lon: here.lon) }
        }
        PageCard(L("mw_when")) {
            FlowLayoutView(spacing: 6) { ForEach(MeetupDays.next(), id: \.self) { day($0) } }
        }
    }

    @ViewBuilder private var results: some View {
        let text = query.trimmingCharacters(in: .whitespaces)
        if draft.placeIsGym {
            let found = Array((text.isEmpty ? gyms.favorites + gyms.recents + gyms.nearby : gyms.results).prefix(8))
            if found.isEmpty && !text.isEmpty { SheetNote(L("mw_no_results")) }
            ForEach(found) { e in
                place(e.gym.name, whereIs(e), icon: nil) { clear(); draft = draft.withGym(id: e.gym.id, name: e.gym.name) }
            }
        } else {
            if searched && schools.isEmpty { SheetNote(L("mw_no_results")) }
            ForEach(schools, id: \.id) { s in place(s.name, s.location, icon: nil) { clear(); draft = draft.withSchool(id: s.id, name: s.name) } }
        }
    }

    private func clear() { query = ""; schools = []; searched = false; focused = false }

    private func search() async {
        let text = query.trimmingCharacters(in: .whitespaces)
        if draft.placeIsGym { gyms.query = text; return }
        guard text.count >= 2 else { schools = []; searched = false; return }
        try? await Task.sleep(nanoseconds: 200_000_000)
        guard !Task.isCancelled, let found = try? await AppDependencies.shared.container.searchSchools.invoke(query: text, limit: 8), !Task.isCancelled else { return }
        var seen = Set<String>()
        schools = found.filter { seen.insert($0.id).inserted }
        searched = true
    }

    /// «Madrid · a 3 km».
    private func whereIs(_ e: GymPickerEntry) -> String? {
        var towns: [String] = []
        for t in [e.gym.city, e.gym.province] where !t.isEmpty && !towns.contains(t) { towns.append(t) }
        let parts = [towns.isEmpty ? nil : towns.joined(separator: ", "), GymPresentation.distanceText(e.distanceKm)].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }

    private func place(_ name: String, _ detail: String?, icon: String?, action: (() -> Void)?) -> some View {
        Button { action?() } label: {
            HStack(spacing: 12) {
                MeetupPlaceIcon(gym: draft.placeIsGym, score: nil, size: 40)
                VStack(alignment: .leading, spacing: 1) {
                    Text(name).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    if let detail { Text(detail).font(.system(size: 13)).foregroundStyle(Cumbre.ink2) }
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                if let icon { Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink2) }
            }
            .frame(minHeight: 52).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(action == nil)
    }

    /// Un día; elegido, enseña la nota que se espera.
    private func day(_ iso: String) -> some View {
        let on = draft.days.contains(iso)
        return Button { draft = draft.toggleDay(iso: iso) } label: {
            HStack(spacing: 7) {
                Text(MeetupDays.label(iso)).font(.system(size: 13, weight: .semibold)).foregroundStyle(on ? .white : Cumbre.ink2)
                if on, let score = scores[iso] {
                    Text("\(score)").font(.system(size: 12, weight: .bold)).foregroundStyle(Cumbre.score(score)).padding(.horizontal, 7).padding(.vertical, 1)
                        .background(.white, in: Capsule())
                }
            }
            .padding(.horizontal, 13).padding(.vertical, 7).frame(minHeight: 36).background(on ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
            .contentShape(Capsule())
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Paso 2: qué se hace, de qué grado y cuánta gente se busca. Todo es opcional.
struct MeetupDetailsStep: View {
    @Binding var draft: MeetupDraft

    var body: some View {
        let limits = MeetupDraft.Companion.shared
        WizardQuestion("mw_step2_q")
        PageCard(L("mw_modality_both")) {
            FlowLayoutView(spacing: 6) {
                ChoicePill(L("mw_boulder_title"), draft.hasBoulder) { draft = draft.toggleBoulder() }
                ChoicePill(L("mw_route_title"), draft.hasRoute) { draft = draft.toggleRoute() }
            }
        }
        PageCard([L("mw_grade_group"), gradeRange(draft.gradeMin, draft.gradeMax)].compactMap { $0 }.joined(separator: " · ")) {
            FlowLayoutView(spacing: 6) {
                ForEach(limits.GRADE_LADDER, id: \.self) { g in ChoicePill(g.uppercased(), draft.isGradeSelected(grade: g)) { draft = draft.toggleGrade(tapped: g) } }
            }
            SheetNote(L("fl_meetup_grade_hint"))
        }
        PageCard(L("mw_partners_q")) {
            HStack {
                Text(LP("mw_people", Int(draft.partners))).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                CountStepper(value: Int(draft.partners), range: Int(limits.MIN_PARTNERS)...Int(limits.MAX_PARTNERS)) { draft = draft.withPartners(n: Int32($0)) }
            }
            ChoicePill(L("create_meetup_rope_team"), draft.isRopeTeam) { draft = draft.toggleRopeTeam() }
            if draft.isRopeTeam { SheetNote(L("mw_rope_team_hint")) }
        }
    }
}

/// Paso 3: material, quién puede ir, mensaje, nombre y foto; al final, cómo queda.
struct MeetupFinalStep: View {
    @ObservedObject var model: CreateMeetupModel
    @State private var picking = false
    @State private var picked: PhotosPickerItem?

    var body: some View {
        let draft = model.draft
        let gear = MeetupGearItem.shared.forPlace(discipline: draft.discipline, gym: draft.placeIsGym)
        WizardQuestion(gear.isEmpty ? "mw_step3_details" : "mw_step3_q")
        if !gear.isEmpty { gearCard(gear) }
        PageCard(L("mw_who_joins")) {
            FlowLayoutView(spacing: 6) {
                ForEach(["OPEN", "FOLLOWERS", "WOMEN"], id: \.self) { p in ChoicePill(privacyLabel(p), draft.privacy == p) { model.draft = draft.with(privacy: p) } }
            }
            SheetNote(L(draft.privacy == "WOMEN" ? "mw_privacy_women_sub" : (draft.privacy == "FOLLOWERS" ? "mw_privacy_followers_sub" : "mw_privacy_open_sub")))
        }
        PageCard(L("mw_message")) {
            SheetField(L("mw_message_hint"), text: Binding(get: { model.draft.description_ ?? "" }, set: { text in
                let blank = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                model.draft = model.draft.with(description: .some(blank ? nil : String(text.prefix(300))))
            }), maxLines: 5)
        }
        PageCard(L("mw_name_label")) {
            SheetField(model.defaultName, text: Binding(get: { model.draft.name }, set: { model.draft = model.draft.with(name: $0) }))
            HStack(spacing: 10) {
                if let url = draft.photoUrl.flatMap({ URL(string: $0) }) {
                    CachedImage(url: url) { $0.resizable().scaledToFill().allowsHitTesting(false) } placeholder: { Cumbre.paper }
                        .frame(width: 58, height: 58).clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
                WideButton(L(draft.photoUrl == nil ? "mw_photo_add" : "mw_photo_change"), look: .soft, enabled: !model.uploading, icon: "camera") { picking = true }
                if model.uploading { ProgressView().tint(Cumbre.terra) }
            }
        }
        .photosPicker(isPresented: $picking, selection: $picked, matching: .images)
        .onChange(of: picked) { _, item in if let item { model.upload(item); picked = nil } }
        PageCard(L("mw_summary")) {
            let days = draft.days.sorted().map { MeetupDays.label($0) }.joined(separator: ", ")
            Text([draft.placeName, days].filter { !$0.isEmpty }.joined(separator: " · ")).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink)
            let people = "\(draft.partners) \(LP("mw_people", Int(draft.partners)))"
            SheetNote([draft.discipline.map(disciplineLabel), people, gradeRange(draft.gradeMin, draft.gradeMax)].compactMap { $0 }.joined(separator: " · "))
        }
    }

    /// Se marca lo que hace falta y, si se cuenta, cuánto.
    private func gearCard(_ items: [String]) -> some View {
        PageCard(L("mw_gear_tap")) {
            FlowLayoutView(spacing: 6) {
                ForEach(items, id: \.self) { i in ChoicePill(gearItemLabel(i), model.draft.gear[i] != nil) { model.draft = model.draft.toggleGear(item: i) } }
            }
            ForEach(items.filter { MeetupGearItem.shared.hasQuantity(item: $0) && model.draft.gear[$0] != nil }, id: \.self) { i in
                HStack {
                    Text(gearItemLabel(i)).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                    CountStepper(value: model.draft.gear[i]?.intValue ?? 1, range: 1...Int(MeetupGearItem.shared.MAX_QTY)) {
                        model.draft = model.draft.withGearQty(item: i, qty: Int32($0))
                    }
                }
            }
        }
    }
}
