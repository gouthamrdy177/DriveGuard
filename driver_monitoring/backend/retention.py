from __future__ import annotations

import argparse
from datetime import datetime, timedelta, timezone
from pathlib import Path

from sqlalchemy import select

from driver_monitoring.backend.database import load_backend_config, session_scope
from driver_monitoring.backend.models import AnalysisJob, AnalysisSession, ReportArtifact, UploadedVideo


def cleanup_expired_media(config_path: str = "config.toml") -> dict[str, int]:
    backend = load_backend_config(config_path).backend
    cutoff = datetime.now(timezone.utc) - timedelta(days=backend.media_retention_days)
    upload_root = Path(backend.uploads_directory).expanduser().resolve()
    artifact_root = Path(backend.artifacts_directory).expanduser().resolve()
    removed = {"uploads": 0, "artifacts": 0}

    with session_scope(config_path) as session:
        active_jobs = list(session.scalars(
            select(AnalysisJob).where(AnalysisJob.status.in_(("queued", "processing")))
        ))
        active_job_ids = {job.id for job in active_jobs}
        active_video_ids = {video_id for job in active_jobs for video_id in job.uploaded_video_ids}

        expired_videos = session.scalars(select(UploadedVideo).where(UploadedVideo.created_at < cutoff))
        for video in expired_videos:
            if video.id in active_video_ids:
                continue
            if _remove_managed_file(video.stored_path, upload_root):
                removed["uploads"] += 1
            video.stored_path = ""

        expired_artifacts = session.scalars(select(ReportArtifact).where(ReportArtifact.created_at < cutoff))
        for artifact in expired_artifacts:
            if artifact.job_id in active_job_ids:
                continue
            if _remove_managed_file(artifact.path, artifact_root):
                removed["artifacts"] += 1
            artifact.path = ""

        expired_sessions = session.scalars(select(AnalysisSession).where(AnalysisSession.created_at < cutoff))
        for analysis_session in expired_sessions:
            if analysis_session.job_id in active_job_ids:
                continue
            analysis_session.source_path = None
            analysis_session.export_json_path = None
            analysis_session.export_csv_path = None
            analysis_session.output_directory = ""

        expired_jobs = session.scalars(select(AnalysisJob).where(AnalysisJob.created_at < cutoff))
        for job in expired_jobs:
            if job.id in active_job_ids:
                continue
            job.source_paths = []
            job.config_path = ""
            job.batch_report_export_path = None

    return removed


def _remove_managed_file(raw_path: str, root: Path) -> bool:
    if not raw_path:
        return False
    path = Path(raw_path).expanduser().resolve()
    if not path.is_relative_to(root) or not path.is_file():
        return False
    path.unlink()
    return True


def main() -> None:
    parser = argparse.ArgumentParser(description="Delete DriveGuard media older than the configured retention period.")
    parser.add_argument("--config", default="config.toml", help="Path to DriveGuard TOML configuration.")
    args = parser.parse_args()
    removed = cleanup_expired_media(args.config)
    print(f"Removed {removed['uploads']} upload(s) and {removed['artifacts']} artifact(s).")


if __name__ == "__main__":
    main()
