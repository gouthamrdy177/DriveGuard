<script setup lang="ts">
import { computed, onMounted, ref, watch } from "vue";

import { fetchSession, fetchSessionIncidents } from "../services/api";
import type { AnalysisSessionDto, IncidentDto } from "../types/backend";

const props = defineProps<{
  sessionId: string;
}>();

const loading = ref<boolean>(true);
const error = ref<string>("");
const session = ref<AnalysisSessionDto | null>(null);
const incidents = ref<IncidentDto[]>([]);

const eventCountEntries = computed(() =>
  Object.entries(session.value?.event_counts ?? {}).sort((left, right) => right[1] - left[1]),
);

async function loadSession(): Promise<void> {
  loading.value = true;
  error.value = "";
  try {
    const [sessionResponse, incidentsResponse] = await Promise.all([
      fetchSession(props.sessionId),
      fetchSessionIncidents(props.sessionId),
    ]);
    session.value = sessionResponse;
    incidents.value = incidentsResponse.items;
  } catch (err) {
    error.value = err instanceof Error ? err.message : "Failed to load session detail.";
  } finally {
    loading.value = false;
  }
}

watch(
  () => props.sessionId,
  () => {
    void loadSession();
  },
);

onMounted(() => {
  void loadSession();
});
</script>

<template>
  <section class="hero-panel rounded-4 p-4 p-lg-5 mb-4">
    <div class="row g-4 align-items-center">
      <div class="col-lg-8">
        <span class="stage-badge mb-3">Session Detail</span>
        <h1 class="display-6 fw-bold mb-3">Risk session review</h1>
        <p class="lead mb-0">
          Inspect the persisted score, incidents, event counts, and exported artifact references for one
          processed analysis session.
        </p>
      </div>
    </div>
  </section>

  <div v-if="error" class="alert alert-danger">{{ error }}</div>

  <section v-if="loading" class="glass-panel rounded-4 p-4 text-secondary">Loading session…</section>

  <template v-else-if="session">
    <section class="row g-4 mb-4">
      <div class="col-md-6 col-xl-3">
        <div class="glass-panel rounded-4 p-3 h-100">
          <div class="section-title">Score</div>
          <div class="metric-value mt-2">{{ session.score }}</div>
        </div>
      </div>
      <div class="col-md-6 col-xl-3">
        <div class="glass-panel rounded-4 p-3 h-100">
          <div class="section-title">Incidents</div>
          <div class="metric-value mt-2">{{ incidents.length }}</div>
        </div>
      </div>
      <div class="col-md-6 col-xl-3">
        <div class="glass-panel rounded-4 p-3 h-100">
          <div class="section-title">Frames</div>
          <div class="metric-value mt-2">{{ session.frame_count }}</div>
        </div>
      </div>
      <div class="col-md-6 col-xl-3">
        <div class="glass-panel rounded-4 p-3 h-100">
          <div class="section-title">Duration</div>
          <div class="metric-value mt-2">{{ session.duration_seconds.toFixed(1) }}s</div>
        </div>
      </div>
    </section>

    <section class="row g-4">
      <div class="col-lg-7">
        <div class="glass-panel rounded-4 p-4 h-100">
          <div class="section-title mb-3">Incidents</div>
          <div class="table-responsive">
            <table class="table align-middle mb-0">
              <thead>
                <tr>
                  <th>Type</th>
                  <th>Window</th>
                  <th>Severity</th>
                  <th>Occurrences</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="incident in incidents" :key="incident.id">
                  <td class="fw-semibold">{{ incident.event_type }}</td>
                  <td>{{ incident.started_at_seconds.toFixed(1) }}s – {{ incident.ended_at_seconds.toFixed(1) }}s</td>
                  <td>{{ incident.max_severity }}</td>
                  <td>{{ incident.occurrences }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="col-lg-5">
        <div class="glass-panel rounded-4 p-4 h-100">
          <div class="section-title mb-3">Session context</div>
          <div class="soft-card rounded-4 p-3 mb-3">
            <div class="fw-semibold">{{ session.source_name }}</div>
            <div class="small text-secondary mt-1">{{ session.source_path ?? "Uploaded video source" }}</div>
          </div>

          <div class="soft-card rounded-4 p-3 mb-3">
            <div class="fw-semibold mb-2">Event counts</div>
            <div v-if="eventCountEntries.length === 0" class="small text-secondary">No event counts stored.</div>
            <div v-for="[name, value] in eventCountEntries" :key="name" class="d-flex justify-content-between small mb-1">
              <span>{{ name }}</span>
              <span>{{ value }}</span>
            </div>
          </div>

          <div class="soft-card rounded-4 p-3">
            <div class="fw-semibold mb-2">Artifacts</div>
            <div v-if="session.artifacts.length === 0" class="small text-secondary">No artifacts listed.</div>
            <div v-for="artifact in session.artifacts" :key="artifact.id" class="small mb-2">
              <div class="fw-semibold">{{ artifact.artifact_type }}</div>
              <div class="text-secondary text-break">{{ artifact.path }}</div>
            </div>
          </div>
        </div>
      </div>
    </section>
  </template>
</template>
