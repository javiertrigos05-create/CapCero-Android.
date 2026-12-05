package com.capcero.android

import android.Manifest
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.util.Locale

private val Ink = Color(0xFF090D19)
private val Panel = Color(0xFF151A2D)
private val Panel2 = Color(0xFF20213D)
private val Violet = Color(0xFF9B70FF)
private val Cyan = Color(0xFF67D8F4)
private val Muted = Color(0xFFB8C0D9)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CreativeStudio(this) }
    }
}

private enum class AppTab { HOME, CREATE, VIDEOS, SETTINGS }
private enum class SpeedMode(
    val label: String, val steps: Int, val resolution: String, val description: String
) {
    BASIC("Básico", 8, "384 × 576", "Menos iteraciones y resolución interna contenida."),
    MEDIUM("Medio", 12, "384 × 576", "Equilibrio inicial entre detalle y tiempo."),
    HIGH("Alto", 16, "512 × 768", "Más iteraciones y resolución interna."),
    VERY_HIGH("Súper alto", 20, "512 × 768", "Mayor esfuerzo de inferencia y tiempo."),
    MAXIMUM("Máximo", 26, "640 × 960", "Configuración exigente de iteraciones y resolución."),
    ULTRA("Ultra", 30, "640 × 960", "Máxima configuración disponible en este motor.")
}

@OptIn(UnstableApi::class)
@Composable
private fun CreativeStudio(activity: MainActivity) {
    val prefs = remember { activity.getSharedPreferences("creative_settings", Context.MODE_PRIVATE) }
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var title by remember { mutableStateOf("Mi primer vídeo") }
    var script by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var approved by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf(VideoStyle.CINEMATIC) }
    var styleExpanded by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(SpeedMode.values().firstOrNull { it.name == prefs.getString("speed", "BALANCED") } ?: SpeedMode.MEDIUM) }
    var engineRuntimeProfile by remember { mutableStateOf(EngineRuntimeProfile.values().firstOrNull { it.name == prefs.getString("engine_runtime_profile", "BALANCED") } ?: EngineRuntimeProfile.BALANCED) }
    var installedEngine by remember { mutableStateOf(installedEngineModel(activity)) }
    var engineDownloadBusy by remember { mutableStateOf(false) }
    var engineDownloadPercent by remember { mutableIntStateOf(0) }
    var engineDownloadStatus by remember { mutableStateOf("Descargas protegidas: solo Wi-Fi, nunca datos móviles.") }
    var cleanupMessage by remember { mutableStateOf("") }
    var steps by remember { mutableFloatStateOf(prefs.getInt("steps", speed.steps).toFloat()) }
    var status by remember { mutableStateOf(prefs.getString("generation_status", "Tus ideas, convertidas en historias visuales.") ?: "Tus ideas, convertidas en historias visuales.") }
    var busy by remember { mutableStateOf(prefs.getBoolean("generation_active", false) && isGenerationServiceRunning(activity)) }
    var generationPercent by remember { mutableIntStateOf(prefs.getInt("generation_percent", 0)) }
    var generationStage by remember { mutableStateOf(prefs.getString("generation_stage", "Preparado") ?: "Preparado") }
    var progressKnown by remember { mutableStateOf(generationPercent > 0) }
    var freeRamGb by remember { mutableFloatStateOf(0f) }
    var totalRamGb by remember { mutableFloatStateOf(0f) }
    var remainingMs by remember { mutableStateOf<Long?>(null) }
    var generationStartedAt by remember { mutableLongStateOf(prefs.getLong("generation_started_at", 0L)) }
    var generationElapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(busy) {
        while (busy) {
            generationElapsedSeconds = ((System.currentTimeMillis() - generationStartedAt) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    var resolution by remember { mutableStateOf(prefs.getString("resolution", "512 × 768") ?: "512 × 768") }
    var aspectRatio by remember { mutableStateOf(prefs.getString("aspect_ratio", "9:16") ?: "9:16") }
    var outputQuality by remember { mutableStateOf(prefs.getString("output_quality", "720p") ?: "720p") }
    LaunchedEffect(tab) {
        if (tab == AppTab.SETTINGS) {
            val memory = readMemoryInfo(activity)
            freeRamGb = memory.first
            totalRamGb = memory.second
        }
    }
    var modelReady by remember { mutableStateOf(installedEngine != null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var videoRefresh by remember { mutableIntStateOf(0) }
    val libraryVideos = remember(videoRefresh) { listVideoFiles(activity) }

    LaunchedEffect(Unit) {
        if (prefs.getBoolean("generation_active", false) && !isGenerationServiceRunning(activity)) {
            val interrupted = "La generación anterior se interrumpió al cerrarse el servicio. Puedes iniciar otra."
            prefs.edit().putBoolean("generation_active", false).putString("generation_status", interrupted).apply()
            busy = false
            status = interrupted
        }
    }

    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != GenerationForegroundService.ACTION_STATE) return
                busy = intent.getBooleanExtra(GenerationForegroundService.EXTRA_ACTIVE, false)
                status = intent.getStringExtra(GenerationForegroundService.EXTRA_STATUS) ?: status
                generationPercent = intent.getIntExtra(GenerationForegroundService.EXTRA_PERCENT, generationPercent)
                generationStage = intent.getStringExtra(GenerationForegroundService.EXTRA_STAGE) ?: generationStage
                progressKnown = generationPercent > 0 || generationPercent == 100
                val remaining = intent.getLongExtra(GenerationForegroundService.EXTRA_REMAINING_MS, -1L)
                remainingMs = if (remaining >= 0L) remaining else null
                if (!busy) {
                    intent.getStringExtra(GenerationForegroundService.EXTRA_OUTPUT_PATH)?.let { path ->
                        exportedFile = File(path).takeIf { it.isFile }
                        videoRefresh++
                    }
                    intent.getStringExtra(GenerationForegroundService.EXTRA_SAVED_URI)?.let { savedUri = Uri.parse(it) }
                }
            }
        }
        val filter = IntentFilter(GenerationForegroundService.ACTION_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            activity.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { activity.unregisterReceiver(receiver) } }
    }


    MaterialTheme(colorScheme = darkColorScheme(
        primary = Violet, secondary = Cyan, background = Ink, surface = Panel,
        onPrimary = Color.White, onBackground = Color(0xFFF4F5FF), onSurface = Color(0xFFF4F5FF)
    )) {
        Scaffold(
            containerColor = Ink,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF111529), contentColor = Violet) {
                    val tabs = listOf(AppTab.HOME, AppTab.CREATE, AppTab.VIDEOS, AppTab.SETTINGS)
                    val labels = listOf("Inicio", "Crear", "Mis vídeos", "Ajustes")
                    val icons = listOf("⌂", "▣", "▱", "▥")
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Text(icons[index], style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                            label = { Text(labels[index]) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Violet, selectedTextColor = Violet,
                                indicatorColor = Panel2, unselectedIconColor = Muted, unselectedTextColor = Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                    .background(Brush.verticalGradient(listOf(Color(0xFF121A39), Ink, Color(0xFF080B14))))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                when (tab) {
                    AppTab.HOME -> {
                        HeroHeader()
                        Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(24.dp)) {
                            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("🎬", style = MaterialTheme.typography.displaySmall)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text("Crear vídeo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("Prepara tu idea y tu guion, genera las escenas y monta un vídeo desde tu móvil.", color = Muted)
                                }
                                Button(onClick = { tab = AppTab.CREATE }, shape = RoundedCornerShape(50)) { Text("➜") }
                            }
                        }
                        StudioCard("Motor visual", "La selección y descarga del motor está en Crear.") {
                            Text(installedEngine?.label ?: "No hay ningún motor instalado.", color = Muted)
                            Button(onClick = { tab = AppTab.CREATE }, modifier = Modifier.fillMaxWidth()) {
                                Text("Ver motores disponibles")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickTile("＋", "Crear proyecto") { tab = AppTab.CREATE }
                            QuickTile("▥", "Mis vídeos") { tab = AppTab.VIDEOS }
                            QuickTile("▦", "Motor visual") { tab = AppTab.CREATE }
                            QuickTile("⚙", "Ajustes") { tab = AppTab.SETTINGS }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("◷", color = Violet, style = MaterialTheme.typography.titleLarge)
                            Text("  Proyectos recientes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { tab = AppTab.VIDEOS }) { Text("Ver todos →") }
                        }
                        if (libraryVideos.isEmpty()) {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("🎬", style = MaterialTheme.typography.displaySmall)
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text("Aún no hay proyectos exportados", fontWeight = FontWeight.SemiBold)
                                        Text("Cuando termines un MP4, aparecerá aquí.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            libraryVideos.take(3).forEach { video ->
                                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▶", color = Cyan, style = MaterialTheme.typography.titleLarge)
                                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                            Text(video.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text("${formatBytes(video.length())} · ${formatVideoDate(video.lastModified())}", color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                        TextButton(onClick = { openVideo(activity, video, null) }) { Text("Abrir") }
                                    }
                                }
                            }
                        }
                    }
                    AppTab.CREATE -> {
                        HeroHeader(compact = true)
                        StudioCard("01 · Referencia e idea", "La descripción será la referencia creativa, no el texto que aparecerá repetido en pantalla.") {
                            OutlinedTextField(value = title, onValueChange = { title = it; approved = false },
                                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Título del proyecto") })
                            OutlinedTextField(value = instructions, onValueChange = { instructions = it; approved = false },
                                modifier = Modifier.fillMaxWidth(), minLines = 4,
                                label = { Text("Descripción / referencia") },
                                placeholder = { Text("Explica la historia, ambiente, personajes, intención y cualquier referencia…") })
                            Text("La IA debería analizar la referencia, preguntarte lo necesario, proponer el enfoque y preparar el guion para que lo revises.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text("La conexión directa con ChatGPT y Claude todavía no está activada en esta compilación.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("02 · Guion definitivo", "No se inicia la generación hasta que apruebes el guion.") {
                            OutlinedTextField(value = script, onValueChange = { script = it; approved = false },
                                modifier = Modifier.fillMaxWidth(), minLines = 6, label = { Text("Guion revisado") })
                            Button(onClick = { approved = script.isNotBlank(); status = if (approved) "Guion aprobado." else "Añade un guion primero." },
                                enabled = script.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (approved) "Guion aprobado ✓" else "Aprobar guion")
                            }
                        }
                        StudioCard("03 · Estilo visual") {
                            Box {
                                OutlinedButton(onClick = { styleExpanded = true }, enabled = approved && !busy, modifier = Modifier.fillMaxWidth()) { Text(selectedStyle.label) }
                                DropdownMenu(expanded = styleExpanded, onDismissRequest = { styleExpanded = false }) {
                                    VideoStyle.values().forEach { style -> DropdownMenuItem(text = { Text(style.label) }, onClick = { selectedStyle = style; styleExpanded = false }) }
                                }
                            }
                        }
                        StudioCard("04 · Formato de salida", "Elige dónde se verá el vídeo y su resolución de exportación.") {
                            Text("Relación de aspecto", fontWeight = FontWeight.SemiBold)
                            listOf("9:16" to "Vertical · TikTok, Reels y Shorts", "16:9" to "Horizontal · YouTube y pantallas", "1:1" to "Cuadrado · publicaciones").forEach { (ratio, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = aspectRatio == ratio, onClick = {
                                        aspectRatio = ratio
                                        prefs.edit().putString("aspect_ratio", ratio).apply()
                                    })
                                    Column {
                                        Text(ratio, fontWeight = FontWeight.SemiBold)
                                        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            Divider(color = Color(0xFF343A58))
                            Text("Resolución final", fontWeight = FontWeight.SemiBold)
                            listOf("540p", "720p", "1080p").forEach { quality ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = outputQuality == quality, onClick = {
                                        outputQuality = quality
                                        prefs.edit().putString("output_quality", quality).apply()
                                    })
                                    Text(when (quality) {
                                        "540p" -> "540p · exportación ligera"
                                        "720p" -> "720p · estándar recomendado"
                                        else -> "1080p · exportación más exigente"
                                    })
                                }
                            }
                            Text("720p y 1080p son resoluciones de exportación. La imagen generada por el modelo se amplía para encajar; ampliarla no crea detalle nuevo ni equivale a generar imágenes nativas a esa resolución.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                        }
                        EngineCatalogCard(
                            installedEngine = installedEngine,
                            runtimeProfile = engineRuntimeProfile,
                            downloadBusy = engineDownloadBusy,
                            downloadPercent = engineDownloadPercent,
                            downloadStatus = engineDownloadStatus,
                            onRuntimeProfileChange = { profile ->
                                engineRuntimeProfile = profile
                                prefs.edit().putString("engine_runtime_profile", profile.name).apply()
                            },
                            onDownload = { variant ->
                                if (installedEngine != null) {
                                    engineDownloadStatus = "Primero desinstala ${installedEngine?.label}; solo se permite un motor instalado."
                                } else {
                                    engineDownloadBusy = true
                                    engineDownloadPercent = 0
                                    engineDownloadStatus = "Comprobando conexión Wi-Fi…"
                                    downloadImageModel(
                                        activity = activity,
                                        variant = variant,
                                        onStatus = { engineDownloadStatus = it },
                                        onProgress = { engineDownloadPercent = it },
                                        onComplete = {
                                            installedEngine = variant
                                            modelReady = true
                                            engineDownloadBusy = false
                                            engineDownloadPercent = 100
                                            engineDownloadStatus = "${variant.label} instalado y listo."
                                            status = engineDownloadStatus
                                        },
                                        onError = { message ->
                                            engineDownloadBusy = false
                                            engineDownloadStatus = message
                                            status = message
                                        }
                                    )
                                }
                            },
                            onUninstall = { showDeleteDialog = true }
                        )
                        StudioCard("06 · Generación", "Puedes cambiar de aplicación: el servicio en primer plano seguirá generando y mostrará el avance en una notificación.") {
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    status = "Activa las notificaciones y vuelve a pulsar Crear vídeo para ver el progreso en segundo plano."
                                    activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4217)
                                } else {
                                    val selectedEngine = installedEngineModel(activity)
                                    if (selectedEngine == null) {
                                        modelReady = false
                                        status = "Instala primero un motor desde el catálogo."
                                    } else {
                                        busy = true
                                        generationStartedAt = System.currentTimeMillis()
                                        generationElapsedSeconds = 0L
                                        generationPercent = 0
                                        generationStage = "Iniciando generación en segundo plano"
                                        progressKnown = false
                                        remainingMs = null
                                        exportedFile = null
                                        savedUri = null
                                        val launch = Intent(activity, GenerationForegroundService::class.java).apply {
                                            putExtra(GenerationForegroundService.EXTRA_TITLE, title)
                                            putExtra(GenerationForegroundService.EXTRA_SCRIPT, script)
                                            putExtra(GenerationForegroundService.EXTRA_REFERENCE, instructions)
                                            putExtra(GenerationForegroundService.EXTRA_STYLE, selectedStyle.name)
                                            putExtra(GenerationForegroundService.EXTRA_MODEL_PATH, engineModelFile(activity, selectedEngine).absolutePath)
                                            putExtra(GenerationForegroundService.EXTRA_STEPS, steps.toInt())
                                            putExtra(GenerationForegroundService.EXTRA_RESOLUTION, engineRuntimeProfile.effectiveResolution(resolution))
                                            putExtra(GenerationForegroundService.EXTRA_ASPECT_RATIO, aspectRatio)
                                            putExtra(GenerationForegroundService.EXTRA_OUTPUT_QUALITY, outputQuality)
                                            putExtra(GenerationForegroundService.EXTRA_CPU_THREADS, engineRuntimeProfile.cpuThreads())
                                        }
                                        prefs.edit()
                                            .putBoolean("generation_active", true)
                                            .putLong("generation_started_at", generationStartedAt)
                                            .putString("generation_status", "Iniciando generación en segundo plano…")
                                            .putInt("generation_percent", 0)
                                            .putString("generation_stage", generationStage)
                                            .apply()
                                        try {
                                            ContextCompat.startForegroundService(activity, launch)
                                        } catch (error: Throwable) {
                                            busy = false
                                            prefs.edit().putBoolean("generation_active", false).apply()
                                            status = "No se pudo iniciar el servicio en segundo plano: ${error.message ?: "error desconocido"}"
                                        }
                                    }
                                }
                            }, enabled = approved && modelReady && !busy && !engineDownloadBusy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "Generando en segundo plano…" else "Crear vídeo MP4")
                            }
                            if (busy) {
                                Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(18.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("PROGRESO DEL VÍDEO", color = Muted, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.weight(1f))
                                            Text("$generationPercent%", color = Cyan, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                                        }
                                        LinearProgressIndicator(progress = { generationPercent / 100f }, modifier = Modifier.fillMaxWidth())
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (!progressKnown || (!generationStage.contains("paso") && !generationStage.contains("Exportando") && generationPercent < 100)) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text(generationStage, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        }
                                        Text("Tiempo transcurrido: ${formatDuration(generationElapsedSeconds * 1000L)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                                        Text(remainingMs?.let { "Tiempo restante estimado: ${formatDuration(it)}" } ?: "Calculando tiempo restante…", color = Muted, style = MaterialTheme.typography.bodySmall)
                                        Text("El porcentaje de imágenes se actualiza con los pasos reales del modelo.", color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
                            exportedFile?.let { file ->
                                OutlinedButton(onClick = { shareVideo(activity, file, savedUri) }, modifier = Modifier.fillMaxWidth()) { Text("Compartir vídeo") }
                                OutlinedButton(onClick = { openVideo(activity, file, savedUri) }, modifier = Modifier.fillMaxWidth()) { Text("Abrir MP4") }
                            }
                        }
                    }
                    AppTab.VIDEOS -> {
                        HeroHeader(compact = true)
                        StudioCard("Mi biblioteca", "Vídeos MP4 guardados localmente en este dispositivo.") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${libraryVideos.size} ${if (libraryVideos.size == 1) "vídeo" else "vídeos"}", color = Cyan, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { videoRefresh++ }) { Text("Actualizar") }
                            }
                            if (libraryVideos.isEmpty()) {
                                Text("Todavía no hay vídeos exportados. Cuando termines tu primera generación, aparecerá aquí.", color = Muted)
                            } else {
                                libraryVideos.forEach { video ->
                                    Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(16.dp)) {
                                        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(video.name, fontWeight = FontWeight.SemiBold)
                                            Text("${formatBytes(video.length())} · ${formatVideoDate(video.lastModified())}", color = Muted, style = MaterialTheme.typography.bodySmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(onClick = { openVideo(activity, video, null) }, modifier = Modifier.weight(1f)) { Text("Abrir") }
                                                Button(onClick = { shareVideo(activity, video, null) }, modifier = Modifier.weight(1f)) { Text("Compartir") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        StudioCard("Proyectos y aprendizaje", "La biblioteca ya detecta los MP4 exportados. El historial editable de guiones y el aprendizaje automático por estilo siguen pendientes.") {
                            Text("Los vídeos permanecen en el almacenamiento específico de AICreativeJ y se eliminan al desinstalar la aplicación, salvo las copias guardadas en la galería.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    AppTab.SETTINGS -> {
                        HeroHeader(compact = true)
                        StudioCard("Ajustes del motor visual", "Elige cuánto esfuerzo dedicar a cada imagen.") {
                            val selectedProfile = speed
                            Text("Nivel de esfuerzo", fontWeight = FontWeight.SemiBold)
                            SpeedMode.values().forEach { mode ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = speed == mode, onClick = {
                                        speed = mode
                                        steps = mode.steps.toFloat()
                                        resolution = mode.resolution
                                        prefs.edit().putString("speed", mode.name).putInt("steps", mode.steps).putString("resolution", resolution).apply()
                                    })
                                    Column(Modifier.weight(1f)) {
                                        Text(mode.label, fontWeight = FontWeight.SemiBold)
                                        Text("${mode.steps} pasos · ${mode.resolution}", color = Muted, style = MaterialTheme.typography.labelSmall)
                                        Text(mode.description, color = Muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            Divider(color = Color(0xFF343A58))
                            Text("Los perfiles de consumo de RAM y velocidad se configuran ahora junto al motor visual, dentro de Crear.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Divider(color = Color(0xFF343A58))
                            Text("Ajuste manual de pasos: ${steps.toInt()}", fontWeight = FontWeight.SemiBold)
                            Slider(value = steps, onValueChange = { steps = it },
                                onValueChangeFinished = { prefs.edit().putInt("steps", steps.toInt()).apply() },
                                valueRange = 8f..30f, steps = 21)
                            Text("Más pasos pueden mejorar el refinamiento, pero no garantizan una imagen mejor. También aumentan el tiempo de cálculo.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text("Resolución manual", fontWeight = FontWeight.SemiBold)
                            listOf("384 × 576", "512 × 768", "640 × 960").forEach { size ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = resolution == size, onClick = { resolution = size; prefs.edit().putString("resolution", size).apply() })
                                    Text(when(size) { "384 × 576" -> "Baja · más rápida"; "512 × 768" -> "Media · equilibrada"; else -> "Alta · mayor consumo de RAM" })
                                }
                            }
                            Text("El motor actual usa CPU ARM64. No hay un control real de GPU/NPU disponible en esta integración.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("Formato predeterminado") {
                            Text("Relación de aspecto: $aspectRatio")
                            Text("Resolución de exportación: $outputQuality")
                            Text("Puedes cambiar estos valores antes de generar cada vídeo.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("Conexiones de IA") {
                            Text("ChatGPT y Claude: conexión directa pendiente.", fontWeight = FontWeight.SemiBold)
                            Text("La integración necesitará credenciales API del proveedor elegido. Las suscripciones de ChatGPT y Claude no incluyen automáticamente el uso de API.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("Limpieza y memoria", "Herramientas para liberar espacio temporal de AICreativeJ y preparar el dispositivo.") {
                            Text("RAM física disponible ahora: ${"%.1f".format(freeRamGb)} GB libres de ${"%.1f".format(totalRamGb)} GB.", color = Cyan)
                            Text("AICreativeJ no puede cerrar otras aplicaciones ni vaciar la RAM de todo el móvil. Android administra esa memoria; la app solo puede limpiar sus propios archivos temporales.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = {
                                    val bytes = cleanAicreativeTemporaryFiles(activity)
                                    val memory = readMemoryInfo(activity)
                                    freeRamGb = memory.first
                                    totalRamGb = memory.second
                                    cleanupMessage = if (bytes > 0L) "Liberados ${formatBytes(bytes)} de temporales propios. Los motores instalados y los vídeos MP4 se han conservado." else "No había archivos temporales de AICreativeJ que limpiar."
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Limpiar archivos temporales") }
                            if (cleanupMessage.isNotBlank()) Text(cleanupMessage, color = Muted, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = {
                                    runCatching { activity.startActivity(Intent("android.settings.INTERNAL_STORAGE_SETTINGS")) }
                                        .onFailure { status = "No se pudieron abrir los ajustes de almacenamiento." }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Abrir almacenamiento de Android") }
                            Text("Consejos: cierra juegos o editores de vídeo antes de generar, deja enfriar el móvil y usa el perfil «Menos consumo de RAM» cuando haya poca memoria disponible. Si Android sigue bajo de memoria, reiniciar el dispositivo puede ayudar.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("Generación en segundo plano") {
                            Text("La generación utiliza un servicio en primer plano con notificación. Puedes cambiar de aplicación o apagar la pantalla mientras el proceso siga activo; el servicio mantiene la CPU despierta durante la tarea.", color = Muted)
                            Text("Esto aumenta el consumo de batería y puede generar calor. Android puede detener cualquier proceso por sus límites, memoria, temperatura o cierre forzado; no se garantiza continuidad tras un reinicio.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("AICreativeJ · estudio creativo móvil", Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF8994AE), style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    if (showDeleteDialog) AlertDialog(
        onDismissRequest = { showDeleteDialog = false },
        title = { Text("¿Desinstalar el motor?") },
        text = { Text("Se eliminará el archivo del motor instalado y se liberará su espacio. Los vídeos MP4, proyectos y la aplicación permanecerán intactos.") },
        confirmButton = { TextButton(onClick = {
            val candidates = EngineVariant.values().map { engineModelFile(activity, it) }.filter { it.exists() }
            val allDeleted = candidates.all { it.delete() || !it.exists() }
            installedEngine = installedEngineModel(activity)
            modelReady = installedEngine != null
            status = if (allDeleted && installedEngine == null) "Motor desinstalado. Ya puedes elegir otro en el catálogo." else "No se pudo eliminar todos los archivos del motor."
            engineDownloadStatus = status
            showDeleteDialog = false
        }, enabled = !engineDownloadBusy && !busy) { Text("Desinstalar", color = Color(0xFFFF9B9B)) } },
        dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancelar") } }
    )
}

@Composable
private fun HeroHeader(compact: Boolean = false) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_art),
            contentDescription = "Icono oficial de AICreativeJ",
            modifier = Modifier.size(if (compact) 64.dp else 104.dp)
        )
        Text("AICreativeJ", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
        Text("Convierte tus ideas en vídeos épicos", color = Muted, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EngineCatalogCard(
    installedEngine: EngineVariant?,
    runtimeProfile: EngineRuntimeProfile,
    downloadBusy: Boolean,
    downloadPercent: Int,
    downloadStatus: String,
    onRuntimeProfileChange: (EngineRuntimeProfile) -> Unit,
    onDownload: (EngineVariant) -> Unit,
    onUninstall: () -> Unit
) {
    var catalogExpanded by remember { mutableStateOf(false) }
    var runtimeMenuExpanded by remember { mutableStateOf(false) }
    val appContext = LocalContext.current
    val memoryManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = remember { ActivityManager.MemoryInfo().also { memoryManager.getMemoryInfo(it) } }

    StudioCard("05 · Motor visual", "Elige una variante y un perfil de ejecución. Solo se permite un modelo instalado a la vez.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(installedEngine?.label ?: "Ningún motor instalado", fontWeight = FontWeight.SemiBold)
                Text(
                    if (installedEngine != null) "Espacio ocupado: ${formatBytes(engineModelFile(LocalContext.current, installedEngine).length())}"
                    else "Descarga un motor antes de generar.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (installedEngine != null) {
                OutlinedButton(onClick = onUninstall, enabled = !downloadBusy) { Text("Desinstalar") }
            }
        }
        OutlinedButton(onClick = { catalogExpanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Ver motores disponibles para descargar")
        }
        Text("Perfil de ejecución", fontWeight = FontWeight.SemiBold)
        Box {
            OutlinedButton(onClick = { runtimeMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(runtimeProfile.label)
                Spacer(Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded = runtimeMenuExpanded, onDismissRequest = { runtimeMenuExpanded = false }) {
                EngineRuntimeProfile.values().forEach { profile ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(profile.label)
                                Text(profile.description, color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        onClick = {
                            onRuntimeProfileChange(profile)
                            runtimeMenuExpanded = false
                        }
                    )
                }
            }
        }
        Text("${runtimeProfile.cpuThreads()} hilos de CPU configurados en este dispositivo.", color = Cyan, style = MaterialTheme.typography.bodySmall)
        Text(runtimeProfile.description, color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(
            "RAM disponible ahora: " + formatBytes(memoryInfo.availMem) + " de " + formatBytes(memoryInfo.totalMem) +
                if (memoryInfo.lowMemory) " · Android detecta poca memoria libre." else "",
            color = if (memoryInfo.lowMemory) Color(0xFFFFD18B) else Muted,
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            when (runtimeProfile) {
                EngineRuntimeProfile.LOW_RAM -> "Perfil conservador: limita hilos y resolución. No descarga el modelo de la RAM."
                EngineRuntimeProfile.BALANCED -> "Perfil equilibrado: mitad de los hilos lógicos y resolución solicitada."
                EngineRuntimeProfile.SPEED -> "Perfil rápido: todos los hilos lógicos. Puede elevar temperatura y consumo; no garantiza más velocidad en todos los móviles."
            },
            color = Muted,
            style = MaterialTheme.typography.bodySmall
        )
        Text("Las descargas solo funcionan por Wi-Fi no medido. No se permite usar datos móviles ni itinerancia.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
        if (downloadBusy) {
            LinearProgressIndicator(progress = { downloadPercent / 100f }, modifier = Modifier.fillMaxWidth())
            Text("Descarga del motor: $downloadPercent%", color = Cyan, style = MaterialTheme.typography.bodySmall)
        }
        if (downloadStatus.isNotBlank()) Text(downloadStatus, color = Muted, style = MaterialTheme.typography.bodySmall)
    }

    if (catalogExpanded) {
        AlertDialog(
            onDismissRequest = { catalogExpanded = false },
            title = { Text("Motores disponibles") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Catálogo con tres motores distintos: Stable Diffusion 1.5 generalista, DreamShaper LCM de enfoque realista y pocos pasos, y SD-Turbo destilado para velocidad. No contamos simples cambios de cuantización como motores nuevos.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    EngineVariant.values().forEach { variant ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Panel2),
                            shape = RoundedCornerShape(15.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(variant.label, fontWeight = FontWeight.Bold)
                                Text("${variant.downloadSizeLabel} de descarga", color = Cyan, style = MaterialTheme.typography.labelMedium)
                                Text(variant.description, color = Muted, style = MaterialTheme.typography.bodySmall)
                                Text(variant.memoryNote, color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    when (variant) {
                                        EngineVariant.SD15_Q8 -> "Perfil de calidad: más precisión de pesos que Q4. La diferencia visual no está medida todavía."
                                        EngineVariant.SD_TURBO_Q4 -> "Perfil de velocidad: destilado y pocos pasos; puede sacrificar detalle fino."
                                        EngineVariant.DREAMSHAPER_LCM_Q4 -> "Perfil de estilo: realismo estilizado y muestreo LCM de pocos pasos."
                                        else -> "Perfil de uso general: menor tamaño de descarga y más margen de almacenamiento."
                                    },
                                    color = Cyan,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                when {
                                    installedEngine == variant -> {
                                        Text("Instalado · es el único motor permitido actualmente.", color = Color(0xFF76E0A2), style = MaterialTheme.typography.bodySmall)
                                        OutlinedButton(onClick = { onUninstall(); catalogExpanded = false }, enabled = !downloadBusy, modifier = Modifier.fillMaxWidth()) {
                                            Text("Desinstalar este motor")
                                        }
                                    }
                                    installedEngine != null -> {
                                        Text("Bloqueado: desinstala primero ${installedEngine.label}.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
                                        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                                            Text("Ya hay otro motor instalado")
                                        }
                                    }
                                    downloadBusy -> {
                                        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                                            Text("Hay una descarga en curso")
                                        }
                                    }
                                    else -> {
                                        Button(onClick = {
                                            onDownload(variant)
                                            catalogExpanded = false
                                        }, modifier = Modifier.fillMaxWidth()) {
                                            Text("Descargar ${variant.quantization}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { catalogExpanded = false }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
private fun RowScope.QuickTile(icon: String, label: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.weight(1f).height(104.dp), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(icon, color = Violet, style = MaterialTheme.typography.titleLarge)
            Text(label, color = Color(0xFFE2E5F4), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StudioCard(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = 0.97f)), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            content()
        }
    }
}

private fun modelFile(context: Context): File =
    installedEngineModel(context)?.let { engineModelFile(context, it) } ?: engineModelFile(context, EngineVariant.SD15_Q4)

private fun isWifiUnmeteredAvailable(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !manager.isActiveNetworkMetered
}

private fun downloadImageModel(
    activity: MainActivity,
    variant: EngineVariant,
    onStatus: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onComplete: () -> Unit,
    onError: (String) -> Unit
) {
    val installed = installedEngineModels(activity)
    if (installed.isNotEmpty()) {
        if (installed.size == 1 && installed.first() == variant) onComplete()
        else onError("Ya hay un motor instalado. Desinstálalo antes de descargar otro.")
        return
    }
    if (!isWifiUnmeteredAvailable(activity)) {
        onError("Descargas bloqueadas: conecta el móvil a una red Wi-Fi no medida. AICreativeJ no descargará modelos usando datos móviles.")
        return
    }

    val prefs = activity.getSharedPreferences("creative_settings", Context.MODE_PRIVATE)
    val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val previousId = prefs.getLong("active_model_download_id", -1L)
    if (previousId > 0L) {
        val previous = manager.query(DownloadManager.Query().setFilterById(previousId))
        var previousActive = false
        if (previous != null) {
            if (previous.moveToFirst()) {
                val previousState = previous.getInt(previous.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                previousActive = previousState == DownloadManager.STATUS_PENDING ||
                    previousState == DownloadManager.STATUS_RUNNING ||
                    previousState == DownloadManager.STATUS_PAUSED
            }
            previous.close()
        }
        if (previousActive) {
            onError("Ya hay una descarga de motor en curso. Espera a que termine antes de iniciar otra.")
            return
        }
        prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
    }

    val target = engineModelFile(activity, variant)
    if (target.exists()) target.delete()
    EngineVariant.values().filter { it != variant }.forEach { other ->
        val leftover = engineModelFile(activity, other)
        if (leftover.exists() && !isValidGgufModel(leftover)) leftover.delete()
    }

    val request = DownloadManager.Request(Uri.parse(variant.downloadUrl)).apply {
        setTitle("AICreativeJ · ${variant.quantization}")
        setDescription("Descargando ${variant.label} por Wi-Fi")
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setAllowedOverMetered(false)
        setAllowedOverRoaming(false)
        setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, variant.fileName)
    }

    val id = manager.enqueue(request)
    prefs.edit()
        .putLong("active_model_download_id", id)
        .putString("active_model_download_variant", variant.name)
        .apply()

    val handler = Handler(Looper.getMainLooper())
    lateinit var poll: Runnable
    poll = Runnable {
        val cursor = manager.query(DownloadManager.Query().setFilterById(id))
        if (cursor == null || !cursor.moveToFirst()) {
            cursor?.close()
            target.delete()
            prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
            onError("No se pudo consultar la descarga del motor.")
            return@Runnable
        }
        val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        cursor.close()

        when (state) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
                if (verifyEngineModelFile(target, variant)) {
                    onProgress(100)
                    onStatus("Descarga completada. Comprobando el motor…")
                    onComplete()
                } else {
                    target.delete()
                    onError("La descarga terminó, pero no superó la validación de tamaño, cabecera o SHA-256. Se ha eliminado el archivo para evitar usar un motor incompleto o alterado.")
                }
            }
            DownloadManager.STATUS_FAILED -> {
                target.delete()
                prefs.edit().remove("active_model_download_id").remove("active_model_download_variant").apply()
                onError("Falló la descarga (código $reason). Comprueba el Wi-Fi e inténtalo de nuevo.")
            }
            else -> {
                val percent = if (total > 0L) (downloaded * 100L / total).toInt().coerceIn(0, 99) else 0
                onProgress(percent)
                onStatus("Descargando ${variant.quantization}: $percent% · solo Wi-Fi")
                handler.postDelayed(poll, 1000L)
            }
        }
    }
    onStatus("Descarga iniciada por Wi-Fi. Los datos móviles están bloqueados.")
    handler.post(poll)
}

private fun isGenerationServiceRunning(context: Context): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    @Suppress("DEPRECATION")
    return manager.getRunningServices(Int.MAX_VALUE).any {
        it.service.className == GenerationForegroundService::class.java.name
    }
}

private fun listVideoFiles(activity: MainActivity): List<File> {
    val directory = File(activity.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: activity.filesDir, "AICreativeJ")
    return directory.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        ?: emptyList()
}

private fun formatVideoDate(timestamp: Long): String =
    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(timestamp))
fun saveVideoToGallery(context: Context, file: File): Uri? {
    if (!file.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "AICreativeJ_${System.currentTimeMillis()}.mp4")
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AICreativeJ")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = context.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return null
    return try {
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("No se pudo abrir destino.")
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        uri
    } catch (_: Throwable) { context.contentResolver.delete(uri, null, null); null }
}
private fun shareVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    runCatching {
        require(file.isFile) { "El vídeo ya no está disponible." }
        val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(intent, "Compartir vídeo"))
    }.onFailure {
        Toast.makeText(activity, it.message ?: "No se pudo compartir el vídeo.", Toast.LENGTH_LONG).show()
    }
}
private fun openVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    runCatching {
        require(file.isFile) { "El vídeo ya no está disponible." }
        val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(intent, "Abrir vídeo con"))
    }.onFailure {
        Toast.makeText(activity, it.message ?: "No se pudo abrir el vídeo. Instala un reproductor compatible.", Toast.LENGTH_LONG).show()
    }
}

private fun readMemoryInfo(activity: Context): Pair<Float, Float> {
    val manager = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(info)
    val gb = 1024.0 * 1024.0 * 1024.0
    return Pair((info.availMem / gb).toFloat(), (info.totalMem / gb).toFloat())
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) { value /= 1024.0; unit++ }
    return String.format(Locale.ROOT, "%.2f %s", value, units[unit])
}

private fun formatDuration(ms: Long): String {
    val seconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = seconds / 60L
    return if (minutes > 0) "${minutes} min ${seconds % 60} s" else "${seconds} s"
}
