package com.driveguard.mobile.drive.session.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import com.driveguard.mobile.app.theme.Copper60
import com.driveguard.mobile.app.theme.Ink70
import com.driveguard.mobile.app.theme.Sand10
import com.driveguard.mobile.app.theme.Sand20
import com.driveguard.mobile.camera.CameraPreviewPane

@Composable
fun DriveSessionRoute() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var cameraGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var audioGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    var sessionRunning by remember { mutableStateOf(false) }
    var cameraStatus by remember { mutableStateOf("Camera not ready yet.") }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraWarning by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        cameraGranted = permissions[Manifest.permission.CAMERA] == true
        audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true

        if (!cameraGranted) {
            cameraError = "Camera permission is required to preview the driver feed."
            cameraWarning = null
            sessionRunning = false
        } else if (!audioGranted) {
            cameraError = null
            cameraWarning = "Microphone permission is still missing. Preview works, and recording will use audio once access is granted."
        } else {
            cameraError = null
            cameraWarning = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = context.hasPermission(Manifest.permission.CAMERA)
                audioGranted = context.hasPermission(Manifest.permission.RECORD_AUDIO)
                cameraError = if (cameraGranted) null else "Camera permission is required to preview the driver feed."
                cameraWarning = if (cameraGranted && !audioGranted) {
                    "Microphone permission is still missing. Preview works, and recording will use audio once access is granted."
                } else {
                    null
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Sand10,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Sand10, Sand20),
                    ),
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Drive Session",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Use the front camera as the live cabin preview surface before we add recording and local inference.",
                style = MaterialTheme.typography.bodyLarge,
                color = Ink70,
            )

            PermissionStatusCard(
                cameraGranted = cameraGranted,
                audioGranted = audioGranted,
                onRequestPermissions = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.CAMERA,
                            Manifest.permission.RECORD_AUDIO,
                        ),
                    )
                },
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SessionHeader(
                        sessionRunning = sessionRunning,
                        cameraStatus = cameraStatus,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(24.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            !cameraGranted -> {
                                PreviewPlaceholder(
                                    title = "Camera access needed",
                                    body = "Grant camera permission to turn the phone into the live driver preview surface.",
                                )
                            }

                            cameraError != null -> {
                                PreviewPlaceholder(
                                    title = "Camera unavailable",
                                    body = cameraError ?: "The device camera could not be opened.",
                                )
                            }

                            else -> {
                                CameraPreviewPane(
                                    modifier = Modifier.fillMaxSize(),
                                    preferredLensFacing = CameraSelector.LENS_FACING_FRONT,
                                    onCameraReady = { label ->
                                        cameraStatus = label
                                        cameraError = null
                                        cameraWarning = if (audioGranted) null else {
                                            "Microphone permission is still missing for future recording."
                                        }
                                    },
                                    onCameraError = { message ->
                                        cameraError = message
                                        cameraWarning = null
                                        sessionRunning = false
                                    },
                                )
                            }
                        }
                    }

                    SessionControls(
                        sessionRunning = sessionRunning,
                        canStartSession = cameraGranted && cameraError == null,
                        onStartSession = {
                            sessionRunning = true
                            cameraStatus = "Live drive session is active."
                        },
                        onStopSession = {
                            sessionRunning = false
                            cameraStatus = if (cameraGranted) {
                                "Camera preview is armed and waiting for the next session."
                            } else {
                                "Camera not ready yet."
                            }
                        },
                    )

                    if (cameraError != null) {
                        Text(
                            text = cameraError ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Copper60,
                        )
                    }
                    if (cameraWarning != null) {
                        Text(
                            text = cameraWarning ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink70,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    cameraGranted: Boolean,
    audioGranted: Boolean,
    onRequestPermissions: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Permissions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Camera: ${permissionLabel(cameraGranted)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "Microphone: ${permissionLabel(audioGranted)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = onRequestPermissions) {
                Text("Grant camera and audio access")
            }
        }
    }
}

@Composable
private fun SessionHeader(
    sessionRunning: Boolean,
    cameraStatus: String,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (sessionRunning) "Drive session live" else "Drive session ready",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = cameraStatus,
            style = MaterialTheme.typography.bodyLarge,
            color = Ink70,
        )
    }
}

@Composable
private fun SessionControls(
    sessionRunning: Boolean,
    canStartSession: Boolean,
    onStartSession: () -> Unit,
    onStopSession: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onStartSession,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            enabled = canStartSession && !sessionRunning,
        ) {
            Text("Start session")
        }
        OutlinedButton(
            onClick = onStopSession,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            enabled = sessionRunning,
        ) {
            Text("Stop session")
        }
    }
}

@Composable
private fun PreviewPlaceholder(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = Ink70,
        )
    }
}

private fun permissionLabel(granted: Boolean): String {
    return if (granted) "Granted" else "Missing"
}

private fun android.content.Context.hasPermission(permission: String): Boolean {
    return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
