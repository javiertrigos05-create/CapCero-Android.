package com.capcero.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps an explicit foreground service alive while local image inference and MP4 export run.
 * The service owns the generation lifecycle; the Activity is only a progress display.
 */
class GenerationForegroundService : Service() {

    companion object {
        const val ACTION_STATE = "com.capcero.android.GENERATION_STATE"
        const val EXTRA_ACTIVE = "active"
        const val EXTRA_STATUS = "status"
        const val EXTRA_PERCENT = "percent"
        const val EXTRA_STAGE = "stage"
        const val EXTRA_REMAINING_MS = "remaining_ms"
        const val EXTRA_OUTPUT_PATH = "output_path"
        const val EXTRA_SAVED_URI = "saved_uri"

        const val EXTRA_TITLE = "title"
        const val EXTRA_SCRIPT = "script"
        const val EXTRA_REFERENCE = "reference"
        const val EXTRA_STYLE = "style"
        const val EXTRA_MODEL_PATH = "model_path"
        const val EXTRA_STEPS = "steps"
        const val EXTRA_RESOLUTION = "resolution"
        const val EXTRA_ASPECT_RATIO = "aspect_ratio"
        const val EXTRA_OUTPUT_QUALITY = "output_quality"
        const val EXTRA_CPU_THREADS = "cpu_threads"

        private const val CHANNEL_ID = "aicreativej_generation"
        private const val NOTIFICATION_ID = 4217
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)
    private val cancellationRequested = AtomicBoolean(false)
    private lateinit var notificationManager: NotificationManager
    private var cpuWakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Generación de AICreativeJ",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progreso de la generación local de vídeos"
                    setShowBadge(false)
                }
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || !started.compareAndSet(false, true)) {
            return START_NOT_STICKY
        }

        try {
            val serviceType = when {
                Build.VERSION.SDK_INT >= 35 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                else -> 0
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Use the platform overload so Android receives the declared foreground-service type.
                startForeground(NOTIFICATION_ID, buildNotification("Preparando el motor visual…", 0, true), serviceType)
            } else {
                startForeground(NOTIFICATION_ID, buildNotification("Preparando el motor visual…", 0, true))
            }
            acquireCpuWakeLock()
        } catch (error: Throwable) {
            finishWithError("Android no permitió iniciar la generación en segundo plano: ${error.message ?: "permiso o servicio no disponible"}.", startId)
            return START_NOT_STICKY
        }

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val script = intent.getStringExtra(EXTRA_SCRIPT).orEmpty()
        val reference = intent.getStringExtra(EXTRA_REFERENCE).orEmpty()
        val styleName = intent.getStringExtra(EXTRA_STYLE).orEmpty()
        val modelPath = intent.getStringExtra(EXTRA_MODEL_PATH).orEmpty()
        val steps = intent.getIntExtra(EXTRA_STEPS, 12)
        val resolution = intent.getStringExtra(EXTRA_RESOLUTION) ?: "512 × 768"
        val aspectRatio = intent.getStringExtra(EXTRA_ASPECT_RATIO) ?: "9:16"
        val outputQuality = intent.getStringExtra(EXTRA_OUTPUT_QUALITY) ?: "720p"
        val cpuThreads = intent.getIntExtra(EXTRA_CPU_THREADS, 2)

        val style = runCatching { VideoStyle.valueOf(styleName) }.getOrNull()
        if (script.isBlank() || style == null || modelPath.isBlank() || !File(modelPath).isFile) {
            finishWithError("Faltan datos válidos para iniciar la generación. Comprueba el guion y el motor instalado.", startId)
            return START_NOT_STICKY
        }

        val prefs = getSharedPreferences("creative_settings", MODE_PRIVATE)
        val startedAt = System.currentTimeMillis()
        prefs.edit()
            .putBoolean("generation_active", true)
            .putLong("generation_started_at", startedAt)
            .putString("generation_status", "Generación iniciada. Puedes cambiar de aplicación.")
            .putInt("generation_percent", 0)
            .putString("generation_stage", "Cargando modelo visual")
            .apply()

        publishState(true, "Generación iniciada. Puedes cambiar de aplicación.", 0, "Cargando modelo visual", null)

        try {
            VideoGenerator(this).generate(
                title = title,
                script = script,
                reference = reference,
                style = style,
                modelFile = File(modelPath),
                steps = steps,
                resolution = resolution,
                aspectRatio = aspectRatio,
                outputQuality = outputQuality,
                cpuThreads = cpuThreads,
                cancellationRequested = cancellationRequested,
                onStatus = { message ->
                    publishState(true, message, null, null, null)
                },
                onProgress = { progress ->
                    publishState(true, null, progress.percent, progress.stage, progress.remainingMs)
                },
                onComplete = { output ->
                    Thread {
                        val uri = runCatching { saveVideoToGallery(this, output) }.getOrNull()
                        mainHandler.post {
                            val finalStatus = if (uri != null) {
                                "Vídeo terminado y guardado en Películas/AICreativeJ."
                            } else {
                                "MP4 terminado. Está disponible en Mis vídeos."
                            }
                            val editor = prefs.edit()
                                .putBoolean("generation_active", false)
                                .putString("generation_status", finalStatus)
                                .putInt("generation_percent", 100)
                                .putString("generation_stage", "Vídeo terminado")
                                .putString("generation_output_path", output.absolutePath)
                            if (uri != null) editor.putString("generation_saved_uri", uri.toString())
                            editor.apply()
                            publishState(false, finalStatus, 100, "Vídeo terminado", 0L, output.absolutePath, uri?.toString())
                            releaseCpuWakeLock()
                            notificationManager.notify(NOTIFICATION_ID, buildNotification("Vídeo terminado", 100, false))
                            stopForeground(STOP_FOREGROUND_DETACH)
                            stopSelf(startId)
                        }
                    }.start()
                },
                onError = { message -> finishWithError(message, startId) }
            )
        } catch (error: Throwable) {
            finishWithError(error.message ?: "No se pudo iniciar la generación.", startId)
        }

        return START_NOT_STICKY
    }

    private fun publishState(
        active: Boolean,
        status: String?,
        percent: Int?,
        stage: String?,
        remainingMs: Long?,
        outputPath: String? = null,
        savedUri: String? = null
    ) {
        val prefs = getSharedPreferences("creative_settings", MODE_PRIVATE)
        val editor = prefs.edit().putBoolean("generation_active", active)
        status?.let { editor.putString("generation_status", it) }
        percent?.let { editor.putInt("generation_percent", it) }
        stage?.let { editor.putString("generation_stage", it) }
        editor.apply()

        val currentStatus = status ?: prefs.getString("generation_status", "Generando…").orEmpty()
        val currentPercent = percent ?: prefs.getInt("generation_percent", 0)
        val currentStage = stage ?: prefs.getString("generation_stage", "Generando…").orEmpty()
        val broadcast = Intent(ACTION_STATE).setPackage(packageName)
            .putExtra(EXTRA_ACTIVE, active)
            .putExtra(EXTRA_STATUS, currentStatus)
            .putExtra(EXTRA_PERCENT, currentPercent)
            .putExtra(EXTRA_STAGE, currentStage)
            .putExtra(EXTRA_REMAINING_MS, remainingMs ?: -1L)
        outputPath?.let { broadcast.putExtra(EXTRA_OUTPUT_PATH, it) }
        savedUri?.let { broadcast.putExtra(EXTRA_SAVED_URI, it) }
        sendBroadcast(broadcast)

        if (active) {
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(currentStatus, currentPercent, true)
            )
        }
    }

    private fun finishWithError(message: String, startId: Int) {
        val prefs = getSharedPreferences("creative_settings", MODE_PRIVATE)
        prefs.edit()
            .putBoolean("generation_active", false)
            .putString("generation_status", message)
            .putString("generation_stage", "Generación detenida")
            .apply()
        publishState(false, message, null, "Generación detenida", null)
        releaseCpuWakeLock()
        notificationManager.notify(NOTIFICATION_ID, buildNotification("Generación detenida", 0, false).also {
            // The detailed error remains visible in the app.
        })
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        cancellationRequested.set(true)
        finishWithError(
            "Android alcanzó el límite de tiempo del servicio en segundo plano. La generación se ha detenido; inicia una nueva cuando puedas.",
            startId
        )
    }

    private fun acquireCpuWakeLock() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        val lock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AICreativeJ:VideoGeneration"
        ).apply {
            setReferenceCounted(false)
            // Bound the lock defensively. Android's media-processing foreground service
            // also has system-enforced runtime limits on recent Android versions.
            acquire(4L * 60L * 60L * 1000L)
        }
        cpuWakeLock = lock
    }

    private fun releaseCpuWakeLock() {
        val lock = cpuWakeLock
        cpuWakeLock = null
        if (lock != null && lock.isHeld) runCatching { lock.release() }
    }

    override fun onDestroy() {
        cancellationRequested.set(true)
        releaseCpuWakeLock()
        super.onDestroy()
    }

    private fun buildNotification(message: String, percent: Int, ongoing: Boolean): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (ongoing) "AICreativeJ está generando" else "AICreativeJ")
            .setContentText(message.take(120))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setProgress(100, percent.coerceIn(0, 100), ongoing && percent <= 0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
}
