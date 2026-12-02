"""Seed default versioned stimulus & recovery configuration."""

from __future__ import annotations

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.engines.recovery_engine import DEFAULT_RECOVERY_CONFIG
from app.engines.stimulus_engine import DEFAULT_STIMULUS_CONFIG
from app.models.intelligence import RecoveryModelVersion


def seed_recovery_model_version(db: Session) -> int:
    """Ensure active recovery_model_versions v1.0.0 exists idempotently."""
    existing = db.scalar(
        select(RecoveryModelVersion).where(RecoveryModelVersion.version_tag == "v1.0.0")
    )
    if existing is not None:
        return 0

    db.add(
        RecoveryModelVersion(
            version_tag="v1.0.0",
            is_active=True,
            stimulus_config_json=DEFAULT_STIMULUS_CONFIG,
            recovery_config_json=DEFAULT_RECOVERY_CONFIG,
            notes="Initial configurable stimulus & recovery estimation model.",
        )
    )
    db.commit()
    return 1
