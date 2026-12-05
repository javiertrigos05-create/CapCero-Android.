package com.capcero.android

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Downloadable quantization variants of the same SD 1.5 base model.
 * These are alternatives, not three different model architectures.
 */
enum class EngineVariant(
    val label: String,
    val quantization: String,
    val fileName: String,
    val downloadUrl: String,
    val downloadSizeLabel: String,
    val description: String
) {
    Q4_0(
        "Stable Diffusion 1.5 · Q4_0",
        "Q4_0",
        "stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf",
        "≈ 1,57 GB",
        "Archivo más pequeño; cuantización más agresiva y posible pérdida adicional de precisión."
    ),
    Q5_0(
        "Stable Diffusion 1.5 · Q5_0",
        "Q5_0",
        "stable-diffusion-v1-5-pruned-emaonly-Q5_0.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q5_0.gguf",
        "≈ 1,62 GB",
        "Punto intermedio entre tamaño de archivo y precisión de cuantización."
    ),
    Q8_0(
        "Stable Diffusion 1.5 · Q8_0",
        "Q8_0",
        "stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf",
        "≈ 1,76 GB",
        "Mayor precisión de cuantización de estas tres opciones; necesita más espacio en disco."
    )
}

enum class EngineRuntimeProfile(val label: String, val description: String) {
    LOW_RAM(
        "Menos RAM (2 hilos + 384 × 576)",
        "Baja la resolución interna y limita los hilos para reducir la memoria de trabajo. El modelo sigue cargado en RAM y el ahorro real depende del dispositivo."
    ),
    BALANCED(
        "Equilibrado",
        "Usa aproximadamente la mitad de los procesadores lógicos disponibles."
    ),
    SPEED(
        "Más velocidad (todos los hilos)",
        "Permite usar todos los procesadores lógicos. Puede acelerar el cálculo, pero también aumentar memoria temporal, batería y temperatura."
    );

    fun cpuThreads(availableProcessors: Int = Runtime.getRuntime().availableProcessors()): Int {
        val cores = availableProcessors.coerceAtLeast(1)
        return when (this) {
            LOW_RAM -> minOf(2, cores)
            BALANCED -> maxOf(1, (cores + 1) / 2)
            SPEED -> cores
        }
    }

    fun effectiveResolution(requested: String): String =
        if (this == LOW_RAM) "384 × 576" else requested
}

fun engineModelFile(context: Context, variant: EngineVariant): File {
    val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    return File(directory, variant.fileName)
}

fun installedEngineModels(context: Context): List<EngineVariant> =
    EngineVariant.values().filter { isValidGgufModel(engineModelFile(context, it)) }

fun installedEngineModel(context: Context): EngineVariant? =
    installedEngineModels(context).firstOrNull()

fun isValidGgufModel(file: File): Boolean {
    if (!file.isFile || file.length() < 1_000_000_000L) return false
    return runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(4)
            input.read(header) == 4 && header.contentEquals("GGUF".toByteArray(Charsets.US_ASCII))
        }
    }.getOrDefault(false)
}

/** The app deletes only its own cache and abandoned intermediate scene files. */
fun cleanAicreativeTemporaryFiles(context: Context): Long {
    var freedBytes = 0L

    fun sizeOf(file: File): Long {
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { sizeOf(it) } ?: 0L
    }

    listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { directory ->
        directory.listFiles()?.forEach { child ->
            freedBytes += sizeOf(child)
            child.deleteRecursively()
        }
    }

    val movieDirectory = File(
        context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
        "AICreativeJ"
    )
    val intermediatePattern = Regex("^[0-9a-fA-F-]{36}_scene_[0-9]+\\.png$")
    val narrationPattern = Regex("^[0-9a-fA-F-]{36}_voice\\.wav$")
    movieDirectory.listFiles()?.forEach { file ->
        if (file.isFile && (intermediatePattern.matches(file.name) || narrationPattern.matches(file.name))) {
            freedBytes += file.length()
            file.delete()
        }
    }
    return freedBytes
}
