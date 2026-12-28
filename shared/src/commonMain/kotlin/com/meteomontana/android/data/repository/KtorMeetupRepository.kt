package com.meteomontana.android.data.repository

import com.meteomontana.android.domain.model.OfflineException
import com.meteomontana.android.data.api.KtorMeetupApi
import com.meteomontana.android.data.api.dto.CreateMeetupRequestDto
import com.meteomontana.android.data.api.dto.MeetupAlertDto
import com.meteomontana.android.data.api.dto.MeetupGearDto
import com.meteomontana.android.data.api.dto.ReportRequestDto
import com.meteomontana.android.data.api.dto.SetAlertRequestDto
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.data.saved.MeetupCacheRepository
import com.meteomontana.android.domain.model.CreateMeetupRequest
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupAlertState
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.repository.MeetupRepository
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Clock

/**
 * Adaptador Ktor del puerto [MeetupRepository]. Orquesta la API remota y la caché
 * local (SQLDelight) — stale-while-revalidate: primero red, si falla devuelve la
 * caché filtrada (ver la lista de quedadas offline). La lógica vivía antes
 * repartida en los MeetupUseCases; centralizada aquí (cierra la violación
 * hexagonal: los use cases ya no tocan `KtorMeetupApi` concreto).
 *
 * [cache] es nullable porque en iOS la BD puede no existir; los use cases que la
 * necesitan solo se construyen cuando existe (gate en IosDependencyContainer),
 * pero el adaptador degrada con gracia igualmente.
 */
class KtorMeetupRepository(
    private val api: KtorMeetupApi,
    private val cache: MeetupCacheRepository?,
    /** null = se asume que puede haber red. Con red confirmada ausente, se
     *  salta directo a caché sin esperar el timeout de Ktor (Álvaro,
     *  2026-09-30, mismo fix que school detail). */
    private val networkMonitor: NetworkMonitor? = null,
) : MeetupRepository {

    override suspend fun getMeetups(schoolId: String?, date: String?, relation: String?): List<Meetup> {
        // Caché local, filtrando caducadas CON gracia (expiresAt es medianoche →
        // una quedada de hoy sigue viva; 2 días cubren el día + zonas horarias).
        suspend fun fromCache(): List<Meetup> {
            val cutoff = Clock.System.now().toEpochMilliseconds() -
                com.meteomontana.android.data.saved.MeetupCacheRepository.EXPIRY_GRACE_MS
            var result = (cache?.getAll() ?: emptyList()).filter { it.expiresAt > cutoff }
            if (schoolId != null) result = result.filter { it.schoolId == schoolId }
            if (date != null) result = result.filter { it.days.contains(date) }
            return result
        }
        // La copia no sabe de quién soy seguidor: con ese filtro, sin servidor no hay respuesta (y no «todas»).
        suspend fun fromCacheOr(failure: Exception): List<Meetup> =
            (if (relation == null) fromCache() else emptyList()).ifEmpty { throw failure }
        if (networkMonitor?.isOnlineNow() == false) {
            return fromCacheOr(OfflineException())
        }
        return try {
            val dtos = api.getMeetups(schoolId, date, relation)
            val unfiltered = schoolId == null && date == null && relation == null
            if (dtos.isNotEmpty()) cache?.saveAll(dtos)
            // Lista completa y con respuesta del servidor: lo que ya no viene (una quedada borrada) sale también
            // de la copia, así ni reaparece ni la copia lo devuelve cuando la lista queda vacía.
            if (unfiltered) cache?.retainOnly(dtos.map { it.id }.toSet())
            // Una respuesta vacía es una respuesta: con un filtro puesto, enseñar la copia era enseñar lo que no lo cumple.
            dtos.map { it.toDomain() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin red: caché si la hay. Si la caché TAMBIÉN está vacía, RELANZAMOS
            // en vez de devolver vacío → el VM (su catch conserva la lista actual)
            // no borra las quedadas que ya se veían (bug RC2, definitivo).
            fromCacheOr(e)
        }
    }

    override suspend fun getMeetup(id: String): Meetup? {
        return try {
            val dto = api.getMeetup(id)
            cache?.saveAll(listOf(dto))
            dto.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            when (e.response.status.value) {
                404, 410 -> { cache?.remove(id); throw e }   // ya no existe: enseñar la copia sería una quedada fantasma
                403 -> throw e
                else -> cache?.getById(id) ?: throw e
            }
        } catch (e: Exception) {
            cache?.getById(id) ?: throw e
        }
    }

    override suspend fun savedMeetup(id: String): Meetup? = cache?.getById(id)

    override suspend fun getMeetupByConversation(conversationId: String): Meetup? {
        return try {
            api.getMeetupByConversation(conversationId)?.toDomain()
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun createMeetup(req: CreateMeetupRequest): Meetup {
        val dto = api.createMeetup(
            CreateMeetupRequestDto(
                schoolId = req.schoolId.takeIf { it.isNotBlank() },
                name = req.name,
                description = req.description,
                discipline = req.discipline,
                privacy = req.privacy,
                memberLimit = req.memberLimit,
                photoUrl = req.photoUrl,
                days = req.days,
                gymId = req.gymId,
                gradeMin = req.gradeMin,
                gradeMax = req.gradeMax,
                partnersWanted = req.partnersWanted,
                requiredGear = req.requiredGear.map { MeetupGearDto(it.item, it.qty) }
            )
        )
        cache?.saveAll(listOf(dto))
        return dto.toDomain()
    }

    override suspend fun updateMeetup(meetupId: String, description: String?): Meetup {
        val dto = api.updateMeetup(meetupId, description)
        cache?.saveAll(listOf(dto))
        return dto.toDomain()
    }

    override suspend fun joinMeetup(id: String, invite: String?): Meetup {
        val dto = api.joinMeetup(id, invite = invite)
        cache?.saveAll(listOf(dto))
        return dto.toDomain()
    }

    override suspend fun leaveMeetup(id: String) {
        api.leaveMeetup(id)
        // Actualizar caché: not joined.
        val cached = cache?.getById(id)
        if (cached != null) {
            cache?.updateJoined(id, false, maxOf(0, cached.memberCount - 1))
        }
    }

    override suspend fun kickMember(meetupId: String, targetUid: String) {
        api.kickMember(meetupId, targetUid)
    }

    override suspend fun updateMyGear(meetupId: String, gearJson: String): Meetup =
        api.updateMyGear(meetupId, gearJson).toDomain()

    override suspend fun deleteMeetup(meetupId: String) {
        api.deleteMeetup(meetupId)
        cache?.remove(meetupId)
    }

    override suspend fun reportMeetup(meetupId: String, reportedUid: String?, reason: String, context: String?) {
        api.reportMeetup(meetupId, ReportRequestDto(reportedUid = reportedUid, reason = reason, context = context))
    }

    override suspend fun getMeetupAlert(): MeetupAlertState =
        api.getMeetupAlert()?.toState() ?: MeetupAlertState(enabled = false)

    override suspend fun setMeetupAlert(state: MeetupAlertState): MeetupAlertState {
        val dto = api.setMeetupAlert(
            SetAlertRequestDto(
                enabled = state.enabled, daysCsv = state.daysCsv, schoolId = state.schoolId,
                discipline = state.discipline, privacy = state.privacy,
                maxDistanceKm = state.maxDistanceKm, userLat = state.userLat, userLon = state.userLon
            )
        )
        return dto.toState()
    }

    override suspend fun getInviteLink(id: String): String = api.getInviteLink(id)

    private fun MeetupAlertDto.toState() = MeetupAlertState(
        enabled = enabled, daysCsv = daysCsv, schoolId = schoolId, schoolName = schoolName,
        discipline = discipline, privacy = privacy, maxDistanceKm = maxDistanceKm,
        userLat = userLat, userLon = userLon
    )
}
