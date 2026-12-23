package com.meteomontana.android.domain.util

/** Cómo colocar una foto dentro de una miniatura cuadrada de lado 1: tamaño y esquina, en lados de la miniatura. */
data class ThumbPlacement(val width: Double, val height: Double, val left: Double, val top: Double)

/**
 * Miniatura centrada en la LÍNEA y no en la foto: en una foto apaisada con la vía a un lado, el recorte central la dejaba
 * fuera. La foto llena el cuadrado (como «crop») y se desplaza hasta centrar el trazo, sin enseñar hueco. Compartido por
 * Android e iOS.
 */
object LineThumbCrop {
    /** @param aspect ancho / alto de la foto. @param points trazo normalizado (0..1); vacío = recorte central. */
    fun place(aspect: Double, points: List<Pair<Double, Double>>): ThumbPlacement {
        val ratio = if (aspect.isFinite() && aspect > 0.0) aspect else 1.0
        val w = if (ratio < 1) 1.0 else ratio
        val h = if (ratio < 1) 1 / ratio else 1.0
        val cx = if (points.isEmpty()) 0.5 else (points.minOf { it.first } + points.maxOf { it.first }) / 2
        val cy = if (points.isEmpty()) 0.5 else (points.minOf { it.second } + points.maxOf { it.second }) / 2
        return ThumbPlacement(w, h, offset(cx, w), offset(cy, h))
    }

    private fun offset(center: Double, size: Double): Double = (0.5 - center * size).coerceAtLeast(1 - size).coerceAtMost(0.0)
}
