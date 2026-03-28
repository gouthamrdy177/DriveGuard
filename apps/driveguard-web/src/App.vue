<script setup lang="ts">
import { computed } from "vue";

import { demoJobs, demoStages } from "./services/demoData";

const completedCount = computed(() => demoJobs.filter((job) => job.status === "completed").length);
const averageScore = computed(() => {
  const scoredJobs = demoJobs.filter((job) => typeof job.score === "number");
  if (scoredJobs.length === 0) {
    return 0;
  }
  const total = scoredJobs.reduce((sum, job) => sum + (job.score ?? 0), 0);
  return Math.round(total / scoredJobs.length);
});
</script>

<template>
  <main class="container py-5">
    <section class="glass-panel rounded-4 p-4 p-lg-5 mb-4">
      <div class="row g-4 align-items-center">
        <div class="col-lg-7">
          <span class="stage-badge mb-3">Vue 3 + TypeScript + Vite + Bootstrap</span>
          <h1 class="display-5 fw-bold mb-3">DriveGuard AI Web Dashboard</h1>
          <p class="lead mb-4">
            This folder hosts the future MVP web dashboard. Its role is to provide the most convincing
            browser demo path: upload a cabin video, run a live PC-camera demo, then review persisted
            analysis results.
          </p>
          <div class="d-flex flex-wrap gap-2">
            <button class="btn btn-dark btn-lg" type="button">New analysis</button>
            <button class="btn btn-outline-dark btn-lg" type="button">Live browser demo</button>
          </div>
        </div>
        <div class="col-lg-5">
          <div class="hero-grid">
            <div class="glass-panel rounded-4 p-3">
              <div class="section-title">Completed analyses</div>
              <div class="metric-value mt-2">{{ completedCount }}</div>
            </div>
            <div class="glass-panel rounded-4 p-3">
              <div class="section-title">Average score</div>
              <div class="metric-value mt-2">{{ averageScore }}</div>
            </div>
            <div class="glass-panel rounded-4 p-3">
              <div class="section-title">Data sources</div>
              <div class="fw-semibold mt-2">Web upload, browser live, Android upload</div>
            </div>
            <div class="glass-panel rounded-4 p-3">
              <div class="section-title">Backend target</div>
              <div class="fw-semibold mt-2">FastAPI + SQLAlchemy + simple queue</div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section class="row g-4 mb-4">
      <div class="col-lg-7">
        <div class="glass-panel rounded-4 p-4 h-100">
          <div class="section-title mb-3">Roadmap alignment</div>
          <div v-for="stage in demoStages" :key="stage.id" class="roadmap-line mb-4">
            <div class="d-flex justify-content-between align-items-center gap-3 mb-1">
              <h2 class="h5 mb-0">{{ stage.title }}</h2>
              <span class="badge text-bg-light text-uppercase">{{ stage.owner }}</span>
            </div>
            <p class="mb-0 text-secondary">{{ stage.output }}</p>
          </div>
        </div>
      </div>

      <div class="col-lg-5">
        <div class="glass-panel rounded-4 p-4 h-100">
          <div class="section-title mb-3">Immediate MVP screens</div>
          <ul class="list-group list-group-flush">
            <li class="list-group-item bg-transparent px-0">
              <strong>Home</strong><br />
              Quick metrics and latest analysis status.
            </li>
            <li class="list-group-item bg-transparent px-0">
              <strong>New Analysis</strong><br />
              Upload a file from the computer and create a backend job.
            </li>
            <li class="list-group-item bg-transparent px-0">
              <strong>Live Demo</strong><br />
              Capture a short clip from the browser camera and upload it.
            </li>
            <li class="list-group-item bg-transparent px-0">
              <strong>Analysis Detail</strong><br />
              Display incidents, score, and exported artifacts.
            </li>
          </ul>
        </div>
      </div>
    </section>

    <section class="glass-panel rounded-4 p-4">
      <div class="section-title mb-3">Mock analysis feed</div>
      <div class="table-responsive">
        <table class="table align-middle mb-0">
          <thead>
            <tr>
              <th>Job</th>
              <th>Source</th>
              <th>Status</th>
              <th>Score</th>
              <th>Incidents</th>
              <th>Created</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="job in demoJobs" :key="job.id">
              <td class="fw-semibold">{{ job.id }}</td>
              <td>{{ job.sourceType }}</td>
              <td>
                <span class="badge rounded-pill text-bg-warning" v-if="job.status === 'queued'">queued</span>
                <span class="badge rounded-pill text-bg-info" v-else-if="job.status === 'processing'">processing</span>
                <span class="badge rounded-pill text-bg-success" v-else-if="job.status === 'completed'">completed</span>
                <span class="badge rounded-pill text-bg-danger" v-else>failed</span>
              </td>
              <td>{{ job.score ?? "—" }}</td>
              <td>{{ job.incidents }}</td>
              <td>{{ new Date(job.createdAt).toLocaleString() }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </main>
</template>
