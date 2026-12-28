package com.meteomontana.android

import com.meteomontana.android.util.AppText
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.meteomontana.android.data.local.AccountStores
import com.meteomontana.android.data.outbox.OutboxFlusher
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.photos.CacheFotosOffline
import com.meteomontana.android.data.saved.SavedSchoolsSync
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class MeteoMontanaApp : Application(), ImageLoaderFactory {

    @Inject lateinit var outboxFlusher: OutboxFlusher
    @Inject lateinit var savedSchoolsSync: SavedSchoolsSync
    @Inject lateinit var accountStores: dagger.Lazy<AccountStores>
    @Inject lateinit var outbox: OutboxRepository
    @Inject lateinit var cacheFotos: CacheFotosOffline

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.meteomontana.android.util.AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        com.meteomontana.android.util.AppText.init(this)
        com.meteomontana.android.util.AppBuild.init(BuildConfig.API_BASE_URL, BuildConfig.DEBUG, getString(R.string.default_web_client_id), BuildConfig.VERSION_NAME)
        com.meteomontana.android.data.api.ApiLanguage.code = com.meteomontana.android.util.AppLanguage.effective(this)
        // Lo que no hace falta para pintar la primera pantalla espera a que el hilo principal quede libre.
        android.os.Looper.myQueue().addIdleHandler {
            com.meteomontana.android.data.map.MapLibreInit.ensure(this)
            com.meteomontana.android.push.PushChannel.ensure(this)
            // Lo que guardó una versión anterior es de quien tiene la sesión abierta ahora.
            CoroutineScope(Dispatchers.IO).launch { accountStores.get(); runCatching { outbox.adopt() } }
            outboxFlusher.start(this)
            savedSchoolsSync.start()
            false
        }
    }

    /**
     * Cargador de imágenes con UN interceptor: si la foto que se pide ya está
     * descargada para ver la escuela sin cobertura, se sirve el fichero local.
     *
     * Se hace AQUÍ y no en cada pantalla a propósito: así vale para todas las
     * fotos de la app (piedras, caras, mini-fichas) sin tocar ni un composable,
     * y nadie puede olvidarse de usarlo. Si la foto no está guardada, la
     * petición sigue su curso normal por red.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add { chain ->
                    val url = chain.request.data as? String
                    val local = url?.let { cacheFotos.rutaLocal(it) }
                    if (local == null) {
                        chain.proceed(chain.request)
                    } else {
                        chain.proceed(
                            chain.request.newBuilder().data(File(local)).build()
                        )
                    }
                }
            }
            // Las fotos entran con un fundido (esqueletos de carga, 2026-10): nada aparece de golpe.
            .crossfade(250)
            // Cachés explícitas: 20 % de la RAM de la app para fotos ya decodificadas y 250 MB en disco.
            .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.20).build() }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .build()
}
