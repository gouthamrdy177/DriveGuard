# DriveGuard AI Web

This folder contains the current web dashboard MVP for DriveGuard AI.

## Target stack

- Vue 3
- TypeScript only
- Vite
- Bootstrap 5

## Intended MVP role

This client now supports the first browser-based demonstration flow:

1. upload a video from a desktop browser
2. trigger an analysis job through the FastAPI backend
3. show analysis jobs, sessions, incidents, and score results
4. provide a clean review surface for persisted backend results

The browser camera live demo is planned for the next step.

## Local run

```bash
npm install
npm run dev
```

## Production build

```bash
npm run build
```
