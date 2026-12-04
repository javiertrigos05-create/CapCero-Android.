package com.capcero.android

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.media3.common.util.UnstableApi
import java.io.File

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D32)
private val Violet = Color(0xFF9B8CFF)
private val Cyan = Color(0xFF62D9E8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CreativeStudio(this) }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CreativeStudio(activity: MainActivity) {
    var title by remember { mutableStateOf("Mi primer vídeo") }
    var script by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var approved by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf(VideoStyle.CINEMATIC) }
    var styleExpanded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Prepara una idea o pega un guion para empezar.") }
    var busy by remember { mutableStateOf(false) }
    var modelReady by remember { mutableStateOf(modelFile(activity).exists() && modelFile(activity).length() > 0L) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet,
            secondary = Cyan,
            background = Ink,
            surface = Panel,
            onPrimary = Ink,
            onBackground = Color(0xFFF4F5FF),
            onSurface = Color(0xFFF4F5FF)
        )
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF171D38), Ink, Color(0xFF090D18)))
            )
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(52.dp).background(
                            Brush.linearGradient(listOf(Violet, Cyan)), RoundedCornerShape(17.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) { Text("J", color = Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black) }
                    Column(Modifier.weight(1f)) {
                        Text("IA-J-Creative", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Tu estudio creativo de vídeo con IA", color = Color(0xFFB7C0D8), style = MaterialTheme.typography.bodySmall)
                    }
                    Surface(color = Color(0xFF203B42), shape = RoundedCornerShape(50)) {
                        Text("BETA", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Cyan, style = MaterialTheme.typography.labelSmall)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202744)), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("De una idea a un vídeo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Crea un guion con ayuda de ChatGPT o Claude, define su estilo y genera escenas visuales en tu móvil.", color = Color(0xFFD0D6E8))
                    }
                }

                StudioCard("01  ·  Crear un guion con IA", "Cuéntale a la IA qué tienes en mente. Puede entrevistarte, hacerte preguntas y después preparar un guion.") {
                    OutlinedTextField(
                        value = instructions, onValueChange = { instructions = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 3,
                        label = { Text("Tu idea e instrucciones") },
                        placeholder = { Text("Ej.: Quiero un tráiler de fantasía oscura sobre una ciudad desaparecida…") }
                    )
                    Button(
                        onClick = { openAiBrief(activity, instructions) },
                        enabled = instructions.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Continuar con ChatGPT o Claude") }
                    Text("Se abrirá el menú para compartir el encargo con una IA que tengas instalada. La IA te hará preguntas en su propio chat; después podrás pegar aquí el guion final.", color = Color(0xFFABB6D0), style = MaterialTheme.typography.bodySmall)
                }

                StudioCard("02  ·  Tu guion") {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it; approved = false; exportedFile = null; savedUri = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Título del vídeo") }
                    )
                    OutlinedTextField(
                        value = script, onValueChange = { script = it; approved = false; exportedFile = null; savedUri = null },
                        modifier = Modifier.fillMaxWidth(), minLines = 6,
                        label = { Text("Guion definitivo") },
                        placeholder = { Text("Pega aquí el guion que hayas creado con la IA…") }
                    )
                    Button(
                        onClick = { approved = script.isNotBlank(); status = if (approved) "Guion aprobado. Elige la dirección visual." else "Añade un guion primero." },
                        enabled = script.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (approved) "Guion aprobado ✓" else "Aprobar guion") }
                }

                StudioCard("03  ·  Dirección visual", "Elige la estética que tendrán las escenas generadas.") {
                    Box {
                        OutlinedButton(onClick = { styleExpanded = true }, enabled = approved && !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedStyle.label)
                        }
                        DropdownMenu(expanded = styleExpanded, onDismissRequest = { styleExpanded = false }) {
                            VideoStyle.entries.forEach { style ->
                                DropdownMenuItem(text = { Text(style.label) }, onClick = { selectedStyle = style; styleExpanded = false })
                            }
                        }
                    }
                }

                StudioCard("04  ·  Motor visual local", "El modelo se descarga una vez y trabaja dentro del móvil. No requiere una API de generación de imágenes de pago.") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Stable Diffusion 1.5", fontWeight = FontWeight.SemiBold)
                            Text(if (modelReady) "Modelo instalado · aprox. 1,7 GB" else "Modelo no instalado · aprox. 1,7 GB", color = Color(0xFFB7C0D8), style = MaterialTheme.typography.bodySmall)
                        }
                        Surface(color = if (modelReady) Color(0xFF173D38) else Color(0xFF3B304C), shape = RoundedCornerShape(50)) {
                            Text(if (modelReady) "LISTO" else "PENDIENTE", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = if (modelReady) Color(0xFF8BE0C2) else Violet, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!modelReady) {
                        Button(
                            onClick = {
                                status = "Iniciando descarga del modelo…"
                                downloadImageModel(activity, onStatus = { status = it }, onComplete = {
                                    modelReady = true
                                    status = "Modelo descargado e instalado en el almacenamiento privado de IA-J-Creative."
                                })
                            },
                            enabled = !busy, modifier = Modifier.fillMaxWidth()
                        ) { Text("Descargar modelo gratuito") }
                    } else {
                        OutlinedButton(onClick = { showDeleteDialog = true }, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF9B9B))) {
                            Text("Desinstalar modelo y liberar 1,7 GB")
                        }
                    }
                    Text("Eliminar el modelo no desinstala la aplicación ni borra tus vídeos exportados. Podrás descargarlo de nuevo cuando quieras.", color = Color(0xFFABB6D0), style = MaterialTheme.typography.bodySmall)
                }

                StudioCard("05  ·  Generar y exportar") {
                    Button(
                        onClick = {
                            busy = true; exportedFile = null; savedUri = null
                            VideoGenerator(activity).generate(
                                title = title, script = script, style = selectedStyle, modelFile = modelFile(activity),
                                onStatus = { status = it },
                                onComplete = { file ->
                                    exportedFile = file
                                    status = "MP4 terminado. Guardándolo en la galería…"
                                    Thread {
                                        val uri = saveVideoToGallery(activity, file)
                                        activity.runOnUiThread {
                                            busy = false; savedUri = uri
                                            status = if (uri != null) "Vídeo guardado en Películas/IA-J-Creative. Ya puedes abrirlo o compartirlo." else "MP4 creado. No se pudo copiar a la galería; todavía puedes compartirlo."
                                        }
                                    }.start()
                                },
                                onError = { message -> busy = false; status = message }
                            )
                        },
                        enabled = approved && modelReady && !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "Generando…" else "Crear vídeo MP4") }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(status, color = Color(0xFFD0D6E8), style = MaterialTheme.typography.bodySmall)
                    exportedFile?.let { file ->
                        OutlinedButton(onClick = { shareVideo(activity, file, savedUri) }, modifier = Modifier.fillMaxWidth()) { Text("Compartir vídeo") }
                        OutlinedButton(onClick = { openVideo(activity, file, savedUri) }, modifier = Modifier.fillMaxWidth()) { Text("Abrir MP4") }
                    }
                }
                Text("IA-J-Creative · generación local de imágenes · exportación MP4", Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF8994AE), style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("¿Desinstalar el modelo?") },
            text = { Text("Se eliminará el archivo de Stable Diffusion (aprox. 1,7 GB). IA-J-Creative seguirá instalada y podrás descargar el modelo otra vez. Los vídeos exportados no se borrarán.") },
            confirmButton = {
                TextButton(onClick = {
                    val deleted = modelFile(activity).delete()
                    modelReady = modelFile(activity).exists() && modelFile(activity).length() > 0L
                    status = if (deleted || !modelReady) "Modelo eliminado. Has liberado el espacio que ocupaba." else "No se pudo eliminar el modelo. Inténtalo de nuevo."
                    showDeleteDialog = false
                }) { Text("Eliminar", color = Color(0xFFFF9B9B)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun StudioCard(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = 0.96f)), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = Color(0xFFB7C0D8), style = MaterialTheme.typography.bodySmall)
            content()
        }
    }
}

private fun openAiBrief(activity: MainActivity, instructions: String) {
    val prompt = """
Actúa como guionista y director creativo. Quiero desarrollar un vídeo a partir de estas instrucciones:
$instructions

Antes de escribir el guion:
1. Hazme preguntas para aclarar lo que falte: género, público, duración, tono, personajes, escenario, objetivo y estilo narrativo.
2. Hazlas de una en una, espera mi respuesta y adapta las siguientes preguntas a lo que conteste.
3. No repitas preguntas que ya haya respondido ni inventes restricciones.
4. Cuando tengas información suficiente, propón una breve sinopsis y una estructura de escenas.
5. Después escribe un guion completo, visual y narrable, con escenas claras y sin describir texto que deba aparecer impreso en pantalla.
6. Enséñame el guion para que pueda revisarlo. No lo des por aprobado hasta que yo lo confirme.
""".trimIndent()
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, prompt)
    }
    activity.startActivity(Intent.createChooser(intent, "Continuar con una IA"))
}

private const val MODEL_URL =
    "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"
private const val MODEL_FILENAME = "stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"

private fun modelFile(context: Context): File =
    File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, MODEL_FILENAME)

private fun downloadImageModel(activity: MainActivity, onStatus: (String) -> Unit, onComplete: () -> Unit) {
    val target = modelFile(activity)
    if (target.exists() && target.length() > 0L) { onComplete(); return }
    val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val request = DownloadManager.Request(Uri.parse(MODEL_URL))
        .setTitle("IA-J-Creative · Modelo visual")
        .setDescription("Descargando Stable Diffusion 1.5")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true).setAllowedOverRoaming(false)
        .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, MODEL_FILENAME)
    val downloadId = manager.enqueue(request)
    val handler = Handler(Looper.getMainLooper())
    lateinit var poll: Runnable
    poll = Runnable {
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        if (cursor == null || !cursor.moveToFirst()) {
            cursor?.close(); onStatus("No se pudo consultar la descarga. Revisa las notificaciones de Android."); return@Runnable
        }
        val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        cursor.close()
        when (state) {
            DownloadManager.STATUS_SUCCESSFUL -> if (target.exists() && target.length() > 0L) onComplete() else onStatus("La descarga terminó, pero el archivo no aparece.")
            DownloadManager.STATUS_FAILED -> onStatus("Falló la descarga (código $reason). Puedes volver a intentarlo.")
            else -> {
                val percent = if (total > 0L) downloaded * 100L / total else 0L
                onStatus("Descargando modelo: $percent% · ${downloaded / 1048576L} / ${if (total > 0L) total / 1048576L else 0L} MB")
                handler.postDelayed(poll, 1000L)
            }
        }
    }
    handler.post(poll)
}

private fun saveVideoToGallery(context: Context, file: File): Uri? {
    if (!file.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "IAJCreative_${System.currentTimeMillis()}.mp4")
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/IA-J-Creative")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = context.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return null
    return try {
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("No se pudo abrir el destino.")
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        uri
    } catch (_: Throwable) { context.contentResolver.delete(uri, null, null); null }
}

private fun shareVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply { type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    activity.startActivity(Intent.createChooser(intent, "Compartir vídeo"))
}

private fun openVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, "video/mp4"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    activity.startActivity(intent)
}
