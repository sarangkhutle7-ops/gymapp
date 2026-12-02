# ApexMuscle — AI-Powered Fitness, Workout Tracking & 3D Muscle Intelligence

Modular fitness platform combining a **FastAPI + PostgreSQL/SQLite** backend, deterministic exercise-science engines, an **Android Jetpack Compose** client, and an offline-capable **Three.js + Draco 3D muscular anatomy** viewer derived from **Z-Anatomy**.

## Repository Layout

- `backend/` — FastAPI REST API, SQLAlchemy 2.x models, Alembic migrations (`0001`–`0006`), deterministic workout/stimulus/recovery/overload/report engines, AI coach context & fallback/LLM provider, Pytest suite.
- `android/` — Kotlin + Jetpack Compose + Material 3 + Hilt + Room + DataStore/Tink + `WebViewAssetLoader` Three.js Android client (`minSdk 26`, `targetSdk 35`, `compileSdk 36`).
- `assets-pipeline/` — Blender `5.3.0` Z-Anatomy canonical audit, adaptive Draco GLB exporter (`86` bilateral meshes, `21/21` leaf targets, `<= 250,000` triangles), GLB validator, and pipeline unit tests.
- `docs/` — Asset licensing register and Phase 0 verification report.

## Environment Variables (`.env`)

Copy `.env.example` to `.env` before running locally:

| Variable | Purpose | Default |
|---|---|---|
| `APP_ENV` | Runtime environment (`development` / `production`) | `development` |
| `DATABASE_URL` | PostgreSQL or SQLite SQLAlchemy URI | `postgresql+psycopg://gymapp:gymapp_dev_password@localhost:5432/gymapp` |
| `JWT_SECRET_KEY` | Signing secret for JWT access tokens (min 32 chars in prod) | dev placeholder |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | Short-lived access JWT lifetime | `15` |
| `REFRESH_TOKEN_EXPIRE_DAYS` | Rotating refresh token lifetime | `30` |
| `CORS_ORIGINS` | Comma-separated allowed origins | `http://localhost:3000,http://10.0.2.2:8000` |
| `AI_PROVIDER` / `AI_API_KEY` | Backend-only LLM configuration (`fallback`, `openai`, `gemini`, `openai_compatible`) | `fallback` |

## Running the Backend

### Option A: Local Python Virtual Environment (SQLite Preview)
```powershell
cd C:\Users\SARANG\gymapp\backend
$env:DATABASE_URL = "sqlite:///./dev_preview.db"
.\.venv\Scripts\python.exe -m alembic upgrade head
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

### Option B: Docker Compose (PostgreSQL + FastAPI)
```powershell
docker compose up --build
```
The backend applies `alembic upgrade head`, seeds reference data, and starts on `http://localhost:8000` (Swagger UI at `/docs`).

## Running All Tests

```powershell
# Backend + E2E integration tests
cd C:\Users\SARANG\gymapp\backend
.\.venv\Scripts\python.exe -m pytest -v

# Assets pipeline & GLB validation tests
cd C:\Users\SARANG\gymapp
.\backend\.venv\Scripts\python.exe assets-pipeline\scripts\inspect_glb.py assets-pipeline\output\human_muscles_draco.glb --require-draco
.\backend\.venv\Scripts\python.exe -m pytest assets-pipeline\tests\test_canonical_matcher_and_glb.py -v
```

## Exporting & Verifying 3D Anatomy Assets (Z-Anatomy -> Draco GLB)

```powershell
blender --background assets-pipeline\raw\z-anatomy\Z-Anatomy\Startup.blend --python assets-pipeline\blender\inspect_canonical_matches.py
blender --background assets-pipeline\raw\z-anatomy\Z-Anatomy\Startup.blend --python assets-pipeline\blender\export_muscles_glb.py -- assets-pipeline\output\human_muscles_draco.glb
.\backend\.venv\Scripts\python.exe assets-pipeline\scripts\inspect_glb.py assets-pipeline\output\human_muscles_draco.glb --require-draco
```

## Running the Android App

1. Open `android/` in **Android Studio** (AGP `8.7.2`, Java `17` bytecode target, `compileSdk 36`, `targetSdk 35`, `minSdk 26`).
2. **Emulator**: Connects via `http://10.0.2.2:8000/`.
3. **Physical Phone (USB / Wireless ADB)**: Select **Phone ADB** (`http://127.0.0.1:8000/`) in the Auth debug server bar and forward port `8000`:
   ```powershell
   adb reverse tcp:8000 tcp:8000
   ```
4. Build & unit test via Gradle:
   ```powershell
   cd android
   .\gradlew testDebugUnitTest assembleDebug
   ```

## Asset Attributions
- **3D Human Anatomy**: *Z-Anatomy - The libre 3D atlas of anatomy - CC-BY-SA 4.0* (derived from *BodyParts3D - The Database Center for Life Science - CC-BY-SA 2.1 Japan*), strictly muscular belly meshes excluding visceral and non-commercial sub-assets.
- **Exercise Library & Demonstration Media**: `yuhonas/free-exercise-db` (Public Domain / Unlicense).
