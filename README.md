# DriveGuard AI

DriveGuard AI is a multi-surface driver monitoring prototype that combines:

- a modular Python computer-vision pipeline for webcam and offline video analysis
- a persistent FastAPI backend for uploads, jobs, sessions, incidents, and report artifacts
- a Vue 3 dashboard for upload, browser live demo, and session review
- an Android edge client that now performs local risk detection before sending only useful clips

The repository is intentionally built as a prototyping and portfolio environment rather than a production fleet platform. The goal is to make the full product direction visible end to end: local capture, temporal risk logic, event prioritization, backend analysis orchestration, and human-readable review surfaces.

## Current Product Surfaces

### Python desktop and headless runtime

The original Python stack still provides the main offline and desktop analysis pipeline:

- YOLOv8 generic object detection
- optional dedicated seatbelt model
- DeepSORT tracking
- MediaPipe face analysis
- rule-based incident generation
- cumulative driver safety scoring
- JSON and CSV export
- Tkinter GUI, CLI, API, and worker entry points

### FastAPI backend

The backend persists and exposes:

- uploaded videos
- analysis jobs
- sessions
- incidents
- report artifacts
- provenance-aware source origins such as `web_upload`, `web_live`, and `android_upload`

It supports local inline execution as well as Redis-backed worker execution.

### Web dashboard

`apps/driveguard-web` is now a functional MVP dashboard, not just a scaffold. It supports:

- desktop file upload
- browser live capture
- analysis job progress and status review
- source badges and provenance-aware session detail screens
- polished demo flow from landing page to result review

### Android edge client

`apps/driveguard-android` is now an active on-device demo client with local intelligence. It supports:

- CameraX preview and recording
- MediaPipe face landmark inference on device
- LiteRT YOLOv8n-based local object detection
- local risk rules and behavior/object fusion
- rolling pre-trigger and post-trigger clip capture
- Room persistence for sessions, local events, and useful clips
- WorkManager retry flow for backend upload when connectivity is available again

This is an important shift for the project: Android is no longer just a future uploader shell. It already performs local edge pre-triage before backend delivery.

## What The Repository Contains

- `driver_monitoring/`
  - Python driver monitoring pipeline, backend, CLI, GUI, exports, and worker code
- `apps/driveguard-web/`
  - Vue 3 + TypeScript dashboard
- `apps/driveguard-android/`
  - Kotlin + Jetpack Compose Android edge client
- `tests/`
  - backend and pipeline validation
- `config.toml`
  - runtime configuration for the Python stack
- `backend_uploads/` and `backend_artifacts/`
  - local backend storage used by the FastAPI service
- `outputs/`
  - exported run artifacts from local Python analysis

## End-to-End Capability Snapshot

At a high level, the repository now demonstrates three complementary flows:

1. analyze webcam or cabin video locally with the Python stack
2. upload or record clips through the web dashboard and review persisted backend results
3. detect local driver-risk signals on Android, keep only useful event-driven clips, and push them to the backend as `android_upload`

## Android Edge Pipeline

The Android app now has its own local runtime path:

1. CameraX streams the cabin preview and records rolling local clips
2. MediaPipe Face Landmarker extracts face-derived signals such as:
   - eye closure
   - yawn intensity
   - head turn
   - head pitch
   - simple downward gaze proxy
3. LiteRT runs a lightweight `YOLOv8n` mobile model locally to detect risk objects such as:
   - phone
   - bottle
   - cup
4. the local rule engine converts raw signals into local events such as:
   - `drowsiness_suspected`
   - `distraction_suspected`
   - `face_missing`
   - `phone_usage_suspected`
   - `severe_drowsiness_suspected`
   - `object_distraction_suspected`
5. a local suspicion score and event priority are computed
6. only useful clips are finalized through a rolling pre-trigger / post-trigger buffer
7. the app persists clips and events locally, then creates backend uploads and analysis jobs when network is available

## Architecture Overview

```mermaid
flowchart LR
    Python["Python pipeline"] --> Backend["FastAPI backend"]
    Web["Vue dashboard"] --> Backend
    Android["Android edge app"] --> Local["Local face + object inference"]
    Local --> Rules["Local rule engine + useful clip buffer"]
    Rules --> Backend
    Backend --> Review["Jobs, sessions, incidents, reports"]
```

## Repository Structure

```text
repo/
|-- README.md
|-- config.toml
|-- yolo.py
|-- yolov8n.pt
|-- driver_monitoring/
|   |-- api.py
|   |-- api_gui.py
|   |-- cli.py
|   |-- core.py
|   |-- gui.py
|   |-- pipeline.py
|   |-- backend/
|   `-- assets/
|-- apps/
|   |-- driveguard-web/
|   `-- driveguard-android/
|-- tests/
|-- backend_uploads/
|-- backend_artifacts/
`-- outputs/
```

## Local Run Guide

### 1. Python desktop and backend stack

Requirements:

- Python 3.x
- `ultralytics`
- `opencv-python`
- `pillow`
- `deep-sort-realtime`
- `mediapipe`
- `fastapi`
- `uvicorn`
- `sqlalchemy`
- `redis`
- `rq`
- `python-multipart`
- `httpx`

Install the main Python dependencies:

```bash
python -m pip install ultralytics opencv-python pillow deep-sort-realtime mediapipe fastapi uvicorn sqlalchemy redis rq python-multipart httpx
```

Run the original desktop GUI:

```bash
python yolo.py
```

Run the backend locally:

```bash
python -m uvicorn driver_monitoring.api:app --host 127.0.0.1 --port 8000
```

Run headless analysis:

```bash
python -m driver_monitoring.cli video --source path/to/video.mp4
python -m driver_monitoring.cli batch --sources clip1.mp4 clip2.mp4
python -m driver_monitoring.cli webcam --device 0
```

Run the worker for Redis-backed processing:

```bash
python -m driver_monitoring.worker --config config.toml
```

Run tests:

```bash
python -m unittest discover -s tests -v
```

### 2. Web dashboard

Run the web HMI:

```bash
cd apps/driveguard-web
npm install
npm run dev
```

Build it:

```bash
cd apps/driveguard-web
npm run build
```

### 3. Android edge client

Build the Android app:

```powershell
cd apps/driveguard-android
.\gradlew.bat app:assembleDebug
```

The Android app includes these local assets:

- `face_landmarker.task`
- `yolov8n_float16.tflite`

Typical local setup:

1. start the FastAPI backend on your machine
2. install the Android app on an emulator or device
3. open the Settings screen and configure the backend URL
4. open the Drive Session screen
5. grant camera and microphone permissions
6. start a session and let the app capture only useful local clips

For the Android emulator, the default backend target is `http://10.0.2.2:8000`.

## API Notes

The backend exposes:

- `GET /health`
- `POST /videos`
- `GET /analysis-jobs`
- `POST /analysis-jobs`
- `GET /analysis-jobs/{id}`
- `GET /sessions`
- `GET /sessions/{id}`
- `GET /sessions/{id}/incidents`
- `GET /reports/{id}`
- `GET /docs`
- `GET /redoc`

Development-only convenience endpoints remain available for immediate analysis:

- `POST /dev/analyze/video`
- `POST /dev/analyze/batch`

## Current Implementation Status

### Implemented

- Python desktop GUI and headless pipeline
- FastAPI persistence and job orchestration
- Vue dashboard with upload, browser live demo, and session review
- Android Compose app with:
  - home screen
  - backend settings
  - drive session screen
  - local face inference
  - local risk object detection
  - rule-based behavior/object fusion
  - rolling useful clip buffer
  - local Room queue
  - background upload retry worker

### In progress

- threshold tuning on real cabin footage
- improvement of spatial robustness for seatbelt and driver association
- stronger Android product flow beyond the current drive-session-first MVP

### Planned

- richer calibration and scoring policies
- stronger sequence reasoning beyond heuristics
- richer Android review and upload management flows
- auth, fleet management, and deployment hardening
- cloud-ready storage and migration strategy

## Current Limits

- driver attention still relies on head pose and a simple downward gaze proxy, not full gaze tracking
- Android risk object detection is intentionally narrow in v1 and currently focuses on phone and drink-related classes
- scoring remains heuristic and is not statistically calibrated on a proprietary fleet dataset
- backend storage is still local filesystem based
- the project does not yet include authentication, fleet management, or multi-tenant controls

## Additional Docs

- Android client details: `apps/driveguard-android/README.md`
- Web dashboard details: `apps/driveguard-web/README.md`

## Development Notes

- the repository started from a simple YOLO webcam detector and was progressively refactored into a broader product prototype
- the codebase is intentionally explicit and modular so each layer can be understood and evolved independently
- the current repo now demonstrates both cloud-style orchestration and edge-style local pre-triage in the same project
