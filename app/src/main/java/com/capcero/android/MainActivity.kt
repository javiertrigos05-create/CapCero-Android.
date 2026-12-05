package com.capcero.android

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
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

private enum class ResourcePreference(val label: String, val description: String) {
    STORAGE("Priorizar almacenamiento", "Preferencia guardada; todavía no modifica el uso real de memoria del motor actual."),
    RAM("Priorizar RAM", "Preferencia guardada; todavía no modifica el uso real de memoria del motor actual."),
    BALANCED("Equilibrado", "Preferencia guardada; todavía no modifica el uso real de memoria del motor actual.")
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
    var resourcePreference by remember { mutableStateOf(ResourcePreference.values().firstOrNull { it.name == prefs.getString("resource_preference", "BALANCED") } ?: ResourcePreference.BALANCED) }
    var resourceMenuExpanded by remember { mutableStateOf(false) }
    var imageAcceleration by remember { mutableStateOf(prefs.getBoolean("image_acceleration", false)) }
    var steps by remember { mutableFloatStateOf(prefs.getInt("steps", speed.steps).toFloat()) }
    var status by remember { mutableStateOf("Tus ideas, convertidas en historias visuales.") }
    var busy by remember { mutableStateOf(false) }
    var generationPercent by remember { mutableIntStateOf(0) }
    var generationStage by remember { mutableStateOf("Preparado") }
    var progressKnown by remember { mutableStateOf(false) }
    var freeRamGb by remember { mutableFloatStateOf(0f) }
    var totalRamGb by remember { mutableFloatStateOf(0f) }
    var remainingMs by remember { mutableStateOf<Long?>(null) }
    var generationStartedAt by remember { mutableLongStateOf(0L) }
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
    var modelReady by remember { mutableStateOf(isValidModelFile(modelFile(activity))) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var videoRefresh by remember { mutableIntStateOf(0) }
    val libraryVideos = remember(videoRefresh) { listVideoFiles(activity) }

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
                        ModelStatusCard(modelReady, modelFile(activity).length(), onDelete = { showDeleteDialog = true }, onDownload = {
                            status = "Iniciando descarga del modelo…"
                            downloadImageModel(activity, onStatus = { status = it }, onComplete = {
                                modelReady = true; status = "Modelo descargado."
                            })
                        })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickTile("＋", "Crear proyecto") { tab = AppTab.CREATE }
                            QuickTile("▥", "Mis vídeos") { tab = AppTab.VIDEOS }
                            QuickTile("▦", "Motor visual") { tab = AppTab.SETTINGS }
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
                        ModelStatusCard(modelReady, modelFile(activity).length(), onDelete = { showDeleteDialog = true }, onDownload = {
                            downloadImageModel(activity, onStatus = { status = it }, onComplete = { modelReady = true; status = "Modelo descargado." })
                        })
                        StudioCard("05 · Generación") {
                            Button(onClick = {
                                busy = true; generationStartedAt = System.currentTimeMillis(); generationElapsedSeconds = 0L; generationPercent = 0; generationStage = "Preparando escenas"; progressKnown = false; remainingMs = null; exportedFile = null; savedUri = null
                                VideoGenerator(activity).generate(
                                    title = title, script = script, reference = instructions, style = selectedStyle, modelFile = modelFile(activity),
                                    steps = steps.toInt(),
                                    resolution = resolution,
                                    aspectRatio = aspectRatio,
                                    outputQuality = outputQuality,
                                    onStatus = { status = it },
                                    onProgress = { p ->
                                        generationPercent = p.percent.coerceIn(0, 100)
                                        generationStage = p.stage
                                        progressKnown = p.percent > 0 || p.stage.contains("paso") || p.stage.contains("Exportando") || p.percent == 100
                                        remainingMs = p.remainingMs
                                    },
                                    onComplete = { file ->
                                        exportedFile = file; status = "MP4 terminado. Guardándolo…"
                                        Thread {
                                            val uri = saveVideoToGallery(activity, file)
                                            activity.runOnUiThread {
                                                busy = false; savedUri = uri; videoRefresh++
                                                status = if (uri != null) "Vídeo guardado en Películas/AICreativeJ." else "MP4 creado; no se pudo copiar a la galería. Sigue disponible en Mis vídeos."
                                            }
                                        }.start()
                                    },
                                    onError = { message -> busy = false; status = message }
                                )
                            }, enabled = approved && modelReady && !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "Generando…" else "Crear vídeo MP4")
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
                            Text("Preferencia de recursos", fontWeight = FontWeight.SemiBold)
                            Box {
                                OutlinedButton(onClick = { resourceMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(resourcePreference.label)
                                    Spacer(Modifier.weight(1f))
                                    Text("▾")
                                }
                                DropdownMenu(expanded = resourceMenuExpanded, onDismissRequest = { resourceMenuExpanded = false }) {
                                    ResourcePreference.values().forEach { option ->
                                        DropdownMenuItem(
                                            text = { Column { Text(option.label); Text(option.description, color = Muted, style = MaterialTheme.typography.bodySmall) } },
                                            onClick = {
                                                resourcePreference = option
                                                prefs.edit().putString("resource_preference", option.name).apply()
                                                resourceMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Text(resourcePreference.description + " La estrategia efectiva requiere soporte de offload/caché en el backend, aún no conectado.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Divider(color = Color(0xFF343A58))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = imageAcceleration, onCheckedChange = {
                                    imageAcceleration = it
                                    prefs.edit().putBoolean("image_acceleration", it).apply()
                                })
                                Column(Modifier.weight(1f)) {
                                    Text("Mejorar velocidad de generación de imagen", fontWeight = FontWeight.SemiBold)
                                    Text("Preferencia guardada; la aceleración efectiva se activará cuando el motor seleccionado la admita.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text(if (imageAcceleration) "Consumo adicional: pendiente de medir para este motor y dispositivo. No se muestra una cifra estimada sin pruebas." else "Aceleración adicional desactivada.", color = if (imageAcceleration) Color(0xFFFFD18B) else Muted, style = MaterialTheme.typography.bodySmall)
                            Divider(color = Color(0xFF343A58))
                            Text("RAM recomendada para ${selectedProfile.label}", fontWeight = FontWeight.SemiBold)
                            Text("Memoria física disponible ahora: ${"%.1f".format(freeRamGb)} GB libres de ${"%.1f".format(totalRamGb)} GB.", color = Cyan)
                            Text("No se asignan requisitos fijos por nivel todavía: el consumo depende del modelo, cuantización, resolución, backend y carga térmica. Se medirán picos reales por motor antes de recomendar RAM. La RAM extendida no equivale a RAM física.", color = Color(0xFFFFD18B), style = MaterialTheme.typography.bodySmall)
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
                        StudioCard("Modelo instalado") {
                            Text("Stable Diffusion 1.5 · ${if (modelReady) "instalado" else "no instalado"}")
                            val installedModel = modelFile(activity)
                            Text("Tamaño descargado: ${if (modelReady) formatBytes(installedModel.length()) else "0 B"}. El tamaño en disco no equivale al pico de RAM durante la inferencia.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text("Ubicación: ${installedModel.absolutePath}", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text("Se guarda en la carpeta específica de AICreativeJ dentro del almacenamiento externo de la aplicación. Android la elimina al desinstalarla; no es una carpeta compartida de usuario.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            if (modelReady) OutlinedButton(onClick = { showDeleteDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Eliminar modelo y liberar espacio") }
                            else Button(onClick = {
                                downloadImageModel(activity, onStatus = { status = it }, onComplete = { modelReady = true; status = "Modelo descargado." })
                            }, modifier = Modifier.fillMaxWidth()) { Text("Descargar modelo") }
                        }
                        StudioCard("Conexiones de IA") {
                            Text("ChatGPT y Claude: conexión directa pendiente.", fontWeight = FontWeight.SemiBold)
                            Text("La integración necesitará credenciales API del proveedor elegido. Las suscripciones de ChatGPT y Claude no incluyen automáticamente el uso de API.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        StudioCard("Generación en segundo plano") {
                            Text("Todavía no está activa. La generación actual permanece vinculada al proceso de la aplicación.", color = Color(0xFFFFD18B))
                        }
                    }
                }
                Text("AICreativeJ · estudio creativo móvil", Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF8994AE), style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    if (showDeleteDialog) AlertDialog(
        onDismissRequest = { showDeleteDialog = false },
        title = { Text("¿Eliminar el modelo?") },
        text = { Text("Se eliminará el archivo local de Stable Diffusion. La aplicación y los vídeos exportados no se borrarán.") },
        confirmButton = { TextButton(onClick = {
            val deleted = modelFile(activity).delete()
            modelReady = isValidModelFile(modelFile(activity))
            status = if (deleted || !modelReady) "Modelo eliminado." else "No se pudo eliminar el modelo."
            showDeleteDialog = false
        }) { Text("Eliminar", color = Color(0xFFFF9B9B)) } },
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
private fun ModelStatusCard(ready: Boolean, modelSizeBytes: Long, onDelete: () -> Unit, onDownload: () -> Unit) {
    StudioCard("Motor visual", "Stable Diffusion 1.5 · ${if (ready) "Instalado" else "Pendiente"}") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("▦", color = Violet, style = MaterialTheme.typography.displaySmall)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(if (ready) "Modelo listo" else "Modelo no instalado", fontWeight = FontWeight.SemiBold)
                Text("Espacio ocupado: ${if (ready) formatBytes(modelSizeBytes) else "0 B"}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (ready) OutlinedButton(onClick = onDelete) { Text("Eliminar") } else Button(onClick = onDownload) { Text("Descargar") }
        }
        if (ready) LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF22D36A))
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

private const val MODEL_URL = "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"
private const val MODEL_FILENAME = "stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"
private fun modelFile(context: Context): File = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, MODEL_FILENAME)

private fun isValidModelFile(file: File): Boolean {
    if (!file.isFile || file.length() < 4L) return false
    return runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(4)
            input.read(header) == 4 && header.contentEquals("GGUF".toByteArray(Charsets.US_ASCII))
        }
    }.getOrDefault(false)
}

private fun downloadImageModel(activity: MainActivity, onStatus: (String) -> Unit, onComplete: () -> Unit) {
    val target = modelFile(activity)
    if (isValidModelFile(target)) { onComplete(); return }
    if (target.exists()) target.delete()
    val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val request = DownloadManager.Request(Uri.parse(MODEL_URL))
        .setTitle("AICreativeJ · Modelo visual").setDescription("Descargando Stable Diffusion 1.5")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true).setAllowedOverRoaming(false)
        .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, MODEL_FILENAME)
    val id = manager.enqueue(request)
    val handler = Handler(Looper.getMainLooper())
    lateinit var poll: Runnable
    poll = Runnable {
        val cursor = manager.query(DownloadManager.Query().setFilterById(id))
        if (cursor == null || !cursor.moveToFirst()) { cursor?.close(); onStatus("No se pudo consultar la descarga."); return@Runnable }
        val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        cursor.close()
        when (state) {
            DownloadManager.STATUS_SUCCESSFUL -> if (isValidModelFile(target)) onComplete() else { target.delete(); onStatus("La descarga terminó, pero el archivo no tiene una cabecera GGUF válida. Vuelve a intentarlo.") }
            DownloadManager.STATUS_FAILED -> onStatus("Falló la descarga (código $reason).")
            else -> { val pct = if (total > 0L) downloaded * 100L / total else 0L; onStatus("Descargando modelo: $pct%"); handler.postDelayed(poll, 1000L) }
        }
    }
    handler.post(poll)
}

private fun listVideoFiles(activity: MainActivity): List<File> {
    val directory = File(activity.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: activity.filesDir, "AICreativeJ")
    return directory.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        ?: emptyList()
}

private fun formatVideoDate(timestamp: Long): String =
    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(timestamp))
private fun saveVideoToGallery(context: Context, file: File): Uri? {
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
