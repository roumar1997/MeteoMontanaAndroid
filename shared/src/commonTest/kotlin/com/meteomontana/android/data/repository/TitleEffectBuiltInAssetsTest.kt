package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.dto.TitleEffectDto
import com.meteomontana.android.data.api.dto.TitleEffectSpriteDto
import com.meteomontana.android.data.api.dto.TitleEffectsDto
import com.meteomontana.android.data.repository.TitleEffectRepositoryImpl.Companion.toDomain
import com.meteomontana.android.domain.model.TitleEffectCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TitleEffectBuiltInAssetsTest {

    @Test
    fun cameraIsBuiltIn() {
        val camera = assertNotNull(TitleEffectCatalog.BUILT_IN.find("CAMERA"))
        assertEquals(listOf("effect_camera1", "effect_camera2"), camera.sprites.map { it.asset })
    }

    @Test
    fun serverSpriteWithoutAssetBorrowsTheBundledOne() {
        // El servidor manda la cámara solo con URL: la app debe usar igualmente su copia empaquetada (sin esperar al CDN).
        val dto = TitleEffectsDto(listOf(TitleEffectDto(
            key = "camera",
            sprites = listOf(TitleEffectSpriteDto(url = "https://x/c1.png"), TitleEffectSpriteDto(url = "https://x/c2.png")),
        )))
        val camera = assertNotNull(dto.toDomain().find("CAMERA"))
        assertEquals(listOf("effect_camera1", "effect_camera2"), camera.sprites.map { it.asset })
        assertEquals(listOf("https://x/c1.png", "https://x/c2.png"), camera.sprites.map { it.url })
    }

    @Test
    fun unknownEffectKeepsItsServerAssets() {
        val dto = TitleEffectsDto(listOf(TitleEffectDto(key = "NEW", sprites = listOf(TitleEffectSpriteDto(url = "https://x/n.png")))))
        assertEquals(listOf(null), assertNotNull(dto.toDomain().find("NEW")).sprites.map { it.asset })
    }
}
