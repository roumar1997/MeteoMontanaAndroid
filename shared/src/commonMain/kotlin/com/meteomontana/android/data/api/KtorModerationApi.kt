package com.meteomontana.android.data.api

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

/** Denuncia de contenido (para la cola del admin). */
@Serializable
data class ContentReportDto(
    val id: String,
    val targetType: String,          // COMMENT / NOTE / USER
    val targetId: String,
    val reason: String,              // SPAM / OFFENSIVE / FALSE_INFO / OTHER / HARASSMENT / INAPPROPRIATE_PHOTO / OFFENSIVE_NAME
    val snapshot: String? = null,    // copia del contenido denunciado
    val authorUid: String? = null,
    val reporterUid: String = "",
    val status: String = "PENDING",
    val resolution: String? = null,
    val createdAt: String? = null,
    /** Lo que contó quien denuncia (opcional). */
    val details: String? = null
)

@Serializable
data class ReportRequest(val targetType: String, val targetId: String, val reason: String, val details: String? = null)

/** Fila de denuncia en el historial de moderación de un usuario. */
@Serializable
data class ModReportRowDto(
    val type: String,
    val reason: String,
    val snapshot: String? = null,
    val createdAt: String? = null
)

/** Una acción de moderación ya aplicada (auditoría con motivo). */
@Serializable
data class ModActionRowDto(
    val action: String,           // WARN/SUSPEND/BAN/UNBAN/DELETE_NOTE/DELETE_COMMENT
    val reason: String? = null,
    val snapshot: String? = null,
    val createdAt: String? = null
)

/** Resumen de moderación de un usuario (consola de admin). */
@Serializable
data class UserModerationDto(
    val uid: String,
    val username: String? = null,
    val displayName: String? = null,
    val banned: Boolean = false,
    val suspendedUntil: String? = null,
    val warnings: Int = 0,
    val reportCount: Long = 0,
    val reports: List<ModReportRowDto> = emptyList(),
    val actions: List<ModActionRowDto> = emptyList()
)

/**
 * Moderación UGC (requisito App Store): denunciar comentarios/notas/usuarios,
 * bloquear usuarios, y la cola de revisión del admin.
 */
/** Resultado de renombrar desde admin: [moderation] si ha ido bien, si no [error] (taken / invalid / failed). */
data class AdminRenameResult(val moderation: UserModerationDto?, val error: String?)

class KtorModerationApi(private val client: HttpClient) {

    // Denunciar o bloquear dos veces da igual ([alreadyDoneIsFine]), pero si no llega al servidor hay que decirlo: antes
    // se callaba y la app contestaba «Gracias por avisar» sin haber mandado nada.
    @Throws(Exception::class)
    suspend fun report(targetType: String, targetId: String, reason: String, details: String? = null) = alreadyDoneIsFine {
        client.post("reports") {
            contentType(ContentType.Application.Json)
            setBody(ReportRequest(targetType, targetId, reason, details?.takeIf { it.isNotBlank() }))
        }
    }

    @Throws(Exception::class)
    suspend fun blockUser(uid: String) = alreadyDoneIsFine { client.post("users/$uid/block") }

    @Throws(Exception::class)
    suspend fun unblockUser(uid: String) = alreadyDoneIsFine { client.delete("users/$uid/block") }

    /** Uids que tengo bloqueados. LANZA si falla: una lista vacía borraría lo que el móvil ya sabe (ver `BlockedPeople`). */
    @Throws(Exception::class)
    suspend fun getBlocked(): Set<String> = client.get("me/blocked").body()

    // ── Admin ────────────────────────────────────────────────────────────

    // Las listas LANZAN si el servidor falla: devolver una vacía hacía que el panel dijera «Sin denuncias pendientes»
    // sin haberlas podido leer (Álvaro, 2026-12-25).

    @Throws(Exception::class)
    suspend fun getContentReports(): List<ContentReportDto> = client.get("admin/content-reports").body()

    /** action: REMOVE (borra el contenido) / IGNORE. null = ya la había resuelto alguien; cualquier otro fallo se lanza. */
    @Throws(Exception::class)
    suspend fun resolveContentReport(id: String, action: String): ContentReportDto? =
        try {
            client.post("admin/content-reports/$id/resolve") {
                contentType(ContentType.Application.Json)
                setBody(mapOf("action" to action))
            }.body()
        } catch (e: ResponseException) {
            if (e.response.status.value == 404 || e.response.status.value == 409) null else throw e
        }

    /** Listas del panel de admin (STATS pulsables). */
    @Throws(Exception::class)
    suspend fun getAdminUsers(): List<AdminUserRowDto> = client.get("admin/users").body()

    /** Quienes abrieron la app en los últimos [days] días (1 = hoy): misma cuenta que el cuadradito de la portada. */
    @Throws(Exception::class)
    suspend fun getAdminActiveUsers(days: Int): List<AdminUserRowDto> =
        client.get("admin/users") { parameter("activeDays", days) }.body()

    /** Quién entró un día concreto (Álvaro, 2026-09-30). [date] en ISO
     *  (yyyy-MM-dd); null = hoy. */
    @Throws(Exception::class)
    suspend fun getDailyActivity(date: String? = null): com.meteomontana.android.data.api.dto.DailyActivityDto =
        client.get("admin/activity/daily") {
            if (date != null) parameter("date", date)
        }.body()

    @Throws(Exception::class)
    suspend fun getAdminNotes(): List<AdminNoteRowDto> = client.get("admin/notes").body()

    /** Sugerencias/fallos mandados desde el botón "?" de ayuda. */
    @Throws(Exception::class)
    suspend fun getAdminSuggestions(): List<AdminSuggestionRowDto> = client.get("admin/suggestions").body()

    /** Marcar atendida y/o responder (push al autor si `reply` trae texto). */
    @Throws(Exception::class)
    suspend fun respondToSuggestion(id: String, resolved: Boolean?, reply: String?): AdminSuggestionRowDto? =
        client.patch("admin/suggestions/$id") {
            contentType(ContentType.Application.Json)
            setBody(RespondSuggestionRequest(resolved, reply))
        }.body()

    // ── Consola de moderación de usuarios (admin) ──────────────────────────
    // Devuelven el resumen actualizado para refrescar la ficha. Leer y sancionar LANZAN si fallan (un baneo que no llega
    // no puede parecer hecho); las de mensaje y nombre devuelven null y su pantalla lo dice.

    @Throws(Exception::class)
    suspend fun getUserModeration(uid: String): UserModerationDto? = client.get("admin/users/$uid/moderation").body()

    @Throws(Exception::class)
    suspend fun warnUser(uid: String, reason: String?): UserModerationDto? =
        client.post("admin/users/$uid/warn") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("reason" to (reason ?: "")))
        }.body()

    @Throws(Exception::class)
    suspend fun suspendUser(uid: String, days: Int, reason: String? = null): UserModerationDto? =
        client.post("admin/users/$uid/suspend") {
            contentType(ContentType.Application.Json)
            setBody(SuspendRequest(days, reason ?: ""))
        }.body()

    @Throws(Exception::class)
    suspend fun banUser2(uid: String, reason: String? = null): UserModerationDto? =
        client.post("admin/users/$uid/ban") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("reason" to (reason ?: "")))
        }.body()

    /** Mensaje del «Equipo Cumbre» (no del admin): le llega por push y se queda en su campana. null si falla. */
    suspend fun sendTeamMessage(uid: String, body: String): UserModerationDto? =
        try {
            client.post("admin/users/$uid/message") {
                contentType(ContentType.Application.Json)
                setBody(mapOf("body" to body))
            }.body()
        } catch (_: Throwable) { null }

    /** Cambia un nombre de usuario que no cumple las normas por uno neutro y se le explica. null si falla. */
    suspend fun resetUsername(uid: String): UserModerationDto? =
        try { client.post("admin/users/$uid/reset-username").body() } catch (_: Throwable) { null }

    /**
     * El admin pone el nombre visible y/o el usuario que elija (null o vacío = no se toca). Nunca lanza (Swift):
     * devuelve la ficha actualizada o el motivo del fallo («taken» = usuario ya cogido, «invalid» = formato, «failed»).
     */
    suspend fun renameUser(uid: String, username: String?, displayName: String?): AdminRenameResult =
        try {
            val m: UserModerationDto = client.post("admin/users/$uid/rename") {
                contentType(ContentType.Application.Json)
                setBody(mapOf("username" to (username ?: ""), "displayName" to (displayName ?: "")))
            }.body()
            AdminRenameResult(m, null)
        } catch (e: ResponseException) {
            AdminRenameResult(null, when (e.response.status.value) { 409 -> "taken"; 400 -> "invalid"; else -> "failed" })
        } catch (_: Throwable) { AdminRenameResult(null, "failed") }

    /** Cambia un nombre visible que no cumple las normas por uno neutro y se le explica. null si falla. */
    suspend fun resetDisplayName(uid: String): UserModerationDto? =
        try { client.post("admin/users/$uid/reset-name").body() } catch (_: Throwable) { null }

    @Throws(Exception::class)
    suspend fun unbanUser2(uid: String, reason: String? = null): UserModerationDto? =
        client.post("admin/users/$uid/unban") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("reason" to (reason ?: "")))
        }.body()
}

@Serializable
private data class SuspendRequest(val days: Int, val reason: String)

/** Fila de usuario para el panel de admin (STATS pulsables). */
@Serializable
data class AdminUserRowDto(
    val uid: String,
    val username: String? = null,
    val displayName: String? = null,
    val isAdmin: Boolean = false,
    val createdAt: String? = null,
    val lastSeen: String? = null,
    val photoPath: String? = null,
    /** Aportaciones aprobadas y denuncias recibidas. */
    val contributionCount: Long = 0,
    val reportCount: Long = 0
)

/** Fila de nota para el panel de admin. */
@Serializable
data class AdminNoteRowDto(
    val id: String,
    val schoolId: String? = null,
    val author: String? = null,
    val uid: String = "",
    val text: String = "",
    val createdAt: String? = null
)

@Serializable
private data class RespondSuggestionRequest(val resolved: Boolean?, val reply: String?)

/** Fila de sugerencia/fallo para el panel de admin. */
@Serializable
data class AdminSuggestionRowDto(
    val id: String,
    val uid: String = "",
    val email: String? = null,
    val displayName: String? = null,
    val message: String = "",
    val platform: String = "",
    val appVersion: String? = null,
    val createdAt: String? = null,
    val resolved: Boolean = false,
    val adminReply: String? = null,
    val repliedAt: String? = null
)
