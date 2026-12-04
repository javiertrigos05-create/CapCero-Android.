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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.media3.common.util.UnstableApi
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CapCeroApp(this) }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CapCeroApp(activity: MainActivity) {
    var title by remember { mutableStateOf("Mi primer vídeo") }
    var script by remember { mutableStateOf("") }
    var approved by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf(VideoStyle.CINEMATIC) }
    var styleMenuExpanded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Pega tu guion. CapCero preparará escenas visuales sin imprimir el guion sobre la imagen.") }
    var busy by remember { mutableStateOf(false) }
    var modelReady by remember { mutableStateOf(modelFile(activity).exists() && modelFile(activity).length() > 0L) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("CapCero", style = MaterialTheme.typography.headlineLarge)
                Text("Motor universal de vídeo · generación visual local", style = MaterialTheme.typography.bodyLarge)

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("1. Tu historia", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it; approved = false; exportedFile = null; savedUri = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Título del vídeo") }
                        )
                        OutlinedTextField(
                            value = script,
                            onValueChange = { script = it; approved = false; exportedFile = null; savedUri = null },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 7,
                            label = { Text("Guion") },
                            placeholder = { Text("Pega aquí el guion de ChatGPT o Claude…") }
                        )
                        Button(
                            onClick = {
                                approved = script.isNotBlank()
                                status = if (approved) "Guion aprobado. Ahora elige el estilo visual." else "Añade un guion primero."
                            },
                            enabled = script.isNotBlank() && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (approved) "Guion aprobado ✓" else "Aprobar guion") }
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("2. Dirección visual", style = MaterialTheme.typography.titleLarge)
                        Text("Asistente creativo: ¿qué estilo de vídeo quieres?", style = MaterialTheme.typography.bodyMedium)
                        Box {
                            OutlinedButton(
                                onClick = { styleMenuExpanded = true },
                                enabled = approved && !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(selectedStyle.label) }
                            DropdownMenu(
                                expanded = styleMenuExpanded,
                                onDismissRequest = { styleMenuExpanded = false }
                            ) {
                                VideoStyle.entries.forEach { style ->
                                    DropdownMenuItem(
                                        text = { Text(style.label) },
                                        onClick = { selectedStyle = style; styleMenuExpanded = false }
                                    )
                                }
                            }
                        }
                        Text(
                            "Cada escena se ilustrará con una imagen generada por Stable Diffusion en el propio móvil. El guion se narrará por separado; no se pegarán párrafos encima de fondos.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("3. Motor visual local", style = MaterialTheme.typography.titleLarge)
                        if (modelReady) {
                            Text("Modelo Stable Diffusion 1.5 instalado. La generación de imágenes puede funcionar sin conexión.", color = MaterialTheme.colorScheme.primary)
                        } else {
                            Text("Para crear imágenes reales hay que descargar el modelo una vez (aprox. 1,7 GB). Después la generación funciona localmente y no necesita una API de pago.")
                            Button(
                                onClick = {
                                    status = "Iniciando descarga del modelo…"
                                    downloadImageModel(
                                        activity,
                                        onStatus = { status = it },
                                        onComplete = {
                                            modelReady = true
                                            status = "Modelo instalado. Ya puedes generar escenas visuales."
                                        }
                                    )
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Descargar modelo gratuito (1,7 GB)") }
                        }
                        Text(
                            "El primer render puede tardar varios minutos: el modelo se ejecuta en el procesador del móvil y consume memoria, batería y espacio.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("4. Crear vídeo", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = {
                                busy = true
                                exportedFile = null
                                savedUri = null
                                VideoGenerator(activity).generate(
                                    title = title,
                                    script = script,
                                    style = selectedStyle,
                                    modelFile = modelFile(activity),
                                    onStatus = { status = it },
                                    onComplete = { file ->
                                        exportedFile = file
                                        status = "MP4 terminado. Guardándolo en la galería…"
                                        Thread {
                                            val uri = saveVideoToGallery(activity, file)
                                            activity.runOnUiThread {
                                                busy = false
                                                savedUri = uri
                                                status = if (uri != null) {
                                                    "Vídeo guardado en Películas/CapCero. Ya puedes abrirlo o compartirlo."
                                                } else {
                                                    "MP4 creado. No se pudo copiar a la galería; todavía puedes compartir el archivo."
                                                }
                                            }
                                        }.start()
                                    },
                                    onError = { message -> busy = false; status = message }
                                )
                            },
                            enabled = approved && modelReady && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Generando escenas…" else "Generar vídeo MP4") }
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        if (busy) {
                            Text("No cierres CapCero mientras genera las imágenes y monta el vídeo.")
                        }
                        exportedFile?.let { file ->
                            Text("Archivo: ${file.name}")
                            OutlinedButton(
                                onClick = { shareVideo(activity, file, savedUri) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Compartir vídeo") }
                            OutlinedButton(
                                onClick = { openVideo(activity, file, savedUri) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Abrir MP4") }
                        }
                    }
                }
                Text(
                    "CapCero 0.3 · escenas generadas localmente · exportación MP4 · guardado en galería",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

private const val MODEL_URL =
    "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/main/stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"
private const val MODEL_FILENAME = "stable-diffusion-v1-5-pruned-emaonly-Q8_0.gguf"

private fun modelFile(context: Context): File =
    File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, MODEL_FILENAME)

private fun downloadImageModel(
    activity: MainActivity,
    onStatus: (String) -> Unit,
    onComplete: () -> Unit
) {
    val target = modelFile(activity)
    if (target.exists() && target.length() > 0L) {
        onComplete()
        return
    }
    val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val request = DownloadManager.Request(Uri.parse(MODEL_URL))
        .setTitle("CapCero · Modelo visual")
        .setDescription("Descargando Stable Diffusion 1.5 (aprox. 1,7 GB)")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, MODEL_FILENAME)
    val downloadId = manager.enqueue(request)
    val handler = Handler(Looper.getMainLooper())
    lateinit var poll: Runnable
    poll = Runnable {
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        if (cursor == null || !cursor.moveToFirst()) {
            cursor?.close()
            onStatus("No se pudo consultar la descarga. Revisa las notificaciones de Android.")
            return@Runnable
        }
        val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        cursor.close()
        when (state) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                if (target.exists() && target.length() > 0L) onComplete()
                else onStatus("La descarga terminó, pero el archivo del modelo no aparece.")
            }
            DownloadManager.STATUS_FAILED -> onStatus("Falló la descarga del modelo (código $reason). Puedes volver a intentarlo.")
            else -> {
                val progress = if (total > 0L) (downloaded * 100L / total).toInt() else 0
                val downloadedMb = downloaded / (1024L * 1024L)
                val totalMb = if (total > 0L) total / (1024L * 1024L) else 0L
                onStatus("Descargando modelo: $progress% · $downloadedMb / $totalMb MB")
                handler.postDelayed(poll, 1000L)
            }
        }
    }
    handler.post(poll)
}

private fun saveVideoToGallery(context: Context, file: File): Uri? {
    if (!file.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "CapCero_${System.currentTimeMillis()}.mp4")
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CapCero")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values) ?: return null
    return try {
        resolver.openOutputStream(uri)?.use { output ->
            file.inputStream().use { input -> input.copyTo(output) }
        } ?: error("No se pudo abrir el archivo de destino.")
        val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, ready, null, null)
        uri
    } catch (_: Throwable) {
        resolver.delete(uri, null, null)
        null
    }
}

private fun shareVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    activity.startActivity(Intent.createChooser(intent, "Compartir vídeo"))
}

private fun openVideo(activity: MainActivity, file: File, savedUri: Uri?) {
    val uri = savedUri ?: FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    activity.startActivity(intent)
}
