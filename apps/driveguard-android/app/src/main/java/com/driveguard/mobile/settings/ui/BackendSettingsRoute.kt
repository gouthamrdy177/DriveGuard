package com.driveguard.mobile.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.driveguard.mobile.app.theme.Ink70
import com.driveguard.mobile.app.theme.Sand10
import com.driveguard.mobile.settings.data.BackendSettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun BackendSettingsRoute(
    repository: BackendSettingsRepository,
) {
    val coroutineScope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var persistedUrl by remember { mutableStateOf(BackendSettingsRepository.DEFAULT_BACKEND_URL) }
    var statusMessage by remember { mutableStateOf("Use your LAN IP or emulator loopback depending on where the backend runs.") }

    LaunchedEffect(repository) {
        val settings = repository.settings.first()
        persistedUrl = settings.backendUrl
        input = settings.backendUrl
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Sand10,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Backend settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "This value will drive future upload, polling, and device session calls from the Android client.",
                style = MaterialTheme.typography.bodyLarge,
                color = Ink70,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Backend base URL") },
                        supportingText = {
                            Text("Examples: http://10.0.2.2:8000 or http://192.168.1.24:8000")
                        },
                        singleLine = true,
                    )

                    Button(
                        onClick = {
                            val normalized = input.trim().removeSuffix("/")
                            input = normalized
                            persistedUrl = normalized.ifBlank { BackendSettingsRepository.DEFAULT_BACKEND_URL }
                            statusMessage = "Backend target saved for the next Android modules."
                            coroutineScope.launch {
                                repository.saveBackendUrl(persistedUrl)
                            }
                        },
                    ) {
                        Text("Save backend URL")
                    }

                    TextButton(
                        onClick = {
                            input = BackendSettingsRepository.DEFAULT_BACKEND_URL
                            persistedUrl = BackendSettingsRepository.DEFAULT_BACKEND_URL
                            statusMessage = "Default emulator backend target restored."
                            coroutineScope.launch {
                                repository.saveBackendUrl(persistedUrl)
                            }
                        },
                    ) {
                        Text("Reset to emulator default")
                    }

                    Text(
                        text = "Current saved target: $persistedUrl",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink70,
                    )
                }
            }
        }
    }
}
