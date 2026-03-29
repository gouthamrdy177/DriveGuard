<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from "vue";
import { useRouter } from "vue-router";

import { cancelJob, createAnalysisJob, fetchJob, uploadVideo } from "../services/api";
import type { AnalysisJobDto, UploadedVideoDto } from "../types/backend";

const router = useRouter();

const selectedFile = ref<File | null>(null);
const loading = ref<boolean>(false);
const canceling = ref<boolean>(false);
const error = ref<string>("");
const uploadedVideo = ref<UploadedVideoDto | null>(null);
const createdJob = ref<AnalysisJobDto | null>(null);
const uploadProgress = ref<number>(0);
const processingProgress = ref<number>(0);
const uploadStageLabel = ref<string>("Waiting for video selection.");
const processingStageLabel = ref<string>("No analysis job started yet.");
const progressMode = ref<"idle" | "uploading" | "creating" | "processing" | "completed" | "failed" | "canceled">(
  "idle",
);

let pollHandle: number | null = null;

const fileLabel = computed(() => selectedFile.value?.name ?? "No file selected");
const uploadProgressStyle = computed(() => ({ width: `${uploadProgress.value}%` }));
const processingProgressStyle = computed(() => ({ width: `${processingProgress.value}%` }));
const isJobTerminal = computed<boolean>(() => {
  const status = createdJob.value?.status;
  return status === "completed" || status === "failed" || status === "canceled";
});
const canCancelJob = computed<boolean>(() => {
  if (!createdJob.value) {
    return false;
  }
  return !isJobTerminal.value && !createdJob.value.cancel_requested;
});
const processingDetails = computed<string>(() => {
  const job = createdJob.value;
  if (!job) {
    return "Waiting for analysis progress.";
  }

  const frameDetails =
    job.total_frames_estimate > 0 ? `${job.processed_frames}/${job.total_frames_estimate} frames processed` : null;
  const etaDetails =
    job.estimated_remaining_seconds !== null ? `ETA ${formatDuration(job.estimated_remaining_seconds)}` : null;

  return [frameDetails, etaDetails].filter((value): value is string => Boolean(value)).join(" • ")
    || "Waiting for analysis progress.";
});

function onFileChange(event: Event): void {
  const target = event.target as HTMLInputElement;
  selectedFile.value = target.files?.[0] ?? null;
  uploadedVideo.value = null;
  createdJob.value = null;
  uploadProgress.value = 0;
  processingProgress.value = 0;
  uploadStageLabel.value = "Waiting for video selection.";
  processingStageLabel.value = "No analysis job started yet.";
  progressMode.value = "idle";
  error.value = "";
  stopPolling();
}

async function submitAnalysis(): Promise<void> {
  if (!selectedFile.value) {
    error.value = "Please select a video file before creating a job.";
    return;
  }

  loading.value = true;
  error.value = "";
  createdJob.value = null;
  uploadProgress.value = 0;
  processingProgress.value = 0;
  progressMode.value = "uploading";
  uploadStageLabel.value = "Uploading video to backend storage.";
  processingStageLabel.value = "Waiting for upload completion.";
  stopPolling();

  try {
    const uploaded = await uploadVideo(selectedFile.value, {
      onProgress(percent: number): void {
        uploadProgress.value = percent;
        uploadStageLabel.value =
          percent >= 100 ? "Upload complete. Creating analysis job." : `Uploading video: ${percent}%`;
      },
    });
    uploadedVideo.value = uploaded;
    progressMode.value = "creating";
    processingStageLabel.value = "Submitting analysis job to backend.";

    const job = await createAnalysisJob({
      source_type: "video",
      source_paths: [],
      uploaded_video_ids: [uploaded.id],
      config_path: "config.toml",
    });
    createdJob.value = job;
    syncJobProgress(job);

    if (isTerminalStatus(job.status)) {
      progressMode.value = resolveTerminalMode(job.status);
    } else {
      progressMode.value = "processing";
      startPolling(job.id);
    }
  } catch (err) {
    progressMode.value = "failed";
    error.value = err instanceof Error ? err.message : "Analysis creation failed.";
    processingStageLabel.value = "Analysis workflow failed.";
  } finally {
    loading.value = false;
  }
}

function openFirstSession(): void {
  const sessionId = createdJob.value?.sessions[0]?.id;
  if (!sessionId) {
    return;
  }
  void router.push({ name: "session-detail", params: { sessionId } });
}

function syncJobProgress(job: AnalysisJobDto): void {
  processingProgress.value = Math.max(0, Math.min(100, job.progress_percent));
  processingStageLabel.value =
    job.progress_message ??
    (job.status === "queued" ? "Job queued for execution." : `Job status: ${job.status}`);
}

async function cancelCurrentJob(): Promise<void> {
  if (!createdJob.value || !canCancelJob.value) {
    return;
  }

  canceling.value = true;
  error.value = "";
  try {
    const job = await cancelJob(createdJob.value.id);
    createdJob.value = job;
    syncJobProgress(job);
    if (isTerminalStatus(job.status)) {
      progressMode.value = resolveTerminalMode(job.status);
      stopPolling();
    }
  } catch (err) {
    error.value = err instanceof Error ? err.message : "Failed to cancel analysis job.";
  } finally {
    canceling.value = false;
  }
}

function isTerminalStatus(status: string): boolean {
  return ["completed", "failed", "canceled"].includes(status);
}

function stopPolling(): void {
  if (pollHandle !== null) {
    window.clearInterval(pollHandle);
    pollHandle = null;
  }
}

function startPolling(jobId: string): void {
  stopPolling();
  pollHandle = window.setInterval(async () => {
    try {
      const job = await fetchJob(jobId);
      createdJob.value = job;
      syncJobProgress(job);
      if (isTerminalStatus(job.status)) {
        progressMode.value = resolveTerminalMode(job.status);
        stopPolling();
      }
    } catch (err) {
      error.value = err instanceof Error ? err.message : "Failed to refresh analysis job.";
      progressMode.value = "failed";
      stopPolling();
    }
  }, 1200);
}

onBeforeUnmount(() => {
  stopPolling();
});

function formatDuration(totalSeconds: number): string {
  const safeSeconds = Math.max(0, Math.round(totalSeconds));
  const minutes = Math.floor(safeSeconds / 60);
  const seconds = safeSeconds % 60;
  if (minutes <= 0) {
    return `${seconds}s`;
  }
  return `${minutes}m ${seconds.toString().padStart(2, "0")}s`;
}

function resolveTerminalMode(status: string): "completed" | "failed" | "canceled" {
  if (status === "completed") {
    return "completed";
  }
  if (status === "canceled") {
    return "canceled";
  }
  return "failed";
}
</script>

<template>
  <section class="hero-panel rounded-4 p-4 p-lg-5 mb-4">
    <div class="row g-4 align-items-center">
      <div class="col-lg-8">
        <span class="stage-badge mb-3">New Analysis</span>
        <h1 class="display-6 fw-bold mb-3">Create a backend analysis job</h1>
        <p class="lead mb-0">
          Upload a cabin video from your machine, persist it through the backend, and track every step of the
          pipeline from transfer to final scoring.
        </p>
      </div>
    </div>
  </section>

  <div v-if="error" class="alert alert-danger">{{ error }}</div>

  <section class="row g-4">
    <div class="col-lg-7">
      <div class="glass-panel rounded-4 p-4 h-100">
        <div class="section-title mb-3">Upload workflow</div>
        <label class="form-label fw-semibold" for="analysis-file">Video file</label>
        <input id="analysis-file" class="form-control mb-3" type="file" accept="video/*" @change="onFileChange" />
        <div class="small text-secondary mb-4">{{ fileLabel }}</div>

        <div class="progress-stack mb-4">
          <div class="soft-card rounded-4 p-3">
            <div class="d-flex justify-content-between align-items-center mb-2">
              <div class="fw-semibold">Upload progress</div>
              <div class="small text-secondary">{{ uploadProgress }}%</div>
            </div>
            <div class="progress progress-shell">
              <div class="progress-bar upload-progress-bar" role="progressbar" :style="uploadProgressStyle" />
            </div>
            <div class="small text-secondary mt-2">{{ uploadStageLabel }}</div>
          </div>

          <div class="soft-card rounded-4 p-3">
            <div class="d-flex justify-content-between align-items-center mb-2">
              <div class="fw-semibold">Processing progress</div>
              <div class="small text-secondary">{{ processingProgress }}%</div>
            </div>
            <div class="progress progress-shell">
              <div class="progress-bar processing-progress-bar" role="progressbar" :style="processingProgressStyle" />
            </div>
            <div class="small text-secondary mt-2">{{ processingStageLabel }}</div>
            <div class="small text-secondary mt-1">{{ processingDetails }}</div>
          </div>
        </div>

        <div class="d-flex flex-wrap gap-3">
          <button class="btn btn-dark btn-lg" type="button" :disabled="loading" @click="submitAnalysis">
            {{ loading ? "Submitting..." : "Upload and create job" }}
          </button>
          <button
            class="btn btn-outline-danger btn-lg"
            type="button"
            :disabled="!canCancelJob || canceling"
            @click="cancelCurrentJob"
          >
            {{ canceling ? "Stopping..." : "Stop processing" }}
          </button>
        </div>
      </div>
    </div>

    <div class="col-lg-5">
      <div class="glass-panel rounded-4 p-4 h-100">
        <div class="section-title mb-3">Result</div>

        <div v-if="!uploadedVideo && !createdJob && progressMode === 'idle'" class="text-secondary">
          No upload has been sent yet.
        </div>

        <div v-if="uploadedVideo" class="soft-card rounded-4 p-3 mb-3">
          <div class="fw-semibold">Uploaded video</div>
          <div class="small text-secondary mt-1">{{ uploadedVideo.original_filename }}</div>
          <div class="small text-secondary">{{ uploadedVideo.stored_path }}</div>
        </div>

        <div v-if="createdJob" class="soft-card rounded-4 p-3">
          <div class="d-flex justify-content-between align-items-start gap-3">
            <div>
              <div class="fw-semibold">Created job</div>
              <div class="small text-secondary mt-1">{{ createdJob.id }}</div>
            </div>
            <span
              class="badge rounded-pill"
              :class="{
                'text-bg-success': createdJob.status === 'completed',
                'text-bg-danger': createdJob.status === 'failed',
                'text-bg-secondary': createdJob.status === 'canceled',
                'text-bg-warning': !['completed', 'failed', 'canceled'].includes(createdJob.status),
              }"
            >
              {{ createdJob.status }}
            </span>
          </div>
          <div class="small text-secondary mt-3">
            {{ createdJob.total_incidents }} incidents • {{ createdJob.total_sources }} source(s)
          </div>
          <div class="small text-secondary mt-2">
            {{ createdJob.progress_phase }} • {{ createdJob.progress_percent.toFixed(1) }}%
          </div>
          <div class="small text-secondary mt-2">{{ processingDetails }}</div>
          <div class="d-flex flex-wrap gap-2 mt-3">
            <RouterLink class="btn btn-outline-dark btn-sm" :to="{ name: 'jobs' }">View jobs</RouterLink>
            <button
              class="btn btn-dark btn-sm"
              type="button"
              :disabled="!createdJob.sessions.length || !isJobTerminal"
              @click="openFirstSession"
            >
              Open session
            </button>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
