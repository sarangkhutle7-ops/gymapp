"""FastAPI application entrypoint with cloud logging, security checks, and DB health probe."""

from __future__ import annotations

import logging
import time
import uuid
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from slowapi import _rate_limit_exceeded_handler
from slowapi.errors import RateLimitExceeded
from sqlalchemy import text
from sqlalchemy.orm import Session

from app.api.deps import limiter
from app.api.v1 import (
    advanced_intelligence,
    ai,
    auth,
    dashboard,
    exercises,
    muscle_intelligence,
    reports,
    splits,
    users,
    workouts,
)
from app.core.config import get_settings
from app.db.seed_runner import seed_all
from app.db.session import SessionLocal, get_db

logger = logging.getLogger("gymapp.api")


def _configure_logging(level_name: str) -> None:
    level = getattr(logging, level_name.strip().upper(), logging.INFO)
    root = logging.getLogger()
    if not root.handlers:
        logging.basicConfig(
            level=level,
            format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
        )
    else:
        root.setLevel(level)


@asynccontextmanager
async def lifespan(_: FastAPI):
    settings = get_settings()
    _configure_logging(settings.log_level)
    settings.validate_production_security()

    if settings.app_env != "test":
        try:
            with SessionLocal() as db:
                counts = seed_all(db)
                logger.info("Startup reference seed check complete: %s", counts)
        except Exception as exc:
            # Allow app startup prior to running migrations (e.g., CLI schema inspection)
            logger.warning("Startup seed skipped or deferred: %s", exc)
    yield


def create_app() -> FastAPI:
    settings = get_settings()
    _configure_logging(settings.log_level)
    settings.validate_production_security()

    app = FastAPI(
        title=settings.app_name,
        version="0.1.0",
        lifespan=lifespan,
        docs_url=None if settings.is_production else "/docs",
        redoc_url=None if settings.is_production else "/redoc",
    )
    app.state.limiter = limiter
    app.add_exception_handler(RateLimitExceeded, _rate_limit_exceeded_handler)

    origins = settings.cors_origin_list
    allow_creds = "*" not in origins
    app.add_middleware(
        CORSMiddleware,
        allow_origins=origins,
        allow_credentials=allow_creds,
        allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
        allow_headers=["Authorization", "Content-Type", "Idempotency-Key", "X-Request-ID"],
    )

    @app.middleware("http")
    async def request_context_logging(request: Request, call_next):
        req_id = request.headers.get("X-Request-ID") or str(uuid.uuid4())[:8]
        start = time.perf_counter()
        response = await call_next(request)
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        response.headers["X-Request-ID"] = req_id
        if request.url.path != "/health":
            logger.info(
                "req=%s %s %s status=%d duration_ms=%.1f",
                req_id,
                request.method,
                request.url.path,
                response.status_code,
                elapsed_ms,
            )
        return response

    @app.exception_handler(Exception)
    async def unhandled_exception_handler(request: Request, exc: Exception) -> JSONResponse:
        # Log full traceback server-side, never expose internal stack traces or secrets to clients
        logger.exception("Unhandled error on %s %s", request.method, request.url.path, exc_info=exc)
        return JSONResponse(
            status_code=500,
            content={"detail": "Internal server error"},
        )

    @app.get("/health", tags=["system"])
    def health(db: Session = Depends(get_db)):
        try:
            db.execute(text("SELECT 1"))
            return {"status": "ok", "environment": settings.app_env, "database": "ok"}
        except Exception as exc:
            logger.error("Health check DB probe failed: %s", exc)
            return JSONResponse(
                status_code=503,
                content={"status": "degraded", "environment": settings.app_env, "database": "unavailable"},
            )

    app.include_router(auth.router, prefix=settings.api_v1_prefix)
    app.include_router(users.router, prefix=settings.api_v1_prefix)
    app.include_router(dashboard.router, prefix=settings.api_v1_prefix)
    app.include_router(exercises.router, prefix=settings.api_v1_prefix)
    app.include_router(splits.router, prefix=settings.api_v1_prefix)
    app.include_router(workouts.router, prefix=settings.api_v1_prefix)
    app.include_router(muscle_intelligence.router, prefix=settings.api_v1_prefix)
    app.include_router(advanced_intelligence.router, prefix=settings.api_v1_prefix)
    app.include_router(ai.router, prefix=settings.api_v1_prefix)
    app.include_router(reports.router, prefix=settings.api_v1_prefix)

    return app


app = create_app()
