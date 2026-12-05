package com.capcero.android

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Two genuinely different model families. Q4/Q8 are precision variants inside each family.
 */
enum class EngineVariant(
    val label: String,
    val quantization: String,
    val fileName: String,
    val downloadUrl: String,
    val downloadSizeLabel: String,
    val description: String,
    val expectedSizeBytes: Long? = null,
    val expectedSha256: String? = null,
    val isTurbo: Boolean = false,
    val isLcm: Boolean = false
) {
    SD15_Q4(
        "Stable Diffusion 1.5 · Compacto",
        "Q4_0",
        "stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf",
        "1,57 GB",
        "Motor generalista para escenas detalladas. Menor descarga; más compresión de pesos."
    ),
    SD15_Q8(
        "Stable Diffusion 1.5 · Alta precisión",
        "Q8_0",
        "stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf",
        "1,76 GB",
        "Misma base que el compacto, con cuantización menos agresiva. No es otra arquitectura."
    ),
    SD15_F16(
        "Stable Diffusion 1.5 · Precisión F16",
        "F16",
        "stable-diffusion-v1-5-pruned-emaonly-f16.gguf",
        "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-f16.gguf",
        "2,13 GB",
        "Pesos F16 con mucha menos cuantización. Ocupa más y puede exigir más memoria; no cambia la arquitectura."
    ),
    DREAMSHAPER_LCM_Q4(
        "DreamShaper LCM · Rápido realista",
        "Q4_0 + LCM",
        "dreamshaper-7-lcm-q4_0.gguf",
        "https://huggingface.co/darkmaniac7/TokForge-DreamShaper-LCM-GGUF-q4/resolve/main/dreamshaper-7-lcm-q4_0.gguf",
        "1,63 GB",
        "DreamShaper 7 con LCM integrado: estilo realista y generación destilada en pocos pasos. Modelo diferente de SD 1.5 base y SD-Turbo.",
        null,
        null,
        false,
        true
    ),
    SD_TURBO_Q4(
        "SD-Turbo · Rápido",
        "Q4_0",
        "sd_turbo_q4_0.gguf",
        "https://huggingface.co/samoudi/sd-turbo-gguf/resolve/main/sd_turbo_q4_0.gguf",
        "1,85 GB",
        "Modelo destilado diferente: genera en pocos pasos. Está orientado a velocidad, no a sustituir la calidad máxima de SD 1.5.",
        1_847_909_248L,
        "d069ef2b2d3d5c2465662d706c242a1016db56163c109bd7e3008a94cdd00359",
        true
    ),
    SD_TURBO_Q8(
        "SD-Turbo · Rápido alta precisión",
        "Q8_0",
        "sd_turbo_q8_0.gguf",
        "https://huggingface.co/samoudi/sd-turbo-gguf/resolve/main/sd_turbo_q8_0.gguf",
        "2,15 GB",
        "La misma arquitectura Turbo con mayor precisión de cuantización. Prioriza rapidez de muestreo; no es el motor de máximo detalle.",
        2_149_136_352L,
        "604cfbd79e72706884027ea9e883c2daf9b243598b71daa19b15871f6d8dc15f",
        true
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

/**
 * Reconciles the persisted DownloadManager request before treating a file as installed.
 * A partial GGUF file must never become selectable just because its header was written.
 */
fun hasActiveEngineDownload(context: Context): Boolean {
    val prefs = context.getSharedPreferences("creative_settings", Context.MODE_PRIVATE)
    val downloadId = prefs.getLong("active_model_download_id", -1L)
    if (downloadId <= 0L) return false

    val variant = runCatching {
        EngineVariant.valueOf(prefs.getString("active_model_download_variant", "").orEmpty())
    }.getOrNull()
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val cursor = runCatching {
        manager.query(DownloadManager.Query().setFilterById(downloadId))
    }.getOrNull()

    if (cursor == null) {
        variant?.let { engineModelFile(context, it).delete() }
        prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
        return false
    }

    val state = try {
        if (!cursor.moveToFirst()) null
        else cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
    } catch (_: Throwable) {
        null
    } finally {
        cursor.close()
    }

    return when (state) {
        DownloadManager.STATUS_PENDING,
        DownloadManager.STATUS_RUNNING,
        DownloadManager.STATUS_PAUSED -> true

        DownloadManager.STATUS_SUCCESSFUL -> {
            prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
            false
        }

        DownloadManager.STATUS_FAILED, null -> {
            variant?.let { engineModelFile(context, it).delete() }
            prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
            false
        }

        else -> true
    }
}

fun installedEngineModels(context: Context): List<EngineVariant> {
    if (hasActiveEngineDownload(context)) return emptyList()
    return EngineVariant.values().filter { isValidGgufModel(engineModelFile(context, it)) }
}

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

fun verifyEngineModelFile(file: File, variant: EngineVariant): Boolean {
    if (!isValidGgufModel(file)) return false
    if (variant.expectedSizeBytes != null && file.length() != variant.expectedSizeBytes) return false
    val expectedHash = variant.expectedSha256 ?: return true
    return runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }.equals(expectedHash, ignoreCase = true)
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
