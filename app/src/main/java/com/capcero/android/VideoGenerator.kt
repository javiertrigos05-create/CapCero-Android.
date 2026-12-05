package com.capcero.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.app.ActivityManager
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Effects
import androidx.media3.effect.Presentation
import androidx.media3.effect.MatrixTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos

data class GenerationProgress(val percent: Int, val stage: String, val remainingMs: Long?)

enum class VideoStyle(val label: String, val visualPrompt: String) {
    CINEMATIC("Cinematográfico realista", "cinematic photorealistic movie still, natural film lighting, realistic environments, detailed composition"),
    ANIME("Anime", "high quality Japanese anime film frame, expressive character design, hand-painted background, detailed anime illustration"),
    DOCUMENTARY("Documental", "documentary photography, authentic natural lighting, realistic candid scene, editorial visual storytelling"),
    THREE_D("Animación 3D", "high-end 3D animated film frame, detailed materials, cinematic lighting, expressive characters"),
    WATERCOLOR("Acuarela", "beautiful watercolor illustration, visible paper texture, expressive brushwork, atmospheric colors"),
    PIXEL("Pixel art", "high quality pixel art scene, deliberate pixel clusters, rich retro game environment")
}

/**
 * Builds a short vertical film from real locally generated scene illustrations.
 * Script paragraphs are not burned into the images: the story is shown visually and narrated
 * separately. Stable Diffusion inference runs locally through stable-diffusion.cpp.
 */
@UnstableApi
class VideoGenerator(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun generate(
        title: String,
        script: String,
        reference: String = "",
        style: VideoStyle,
        modelFile: File,
        steps: Int = 20,
        resolution: String = "512 × 768",
        aspectRatio: String = "9:16",
        outputQuality: String = "720p",
        cpuThreads: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
        cancellationRequested: AtomicBoolean = AtomicBoolean(false),
        onStatus: (String) -> Unit,
        onProgress: (GenerationProgress) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (script.isBlank()) {
            onError("Escribe un guion antes de generar el vídeo.")
            return
        }
        if (!NativeDiffusionGenerator.nativeAvailable) {
            onError("Esta compilación no incluye el motor nativo de imágenes.")
            return
        }
        if (!modelFile.exists() || modelFile.length() == 0L) {
            onError("Falta el modelo de imágenes. Descárgalo antes de generar.")
            return
        }

        Thread {
            val outputDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                "AICreativeJ"
            ).apply { mkdirs() }
            val jobId = UUID.randomUUID().toString()
            var sceneFiles: List<File> = emptyList()
            try {
                check(!cancellationRequested.get()) { "Generación cancelada." }
                val scenes = splitIntoScenes(script)
                if (scenes.isEmpty()) error("No se han podido detectar escenas en el guion.")
                if (scenes.size > 12) error("El guion se divide en ${scenes.size} escenas. Esta versión admite hasta 12 por vídeo; acorta o divide el guion para evitar que se omita contenido.")
                val dimensions = when (resolution) {
                    "384 × 576" -> 384 to 576
                    "640 × 960" -> 640 to 960
                    else -> 512 to 768
                }
                check(outputDir.isDirectory && outputDir.canWrite()) {
                    "AICreativeJ no puede escribir en su carpeta de vídeos. Comprueba el almacenamiento disponible."
                }
                val availableBytes = StatFs(outputDir.absolutePath).availableBytes
                val estimatedWorkspaceBytes = maxOf(
                    384L * 1024L * 1024L,
                    scenes.size.toLong() * dimensions.first * dimensions.second * 4L +
                        128L * 1024L * 1024L
                )
                check(availableBytes >= estimatedWorkspaceBytes) {
                    "Espacio insuficiente para generar con seguridad. Libera espacio e inténtalo de nuevo. " +
                        "Disponible: ${formatStorage(availableBytes)}; recomendado antes de empezar: ${formatStorage(estimatedWorkspaceBytes)}."
                }
                val preflightWarnings = mutableListOf<String>()
                val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memoryInfo)
                if (memoryInfo.lowMemory) {
                    preflightWarnings.add("Android indica que queda poca memoria libre; cerrar otras aplicaciones puede ayudar.")
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    if (powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                        preflightWarnings.add("El dispositivo está muy caliente; conviene dejarlo enfriar antes de una generación larga.")
                    }
                }
                val preflightStatus = if (preflightWarnings.isEmpty()) {
                    "Almacenamiento comprobado. Cargando el modelo visual en memoria…"
                } else {
                    "Aviso antes de generar: ${preflightWarnings.joinToString(" ")}"
                }
                postStatus(onStatus, preflightStatus)
                postProgress(onProgress, GenerationProgress(0, "Cargando modelo · preparando motor", null))
                val diffusion = NativeDiffusionGenerator(modelFile, cpuThreads.coerceIn(1, Runtime.getRuntime().availableProcessors().coerceAtLeast(1)))
                val sceneTimes = mutableListOf<Long>()
                try {
                    val generatedScenes = mutableListOf<File>()
                    sceneFiles = generatedScenes
                    val seedBase = (title + "|" + reference).hashCode().toLong()
                    scenes.forEachIndexed { index, scene ->
                        check(!cancellationRequested.get()) { "Generación cancelada antes de la escena ${index + 1}." }
                        // Re-check Android's system memory-pressure signal between native
                        // inference calls. Never silently lower the user's chosen resolution.
                        val sceneMemoryInfo = ActivityManager.MemoryInfo()
                        activityManager.getMemoryInfo(sceneMemoryInfo)
                        check(!sceneMemoryInfo.lowMemory) {
                            "Android ha señalado presión crítica de memoria antes de la escena ${index + 1}. " +
                                "La generación se ha detenido para reducir el riesgo de cierre. " +
                                "Cierra otras aplicaciones y vuelve a intentarlo; la resolución elegida no se ha cambiado."
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            val scenePowerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                            check(scenePowerManager.currentThermalStatus < PowerManager.THERMAL_STATUS_SEVERE) {
                                "El dispositivo ha alcanzado una temperatura elevada durante la generación. " +
                                    "Se ha detenido antes de iniciar otra escena; deja que se enfríe y vuelve a intentarlo."
                            }
                        }
                        val started = System.currentTimeMillis()
                        postStatus(onStatus, "Generando imagen ${index + 1} de ${scenes.size} (${style.label})…")
                        val prompt = buildVisualPrompt(title, scene, reference, style, index, scenes.size, aspectRatio)
                        val isTurboEngine = modelFile.name.startsWith("sd_turbo_", ignoreCase = true)
                        val isLcmEngine = modelFile.name.contains("lcm", ignoreCase = true)
                        val engineSteps = when {
                            isTurboEngine -> 4
                            isLcmEngine -> 6
                            else -> steps.coerceIn(8, 30)
                        }
                        val engineCfgScale = when {
                            isTurboEngine -> 1.0f
                            isLcmEngine -> 1.5f
                            else -> 7.0f
                        }
                        when {
                            isTurboEngine -> postStatus(onStatus, "SD-Turbo: 4 pasos destilados · CFG 1.0")
                            isLcmEngine -> postStatus(onStatus, "DreamShaper LCM: 6 pasos · CFG 1.5 · sampler LCM")
                        }
                        val bitmap = diffusion.generate(
                            prompt,
                            seedBase + index.toLong() * 1_000_003L,
                            engineSteps,
                            engineCfgScale,
                            dimensions.first,
                            dimensions.second,
                            DiffusionProgressListener { step, total ->
                                if (total > 0) {
                                    val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                                    val stepFraction = (step.toFloat() / total.toFloat()).coerceIn(0.01f, 1f)
                                    val estimatedSceneTotal = (elapsed / stepFraction).toLong()
                                    val remainingCurrent = (estimatedSceneTotal - elapsed).coerceAtLeast(0L)
                                    val averageScene = if (sceneTimes.isNotEmpty()) sceneTimes.average().toLong() else estimatedSceneTotal
                                    val remainingFuture = averageScene * (scenes.size - index - 1)
                                    val overall = (((index + stepFraction) / scenes.size) * 80f).toInt().coerceIn(1, 80)
                                    postProgress(
                                        onProgress,
                                        GenerationProgress(
                                            overall,
                                            "Imagen ${index + 1}/${scenes.size} · paso $step/$total",
                                            remainingCurrent + remainingFuture
                                        )
                                    )
                                }
                            }
                        )
                        check(!cancellationRequested.get()) { "Generación cancelada tras la escena ${index + 1}." }
                        val file = File(outputDir, "${jobId}_scene_${index + 1}.png")
                        generatedScenes.add(file)
                        try {
                            FileOutputStream(file).use { stream ->
                                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                                    "No se pudo guardar la imagen de la escena ${index + 1}."
                                }
                            }
                        } finally {
                            bitmap.recycle()
                        }
                        sceneTimes.add(System.currentTimeMillis() - started)
                        val done = index + 1
                        val avg = sceneTimes.average().toLong()
                        val eta = avg * (scenes.size - done)
                        postProgress(onProgress, GenerationProgress((done * 80f / scenes.size).toInt(), "Imágenes completadas: $done/${scenes.size}", eta))
                    }
                } finally {
                    diffusion.close()
                }
                check(!cancellationRequested.get()) { "Generación cancelada antes de preparar la narración." }
                postStatus(onStatus, "Imágenes terminadas. Preparando narración…")
                postProgress(onProgress, GenerationProgress(82, "Preparando narración", null))
                if (cancellationRequested.get()) error("Generación cancelada antes de exportar.")
                createNarrationAndExport(script, sceneFiles, outputDir, jobId, aspectRatio, outputQuality, cancellationRequested, onStatus, onProgress, onComplete, onError)
            } catch (error: Throwable) {
                sceneFiles.forEach { it.delete() }
                postError(onError, error.message ?: "No se pudieron generar las escenas.")
            }
        }.start()
    }

    private fun formatStorage(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) String.format(Locale.ROOT, "%.2f GB", gb)
        else String.format(Locale.ROOT, "%.0f MB", bytes / (1024.0 * 1024.0))
    }

    private fun buildVisualPrompt(title: String, scene: String, reference: String, style: VideoStyle, index: Int, total: Int, aspectRatio: String): String {
        val cleanScene = scene.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ").take(520)
        val cleanReference = reference.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ").take(300)
        val composition = when (aspectRatio) {
            "16:9" -> "wide horizontal cinematic composition 16:9"
            "1:1" -> "balanced square composition 1:1"
            else -> "vertical portrait composition 9:16"
        }
        return "${style.visualPrompt}, $composition, a single carefully directed story-film shot, " +
            "story title '${title.take(100)}', shot ${index + 1} of $total. " +
            "Creative direction and visual identity: $cleanReference. " +
            "Depict this exact story moment, not a poster or a collage: $cleanScene. " +
            "Prioritize one readable focal subject, a clear foreground and background, " +
            "intentional camera distance and angle, expressive but natural pose, " +
            "believable lighting motivated by the location, controlled depth and clean silhouette. " +
            "Preserve the same character identity, clothing, age, hairstyle, facial features, " +
            "environment design and color language whenever they recur in the sequence. " +
            "Keep important faces and story actions unobstructed; avoid random extra people or props. " +
            "Polished professional visual storytelling, coherent perspective and anatomy, " +
            "no lettering, no typography, no subtitles, no captions, no logos, no watermark."
    }

    private fun splitIntoScenes(script: String): List<String> {
        val paragraphs = script.trim().split(Regex("\\n\\s*\\n"))
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
        val source = if (paragraphs.size > 1) paragraphs else {
            script.trim().replace(Regex("\\s+"), " ")
                .split(Regex("(?<=[.!?])\\s+"))
                .filter { it.isNotBlank() }
                .chunked(2)
                .map { it.joinToString(" ") }
        }
        val scenes = mutableListOf<String>()
        source.forEach { paragraph ->
            val current = StringBuilder()
            paragraph.split(Regex("\\s+")).forEach { word ->
                if (word.length > 520) {
                    if (current.isNotEmpty()) {
                        scenes.add(current.toString())
                        current.setLength(0)
                    }
                    word.chunked(520).forEach { scenes.add(it) }
                } else if (current.isNotEmpty() && current.length + word.length + 1 > 520) {
                    scenes.add(current.toString())
                    current.setLength(0)
                    current.append(word)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(word)
                }
            }
            if (current.isNotEmpty()) scenes.add(current.toString())
        }
        return scenes.ifEmpty { listOf(script.take(520)) }
    }

    private fun createNarrationAndExport(
        script: String,
        sceneFiles: List<File>,
        outputDir: File,
        jobId: String,
        aspectRatio: String,
        outputQuality: String,
        cancellationRequested: AtomicBoolean,
        onStatus: (String) -> Unit,
        onProgress: (GenerationProgress) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        val completed = AtomicBoolean(false)
        val audioFile = File(outputDir, "${jobId}_voice.wav")
        fun cancelNarration(ttsInstance: TextToSpeech?) {
            if (!completed.compareAndSet(false, true)) return
            runCatching { ttsInstance?.stop() }
            runCatching { ttsInstance?.shutdown() }
            audioFile.delete()
            sceneFiles.forEach { it.delete() }
            postError(onError, "Generación cancelada durante la narración o antes de exportar.")
        }
        lateinit var tts: TextToSpeech

        fun exportWithAudio(file: File?) {
            if (cancellationRequested.get()) {
                cancelNarration(if (::tts.isInitialized) tts else null)
                return
            }
            if (!completed.compareAndSet(false, true)) return
            runCatching { tts.shutdown() }
            val usableAudio = file?.takeIf { it.exists() && it.length() > 0L }
            if (usableAudio == null) {
                postStatus(onStatus, "Aviso: el servicio de voz no está disponible; se exportará el vídeo sin narración.")
            } else {
                postStatus(onStatus, "Narración lista. Aplicando movimiento y exportando vídeo…")
            }
            postProgress(onProgress, GenerationProgress(85, if (usableAudio == null) "Exportando vídeo sin narración" else "Narración lista · exportando vídeo", null))
            exportVideo(sceneFiles, usableAudio,
                outputDir, jobId, aspectRatio, outputQuality, cancellationRequested, onStatus, onProgress, onComplete, onError)
        }

        tts = TextToSpeech(context) { status ->
            if (cancellationRequested.get()) {
                cancelNarration(tts)
                return@TextToSpeech
            }
            if (status != TextToSpeech.SUCCESS) {
                exportWithAudio(null)
                return@TextToSpeech
            }
            // The app must not rely on an online TTS voice. If Android has no
            // installed offline Spanish voice, export without narration rather than use data.
            val offlineSpanishVoice = runCatching {
                tts.voices
                    ?.filter { it.locale.language == "es" && !it.isNetworkConnectionRequired }
                    ?.sortedBy { it.locale.country != "ES" }
                    ?.firstOrNull()
            }.getOrNull()
            if (offlineSpanishVoice == null) {
                postStatus(onStatus, "No hay una voz española sin conexión instalada. El vídeo se exportará sin narración para evitar consumo de datos.")
                exportWithAudio(null)
                return@TextToSpeech
            }
            val language = tts.isLanguageAvailable(offlineSpanishVoice.locale)
            if (language < TextToSpeech.LANG_AVAILABLE) {
                exportWithAudio(null)
                return@TextToSpeech
            }
            tts.voice = offlineSpanishVoice
            tts.setSpeechRate(0.98f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = exportWithAudio(audioFile)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = exportWithAudio(null)
                override fun onError(utteranceId: String?, errorCode: Int) = exportWithAudio(null)
            })
            if (cancellationRequested.get()) {
                cancelNarration(tts)
                return@TextToSpeech
            }
            val result = tts.synthesizeToFile(script, Bundle(), audioFile, jobId)
            if (result != TextToSpeech.SUCCESS) exportWithAudio(null)
            else postStatus(onStatus, "Narrando el guion y montando las escenas…")
        }
        val cancellationPoll = object : Runnable {
            override fun run() {
                if (completed.get()) return
                if (cancellationRequested.get()) {
                    cancelNarration(tts)
                    return
                }
                mainHandler.postDelayed(this, 300L)
            }
        }
        mainHandler.post(cancellationPoll)
    }

    private fun exportVideo(
        sceneFiles: List<File>,
        audioFile: File?,
        outputDir: File,
        jobId: String,
        aspectRatio: String,
        outputQuality: String,
        cancellationRequested: AtomicBoolean,
        onStatus: (String) -> Unit,
        onProgress: (GenerationProgress) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            onStatus(if (audioFile != null) "Montando vídeo y narración MP4…" else "Montando vídeo MP4…")
            val output = File(outputDir, "AICreativeJ_${jobId.take(8)}.mp4")
            try {
                val narrationDurationMs = audioFile?.let { file ->
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
                        } finally {
                            retriever.release()
                        }
                    }.getOrNull()
                }
                val sceneCount = sceneFiles.size.coerceAtLeast(1)
                val totalSceneDurationMs = maxOf(
                    sceneCount.toLong() * 500L,
                    narrationDurationMs ?: sceneCount.toLong() * 5_000L
                )
                val baseSceneDurationMs = totalSceneDurationMs / sceneCount
                val extraSceneDurationMs = totalSceneDurationMs % sceneCount

                val outputSize = outputDimensions(aspectRatio, outputQuality)
                val framing = Presentation.createForWidthAndHeight(
                    outputSize.first,
                    outputSize.second,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
                val videoItems = sceneFiles.mapIndexed { index, image ->
                    val sceneDurationMs = baseSceneDurationMs + if (index.toLong() < extraSceneDurationMs) 1L else 0L
                    val sceneDurationUs = sceneDurationMs * 1_000L
                    val item = MediaItem.Builder().setUri(Uri.fromFile(image))
                        .setImageDurationMs(sceneDurationMs).build()
                    val direction = if (index % 2 == 0) 1f else -1f
                    val motion = MatrixTransformation { presentationTimeUs ->
                        val progress = (presentationTimeUs.toFloat() / sceneDurationUs.toFloat())
                            .coerceIn(0f, 1f)
                        val eased = ((1.0 - cos(progress * PI)) / 2.0).toFloat()
                        val scale = 1.035f + 0.045f * eased
                        val horizontalShift = direction * (eased - 0.5f) * 0.035f
                        val verticalShift = -direction * (eased - 0.5f) * 0.025f
                        Matrix().apply {
                            postScale(scale, scale)
                            postTranslate(horizontalShift, verticalShift)
                        }
                    }
                    EditedMediaItem.Builder(item)
                        .setFrameRate(30)
                        .setEffects(Effects(emptyList(), listOf(framing, motion)))
                        .build()
                }
                val sequences = mutableListOf(EditedMediaItemSequence.Builder(videoItems).build())
                if (audioFile != null) {
                    val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
                    @Suppress("DEPRECATION")
                    val audioSequence = EditedMediaItemSequence.Builder(listOf(audioItem))
                        .experimentalSetForceAudioTrack(true).build()
                    sequences.add(audioSequence)
                }
                val composition = Composition.Builder(sequences).build()
                val exportStartedAt = System.currentTimeMillis()
                val exportFinished = AtomicBoolean(false)
                val progressHolder = ProgressHolder()
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (!exportFinished.compareAndSet(false, true)) return
                            sceneFiles.forEach { it.delete() }
                            audioFile?.delete()
                            if (cancellationRequested.get()) {
                                output.delete()
                                onError("Generación cancelada durante la exportación del MP4.")
                                return
                            }
                            if (!output.isFile || output.length() <= 0L) {
                                output.delete()
                                onError("La exportación terminó sin producir un MP4 válido. Vuelve a intentarlo.")
                                return
                            }
                            postProgress(onProgress, GenerationProgress(100, "Vídeo terminado", 0L))
                            onComplete(output)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (!exportFinished.compareAndSet(false, true)) return
                            output.delete()
                            sceneFiles.forEach { it.delete() }
                            audioFile?.delete()
                            if (cancellationRequested.get()) {
                                onError("Generación cancelada durante la exportación del MP4.")
                            } else {
                                onError("No se pudo exportar el MP4: ${exportException.message ?: "error multimedia"}.")
                            }
                        }
                    }).build()
                transformer.start(composition, output.absolutePath)
                val pollProgress = object : Runnable {
                    override fun run() {
                        if (exportFinished.get()) return
                        if (cancellationRequested.get()) {
                            if (exportFinished.compareAndSet(false, true)) {
                                runCatching { transformer.cancel() }
                                output.delete()
                                sceneFiles.forEach { it.delete() }
                                audioFile?.delete()
                                onError("Generación cancelada durante la exportación del MP4.")
                            }
                            return
                        }
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val fraction = (progressHolder.progress / 100f).coerceIn(0f, 1f)
                            val percent = 85 + (fraction * 15f).toInt()
                            val remaining = if (fraction > 0.02f) {
                                val elapsed = System.currentTimeMillis() - exportStartedAt
                                (elapsed * (1f - fraction) / fraction).toLong().coerceAtLeast(0L)
                            } else null
                            postProgress(onProgress, GenerationProgress(percent.coerceIn(85, 99), "Exportando MP4", remaining))
                        }
                        if (!exportFinished.get()) mainHandler.postDelayed(this, 500L)
                    }
                }
                mainHandler.post(pollProgress)
            } catch (error: Throwable) {
                output.delete()
                sceneFiles.forEach { it.delete() }
                audioFile?.delete()
                onError(error.message ?: "Error al montar el vídeo.")
            }
        }
    }

    private fun outputDimensions(aspectRatio: String, quality: String): Pair<Int, Int> {
        val base = when (quality) {
            "540p" -> 540
            "1080p" -> 1080
            else -> 720
        }
        return when (aspectRatio) {
            "16:9" -> base * 16 / 9 to base
            "1:1" -> base to base
            else -> base to base * 16 / 9
        }
    }

    private fun postStatus(callback: (String) -> Unit, message: String) {
        mainHandler.post { callback(message) }
    }

    private fun postError(callback: (String) -> Unit, message: String) {
        mainHandler.post { callback(message) }
    }

    private fun postProgress(callback: (GenerationProgress) -> Unit, progress: GenerationProgress) {
        mainHandler.post { callback(progress) }
    }
}
