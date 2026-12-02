"""Application settings loaded from environment variables."""

from __future__ import annotations

from functools import lru_cache
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict

_INSECURE_JWT_DEFAULTS = {
    "dev-only-insecure-secret-change-in-production-32chars",
    "replace-with-a-long-random-secret-key-at-least-32-chars",
    "changeme",
    "secret",
}


def normalize_database_url(raw_url: str) -> tuple[str, bool]:
    """Normalize cloud PostgreSQL URIs for SQLAlchemy+psycopg3 and detect PgBouncer poolers.

    Returns (normalized_url, detected_pgbouncer).
    """
    url = raw_url.strip()
    if url.startswith("postgres://"):
        url = "postgresql+psycopg://" + url[len("postgres://") :]
    elif url.startswith("postgresql://"):
        url = "postgresql+psycopg://" + url[len("postgresql://") :]

    if url.startswith("sqlite"):
        return url, False

    parsed = urlsplit(url)
    query_pairs = parse_qsl(parsed.query, keep_blank_values=True)
    detected_pgbouncer = parsed.port == 6543 or ("-pooler." in (parsed.hostname or "").lower())

    filtered_pairs: list[tuple[str, str]] = []
    for k, v in query_pairs:
        if k.lower() == "pgbouncer":
            if v.lower() in ("1", "true", "yes"):
                detected_pgbouncer = True
            continue  # psycopg3 rejects unsupported libpq param "pgbouncer"
        filtered_pairs.append((k, v))

    # Require TLS for non-local Postgres hosts when sslmode is not explicitly provided
    host_lower = (parsed.hostname or "").lower()
    has_sslmode = any(k.lower() == "sslmode" for k, _ in filtered_pairs)
    is_local_host = host_lower in ("", "localhost", "127.0.0.1", "postgres", "db")
    if url.startswith("postgresql+psycopg://") and not has_sslmode and not is_local_host:
        filtered_pairs.append(("sslmode", "require"))

    rebuilt = urlunsplit(
        (parsed.scheme, parsed.netloc, parsed.path, urlencode(filtered_pairs), parsed.fragment)
    )
    return rebuilt, detected_pgbouncer


class Settings(BaseSettings):
    """Typed backend configuration."""

    model_config = SettingsConfigDict(
        env_file=(".env", "../.env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_env: str = "development"
    app_name: str = "ApexMuscle Intelligence API"
    api_v1_prefix: str = "/api/v1"
    log_level: str = "INFO"

    database_url: str = Field(
        default="postgresql+psycopg://gymapp:gymapp_dev_password@localhost:5432/gymapp"
    )
    db_pool_size: int = 5
    db_max_overflow: int = 10
    db_pool_recycle_sec: int = 300
    db_use_pgbouncer: bool = False

    jwt_secret_key: str = Field(
        default="dev-only-insecure-secret-change-in-production-32chars"
    )
    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 15
    refresh_token_expire_days: int = 30

    cors_origins: str = "http://localhost:3000,http://10.0.2.2:8000"

    ai_provider: str = "fallback"
    ai_api_key: str = ""
    ai_model: str = ""
    ai_base_url: str = ""
    ai_timeout_seconds: float = 25.0

    @property
    def is_production(self) -> bool:
        return self.app_env.strip().lower() == "production"

    @property
    def normalized_database_url(self) -> str:
        normalized, _ = normalize_database_url(self.database_url)
        return normalized

    @property
    def uses_pgbouncer(self) -> bool:
        _, detected = normalize_database_url(self.database_url)
        return self.db_use_pgbouncer or detected

    @property
    def cors_origin_list(self) -> list[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]

    def validate_production_security(self) -> None:
        """Fail fast if unsafe defaults are left active in production."""
        if not self.is_production:
            return
        secret = self.jwt_secret_key.strip()
        if secret in _INSECURE_JWT_DEFAULTS or len(secret) < 32:
            raise RuntimeError(
                "Unsafe JWT_SECRET_KEY for APP_ENV=production. Provide a random secret of at least 32 characters."
            )
        db_uri = self.normalized_database_url.lower()
        if db_uri.startswith("sqlite") or "@localhost" in db_uri or "@127.0.0.1" in db_uri:
            raise RuntimeError(
                "Unsafe DATABASE_URL for APP_ENV=production. Configure a persistent cloud PostgreSQL database."
            )


@lru_cache
def get_settings() -> Settings:
    return Settings()
