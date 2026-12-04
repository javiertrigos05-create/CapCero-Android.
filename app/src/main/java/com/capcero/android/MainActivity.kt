package com.capcero.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
    var status by remember { mutableStateOf("Pega tu guion, revísalo y apruébalo antes de generar.") }
    var busy by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("CapCero", style = MaterialTheme.typography.headlineLarge)
                Text("De tu guion a un vídeo vertical MP4.", style = MaterialTheme.typography.bodyLarge)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("1. Prepara el guion", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it; approved = false; exportedFile = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Título del vídeo") }
                        )
                        OutlinedTextField(
                            value = script,
                            onValueChange = { script = it; approved = false; exportedFile = null },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 8,
                            label = { Text("Guion") },
                            placeholder = { Text("Pega aquí el guion de ChatGPT o Claude…") }
                        )
                        Button(
                            onClick = {
                                approved = script.isNotBlank()
                                status = if (approved) "Guion aprobado. Ya puedes generar el vídeo." else "Añade un guion primero."
                            },
                            enabled = script.isNotBlank() && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (approved) "Guion aprobado ✓" else "Aprobar guion") }
                    }
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("2. Genera el vídeo", style = MaterialTheme.typography.titleLarge)
                        Text("CapCero crea escenas verticales a partir del texto y añade narración en español si el móvil tiene una voz española instalada. El procesamiento se hace en el dispositivo.")
                        Button(
                            onClick = {
                                busy = true
                                exportedFile = null
                                VideoGenerator(activity).generate(
                                    title = title,
                                    script = script,
                                    onStatus = { status = it },
                                    onComplete = { file -> busy = false; exportedFile = file; status = "Vídeo terminado correctamente." },
                                    onError = { message -> busy = false; status = message }
                                )
                            },
                            enabled = approved && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Generando…" else "Generar vídeo MP4") }
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        exportedFile?.let { file ->
                            Text("Archivo: ${file.name}")
                            Button(onClick = { shareVideo(activity, file) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Compartir / guardar vídeo")
                            }
                        }
                    }
                }
                Text("Versión de desarrollo · primer motor de vídeo para probar en el dispositivo.", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun shareVideo(activity: MainActivity, file: File) {
    val uri: Uri = FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    activity.startActivity(Intent.createChooser(intent, "Compartir vídeo"))
}
