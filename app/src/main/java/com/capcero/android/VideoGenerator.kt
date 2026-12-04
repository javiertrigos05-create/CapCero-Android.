package com.capcero.android

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/** Creates a vertical MP4 from script cards and the device's Spanish text-to-speech voice. */
@UnstableApi
class VideoGenerator(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun generate(
        title: String,
        script: String,
        onStatus: (String) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (script.isBlank()) {
            onError("Escribe un guion antes de generar el vídeo.")
            return
        }

        Thread {
            try {
                mainHandler.post { onStatus("Preparando escenas…") }
                val outputDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                    "CapCero"
                ).apply { mkdirs() }
                val jobId = UUID.randomUUID().toString()
                val sceneFiles = createSceneImages(outputDir, jobId, title.ifBlank { "CapCero" }, script)
                mainHandler.post { onStatus("Preparando narración…") }
                createNarrationAndExport(
                    script, sceneFiles, outputDir, jobId, onStatus, onComplete, onError
                )
            } catch (error: Exception) {
                mainHandler.post { onError(error.message ?: "No se pudieron preparar las escenas.") }
            }
        }.start()
    }

    private fun createSceneImages(directory: File, jobId: String, title: String, script: String): List<File> {
        val chunks = splitIntoScenes(script)
        return chunks.mapIndexed { index, text ->
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            drawScene(Canvas(bitmap), title, text, index + 1, chunks.size)
            val file = File(directory, "${jobId}_scene_${index + 1}.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bitmap.recycle()
            file
        }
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
            if (paragraph.length <= 360) scenes.add(paragraph)
            else paragraph.chunked(300).forEach { scenes.add(it) }
        }
        return scenes.take(24).ifEmpty { listOf(script.take(350)) }
    }

    private fun drawScene(canvas: Canvas, title: String, body: String, index: Int, total: Int) {
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 1080f, 1920f,
                intArrayOf(0xFF101A35.toInt(), 0xFF172B4D.toInt(), 0xFF34214F.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, 1080f, 1920f, background)
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF62D6C8.toInt() }
        canvas.drawRoundRect(RectF(76f, 150f, 94f, 330f), 9f, 9f, accent)

        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9FB5D5.toInt()
            textSize = 32f
        }
        canvas.drawText("CAPCERO  /  ${index.toString().padStart(2, '0')}", 126f, 210f, small)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 64f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        drawWrapped(canvas, title.take(54), titlePaint, 126f, 390f, 820f, 78f, 2)

        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x667EA4C9 }
        canvas.drawRect(126f, 510f, 954f, 514f, divider)

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF1F5FC.toInt()
            textSize = if (body.length > 230) 38f else 46f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            isSubpixelText = true
        }
        drawWrapped(canvas, body, bodyPaint, 126f, 650f, 820f, 62f, 15)

        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9FB5D5.toInt()
            textSize = 30f
        }
        canvas.drawText("GUION APROBADO", 126f, 1780f, footer)
        canvas.drawText("$index / $total", 820f, 1780f, footer)
    }

    private fun drawWrapped(
        canvas: Canvas, text: String, paint: Paint, x: Float,
        startY: Float, maxWidth: Float, lineHeight: Float, maxLines: Int
    ) {
        val words = text.split(Regex("\\s+"))
        var line = ""
        var y = startY
        var lines = 0
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
                y += lineHeight
                lines++
                line = word
                if (lines >= maxLines) break
            } else line = candidate
        }
        if (lines < maxLines && line.isNotEmpty()) canvas.drawText(line, x, y, paint)
    }

    private fun createNarrationAndExport(
        script: String,
        sceneFiles: List<File>,
        outputDir: File,
        jobId: String,
        onStatus: (String) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(context) { status ->
            if (status != TextToSpeech.SUCCESS) {
                exportVideo(sceneFiles, null, outputDir, jobId, onStatus, onComplete, onError)
                return@TextToSpeech
            }
            val language = tts.setLanguage(Locale("es", "ES"))
            if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.shutdown()
                exportVideo(sceneFiles, null, outputDir, jobId, onStatus, onComplete, onError)
                return@TextToSpeech
            }
            tts.setSpeechRate(1.0f)
            val audioFile = File(outputDir, "${jobId}_voice.wav")
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    tts.shutdown()
                    exportVideo(sceneFiles, audioFile.takeIf { it.exists() && it.length() > 0L },
                        outputDir, jobId, onStatus, onComplete, onError)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    tts.shutdown()
                    exportVideo(sceneFiles, null, outputDir, jobId, onStatus, onComplete, onError)
                }
            })
            val result = tts.synthesizeToFile(script, Bundle(), audioFile, jobId)
            if (result != TextToSpeech.SUCCESS) {
                tts.shutdown()
                exportVideo(sceneFiles, null, outputDir, jobId, onStatus, onComplete, onError)
            }
        }
    }

    private fun exportVideo(
        sceneFiles: List<File>, audioFile: File?, outputDir: File, jobId: String,
        onStatus: (String) -> Unit, onComplete: (File) -> Unit, onError: (String) -> Unit
    ) {
        // Media3 Transformer must be created and used on the application's main thread.
        mainHandler.post {
            onStatus("Montando vídeo MP4…")
            val output = File(outputDir, "CapCero_${jobId.take(8)}.mp4")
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
                val perSceneDurationMs = narrationDurationMs
                    ?.div(sceneFiles.size.coerceAtLeast(1))
                    ?.coerceAtLeast(1_500L)
                    ?: 4_000L
                val videoItems = sceneFiles.map { image ->
                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.fromFile(image))
                        .setImageDurationMs(perSceneDurationMs)
                        .build()
                    EditedMediaItem.Builder(mediaItem).setFrameRate(30).build()
                }
                val videoSequence = EditedMediaItemSequence.Builder(videoItems).build()
                val sequences = mutableListOf(videoSequence)
                if (audioFile != null) {
                    val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
                    @Suppress("DEPRECATION")
                    val audioSequence = EditedMediaItemSequence.Builder(listOf(audioItem))
                        .experimentalSetForceAudioTrack(true)
                        .build()
                    sequences.add(audioSequence)
                }
                val composition = Composition.Builder(sequences).build()
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            sceneFiles.forEach { it.delete() }
                            audioFile?.delete()
                            onComplete(output)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            output.delete()
                            onError("No se pudo exportar el MP4: ${exportException.message ?: "error del motor multimedia"}.")
                        }
                    })
                    .build()
                transformer.start(composition, output.absolutePath)
            } catch (error: Exception) {
                onError(error.message ?: "Error al montar el vídeo.")
            }
        }
    }
}
