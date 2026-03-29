<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { RouterLink } from "vue-router";

import MetricCard from "../components/MetricCard.vue";
import StatusBadge from "../components/StatusBadge.vue";
import { fetchHealth, fetchJobs, fetchSessions } from "../services/api";
import type { AnalysisJobDto, AnalysisSessionDto, HealthDto } from "../types/backend";

const loading = ref<boolean>(true);
const error = ref<string>("");
const health = ref<HealthDto | null>(null);
const jobs = ref<AnalysisJobDto[]>([]);
const sessions = ref<AnalysisSessionDto[]>([]);

const completedJobs = computed(() => jobs.value.filter((job) => job.status === "completed").length);
const averageScore = computed(() => {
  if (sessions.value.length === 0) {
    return "—";
  }
  const total = sessions.value.reduce((sum, session) => sum + session.score, 0);
  return Math.round(total / sessions.value.length);
});

async function loadDashboard(): Promise<void> {
  loading.value = true;
  error.value = "";
  try {
    const [healthResponse, jobsResponse, sessionsResponse] = await Promise.all([
      fetchHealth(),
      fetchJobs(),
      fetchSessions(),
    ]);
    health.value = healthResponse;
    jobs.value = jobsResponse.items;
    sessions.value = sessionsResponse.items;
  } catch (err) {
    error.value = err instanceof Error ? err.message : "Failed to load dashboard data.";
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  void loadDashboard();
});
</script>

<template>
  <section class="hero-panel rounded-4 p-4 p-lg-5 mb-4">
    <div class="row g-4 align-items-center">
      <div class="col-lg-7">
        <span class="stage-badge mb-3">MVP Command Surface</span>
        <h1 class="display-6 fw-bold mb-3">DriveGuard AI Operations HMI</h1>
        <p class="lead mb-4">
          Review backend health, recent jobs, and the latest risk sessions from one clean operational
          surface. This dashboard is now the main visual entry point for the project.
        </p>
        <button class="btn btn-dark btn-lg" type="button" @click="loadDashboard">Refresh Dashboard</button>
        <RouterLink class="btn btn-outline-dark btn-lg ms-3" :to="{ name: 'live-demo' }">
          Open Live Demo
        </RouterLink>
      </div>
      <div class="col-lg-5">
        <div class="glass-panel rounded-4 p-4">
          <div class="section-title mb-3">Backend heartbeat</div>
          <div v-if="health" class="d-flex align-items-center justify-content-between">
            <div>
              <div class="h5 mb-1">{{ health.status }}</div>
              <div class="small text-secondary">Queue: {{ health.queue_backend }}</div>
            </div>
            <span class="badge text-bg-success rounded-pill px-3 py-2">Connected</span>
          </div>
          <div v-else-if="loading" class="text-secondary">Checking backend…</div>
          <div v-else class="text-danger">Backend unavailable</div>
        </div>
      </div>
    </div>
  </section>

  <div v-if="error" class="alert alert-danger">{{ error }}</div>

  <section class="row g-4 mb-4">
    <div class="col-md-6 col-xl-3">
      <MetricCard label="Jobs loaded" :value="jobs.length" helper="Latest backend job records" />
    </div>
    <div class="col-md-6 col-xl-3">
      <MetricCard label="Completed jobs" :value="completedJobs" helper="Ready for review" />
    </div>
    <div class="col-md-6 col-xl-3">
      <MetricCard label="Sessions" :value="sessions.length" helper="Persisted analysis sessions" />
    </div>
    <div class="col-md-6 col-xl-3">
      <MetricCard label="Average score" :value="averageScore" helper="Across loaded sessions" />
    </div>
  </section>

  <section class="row g-4">
    <div class="col-lg-7">
      <div class="glass-panel rounded-4 p-4 h-100">
        <div class="section-title mb-3">Recent jobs</div>
        <div v-if="loading" class="text-secondary">Loading jobs…</div>
        <div v-else class="table-responsive">
          <table class="table align-middle mb-0">
            <thead>
              <tr>
                <th>Job</th>
                <th>Status</th>
                <th>Sources</th>
                <th>Incidents</th>
                <th>Created</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="job in jobs.slice(0, 6)" :key="job.id">
                <td class="fw-semibold">{{ job.id }}</td>
                <td><StatusBadge :status="job.status" /></td>
                <td>{{ job.total_sources }}</td>
                <td>{{ job.total_incidents }}</td>
                <td>{{ new Date(job.created_at).toLocaleString() }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <div class="col-lg-5">
      <div class="glass-panel rounded-4 p-4 h-100">
        <div class="section-title mb-3">Latest session scores</div>
        <div v-if="loading" class="text-secondary">Loading sessions…</div>
        <div v-else class="d-grid gap-3">
          <div v-for="session in sessions.slice(0, 5)" :key="session.id" class="soft-card rounded-4 p-3">
            <div class="d-flex justify-content-between align-items-start gap-3">
              <div>
                <div class="fw-semibold">{{ session.source_name }}</div>
                <div class="small text-secondary">{{ session.frame_count }} frames</div>
              </div>
              <div class="score-pill">{{ session.score }}</div>
            </div>
            <div class="small text-secondary mt-2">
              {{ Object.keys(session.event_counts).length }} event types • {{ session.duration_seconds.toFixed(1) }}s
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
