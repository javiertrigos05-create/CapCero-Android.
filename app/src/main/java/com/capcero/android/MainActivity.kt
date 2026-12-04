package com.capcero.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CapCeroApp() }
    }
}

@Composable
private fun CapCeroApp() {
    var script by remember { mutableStateOf("") }
    var approved by remember { mutableStateOf(false) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("CapCero", style = MaterialTheme.typography.headlineLarge)
                Text("Tu espacio para convertir guiones en vídeos.")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("1. Prepara tu guion", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text("Pega aquí el guion que hayas creado con ChatGPT o Claude. Podrás revisarlo antes de producir el vídeo.")
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = script,
                            onValueChange = {
                                script = it
                                approved = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 7,
                            label = { Text("Guion") },
                            placeholder = { Text("Pega o escribe tu guion…") }
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { approved = script.isNotBlank() },
                            enabled = script.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Aprobar guion")
                        }
                        if (approved) {
                            Text("Guion aprobado. La generación de vídeo todavía no está disponible en esta versión.")
                        }
                    }
                }
                Text("Versión inicial · 0.1.0", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
