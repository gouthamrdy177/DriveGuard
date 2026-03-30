package com.driveguard.mobile.drive.session.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.driveguard.mobile.camera.DriveSessionCameraController
import com.driveguard.mobile.camera.LocalRecordingState
import com.driveguard.mobile.data.local.LocalCaptureRepository
import com.driveguard.mobile.data.local.LocalClipRecordEntity
import com.driveguard.mobile.data.local.LocalDriveSessionEntity
import com.driveguard.mobile.data.remote.AnalysisJobPayload
import com.driveguard.mobile.data.remote.DriveGuardBackendClient
import com.driveguard.mobile.inference.face.FaceLandmarkerAnalyzer
import com.driveguard.mobile.inference.face.FaceSignalSnapshot
import com.driveguard.mobile.settings.data.BackendSettingsRepository
import com.driveguard.mobile.workers.PendingClipUploadWorker
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DriveSessionRoute() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraController = remember { DriveSessionCameraController() }
    val backendSettingsRepository = BackendSettingsRepository.fromCurrentContext()
    val localCaptureRepository = LocalCaptureRepository.fromCurrentContext()
    val backendUrl = backendSettingsRepository.rememberBackendUrl()
    val recentLocalSessions = localCaptureRepository.rememberRecentSessions()
    val recentLocalClips = localCaptureRepository.rememberRecentClips()
    val backendClient = remember { DriveGuardBackendClient() }
    val coroutineScope = rememberCoroutineScope()
    var faceSignals by remember { mutableStateOf(FaceSignalSnapshot()) }
    var faceAnalyzerError by remember { mutableStateOf<String?>(null) }
    val faceAnalyzer = remember(context) {
        FaceLandmarkerAnalyzer(
            context = context,
            onSignalsReady = { snapshot ->
                faceSignals = snapshot
            },
            onError = { message ->
                faceAnalyzerError = message
            },
        )
    }

    var cameraGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var audioGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    var sessionRunning by remember { mutableStateOf(false) }
    var cameraStatus by remember { mutableStateOf("Camera not ready yet.") }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraWarning by remember { mutableStateOf<String?>(null) }
    var latestClipName by rememberSaveable { mutableStateOf<String?>(null) }
    var latestClipPath by rememberSaveable { mutableStateOf<String?>(null) }
    var latestClipSizeBytes by rememberSaveable { mutableStateOf<Long?>(null) }
    var recordingStateLabel by rememberSaveable { mutableStateOf("Ready") }
    var recordingDetail by rememberSaveable { mutableStateOf("No local clip captured yet.") }
    var currentLocalSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeLocalClipRecordId by rememberSaveable { mutableStateOf<Long?>(null) }
    var uploadStateLabel by rememberSaveable { mutableStateOf("Idle") }
    var uploadDetail by rememberSaveable { mutableStateOf("Record a local clip, then send it into the existing backend workflow.") }
    var uploadProgressPercent by rememberSaveable { mutableStateOf(0) }
    var uploadedVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var createdJobId by rememberSaveable { mutableStateOf<String?>(null) }
    var backendJobStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var backendJobPhase by rememberSaveable { mutableStateOf<String?>(null) }
    var backendJobProgressPercent by rememberSaveable { mutableStateOf(0) }
    var backendJobMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var backendSessionId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(createdJobId, backendUrl) {
        val jobId = createdJobId ?: return@LaunchedEffect
        while (true) {
            val snapshotResult = runCatching {
                backendClient.fetchJob(
                    baseUrl = backendUrl,
                    jobId = jobId,
                )
            }

            if (snapshotResult.isFailure) {
                val error = snapshotResult.exceptionOrNull()
                backendJobMessage = error?.message ?: "Could not refresh backend job status."
                activeLocalClipRecordId?.let { clipId ->
                    localCaptureRepository.markClipFailed(
                        clipId = clipId,
                        backendMessage = backendJobMessage ?: "Could not refresh backend job status.",
                    )
                }
                break
            }
            val snapshot = snapshotResult.getOrThrow()

            applyJobSnapshot(
                snapshot = snapshot,
                onStatus = { status ->
                    backendJobStatus = status
                },
                onPhase = { phase ->
                    backendJobPhase = phase
                },
                onProgress = { progress ->
                    backendJobProgressPercent = progress
                },
                onMessage = { message ->
                    backendJobMessage = message
                },
                onSessionId = { sessionId ->
                    backendSessionId = sessionId
                },
            )

            if (snapshot.status in TERMINAL_JOB_STATUSES) {
                uploadStateLabel = if (snapshot.status == "completed") "Completed" else "Finished"
                uploadDetail = if (snapshot.status == "completed") {
                    "Backend analysis finished. You can now inspect this job in the web dashboard."
                } else {
                    snapshot.errorMessage ?: snapshot.progressMessage ?: "Backend job finished with status ${snapshot.status}."
                }
                activeLocalClipRecordId?.let { clipId ->
                    localCaptureRepository.markJobProgress(
                        clipId = clipId,
                        uploadState = if (snapshot.status == "completed") "completed" else snapshot.status,
                        backendJobId = snapshot.id,
                        backendSessionId = snapshot.sessionIds.firstOrNull(),
                        backendMessage = uploadDetail,
                    )
                }
                break
            }

            activeLocalClipRecordId?.let { clipId ->
                localCaptureRepository.markJobProgress(
                    clipId = clipId,
                    uploadState = "processing",
                    backendJobId = snapshot.id,
                    backendSessionId = snapshot.sessionIds.firstOrNull(),
                    backendMessage = snapshot.errorMessage ?: snapshot.progressMessage,
                )
            }

            delay(2_000)
        }
    }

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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Sand10, Sand20),
                    ),
                ),
        ) {
            val previewHeight = when {
                maxHeight < 720.dp -> 220.dp
                maxHeight < 840.dp -> 260.dp
                else -> 320.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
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

                        SessionControls(
                            sessionRunning = sessionRunning,
                            canStartSession = cameraGranted && cameraError == null,
                            onStartSession = {
                                sessionRunning = true
                                cameraStatus = "Live drive session is active."
                                coroutineScope.launch {
                                    currentLocalSessionId = localCaptureRepository.startSession(backendUrl)
                                }
                            },
                            onStopSession = {
                                sessionRunning = false
                                cameraController.stopRecording()
                                cameraStatus = if (cameraGranted) {
                                    "Camera preview is armed and waiting for the next session."
                                } else {
                                    "Camera not ready yet."
                                }
                                currentLocalSessionId?.let { sessionId ->
                                    coroutineScope.launch {
                                        localCaptureRepository.stopSession(sessionId)
                                        currentLocalSessionId = null
                                    }
                                }
                            },
                        )

                        RecordingControls(
                            sessionRunning = sessionRunning,
                            recordingStateLabel = recordingStateLabel,
                            canRecord = cameraGranted && cameraError == null && sessionRunning,
                            onStartRecording = {
                                cameraController.startRecording(
                                    context = context,
                                    audioEnabled = audioGranted,
                                ) { state ->
                                    when (state) {
                                        is LocalRecordingState.Ready -> {
                                            recordingStateLabel = "Ready"
                                            recordingDetail = "Camera is armed for local clip capture."
                                        }

                                        is LocalRecordingState.Recording -> {
                                            latestClipName = state.file.name
                                            latestClipPath = state.file.absolutePath
                                            latestClipSizeBytes = null
                                            recordingStateLabel = "Recording"
                                            recordingDetail = "Recording local clip into temporary storage."
                                        }

                                        is LocalRecordingState.Finalized -> {
                                            latestClipName = state.file.name
                                            latestClipPath = state.file.absolutePath
                                            latestClipSizeBytes = state.bytes
                                            recordingStateLabel = "Finalized"
                                            recordingDetail = "Local clip saved in the app cache and ready for the next workflow."
                                            uploadStateLabel = "Ready to send"
                                            uploadDetail = "Clip finalized locally. Send it to the backend to create an analysis job."
                                            uploadProgressPercent = 0
                                            coroutineScope.launch {
                                                activeLocalClipRecordId = localCaptureRepository.saveFinalizedClip(
                                                    sessionId = currentLocalSessionId,
                                                    backendUrl = backendUrl,
                                                    clipFile = state.file,
                                                    sizeBytes = state.bytes,
                                                )
                                                PendingClipUploadWorker.enqueue(context)
                                            }
                                        }

                                        is LocalRecordingState.Error -> {
                                            recordingStateLabel = "Error"
                                            recordingDetail = state.message
                                        }
                                    }
                                }
                            },
                            onStopRecording = {
                                cameraController.stopRecording()
                            },
                        )

                        RecordingStatusCard(
                            stateLabel = recordingStateLabel,
                            detail = recordingDetail,
                            clipName = latestClipName,
                            clipSizeBytes = latestClipSizeBytes,
                        )

                        FaceSignalsCard(
                            snapshot = faceSignals,
                            analyzerError = faceAnalyzerError,
                        )

                        BackendUploadCard(
                            backendUrl = backendUrl,
                            uploadStateLabel = uploadStateLabel,
                            uploadDetail = uploadDetail,
                            uploadProgressPercent = uploadProgressPercent,
                            uploadedVideoId = uploadedVideoId,
                            jobId = createdJobId,
                            backendJobStatus = backendJobStatus,
                            backendJobPhase = backendJobPhase,
                            backendJobProgressPercent = backendJobProgressPercent,
                            backendJobMessage = backendJobMessage,
                            backendSessionId = backendSessionId,
                            canUpload = latestClipPath != null && recordingStateLabel != "Recording",
                            onUpload = {
                                val clipPath = latestClipPath
                                if (clipPath == null) {
                                    uploadStateLabel = "Error"
                                    uploadDetail = "No finalized clip is available for upload yet."
                                    return@BackendUploadCard
                                }

                                val clipFile = File(clipPath)
                                if (!clipFile.exists()) {
                                    uploadStateLabel = "Error"
                                    uploadDetail = "The local clip file is no longer available."
                                    return@BackendUploadCard
                                }

                                coroutineScope.launch {
                                    uploadStateLabel = "Uploading"
                                    uploadDetail = "Sending the local clip to the backend storage endpoint."
                                    uploadProgressPercent = 0
                                    uploadedVideoId = null
                                    createdJobId = null
                                    backendJobStatus = null
                                    backendJobPhase = null
                                    backendJobProgressPercent = 0
                                    backendJobMessage = null
                                    backendSessionId = null
                                    activeLocalClipRecordId?.let { clipId ->
                                        localCaptureRepository.markClipUploading(clipId)
                                    }

                                    runCatching {
                                        val uploadedVideo = backendClient.uploadVideo(
                                            baseUrl = backendUrl,
                                            clipFile = clipFile,
                                            sourceOrigin = "android_upload",
                                            onProgress = { percent ->
                                                uploadProgressPercent = percent
                                            },
                                        )
                                        uploadedVideoId = uploadedVideo.id
                                        uploadStateLabel = "Creating job"
                                        uploadDetail = "Clip stored on the backend. Creating the analysis job now."
                                        activeLocalClipRecordId?.let { clipId ->
                                            localCaptureRepository.markClipUploaded(
                                                clipId = clipId,
                                                uploadedVideoId = uploadedVideo.id,
                                            )
                                        }

                                        val job = backendClient.createAnalysisJob(
                                            baseUrl = backendUrl,
                                            uploadedVideoId = uploadedVideo.id,
                                        )
                                        createdJobId = job.id
                                        activeLocalClipRecordId?.let { clipId ->
                                            localCaptureRepository.markJobCreated(
                                                clipId = clipId,
                                                backendJobId = job.id,
                                                backendMessage = "Backend job created and queued for analysis.",
                                            )
                                        }
                                        applyJobSnapshot(
                                            snapshot = job,
                                            onStatus = { status ->
                                                backendJobStatus = status
                                            },
                                            onPhase = { phase ->
                                                backendJobPhase = phase
                                            },
                                            onProgress = { progress ->
                                                backendJobProgressPercent = progress
                                            },
                                            onMessage = { message ->
                                                backendJobMessage = message
                                            },
                                            onSessionId = { sessionId ->
                                                backendSessionId = sessionId
                                            },
                                        )
                                        uploadStateLabel = "Job created"
                                        uploadDetail = "Backend job created successfully. The web dashboard can now pick it up."
                                    }.onFailure { error ->
                                        uploadStateLabel = "Error"
                                        uploadDetail = error.message ?: "Could not upload the clip to the backend."
                                        activeLocalClipRecordId?.let { clipId ->
                                            localCaptureRepository.markClipFailed(
                                                clipId = clipId,
                                                backendMessage = uploadDetail,
                                            )
                                        }
                                        PendingClipUploadWorker.enqueue(context)
                                    }
                                }
                            },
                            onRefreshJob = {
                                val jobId = createdJobId ?: return@BackendUploadCard
                                coroutineScope.launch {
                                    uploadDetail = "Refreshing backend job status."
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            backendClient.fetchJob(
                                                baseUrl = backendUrl,
                                                jobId = jobId,
                                            )
                                        }
                                    }.onSuccess { snapshot ->
                                        applyJobSnapshot(
                                            snapshot = snapshot,
                                            onStatus = { status ->
                                                backendJobStatus = status
                                            },
                                            onPhase = { phase ->
                                                backendJobPhase = phase
                                            },
                                            onProgress = { progress ->
                                                backendJobProgressPercent = progress
                                            },
                                            onMessage = { message ->
                                                backendJobMessage = message
                                            },
                                            onSessionId = { sessionId ->
                                                backendSessionId = sessionId
                                            },
                                        )
                                        uploadDetail = "Backend job status refreshed."
                                    }.onFailure { error ->
                                        uploadDetail = error.message ?: "Could not refresh backend job status."
                                    }
                                }
                            },
                        )

                        LocalQueueCard(
                            currentLocalSessionId = currentLocalSessionId,
                            recentSessions = recentLocalSessions,
                            recentClips = recentLocalClips,
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewHeight)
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
                                        controller = cameraController,
                                        preferredLensFacing = CameraSelector.LENS_FACING_FRONT,
                                        frameAnalyzer = faceAnalyzer,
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
            if (!cameraGranted || !audioGranted) {
                Button(onClick = onRequestPermissions) {
                    Text("Grant camera and audio access")
                }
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
private fun RecordingStatusCard(
    stateLabel: String,
    detail: String,
    clipName: String?,
    clipSizeBytes: Long?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Local recording",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "State: $stateLabel",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            if (clipName != null) {
                Text(
                    text = "Latest clip: $clipName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (clipSizeBytes != null) {
                Text(
                    text = "Clip size: ${formatBytes(clipSizeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
        }
    }
}

@Composable
private fun RecordingControls(
    sessionRunning: Boolean,
    recordingStateLabel: String,
    canRecord: Boolean,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
) {
    val isRecording = recordingStateLabel == "Recording"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onStartRecording,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            enabled = canRecord && !isRecording,
        ) {
            Text("Start clip")
        }
        OutlinedButton(
            onClick = onStopRecording,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            enabled = sessionRunning && isRecording,
        ) {
            Text("Stop clip")
        }
    }
}

@Composable
private fun FaceSignalsCard(
    snapshot: FaceSignalSnapshot,
    analyzerError: String?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Local face signals",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Face present: ${if (snapshot.facePresent) "Yes" else "No"}",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = "Eye closure: ${snapshot.eyeClosurePercent}%",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = "Yawn proxy: ${snapshot.yawnPercent}%",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = "Head orientation: ${snapshot.headOrientationLabel} (${snapshot.headTurnPercent}%)",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = snapshot.statusLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            if (analyzerError != null) {
                Text(
                    text = analyzerError,
                    style = MaterialTheme.typography.bodySmall,
                    color = Copper60,
                )
            }
        }
    }
}

@Composable
private fun LocalQueueCard(
    currentLocalSessionId: String?,
    recentSessions: List<LocalDriveSessionEntity>,
    recentClips: List<LocalClipRecordEntity>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Local queue",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Current session: ${currentLocalSessionId ?: "No active local session"}",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = "Saved sessions: ${recentSessions.size}  •  Saved clips: ${recentClips.size}",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            if (recentClips.isEmpty()) {
                Text(
                    text = "No local clips stored yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            } else {
                recentClips.take(4).forEach { clip ->
                    Text(
                        text = "${clip.fileName}  •  ${clip.uploadState}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink70,
                    )
                    if (!clip.backendMessage.isNullOrBlank()) {
                        Text(
                            text = clip.backendMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink70,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackendUploadCard(
    backendUrl: String,
    uploadStateLabel: String,
    uploadDetail: String,
    uploadProgressPercent: Int,
    uploadedVideoId: String?,
    jobId: String?,
    backendJobStatus: String?,
    backendJobPhase: String?,
    backendJobProgressPercent: Int,
    backendJobMessage: String?,
    backendSessionId: String?,
    canUpload: Boolean,
    onUpload: () -> Unit,
    onRefreshJob: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Backend handoff",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Target: $backendUrl",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            Text(
                text = "Upload state: $uploadStateLabel",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = uploadDetail,
                style = MaterialTheme.typography.bodyMedium,
                color = Ink70,
            )
            if (uploadStateLabel in setOf("Uploading", "Creating job", "Job created", "Completed", "Finished")) {
                LinearProgressIndicator(
                    progress = { (uploadProgressPercent.coerceIn(0, 100) / 100f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Clip upload: $uploadProgressPercent%",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink70,
                )
            }
            if (uploadedVideoId != null) {
                Text(
                    text = "Uploaded video id: $uploadedVideoId",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (jobId != null) {
                Text(
                    text = "Backend job id: $jobId",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (backendJobStatus != null) {
                Text(
                    text = "Job status: $backendJobStatus",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (backendJobPhase != null) {
                Text(
                    text = "Job phase: $backendJobPhase",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (jobId != null) {
                LinearProgressIndicator(
                    progress = { backendJobProgressPercent.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Backend analysis: $backendJobProgressPercent%",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink70,
                )
            }
            if (backendJobMessage != null) {
                Text(
                    text = backendJobMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            if (backendSessionId != null) {
                Text(
                    text = "Session id ready for web review: $backendSessionId",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink70,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onUpload,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    enabled = canUpload && uploadStateLabel != "Uploading" && uploadStateLabel != "Creating job",
                ) {
                    Text("Send clip to backend")
                }
                OutlinedButton(
                    onClick = onRefreshJob,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    enabled = jobId != null,
                ) {
                    Text("Refresh job")
                }
            }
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

private fun formatBytes(bytes: Long): String {
    val safeBytes = max(bytes, 0L)
    val megabytes = safeBytes / (1024f * 1024f)
    return String.format("%.2f MB", megabytes)
}

private fun android.content.Context.hasPermission(permission: String): Boolean {
    return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

private fun applyJobSnapshot(
    snapshot: AnalysisJobPayload,
    onStatus: (String) -> Unit,
    onPhase: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onMessage: (String?) -> Unit,
    onSessionId: (String?) -> Unit,
) {
    onStatus(snapshot.status)
    onPhase(snapshot.progressPhase)
    onProgress(snapshot.progressPercent.toInt().coerceIn(0, 100))
    onMessage(snapshot.errorMessage ?: snapshot.progressMessage)
    onSessionId(snapshot.sessionIds.firstOrNull())
}

private val TERMINAL_JOB_STATUSES = setOf("completed", "failed", "canceled")
