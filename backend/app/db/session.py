"""SQLAlchemy declarative base and session dependency with cloud PostgreSQL pooling."""

from __future__ import annotations

from collections.abc import Generator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from app.core.config import get_settings


class Base(DeclarativeBase):
    pass


def _build_engine():
    settings = get_settings()
    db_url = settings.normalized_database_url

    if db_url.startswith("sqlite"):
        return create_engine(
            db_url,
            pool_pre_ping=True,
            connect_args={"check_same_thread": False},
        )

    connect_args: dict = {"connect_timeout": 10}
    if settings.uses_pgbouncer:
        # PgBouncer transaction pooling (Supabase port 6543 / Neon pooler) disables server prepared stmts
        connect_args["prepare_threshold"] = None

    return create_engine(
        db_url,
        pool_pre_ping=True,
        pool_size=max(1, settings.db_pool_size),
        max_overflow=max(0, settings.db_max_overflow),
        pool_recycle=max(60, settings.db_pool_recycle_sec),
        connect_args=connect_args,
    )


engine = _build_engine()
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False, expire_on_commit=False)


def get_db() -> Generator[Session, None, None]:
    """Yield a database session per request."""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
