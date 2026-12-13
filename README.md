# ApexMuscle — AI-Powered Fitness, Workout Tracking & 3D Muscle Intelligence

Modular fitness platform combining a **cloud-hosted FastAPI + Neon PostgreSQL** backend on **Render**, deterministic exercise-science engines, an **Android Jetpack Compose** client (Dark & Light Material 3 theme), and an offline-capable **Three.js + Draco 3D muscular anatomy** viewer derived from **Z-Anatomy**.

> **Live Cloud API**: `https://apexmuscle-api.onrender.com` (health check: `GET /health`)

---

## Repository Layout

- `backend/` — FastAPI REST API, SQLAlchemy 2.x models, Alembic migrations (`0001`–`0007`), custom exercise 3D muscle mapping, deterministic workout/stimulus/recovery/overload/report engines, AI coach context & Gemini/fallback provider, Pytest suite (`39` tests).
- `android/` — Kotlin + Jetpack Compose + Material 3 + Hilt + Room + DataStore/Tink + `WebViewAssetLoader` Three.js Android client (`minSdk 26`, `targetSdk 35`, `compileSdk 36`), Dark/Light/System theme system, and custom exercise builder with live 3D muscle preview.
- `assets-pipeline/` — Blender `5.3.0` Z-Anatomy canonical audit, adaptive Draco GLB exporter (`86` bilateral meshes, `21/21` leaf targets, `<= 250,000` triangles), GLB validator, and pipeline unit tests.
- `render.yaml` — Render Docker web service specification (`apexmuscle-api`, auto-deploy from `main`, `RUN_MIGRATIONS_ON_START=true`).
- `.github/workflows/ci.yml` — GitHub Actions CI running backend Pytest (SQLite & PostgreSQL 16 + Alembic migrations), Docker build check, and Android Gradle `testDebugUnitTest assembleDebug`.
- `docs/` — Cloud deployment guide (`docs/CLOUD_DEPLOYMENT.md`), asset licensing register, and Phase 0 verification report.

---

## Cloud Architecture (Production)

The Android app connects directly to the cloud backend over HTTPS — **no local server or laptop setup is required for normal usage**:

- **API Hosting**: **Render** (`https://apexmuscle-api.onrender.com`), built from `backend/Dockerfile` (`start.sh` automatically runs `alembic upgrade head` and idempotent reference seeding on startup).
- **Database**: **Neon PostgreSQL** configured via `DATABASE_URL` in Render environment variables (connection pooling + Alembic migrations `0001`–`0007`).
- **AI / LLM**: Server-side Gemini / fallback provider configured via backend environment variables (`AI_PROVIDER`, `AI_API_KEY`, `AI_MODEL`). No LLM secrets or DB credentials are stored in the Android app.

For full cloud environment and redeployment instructions, see [docs/CLOUD_DEPLOYMENT.md](docs/CLOUD_DEPLOYMENT.md).

---

## Environment Variables (`.env.example`)

Copy `.env.example` to `.env` only when running the backend locally for development/testing:

| Variable | Purpose | Default |
|---|---|---|
| `APP_ENV` | Runtime environment (`development` / `production`) | `development` |
| `DATABASE_URL` | Neon PostgreSQL (cloud) or local SQLite/PostgreSQL URI | `postgresql+psycopg://...` |
| `JWT_SECRET_KEY` | Signing secret for JWT access tokens (min 32 chars in prod) | dev placeholder |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | Short-lived access JWT lifetime | `15` |
| `REFRESH_TOKEN_EXPIRE_DAYS` | Rotating refresh token lifetime | `30` |
| `CORS_ORIGINS` | Comma-separated allowed origins | `""` in cloud |
| `AI_PROVIDER` / `AI_API_KEY` | Backend-only LLM configuration (`gemini`, `openai`, `openai_compatible`, `fallback`) | `fallback` |

---

## Running Tests & Local Development (Optional)

You do **not** need to run a local server to use the Android app. For local development or running automated tests:

```powershell
# Backend + custom exercise & 3D stimulus integration tests
cd C:\Users\SARANG\gymapp\backend
.\.venv\Scripts\python.exe -m pytest -v

# Optional local FastAPI preview (SQLite)
$env:DATABASE_URL = "sqlite:///./dev_preview.db"
.\.venv\Scripts\python.exe -m alembic upgrade head
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000

# Assets pipeline & GLB validation tests
cd C:\Users\SARANG\gymapp
.\backend\.venv\Scripts\python.exe assets-pipeline\scripts\inspect_glb.py assets-pipeline\output\human_muscles_draco.glb --require-draco
.\backend\.venv\Scripts\python.exe -m pytest assets-pipeline\tests\test_canonical_matcher_and_glb.py -v
```

---

## Exporting & Verifying 3D Anatomy Assets (Z-Anatomy -> Draco GLB)

```powershell
blender --background assets-pipeline\raw\z-anatomy\Z-Anatomy\Startup.blend --python assets-pipeline\blender\inspect_canonical_matches.py
blender --background assets-pipeline\raw\z-anatomy\Z-Anatomy\Startup.blend --python assets-pipeline\blender\export_muscles_glb.py -- assets-pipeline\output\human_muscles_draco.glb
.\backend\.venv\Scripts\python.exe assets-pipeline\scripts\inspect_glb.py assets-pipeline\output\human_muscles_draco.glb --require-draco
```

---

## Building & Installing the Android App (Cloud-Connected)

1. Open `android/` in **Android Studio** (AGP `8.7.2`, Java `17` bytecode target, `compileSdk 36`, `targetSdk 35`, `minSdk 26`), or build directly from terminal.
2. **Release builds** automatically point to `https://apexmuscle-api.onrender.com/` (HTTPS enforced).
3. **Debug builds against Cloud API** (`testDebugUnitTest` + `assembleDebug`):
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-23"
   cd C:\Users\SARANG\gymapp\android
   & "C:\Users\SARANG\.gradle\wrapper\dists\gradle-8.11.1-bin\bpt9gzteqjrbo1mjrsomdt32c\gradle-8.11.1\bin\gradle.bat" testDebugUnitTest assembleDebug "-PGYMAPP_DEBUG_API_URL=https://apexmuscle-api.onrender.com/" --offline --no-daemon
   ```
4. **Install directly onto a connected Android device**:
   ```powershell
   adb install -r "C:\Users\SARANG\gymapp\android\app\build\outputs\apk\debug\app-debug.apk"
   ```

---

## Asset Attributions
- **3D Human Anatomy**: *Z-Anatomy - The libre 3D atlas of anatomy - CC-BY-SA 4.0* (derived from *BodyParts3D - The Database Center for Life Science - CC-BY-SA 2.1 Japan*), strictly muscular belly meshes excluding visceral and non-commercial sub-assets.
- **Exercise Library & Demonstration Media**: `yuhonas/free-exercise-db` (Public Domain / Unlicense).
