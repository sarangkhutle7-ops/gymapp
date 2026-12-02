"""Pytest fixtures configuring an isolated database and Alembic migration run."""

from __future__ import annotations

import os
from collections.abc import Generator
from pathlib import Path

import pytest
from alembic import command
from alembic.config import Config
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import Session, sessionmaker

from app.api.deps import limiter
from app.core.config import get_settings
from app.db.seed_runner import seed_all
from app.db.session import get_db
from app.main import create_app


@pytest.fixture(scope="session")
def test_db_url(tmp_path_factory: pytest.TempPathFactory) -> str:
    env_url = os.getenv("TEST_DATABASE_URL")
    if env_url:
        return env_url
    db_file = tmp_path_factory.mktemp("db") / "test_phase1.db"
    return f"sqlite:///{db_file.as_posix()}"


@pytest.fixture(scope="session")
def migrated_engine(test_db_url: str):
    os.environ["APP_ENV"] = "test"
    os.environ["DATABASE_URL"] = test_db_url
    get_settings.cache_clear()
    backend_dir = Path(__file__).resolve().parents[1]
    alembic_cfg = Config(str(backend_dir / "alembic.ini"))
    alembic_cfg.set_main_option("script_location", str(backend_dir / "alembic"))
    alembic_cfg.set_main_option("sqlalchemy.url", test_db_url)
    command.upgrade(alembic_cfg, "head")

    connect_args = {"check_same_thread": False} if test_db_url.startswith("sqlite") else {}
    engine = create_engine(test_db_url, connect_args=connect_args)
    SessionMaker = sessionmaker(bind=engine, autoflush=False, autocommit=False, expire_on_commit=False)
    with SessionMaker() as db:
        seed_all(db)
    yield engine
    engine.dispose()


@pytest.fixture()
def db_session(migrated_engine) -> Generator[Session, None, None]:
    SessionMaker = sessionmaker(
        bind=migrated_engine, autoflush=False, autocommit=False, expire_on_commit=False
    )
    session = SessionMaker()
    try:
        yield session
    finally:
        session.close()


@pytest.fixture()
def client(migrated_engine) -> Generator[TestClient, None, None]:
    SessionMaker = sessionmaker(
        bind=migrated_engine, autoflush=False, autocommit=False, expire_on_commit=False
    )
    limiter.enabled = False
    app = create_app()

    def override_get_db() -> Generator[Session, None, None]:
        db = SessionMaker()
        try:
            yield db
        finally:
            db.close()

    app.dependency_overrides[get_db] = override_get_db
    with TestClient(app) as test_client:
        yield test_client
