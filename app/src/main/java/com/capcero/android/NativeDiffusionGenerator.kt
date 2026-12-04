package com.capcero.android

import android.graphics.Bitmap
import java.io.File

/**
 * Real, offline text-to-image generation using the MIT-licensed stable-diffusion.cpp runtime.
 * The model weights are downloaded separately by the user and never bundled in the APK.
 */
class NativeDiffusionGenerator(private val modelFile: File) {

    fun generate(prompt: String, seed: Long, steps: Int = 20, width: Int = 512, height: Int = 768): Bitmap {
        check(nativeAvailable) { "El motor de difusión nativo no está disponible en esta compilación." }
        check(modelFile.exists() && modelFile.length() > 0L) {
            "No se encuentra el modelo de imágenes. Descárgalo desde CapCero."
        }
        require(width in listOf(384, 512, 640) && height in listOf(576, 768, 960)) { "Resolución no compatible." }
        val pixels = nativeTxt2Img(
            modelFile.absolutePath,
            prompt,
            steps.coerceIn(8, 30),
            seed,
            width,
            height,
        ) ?: error("El modelo no pudo generar la imagen. Prueba con menos pasos o revisa el modelo descargado.")
        check(pixels.size == width * height) { "El motor devolvió una imagen incompleta." }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    private external fun nativeTxt2Img(
        modelPath: String,
        prompt: String,
        steps: Int,
        seed: Long,
        width: Int,
        height: Int,
    ): IntArray?

    companion object {
        val nativeAvailable: Boolean = runCatching {
            System.loadLibrary("capcero_diffusion")
        }.isSuccess
    }
}
