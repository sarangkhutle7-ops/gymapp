"""Muscle taxonomy and searchable exercise library routes."""

from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import func, or_, select
from sqlalchemy.orm import Session, selectinload

from app.db.session import get_db
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
)
from app.models.user import Equipment
from app.schemas.planning import (
    ExerciseDetailRead,
    ExerciseListResponse,
    ExerciseMediaRead,
    ExerciseMuscleTargetRead,
    ExerciseSummaryRead,
    MuscleDetailResponse,
    MuscleGroupRead,
)

router = APIRouter(tags=["exercises"])


def _to_exercise_summary(ex: Exercise) -> ExerciseSummaryRead:
    primary: list[str] = []
    secondary: list[str] = []
    for mapping in ex.muscle_mappings:
        grp_name = mapping.individual_muscle.muscle_group.name
        if mapping.role == "primary" and grp_name not in primary:
            primary.append(grp_name)
        elif mapping.role == "secondary" and grp_name not in secondary:
            secondary.append(grp_name)

    thumb = ex.media[0].url if ex.media else None
    return ExerciseSummaryRead(
        id=ex.id,
        slug=ex.slug,
        name=ex.name,
        category=ex.category,
        modality=ex.modality,
        difficulty=ex.difficulty,
        location_support=ex.location_support,
        equipment_slug=ex.equipment.slug if ex.equipment else None,
        equipment_name=ex.equipment.name if ex.equipment else None,
        primary_muscles=primary,
        secondary_muscles=secondary,
        thumbnail_url=thumb,
        suggested_sets=ex.suggested_sets,
        suggested_reps=ex.suggested_reps,
    )


def _exercise_load_options():
    return (
        selectinload(Exercise.equipment),
        selectinload(Exercise.media),
        selectinload(Exercise.muscle_mappings)
        .selectinload(ExerciseMuscleMapping.individual_muscle)
        .selectinload(IndividualMuscle.muscle_group),
    )


@router.get("/muscles", response_model=list[MuscleGroupRead])
def list_muscles(db: Session = Depends(get_db)) -> list[MuscleGroupRead]:
    """Return all 24 muscle groups/sub-muscles with their individual anatomical muscles."""
    groups = db.scalars(
        select(MuscleGroup)
        .options(selectinload(MuscleGroup.individual_muscles))
        .order_by(MuscleGroup.display_order)
    ).all()
    return [MuscleGroupRead.model_validate(g) for g in groups]


@router.get("/muscles/{muscle_id}", response_model=MuscleDetailResponse)
def get_muscle_detail(muscle_id: str, db: Session = Depends(get_db)) -> MuscleDetailResponse:
    """Return a muscle group (by UUID or slug) along with exercises targeting it."""
    group: MuscleGroup | None = None
    try:
        parsed = uuid.UUID(muscle_id)
        group = db.scalar(
            select(MuscleGroup)
            .where(MuscleGroup.id == parsed)
            .options(selectinload(MuscleGroup.individual_muscles))
        )
    except ValueError:
        group = db.scalar(
            select(MuscleGroup)
            .where(MuscleGroup.slug == muscle_id)
            .options(selectinload(MuscleGroup.individual_muscles))
        )

    if group is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Muscle group not found")

    child_ids = list(
        db.scalars(select(MuscleGroup.id).where(MuscleGroup.parent_group_id == group.id)).all()
    )
    target_group_ids = [group.id, *child_ids]

    ex_ids = list(
        db.scalars(
            select(ExerciseMuscleMapping.exercise_id)
            .join(IndividualMuscle, ExerciseMuscleMapping.individual_muscle_id == IndividualMuscle.id)
            .where(IndividualMuscle.muscle_group_id.in_(target_group_ids))
            .distinct()
        ).all()
    )

    exercises: list[Exercise] = []
    if ex_ids:
        exercises = list(
            db.scalars(
                select(Exercise)
                .where(Exercise.id.in_(ex_ids))
                .options(*_exercise_load_options())
                .order_by(Exercise.name)
            ).all()
        )

    return MuscleDetailResponse(
        muscle_group=MuscleGroupRead.model_validate(group),
        exercises=[_to_exercise_summary(e) for e in exercises],
    )


@router.get("/exercises", response_model=ExerciseListResponse)
def list_exercises(
    q: str | None = Query(default=None, max_length=100),
    muscle_group: str | None = Query(default=None),
    primary_muscle: str | None = Query(default=None),
    equipment: str | None = Query(default=None),
    difficulty: str | None = Query(default=None),
    location: str | None = Query(default=None),
    category: str | None = Query(default=None),
    limit: int = Query(default=50, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
) -> ExerciseListResponse:
    """Search and filter the exercise database across muscle, equipment, difficulty, location, and type."""
    stmt = select(Exercise).options(*_exercise_load_options())

    if q and q.strip():
        pattern = f"%{q.strip()}%"
        stmt = stmt.where(or_(Exercise.name.ilike(pattern), Exercise.description.ilike(pattern)))

    if difficulty:
        stmt = stmt.where(Exercise.difficulty == difficulty.strip().lower())

    if category:
        stmt = stmt.where(Exercise.category == category.strip().lower())

    if location in ("gym", "home"):
        stmt = stmt.where(Exercise.location_support.in_([location, "both"]))
    elif location == "both":
        stmt = stmt.where(Exercise.location_support == "both")

    if equipment:
        eq_slug = equipment.strip().lower()
        eq_row = db.scalar(select(Equipment).where(Equipment.slug == eq_slug))
        if eq_row is None:
            return ExerciseListResponse(items=[], total=0, limit=limit, offset=offset)
        stmt = stmt.where(Exercise.equipment_id == eq_row.id)

    for filter_slug, primary_only in ((muscle_group, False), (primary_muscle, True)):
        if not filter_slug:
            continue
        grp = db.scalar(select(MuscleGroup).where(MuscleGroup.slug == filter_slug.strip().lower()))
        if grp is None:
            return ExerciseListResponse(items=[], total=0, limit=limit, offset=offset)
        child_ids = list(
            db.scalars(select(MuscleGroup.id).where(MuscleGroup.parent_group_id == grp.id)).all()
        )
        group_ids = [grp.id, *child_ids]
        subq = (
            select(ExerciseMuscleMapping.exercise_id)
            .join(IndividualMuscle, ExerciseMuscleMapping.individual_muscle_id == IndividualMuscle.id)
            .where(IndividualMuscle.muscle_group_id.in_(group_ids))
        )
        if primary_only:
            subq = subq.where(ExerciseMuscleMapping.role == "primary")
        stmt = stmt.where(Exercise.id.in_(subq))

    total = db.scalar(select(func.count()).select_from(stmt.subquery())) or 0
    rows = db.scalars(stmt.order_by(Exercise.name).limit(limit).offset(offset)).all()
    return ExerciseListResponse(
        items=[_to_exercise_summary(r) for r in rows],
        total=int(total),
        limit=limit,
        offset=offset,
    )


@router.get("/exercises/{exercise_id}", response_model=ExerciseDetailRead)
def get_exercise_detail(exercise_id: str, db: Session = Depends(get_db)) -> ExerciseDetailRead:
    """Return full exercise instructions, safety notes, muscle weights, and verified media."""
    stmt = select(Exercise).options(*_exercise_load_options())
    try:
        parsed = uuid.UUID(exercise_id)
        ex = db.scalar(stmt.where(Exercise.id == parsed))
    except ValueError:
        ex = db.scalar(stmt.where(Exercise.slug == exercise_id))

    if ex is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found")

    # Deduplicate bilateral L/R rows into clean target summaries while preserving side detail if different
    targets = [
        ExerciseMuscleTargetRead(
            muscle_slug=m.individual_muscle.slug,
            anatomical_name=m.individual_muscle.anatomical_name,
            muscle_group_slug=m.individual_muscle.muscle_group.slug,
            muscle_group_name=m.individual_muscle.muscle_group.name,
            role=m.role,
            contribution_weight=m.contribution_weight,
        )
        for m in sorted(
            ex.muscle_mappings,
            key=lambda x: (0 if x.role == "primary" else (1 if x.role == "secondary" else 2), -x.contribution_weight),
        )
    ]

    return ExerciseDetailRead(
        id=ex.id,
        slug=ex.slug,
        name=ex.name,
        description=ex.description,
        category=ex.category,
        modality=ex.modality,
        difficulty=ex.difficulty,
        location_support=ex.location_support,
        equipment_slug=ex.equipment.slug if ex.equipment else None,
        equipment_name=ex.equipment.name if ex.equipment else None,
        starting_position=ex.starting_position,
        movement_technique=ex.movement_technique,
        breathing_instructions=ex.breathing_instructions,
        common_mistakes=ex.common_mistakes_json,
        safety_considerations=ex.safety_considerations,
        suggested_sets=ex.suggested_sets,
        suggested_reps=ex.suggested_reps,
        source_name=ex.source_name,
        license_spdx=ex.license_spdx,
        muscle_targets=targets,
        media=[ExerciseMediaRead.model_validate(m) for m in ex.media],
    )
