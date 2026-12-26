package com.meteomontana.android.data.api.dto

import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupGear
import com.meteomontana.android.domain.model.MeetupGearCoverage
import com.meteomontana.android.domain.model.MeetupMember
import kotlinx.datetime.LocalDate

fun MeetupDto.toDomain(): Meetup = Meetup(
    id = id,
    schoolId = schoolId.orEmpty(),
    schoolName = schoolName,
    schoolLat = schoolLat,
    schoolLon = schoolLon,
    name = name,
    description = description,
    discipline = discipline,
    privacy = privacy,
    memberLimit = memberLimit,
    memberCount = memberCount,
    photoUrl = photoUrl,
    creatorUid = creatorUid,
    creatorUsername = creatorUsername,
    creatorPhotoUrl = creatorPhotoUrl,
    conversationId = conversationId,
    days = days,
    lastDay = lastDay,
    expiresAt = isoToEpochMillis(expiresAt),
    createdAt = isoToEpochMillis(createdAt),
    members = members.map { it.toDomain() },
    joined = joined,
    gymId = gymId,
    placeName = placeName,
    gradeMin = gradeMin,
    gradeMax = gradeMax,
    partnersWanted = partnersWanted,
    requiredGear = requiredGear.map { MeetupGear(it.item, it.qty) },
    gearCoverage = gearCoverage.map { MeetupGearCoverage(it.item, it.required, it.provided, it.ok) }
)

fun MeetupMemberDto.toDomain() = MeetupMember(
    uid = uid,
    username = username,
    displayName = displayName,
    photoUrl = photoUrl,
    gearJson = gearJson
)

private const val DAY_MS = 86_400_000L

/** Solo el día («2026-07-06T00:00:00» → su medianoche): basta para saber si una quedada ya pasó. */
internal fun isoToEpochMillis(iso: String): Long =
    runCatching { LocalDate.parse(iso.substringBefore('T')).toEpochDays() * DAY_MS }.getOrDefault(0L)

internal fun epochMillisToIso(millis: Long): String = "${LocalDate.fromEpochDays((millis / DAY_MS).toInt())}T00:00:00"
