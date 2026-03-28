import type { DemoAnalysisJob, DemoStage } from "../types/api";

export const demoJobs: DemoAnalysisJob[] = [
  {
    id: "job-web-upload-001",
    sourceType: "web_upload",
    status: "completed",
    score: 84,
    incidents: 3,
    createdAt: "2026-03-28T10:14:00Z",
  },
  {
    id: "job-web-live-002",
    sourceType: "web_live",
    status: "processing",
    incidents: 0,
    createdAt: "2026-03-28T10:28:00Z",
  },
  {
    id: "job-android-003",
    sourceType: "android_upload",
    status: "queued",
    incidents: 0,
    createdAt: "2026-03-28T10:31:00Z",
  },
];

export const demoStages: DemoStage[] = [
  {
    id: "stage-1",
    title: "Backend MVP + visual API validation",
    owner: "backend",
    output: "Swagger UI + Tkinter API tester + persisted jobs",
  },
  {
    id: "stage-2",
    title: "Web dashboard MVP",
    owner: "web",
    output: "Upload page, analyses list, session detail",
  },
  {
    id: "stage-3",
    title: "Browser live demo",
    owner: "web",
    output: "Short webcam capture from PC and upload to backend",
  },
  {
    id: "stage-4",
    title: "Android uploader MVP",
    owner: "android",
    output: "Record/select video and send it to backend",
  },
  {
    id: "stage-5",
    title: "Unified result review",
    owner: "web",
    output: "Single dashboard for web and Android demo results",
  },
];
