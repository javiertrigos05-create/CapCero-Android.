package com.capcero.android

import android.graphics.Bitmap
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

fun interface DiffusionProgressListener {
    fun onProgress(step: Int, totalSteps: Int)
}

/**
 * Keeps one Stable Diffusion context alive for the complete scene batch.
 * This avoids reloading the 1.7 GB model for every image.
 */
class NativeDiffusionGenerator(private val modelFile: File, private val cpuThreads: Int) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val nativeContext: Long
    private val isTurbo: Boolean = modelFile.name.startsWith("sd_turbo_", ignoreCase = true)
    private val isLcm: Boolean = modelFile.name.contains("lcm", ignoreCase = true)

    init {
        check(nativeAvailable) { "El motor de difusión nativo no está disponible en esta compilación." }
        check(modelFile.isFile && modelFile.length() >= 1_000_000_000L) {
            "No se encuentra el modelo de imágenes. Descárgalo antes de generar."
        }
        val hasGgufHeader = runCatching {
            modelFile.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 && header.contentEquals("GGUF".toByteArray(Charsets.US_ASCII))
            }
        }.getOrDefault(false)
        check(hasGgufHeader) {
            "El archivo del modelo no tiene una cabecera GGUF válida. Elimínalo y vuelve a descargarlo."
        }
        nativeContext = nativeCreateContext(modelFile.absolutePath, cpuThreads.coerceIn(1, Runtime.getRuntime().availableProcessors().coerceAtLeast(1)))
        check(nativeContext != 0L) {
            "No se pudo cargar el modelo Stable Diffusion. Comprueba el archivo y la memoria disponible."
        }
    }

    fun generate(
        prompt: String,
        seed: Long,
        steps: Int = 20,
        cfgScale: Float = when { isLcm -> 1.5f; isTurbo -> 1.0f; else -> 7.0f },
        width: Int = 512,
        height: Int = 768,
        progressListener: DiffusionProgressListener? = null
    ): Bitmap {
        check(!closed.get()) { "El motor de imágenes ya se ha cerrado." }
        require(width in listOf(384, 512, 640) && height in listOf(576, 768, 960)) {
            "Resolución no compatible."
        }
        val pixels = nativeGenerateImage(
            nativeContext,
            prompt,
            steps.coerceIn(if (isTurbo || isLcm) 1 else 8, 30),
            cfgScale,
            if (isLcm) 9 else if (isTurbo) 1 else 1,
            seed,
            width,
            height,
            progressListener
        ) ?: error("El modelo no pudo generar la imagen. Prueba con un nivel de esfuerzo inferior o revisa el modelo.")
        check(pixels.size == width * height) { "El motor devolvió una imagen incompleta." }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) nativeReleaseContext(nativeContext)
    }

    private external fun nativeCreateContext(modelPath: String, cpuThreads: Int): Long

    private external fun nativeGenerateImage(
        contextHandle: Long,
        prompt: String,
        steps: Int,
        cfgScale: Float,
        sampleMethod: Int,
        seed: Long,
        width: Int,
        height: Int,
        progressListener: DiffusionProgressListener?
    ): IntArray?

    private external fun nativeReleaseContext(contextHandle: Long)

    companion object {
        val nativeAvailable: Boolean = runCatching {
            System.loadLibrary("capcero_diffusion")
        }.isSuccess
    }
}
