package com.meteomontana.android.ui.components

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.TitleEffectSpec
import com.meteomontana.android.domain.model.UserBadge
import com.meteomontana.android.domain.usecase.profile.GetUserBadgesUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Verificado (admin) y aureola del título alrededor de la foto para CUALQUIER persona en cualquier sitio (perfil, feed,
 * comentarios, chats). Álvaro, 2026-10-19. Las vistas dicen «voy a enseñar a esta persona» y la tienda los pide juntos.
 * Espejo de UserBadgeViews.swift.
 */
@Singleton
class UserBadgeStore @Inject constructor(
    private val getUserBadges: GetUserBadgesUseCase,
    @ApplicationContext context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Lo último que se supo de cada persona se guarda en el móvil: al abrir la app el check y el anillo salen AL INSTANTE
    // (como la foto) y se refrescan en segundo plano (Álvaro, 2026-10-22: «¿por qué tarda tanto?»). Espejo de iOS.
    private val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
    /** Uids de más antiguo a más reciente, para recortar la copia cuando crece. */
    private val order = ArrayDeque<String>()
    private val _badges = MutableStateFlow<Map<String, UserBadge>>(emptyMap())
    val badges: StateFlow<Map<String, UserBadge>> = _badges.asStateFlow()
    private val asked = mutableSetOf<String>()
    private val pending = mutableSetOf<String>()
    private var flushing = false
    private var cacheLoaded = false

    init {
        // Leer y descifrar la copia FUERA del hilo principal (antes se hacía al pintar la primera foto).
        scope.launch {
            val (cached, cachedOrder) = withContext(Dispatchers.IO) { loadCache() }
            val fresh = order.toList()
            order.clear()
            cachedOrder.filter { it !in fresh }.forEach { order.addLast(it) }
            fresh.forEach { order.addLast(it) }
            _badges.value = cached + _badges.value
            cacheLoaded = true
            if (fresh.isNotEmpty()) saveCache()
        }
    }

    private fun loadCache(): Pair<Map<String, UserBadge>, List<String>> = runCatching {
        val arr = JSONArray(prefs.getString(CACHE_KEY, "[]"))
        val map = LinkedHashMap<String, UserBadge>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            // isNull + getString, NO optString: con un null del JSON optString devuelve la CADENA «null».
            val uid = o.getString("uid")
            map[uid] = UserBadge(
                uid, o.getBoolean("verified"), o.getInt("level"), o.getBoolean("hidden"),
                if (o.isNull("title")) null else o.getString("title"),
                if (o.isNull("color")) null else o.getString("color"),
                if (o.isNull("effect")) null else o.getString("effect"),
                if (o.isNull("photo")) null else o.getString("photo")
            )
        }
        Pair<Map<String, UserBadge>, List<String>>(map, map.keys.toList())
    }.getOrDefault(Pair(emptyMap(), emptyList()))

    private fun saveCache() {
        if (!cacheLoaded) return  // aún no se ha leído la copia: se guarda al leerla
        // Foto fija en el hilo principal; el JSON y la escritura, fuera.
        val snapshot = order.mapNotNull { _badges.value[it] }
        scope.launch(Dispatchers.IO) {
            val arr = JSONArray()
            for (b in snapshot) {
                arr.put(JSONObject()
                    .put("uid", b.uid).put("verified", b.verified).put("level", b.titleLevel).put("hidden", b.titleHidden)
                    .put("title", b.specialTitle ?: JSONObject.NULL)
                    .put("color", b.specialColor ?: JSONObject.NULL)
                    .put("effect", b.titleEffect ?: JSONObject.NULL)
                    .put("photo", b.photoUrl ?: JSONObject.NULL))
            }
            prefs.edit().putString(CACHE_KEY, arr.toString()).apply()
        }
    }

    fun want(uid: String?) {
        if (uid.isNullOrBlank() || uid in asked) return
        pending += uid
        if (flushing) return
        flushing = true
        scope.launch {
            delay(50)
            val ids = pending.toList()
            pending.clear()
            flushing = false
            load(ids)
        }
    }

    /** Tras cambiar un título: se vuelve a pedir. */
    fun refresh(uid: String?) {
        if (uid.isNullOrBlank()) return
        asked -= uid
        want(uid)
    }

    private suspend fun load(uids: List<String>) {
        uids.filter { it !in asked }.chunked(150).forEach { chunk ->
            asked += chunk
            runCatching { getUserBadges(chunk) }
                .onSuccess { list ->
                    var map = _badges.value + list.associateBy { it.uid }
                    list.forEach { order.remove(it.uid); order.addLast(it.uid) }
                    // La copia no crece sin límite: se quedan las personas vistas más recientemente.
                    while (order.size > CACHE_LIMIT) map = map - order.removeFirst()
                    _badges.value = map
                    saveCache()
                }
                .onFailure { asked -= chunk.toSet() }
        }
    }

    private companion object {
        const val CACHE_PREFS = "user_badges"
        const val CACHE_KEY = "cache_v1"
        const val CACHE_LIMIT = 400
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UserBadgeStoreEntryPoint {
    fun userBadgeStore(): UserBadgeStore
}

@Composable
fun rememberUserBadgeStore(): UserBadgeStore {
    val context = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(context, UserBadgeStoreEntryPoint::class.java).userBadgeStore() }
}

/** El verificado y el título de una persona (null mientras llega o si no hay red). */
@Composable
fun rememberUserBadge(uid: String?): UserBadge? {
    if (LocalInspectionMode.current) return null // en las vistas previas y las capturas de prueba no hay almacén
    val store = rememberUserBadgeStore()
    LaunchedEffect(uid) { store.want(uid) }
    val all by store.badges.collectAsState()
    return uid?.let { all[it] }
}

/** El catálogo solo se mira si esta persona lleva efecto: casi ninguna foto de una lista lo necesita. */
@Composable
private fun rememberEffect(badge: UserBadge?): TitleEffectSpec? {
    val key = badge?.takeIf { !it.titleHidden }?.titleEffect?.takeIf { it.isNotBlank() } ?: return null
    return rememberTitleEffectCatalog().find(key)
}

/** Si lleva hadas, dragones… alrededor de la foto: animadas necesitan más sitio. */
@Composable
fun rememberHasTitleEffect(uid: String?): Boolean = rememberEffect(rememberUserBadge(uid)) != null

/** Color de la aureola: el del título especial, oro para el nivel 50, el de su título; nada si lo oculta o es Aspirante. */
private fun ringStyle(b: UserBadge): Pair<Color, Boolean>? {
    if (b.titleHidden) return null
    b.specialTitle?.takeIf { it.isNotBlank() }?.let {
        return (colorFromHexOrNull(b.specialColor) ?: Color(0xFFB8860B)) to true
    }
    if (b.titleLevel >= 50) return Color(0xFFD9A621) to true
    if (b.titleLevel <= 0) return null
    return titleColor(b.titleLevel) to false
}

/**
 * La aureola alrededor de la foto: se pone ANTES del `.size()/.clip()` de la imagen, así se dibuja por fuera del
 * círculo. Brillante y girando para «Señor de la Cumbre» y los títulos especiales. [animated]: las figuras del efecto dan
 * vueltas aunque la foto sea pequeña, y el hueco para ellas lo deja quien la pone (ver [rememberHasTitleEffect]).
 */
@Composable
fun Modifier.userRing(uid: String?, size: Dp, animated: Boolean = false): Modifier {
    val badge = rememberUserBadge(uid)
    // Hadas o dragones (los pone un admin): animados en el perfil (foto grande), quietos en el resto.
    val effect = rememberEffect(badge)
    val big = size >= 60.dp
    if (effect != null) return this.titleEffectHalo(effect, size, animated = animated || big, room = big && !animated)
    val style = badge?.let { ringStyle(it) } ?: return this
    val (color, shiny) = style
    val angle = if (shiny) {
        val t by rememberInfiniteTransition(label = "aureola").animateFloat(
            0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "giro")
        t
    } else 0f
    val width = (size * 0.07f).coerceAtLeast(2.dp)
    return this.drawWithContent {
        drawContent()
        val stroke = width.toPx()
        val radius = this.size.minDimension / 2f + stroke / 2f
        if (shiny) {
            rotate(angle) {
                drawCircle(
                    brush = Brush.sweepGradient(listOf(color, Color.White.copy(alpha = 0.95f), color, color.copy(alpha = 0.7f), color)),
                    radius = radius, style = Stroke(stroke)
                )
            }
        } else {
            drawCircle(color = color, radius = radius, style = Stroke(stroke))
        }
    }
}

/** El check azul de verificado junto al nombre, solo si esa persona es admin. */
@Composable
fun VerifiedCheck(uid: String?, size: Dp = 14.dp) {
    val badge = rememberUserBadge(uid)
    if (badge?.verified == true) {
        Icon(Icons.Filled.Verified, contentDescription = stringResource(R.string.verified),
            tint = Color(0xFF1C9CF0), modifier = Modifier.size(size))
    }
}
