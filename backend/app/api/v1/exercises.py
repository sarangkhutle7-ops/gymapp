"""Muscle taxonomy and searchable exercise library routes."""

from __future__ import annotations

import re
import uuid

from fastapi import APIRouter, Depends, HTTPException, Query, Response, status
from sqlalchemy import func, or_, select
from sqlalchemy.orm import Session, selectinload

from app.api.deps import get_current_user, get_optional_current_user
from app.db.session import get_db
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
)
from app.models.user import Equipment, User
from app.models.workout import SessionExercise
from app.schemas.planning import (
    CustomExerciseCreate,
    ExerciseDetailRead,
    ExerciseListResponse,
    ExerciseMediaRead,
    ExerciseMuscleTargetRead,
    ExerciseSummaryRead,
    MuscleDetailResponse,
    MuscleGroupRead,
)

router = APIRouter(tags=["exercises"])


def _visibility_filter(current_user: User | None):
    if current_user is None:
        return Exercise.created_by_user_id.is_(None)
    return or_(
        Exercise.created_by_user_id.is_(None),
        Exercise.created_by_user_id == current_user.id,
    )


def _slugify_name(name: str) -> str:
    cleaned = re.sub(r"[^a-z0-9]+", "-", name.strip().lower()).strip("-")
    return cleaned[:48] or "custom-exercise"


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
        is_custom=ex.is_custom,
    )


def _to_exercise_detail(ex: Exercise) -> ExerciseDetailRead:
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
        is_custom=ex.is_custom,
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
def get_muscle_detail(
    muscle_id: str,
    db: Session = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
) -> MuscleDetailResponse:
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
                .where(Exercise.id.in_(ex_ids), _visibility_filter(current_user))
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
    custom_only: bool = Query(default=False),
    limit: int = Query(default=50, ge=1, le=1000),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
) -> ExerciseListResponse:
    """Search and filter the exercise database across muscle, equipment, difficulty, location, and type."""
    stmt = (
        select(Exercise)
        .where(_visibility_filter(current_user))
        .options(*_exercise_load_options())
    )

    if custom_only:
        if current_user is None:
            return ExerciseListResponse(items=[], total=0, limit=limit, offset=offset)
        stmt = stmt.where(Exercise.is_custom.is_(True), Exercise.created_by_user_id == current_user.id)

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


@router.post("/exercises", response_model=ExerciseDetailRead, status_code=status.HTTP_201_CREATED)
def create_custom_exercise(
    payload: CustomExerciseCreate,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
) -> ExerciseDetailRead:
    """Create a user-owned custom exercise with anatomical muscle mappings for 3D stimulus tracking."""
    clean_name = " ".join(payload.name.split())
    if len(clean_name) < 2:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="Exercise name must contain at least 2 non-whitespace characters",
        )

    equipment_id: uuid.UUID | None = None
    if payload.equipment_slug and payload.equipment_slug.strip().lower() not in ("none", "bodyweight", ""):
        eq_slug = payload.equipment_slug.strip().lower()
        eq_row = db.scalar(select(Equipment).where(Equipment.slug == eq_slug))
        if eq_row is None:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"Unknown equipment slug: {payload.equipment_slug}",
            )
        equipment_id = eq_row.id

    all_groups = list(
        db.scalars(
            select(MuscleGroup).options(
                selectinload(MuscleGroup.individual_muscles),
                selectinload(MuscleGroup.sub_groups).selectinload(MuscleGroup.individual_muscles),
            )
        ).all()
    )
    groups_by_slug = {g.slug: g for g in all_groups}

    def _expand_muscles(slugs: list[str]) -> list[IndividualMuscle]:
        resolved: list[IndividualMuscle] = []
        seen_ids: set[uuid.UUID] = set()
        for raw in slugs:
            slug = raw.strip().lower()
            grp = groups_by_slug.get(slug)
            if grp is None:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail=f"Unknown muscle group: {raw}",
                )
            leaf_groups = grp.sub_groups if grp.sub_groups else [grp]
            for leaf in leaf_groups:
                for im in leaf.individual_muscles:
                    if im.id not in seen_ids:
                        seen_ids.add(im.id)
                        resolved.append(im)
        return resolved

    primary_muscles = _expand_muscles(payload.primary_muscle_slugs)
    if not primary_muscles:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Select at least one valid primary muscle group.",
        )
    secondary_muscles = _expand_muscles(payload.secondary_muscle_slugs)

    primary_names = ", ".join(dict.fromkeys(im.muscle_group.name for im in primary_muscles if im.muscle_group))
    desc = payload.description.strip() or (
        f"Custom exercise targeting {primary_names}." if primary_names else f"Custom exercise: {clean_name}."
    )
    start_pos = (
        payload.starting_position.strip()
        if payload.starting_position and payload.starting_position.strip()
        else f"Set up in a stable, controlled posture with target tension on {primary_names or 'the working muscles'}."
    )
    technique = (
        payload.movement_technique.strip()
        if payload.movement_technique and payload.movement_technique.strip()
        else "Move through a controlled full range of motion, pause briefly at peak contraction, and lower under control."
    )
    breathing = (
        payload.breathing_instructions.strip()
        if payload.breathing_instructions and payload.breathing_instructions.strip()
        else "Inhale during the lowering phase and exhale steadily during exertion."
    )
    safety = (
        payload.safety_considerations.strip()
        if payload.safety_considerations and payload.safety_considerations.strip()
        else "Use a load that preserves clean form and stop if joint pain occurs."
    )

    unique_slug = f"custom-{current_user.id.hex[:6]}-{_slugify_name(clean_name)}-{uuid.uuid4().hex[:6]}"
    ex = Exercise(
        created_by_user_id=current_user.id,
        is_custom=True,
        slug=unique_slug[:118],
        name=clean_name,
        description=desc,
        category=payload.category,
        modality=payload.modality,
        difficulty=payload.difficulty,
        location_support=payload.location_support,
        equipment_id=equipment_id,
        starting_position=start_pos,
        movement_technique=technique,
        breathing_instructions=breathing,
        common_mistakes_json=[m.strip() for m in payload.common_mistakes if m.strip()],
        safety_considerations=safety,
        suggested_sets=payload.suggested_sets.strip(),
        suggested_reps=payload.suggested_reps.strip(),
        source_name="Custom Exercise",
        license_spdx="USER-CUSTOM",
    )
    db.add(ex)
    db.flush()

    assigned_ids: set[uuid.UUID] = set()
    for im in primary_muscles:
        assigned_ids.add(im.id)
        db.add(
            ExerciseMuscleMapping(
                exercise_id=ex.id,
                individual_muscle_id=im.id,
                role="primary",
                contribution_weight=1.0,
            )
        )
    for im in secondary_muscles:
        if im.id in assigned_ids:
            continue
        assigned_ids.add(im.id)
        db.add(
            ExerciseMuscleMapping(
                exercise_id=ex.id,
                individual_muscle_id=im.id,
                role="secondary",
                contribution_weight=0.5,
            )
        )

    db.commit()
    created = db.scalar(
        select(Exercise).where(Exercise.id == ex.id).options(*_exercise_load_options())
    )
    assert created is not None
    return _to_exercise_detail(created)


@router.get("/exercises/{exercise_id}", response_model=ExerciseDetailRead)
def get_exercise_detail(
    exercise_id: str,
    db: Session = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
) -> ExerciseDetailRead:
    """Return full exercise instructions, safety notes, muscle weights, and verified media."""
    stmt = (
        select(Exercise)
        .where(_visibility_filter(current_user))
        .options(*_exercise_load_options())
    )
    try:
        parsed = uuid.UUID(exercise_id)
        ex = db.scalar(stmt.where(Exercise.id == parsed))
    except ValueError:
        ex = db.scalar(stmt.where(Exercise.slug == exercise_id))

    if ex is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found")

    return _to_exercise_detail(ex)


@router.delete("/exercises/{exercise_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_custom_exercise(
    exercise_id: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
) -> Response:
    """Delete a user-created custom exercise if it is not referenced by logged sessions."""
    try:
        parsed = uuid.UUID(exercise_id)
        ex = db.scalar(select(Exercise).where(Exercise.id == parsed))
    except ValueError:
        ex = db.scalar(select(Exercise).where(Exercise.slug == exercise_id))

    if ex is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found")
    if not ex.is_custom or ex.created_by_user_id != current_user.id:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Only custom exercises you created can be deleted.",
        )

    used_count = db.scalar(
        select(func.count(SessionExercise.id)).where(SessionExercise.exercise_id == ex.id)
    ) or 0
    if used_count > 0:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Cannot delete custom exercise already used in logged workouts.",
        )

    db.delete(ex)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)
