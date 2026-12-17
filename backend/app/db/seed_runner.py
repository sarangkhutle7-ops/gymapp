"""Idempotent reference data seeding across phases."""

from __future__ import annotations

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db.seed_phase2 import seed_phase2_catalog
from app.db.seed_phase4 import seed_recovery_model_version
from app.db.seed_phase6 import seed_phase6_substitutions
from app.models.user import Equipment

DEFAULT_EQUIPMENT: list[tuple[str, str, str, str]] = [
    ("bodyweight", "Bodyweight Only", "bodyweight", "both"),
    ("barbell", "Barbell", "free_weights", "gym"),
    ("ez_curl_bar", "EZ Curl Bar", "free_weights", "both"),
    ("dumbbell", "Dumbbells", "free_weights", "both"),
    ("kettlebell", "Kettlebells", "free_weights", "both"),
    ("bench", "Flat / Adjustable Bench", "benches", "both"),
    ("squat_rack", "Squat / Power Rack", "racks", "gym"),
    ("pull_up_bar", "Pull-Up Bar", "bodyweight", "both"),
    ("dip_station", "Dip Bars / Parallel Bars", "bodyweight", "both"),
    ("cable_machine", "Cable Machine", "machines", "gym"),
    ("lat_pulldown", "Lat Pulldown Station", "machines", "gym"),
    ("leg_press", "Leg Press Machine", "machines", "gym"),
    ("leg_curl_ext", "Leg Extension / Curl Machine", "machines", "gym"),
    ("smith_machine", "Smith Machine", "machines", "gym"),
    ("pec_deck", "Pec Deck / Fly Machine", "machines", "gym"),
    ("machine", "Weight Machine", "machines", "gym"),
    ("resistance_bands", "Resistance Bands", "accessories", "home"),
    ("suspension_trainer", "Suspension Trainer (TRX)", "accessories", "home"),
    ("medicine_ball", "Medicine Ball", "accessories", "both"),
    ("exercise_ball", "Exercise Ball", "accessories", "both"),
    ("foam_roller", "Foam Roller", "accessories", "both"),
]


def seed_equipment(db: Session) -> int:
    """Insert missing default equipment rows idempotently."""
    existing_slugs = set(db.scalars(select(Equipment.slug)).all())
    added = 0
    for slug, name, category, location_type in DEFAULT_EQUIPMENT:
        if slug not in existing_slugs:
            db.add(
                Equipment(
                    slug=slug,
                    name=name,
                    category=category,
                    location_type=location_type,
                )
            )
            added += 1
    if added:
        db.commit()
    return added


def seed_all(db: Session) -> dict[str, int]:
    """Run all idempotent reference seeds in dependency order."""
    eq_added = seed_equipment(db)
    p2_counts = seed_phase2_catalog(db)
    p4_added = seed_recovery_model_version(db)
    p6_added = seed_phase6_substitutions(db)
    return {"equipment": eq_added, "model_versions": p4_added, "substitutions": p6_added, **p2_counts}
