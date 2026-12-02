"""Idempotent seeding of curated exercise substitution pairs and biomechanical notes."""

from __future__ import annotations

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.advanced import ExerciseSubstitution
from app.models.planning import Exercise

# (original_slug, substitute_slug, similarity_score, biomechanical_diff_notes)
CURATED_SUBSTITUTIONS: list[tuple[str, str, float, str]] = [
    ("cable-crossover", "dumbbell-chest-fly", 0.92, "Free-weight arc peaks at bottom stretch with less resistance at top lockout compared to continuous cable tension."),
    ("cable-crossover", "pec-deck-fly", 0.94, "Guided machine path removes torso stabilization demand while keeping near-constant horizontal adduction tension."),
    ("barbell-bench-press", "incline-dumbbell-press", 0.88, "Dumbbells allow independent shoulder rotation and slightly higher clavicular chest + stabilizer recruitment."),
    ("barbell-bench-press", "push-up", 0.82, "Closed-chain bodyweight movement increases scapular upward rotation and core bracing demand; load scales via reps or elevation."),
    ("lat-pulldown", "pull-up", 0.93, "Closed-chain bodyweight vertical pull increases core bracing and grip demand while keeping lat/bicep mechanics similar."),
    ("lat-pulldown", "one-arm-dumbbell-row", 0.84, "Shifts from vertical pull to horizontal unilateral pull, adding rhomboid and anti-rotation trunk demand."),
    ("bent-over-barbell-row", "seated-cable-row", 0.90, "Removes isometric hamstring and lumbar hinge fatigue while maintaining horizontal back hypertrophy stimulus."),
    ("bent-over-barbell-row", "one-arm-dumbbell-row", 0.91, "Bench-supported unilateral pull reduces lower-back fatigue and lets you track left/right volume separately."),
    ("barbell-back-squat", "leg-press", 0.87, "Eliminates spinal axial loading and trunk stabilization while keeping high knee-extensor and glute force output."),
    ("barbell-back-squat", "goblet-squat", 0.86, "Anteriorly loaded torso-upright squat suitable for home or beginner setups with lower absolute spinal load."),
    ("romanian-deadlift", "lying-leg-curl", 0.78, "Isolates knee flexion without hip-hinge spinal loading; less glute and erector spinae involvement."),
    ("face-pull", "band-pull-apart", 0.90, "Ascending elastic resistance at peak retraction; easy home substitute without cable stack."),
    ("face-pull", "reverse-dumbbell-fly", 0.86, "Gravity-loaded horizontal abduction with less external rotation than a rope face pull."),
    ("triceps-rope-pushdown", "ez-bar-skullcrusher", 0.88, "Shifts from shoulder-neutral pushdown to shoulder-flexed stretch, emphasizing the triceps long head more."),
    ("barbell-bicep-curl", "dumbbell-bicep-curl", 0.94, "Allows supination throughout the curl and independent left/right tracking."),
]


def seed_phase6_substitutions(db: Session) -> int:
    ex_by_slug = {e.slug: e for e in db.scalars(select(Exercise)).all()}
    existing_pairs = set(
        db.execute(
            select(ExerciseSubstitution.exercise_id, ExerciseSubstitution.substitute_exercise_id)
        ).all()
    )
    added = 0
    for orig_slug, sub_slug, score, notes in CURATED_SUBSTITUTIONS:
        orig = ex_by_slug.get(orig_slug)
        sub = ex_by_slug.get(sub_slug)
        if orig is None or sub is None:
            continue
        if (orig.id, sub.id) not in existing_pairs:
            db.add(
                ExerciseSubstitution(
                    exercise_id=orig.id,
                    substitute_exercise_id=sub.id,
                    similarity_score=score,
                    biomechanical_diff_notes=notes,
                )
            )
            existing_pairs.add((orig.id, sub.id))
            added += 1
    if added:
        db.commit()
    return added
