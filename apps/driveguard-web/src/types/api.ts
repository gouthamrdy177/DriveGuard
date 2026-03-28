export type AnalysisStatus = "queued" | "processing" | "completed" | "failed";

export interface DemoAnalysisJob {
  id: string;
  sourceType: "web_upload" | "web_live" | "android_upload";
  status: AnalysisStatus;
  score?: number;
  incidents: number;
  createdAt: string;
}

export interface DemoStage {
  id: string;
  title: string;
  owner: "backend" | "web" | "android";
  output: string;
}
