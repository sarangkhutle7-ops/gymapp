"""Safe idempotent database migration and reference-data seeding runner for cloud PostgreSQL."""

from __future__ import annotations

import logging
import sys
from pathlib import Path

from alembic import command
from alembic.config import Config
from sqlalchemy import text

BACKEND_DIR = Path(__file__).resolve().parents[1]
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

from app.core.config import get_settings  # noqa: E402
from app.db.seed_runner import seed_all  # noqa: E402
from app.db.session import SessionLocal, engine  # noqa: E402

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [migrate] %(message)s")
logger = logging.getLogger("gymapp.migrate")


def main() -> int:
    settings = get_settings()
    db_url = settings.normalized_database_url
    redacted_host = db_url.split("@")[-1] if "@" in db_url else db_url
    logger.info("Verifying connectivity to %s (pgbouncer=%s)", redacted_host, settings.uses_pgbouncer)

    with engine.connect() as conn:
        conn.execute(text("SELECT 1"))

    alembic_cfg = Config(str(BACKEND_DIR / "alembic.ini"))
    alembic_cfg.set_main_option("script_location", str(BACKEND_DIR / "alembic"))
    alembic_cfg.set_main_option("sqlalchemy.url", db_url.replace("%", "%%"))

    logger.info("Applying Alembic migrations up to head...")
    command.upgrade(alembic_cfg, "head")

    with SessionLocal() as db:
        counts = seed_all(db)
        logger.info("Idempotent seed summary: %s", counts)

    logger.info("Cloud database migration and seeding completed cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
