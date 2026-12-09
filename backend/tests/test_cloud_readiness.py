"""Cloud readiness tests: DB URL normalization, prod security guard, Gemini/OpenAI mocks, and health checks."""

from __future__ import annotations

import json

from pathlib import Path

import pytest
from alembic.config import Config
from alembic.script import ScriptDirectory
from starlette.requests import Request

from app.api.deps import get_client_ip
from app.core.config import Settings, get_settings, normalize_database_url


def test_normalize_database_url_cloud_and_pgbouncer() -> None:
    neon_url, neon_pooler = normalize_database_url(
        "postgres://user:pass@ep-cool-pooler.us-east-2.aws.neon.tech/neondb"
    )
    assert neon_url.startswith("postgresql+psycopg://user:pass@ep-cool-pooler.us-east-2.aws.neon.tech/neondb")
    assert "sslmode=require" in neon_url
    assert neon_pooler is True

    supa_url, supa_pooler = normalize_database_url(
        "postgresql://postgres.proj:pw@aws-0-ap-south-1.pooler.supabase.com:6543/postgres?pgbouncer=true"
    )
    assert supa_url.startswith("postgresql+psycopg://")
    assert "pgbouncer=" not in supa_url
    assert "sslmode=require" in supa_url
    assert supa_pooler is True

    local_pg, local_pooler = normalize_database_url(
        "postgresql://gymapp:pw@localhost:5432/gymapp"
    )
    assert local_pg == "postgresql+psycopg://gymapp:pw@localhost:5432/gymapp"
    assert local_pooler is False

    sq_url, sq_pooler = normalize_database_url("sqlite:///./dev_preview.db")
    assert sq_url == "sqlite:///./dev_preview.db"
    assert sq_pooler is False


def test_production_security_validation_rejects_insecure_defaults() -> None:
    bad_jwt = Settings(
        app_env="production",
        database_url="postgresql+psycopg://u:p@db.example.com:5432/app",
        jwt_secret_key="too-short",
    )
    with pytest.raises(RuntimeError, match="JWT_SECRET_KEY"):
        bad_jwt.validate_production_security()

    bad_db = Settings(
        app_env="production",
        database_url="sqlite:///./local.db",
        jwt_secret_key="x" * 40,
    )
    with pytest.raises(RuntimeError, match="DATABASE_URL"):
        bad_db.validate_production_security()

    valid = Settings(
        app_env="production",
        database_url="postgresql://u:p@ep-test.aws.neon.tech/neondb?sslmode=require",
        jwt_secret_key="a-very-strong-random-production-secret-key-64-chars-long-ok",
    )
    valid.validate_production_security()


def test_proxy_forwarded_for_ip_extraction() -> None:
    scope = {
        "type": "http",
        "method": "GET",
        "path": "/health",
        "headers": [(b"x-forwarded-for", b"203.0.113.42, 10.0.0.5")],
        "client": ("10.0.0.5", 12345),
    }
    req = Request(scope)
    assert get_client_ip(req) == "203.0.113.42"


def test_health_endpoint_reports_database_ok_and_503_on_failure(client) -> None:
    ok_res = client.get("/health")
    assert ok_res.status_code == 200
    assert ok_res.json()["database"] == "ok"

    from app.db.session import get_db

    class BrokenDb:
        def execute(self, *_args, **_kwargs):
            raise RuntimeError("db offline")

    def broken_override():
        yield BrokenDb()

    prev = client.app.dependency_overrides.get(get_db)
    client.app.dependency_overrides[get_db] = broken_override
    try:
        fail_res = client.get("/health")
        assert fail_res.status_code == 503
        assert fail_res.json()["database"] == "unavailable"
    finally:
        if prev is not None:
            client.app.dependency_overrides[get_db] = prev


def test_gemini_mocked_fenced_json_response_and_header_auth(client, monkeypatch) -> None:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": "Cloud Tester", "email": "cloud_gemini@example.com", "password": "Password123!"},
    )
    assert reg.status_code == 201
    headers = {"Authorization": f"Bearer {reg.json()['access_token']}"}

    monkeypatch.setenv("AI_PROVIDER", "gemini")
    monkeypatch.setenv("AI_API_KEY", "test-gemini-secret-key")
    monkeypatch.setenv("AI_MODEL", "gemini-2.0-flash")
    get_settings.cache_clear()

    async def fake_gemini(api_key: str, model: str, system_prompt: str, user_prompt: str, json_mode: bool, timeout_seconds: float = 25.0) -> str:
        assert api_key == "test-gemini-secret-key"
        assert model == "gemini-2.0-flash"
        payload = {
            "reply": "Start with bodyweight squats and push-ups since no workouts are logged yet.",
            "referenced_session_ids": ["00000000-0000-0000-0000-000000000000"],
            "citations": ["ACSM Position Stand (2009)"],
        }
        return f"```json\n{json.dumps(payload)}\n```"

    monkeypatch.setattr("app.services.ai_provider._call_gemini", fake_gemini)

    res = client.post("/api/v1/ai/chat", headers=headers, json={"message": "What should I train today?"})
    assert res.status_code == 200
    msg = res.json()["assistant_message"]
    assert msg["provider_used"] == "gemini"
    assert "Start with bodyweight squats" in msg["content"]
    # Fabricated session ID stripped by grounding validator
    assert msg["referenced_session_ids"] == []

    monkeypatch.delenv("AI_PROVIDER", raising=False)
    monkeypatch.delenv("AI_API_KEY", raising=False)
    monkeypatch.delenv("AI_MODEL", raising=False)
    get_settings.cache_clear()


def test_alembic_revision_ids_fit_postgres_varchar32() -> None:
    backend_dir = Path(__file__).resolve().parents[1]
    cfg = Config(str(backend_dir / "alembic.ini"))
    cfg.set_main_option("script_location", str(backend_dir / "alembic"))
    script = ScriptDirectory.from_config(cfg)
    revs = list(script.walk_revisions())
    assert len(revs) >= 6
    for rev in revs:
        assert len(rev.revision) <= 32, f"Alembic revision '{rev.revision}' exceeds PostgreSQL VARCHAR(32)"

