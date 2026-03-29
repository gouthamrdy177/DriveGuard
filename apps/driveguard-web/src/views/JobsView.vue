<script setup lang="ts">
import { onMounted, ref } from "vue";
import { RouterLink } from "vue-router";

import StatusBadge from "../components/StatusBadge.vue";
import { fetchJobs } from "../services/api";
import type { AnalysisJobDto } from "../types/backend";

const jobs = ref<AnalysisJobDto[]>([]);
const loading = ref<boolean>(true);
const error = ref<string>("");
const statusFilter = ref<string>("");

async function loadJobs(): Promise<void> {
  loading.value = true;
  error.value = "";
  try {
    const response = await fetchJobs(statusFilter.value || undefined);
    jobs.value = response.items;
  } catch (err) {
    error.value = err instanceof Error ? err.message : "Failed to load jobs.";
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  void loadJobs();
});
</script>

<template>
  <section class="hero-panel rounded-4 p-4 p-lg-5 mb-4">
    <div class="row g-4 align-items-center">
      <div class="col-lg-8">
        <span class="stage-badge mb-3">Jobs</span>
        <h1 class="display-6 fw-bold mb-3">Persisted analysis jobs</h1>
        <p class="lead mb-0">
          Review job execution status, score rollups, and jump directly to persisted sessions once they
          are available.
        </p>
      </div>
    </div>
  </section>

  <div v-if="error" class="alert alert-danger">{{ error }}</div>

  <section class="glass-panel rounded-4 p-4">
    <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
      <div>
        <div class="section-title">Job queue</div>
        <div class="small text-secondary">Main review screen for the MVP backend</div>
      </div>
      <div class="d-flex gap-2">
        <select v-model="statusFilter" class="form-select">
          <option value="">All statuses</option>
          <option value="queued">queued</option>
          <option value="processing">processing</option>
          <option value="completed">completed</option>
          <option value="failed">failed</option>
        </select>
        <button class="btn btn-dark" type="button" @click="loadJobs">Refresh</button>
      </div>
    </div>

    <div v-if="loading" class="text-secondary">Loading jobs…</div>
    <div v-else class="table-responsive">
      <table class="table align-middle mb-0">
        <thead>
          <tr>
            <th>Job</th>
            <th>Status</th>
            <th>Source type</th>
            <th>Incidents</th>
            <th>Average score</th>
            <th>Created</th>
            <th class="text-end">Action</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="job in jobs" :key="job.id">
            <td class="fw-semibold">
              <div>{{ job.id }}</div>
              <div class="small text-secondary">{{ job.source_paths[0] ?? "uploaded source" }}</div>
            </td>
            <td><StatusBadge :status="job.status" /></td>
            <td>{{ job.source_type }}</td>
            <td>{{ job.total_incidents }}</td>
            <td>{{ job.average_score ? job.average_score.toFixed(1) : "—" }}</td>
            <td>{{ new Date(job.created_at).toLocaleString() }}</td>
            <td class="text-end">
              <RouterLink
                v-if="job.sessions.length > 0"
                class="btn btn-outline-dark btn-sm"
                :to="{ name: 'session-detail', params: { sessionId: job.sessions[0].id } }"
              >
                Open session
              </RouterLink>
              <span v-else class="small text-secondary">No session yet</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
