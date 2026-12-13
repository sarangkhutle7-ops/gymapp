"""Workout split planning, custom builder, overlap validation, and active plan routes."""

from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import or_, select
from sqlalchemy.orm import Session, selectinload

from app.api.deps import get_current_user
from app.db.session import get_db
from app.engines.split_validator import SplitDayInput, validate_workout_split
from app.models.planning import (
    Exercise,
    MuscleGroup,
    ScheduledExercise,
    ScheduledMuscle,
    UserCustomSplit,
    WorkoutDay,
    WorkoutSplit,
)
from app.models.user import User
from app.schemas.planning import (
    CurrentWorkoutPlanResponse,
    ScheduledExerciseRead,
    SplitValidationRead,
    SplitWarningRead,
    WorkoutDayInput,
    WorkoutDayRead,
    WorkoutSplitCreate,
    WorkoutSplitRead,
    WorkoutSplitUpdate,
)

router = APIRouter(tags=["splits"])


def _split_load_options():
    return (
        selectinload(WorkoutSplit.days)
        .selectinload(WorkoutDay.scheduled_muscles)
        .selectinload(ScheduledMuscle.muscle_group),
        selectinload(WorkoutSplit.days)
        .selectinload(WorkoutDay.scheduled_exercises)
        .selectinload(ScheduledExercise.exercise),
    )


def _hydrate_split(db: Session, split_id: uuid.UUID) -> WorkoutSplit:
    split = db.scalar(
        select(WorkoutSplit).where(WorkoutSplit.id == split_id).options(*_split_load_options())
    )
    assert split is not None
    return split


def _to_split_read(split: WorkoutSplit) -> WorkoutSplitRead:
    ordered_days = sorted(split.days, key=lambda d: d.day_order)
    validator_inputs: list[SplitDayInput] = []
    day_reads: list[WorkoutDayRead] = []

    for day in ordered_days:
        muscle_slugs = [sm.muscle_group.slug for sm in day.scheduled_muscles]
        muscle_names = [sm.muscle_group.name for sm in day.scheduled_muscles]
        validator_inputs.append(
            SplitDayInput(
                day_order=day.day_order,
                name=day.name,
                is_rest_day=day.is_rest_day,
                muscle_slugs=muscle_slugs,
            )
        )
        day_reads.append(
            WorkoutDayRead(
                id=day.id,
                day_order=day.day_order,
                name=day.name,
                is_rest_day=day.is_rest_day,
                muscle_group_slugs=muscle_slugs,
                muscle_group_names=muscle_names,
                exercises=[
                    ScheduledExerciseRead(
                        id=se.id,
                        exercise_id=se.exercise_id,
                        exercise_slug=se.exercise.slug,
                        exercise_name=se.exercise.name,
                        order_index=se.order_index,
                        target_sets=se.target_sets,
                        target_reps=se.target_reps,
                    )
                    for se in sorted(day.scheduled_exercises, key=lambda e: e.order_index)
                ],
            )
        )

    validation = validate_workout_split(validator_inputs)
    return WorkoutSplitRead(
        id=split.id,
        user_id=split.user_id,
        name=split.name,
        split_type=split.split_type,
        days_per_week=split.days_per_week,
        description=split.description,
        is_template=split.is_template,
        is_active=split.is_active,
        created_at=split.created_at,
        updated_at=split.updated_at,
        days=day_reads,
        validation=SplitValidationRead(
            has_warnings=validation.has_warnings,
            warnings=[
                SplitWarningRead(
                    code=w.code,
                    severity=w.severity,
                    message=w.message,
                    affected_days=w.affected_days,
                    muscle_slugs=w.muscle_slugs,
                )
                for w in validation.warnings
            ],
            weekly_muscle_frequency=validation.weekly_muscle_frequency,
        ),
    )


def _populate_split_days(db: Session, split: WorkoutSplit, days_input: list[WorkoutDayInput]) -> None:
    all_slugs = {s for d in days_input for s in d.muscle_group_slugs}
    mg_map = (
        {mg.slug: mg for mg in db.scalars(select(MuscleGroup).where(MuscleGroup.slug.in_(all_slugs))).all()}
        if all_slugs
        else {}
    )
    missing_muscles = sorted(all_slugs - set(mg_map.keys()))
    if missing_muscles:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Unknown muscle group slugs: {', '.join(missing_muscles)}",
        )

    all_ex_ids = {ex.exercise_id for d in days_input for ex in d.exercises}
    ex_map = (
        {
            ex.id: ex
            for ex in db.scalars(
                select(Exercise).where(
                    Exercise.id.in_(all_ex_ids),
                    or_(Exercise.created_by_user_id.is_(None), Exercise.created_by_user_id == split.user_id),
                )
            ).all()
        }
        if all_ex_ids
        else {}
    )
    missing_ex = [str(eid) for eid in all_ex_ids if eid not in ex_map]
    if missing_ex:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Unknown exercise IDs: {', '.join(missing_ex)}",
        )

    for day_in in sorted(days_input, key=lambda d: d.day_order):
        day = WorkoutDay(
            split_id=split.id,
            day_order=day_in.day_order,
            name=day_in.name.strip(),
            is_rest_day=day_in.is_rest_day,
        )
        db.add(day)
        db.flush()

        if not day_in.is_rest_day:
            for slug in dict.fromkeys(day_in.muscle_group_slugs):
                db.add(ScheduledMuscle(workout_day_id=day.id, muscle_group_id=mg_map[slug].id))
            for idx, ex_in in enumerate(sorted(day_in.exercises, key=lambda x: x.order_index)):
                db.add(
                    ScheduledExercise(
                        workout_day_id=day.id,
                        exercise_id=ex_in.exercise_id,
                        order_index=idx,
                        target_sets=ex_in.target_sets,
                        target_reps=ex_in.target_reps,
                    )
                )


def _deactivate_user_splits(db: Session, user_id: uuid.UUID) -> None:
    active = db.scalars(
        select(WorkoutSplit).where(WorkoutSplit.user_id == user_id, WorkoutSplit.is_active.is_(True))
    ).all()
    for sp in active:
        sp.is_active = False


@router.get("/workout-splits", response_model=list[WorkoutSplitRead])
def list_workout_splits(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[WorkoutSplitRead]:
    """List predefined system templates and the authenticated user's saved/custom splits."""
    rows = db.scalars(
        select(WorkoutSplit)
        .where(or_(WorkoutSplit.is_template.is_(True), WorkoutSplit.user_id == current_user.id))
        .options(*_split_load_options())
        .order_by(WorkoutSplit.is_template.asc(), WorkoutSplit.is_active.desc(), WorkoutSplit.name.asc())
    ).all()
    return [_to_split_read(r) for r in rows]


@router.post("/workout-splits", response_model=WorkoutSplitRead, status_code=status.HTTP_201_CREATED)
def create_workout_split(
    payload: WorkoutSplitCreate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSplitRead:
    """Create a user-owned custom workout split (optionally cloned from a template)."""
    if payload.activate:
        _deactivate_user_splits(db, current_user.id)

    split = WorkoutSplit(
        user_id=current_user.id,
        name=payload.name.strip(),
        split_type=payload.split_type,
        days_per_week=payload.days_per_week,
        description=payload.description,
        is_template=False,
        is_active=payload.activate,
    )
    db.add(split)
    db.flush()

    _populate_split_days(db, split, payload.days)

    if payload.base_split_id is not None:
        db.add(
            UserCustomSplit(
                user_id=current_user.id,
                base_split_id=payload.base_split_id,
                custom_split_id=split.id,
            )
        )

    db.commit()
    return _to_split_read(_hydrate_split(db, split.id))


@router.put("/workout-splits/{split_id}", response_model=WorkoutSplitRead)
def update_workout_split(
    split_id: uuid.UUID,
    payload: WorkoutSplitUpdate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSplitRead:
    """Edit, rename, reorder days, or update exercises on a user-owned split."""
    split = db.get(WorkoutSplit, split_id)
    if split is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout split not found")
    if split.is_template or split.user_id != current_user.id:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="System templates are read-only; clone via POST /workout-splits to customize",
        )

    if payload.name is not None:
        split.name = payload.name.strip()
    if payload.split_type is not None:
        split.split_type = payload.split_type
    if payload.days_per_week is not None:
        split.days_per_week = payload.days_per_week
    if payload.description is not None:
        split.description = payload.description
    if payload.is_active is True:
        _deactivate_user_splits(db, current_user.id)
        split.is_active = True
    elif payload.is_active is False:
        split.is_active = False

    if payload.days is not None:
        existing_days = db.scalars(select(WorkoutDay).where(WorkoutDay.split_id == split.id)).all()
        for d in existing_days:
            db.delete(d)
        db.flush()
        _populate_split_days(db, split, payload.days)

    db.commit()
    return _to_split_read(_hydrate_split(db, split.id))


@router.delete("/workout-splits/{split_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_workout_split(
    split_id: uuid.UUID,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> None:
    """Delete a user-owned custom workout split without affecting workout history."""
    split = db.get(WorkoutSplit, split_id)
    if split is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout split not found")
    if split.is_template or split.user_id != current_user.id:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Cannot delete this split")
    db.delete(split)
    db.commit()


@router.post("/workout-splits/{split_id}/activate", response_model=WorkoutSplitRead)
def activate_workout_split(
    split_id: uuid.UUID,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSplitRead:
    """Activate a user split—or clone and activate a system template for this user."""
    target = db.scalar(
        select(WorkoutSplit).where(WorkoutSplit.id == split_id).options(*_split_load_options())
    )
    if target is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout split not found")
    if not target.is_template and target.user_id != current_user.id:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not authorized for this split")

    _deactivate_user_splits(db, current_user.id)

    if target.is_template:
        cloned = WorkoutSplit(
            user_id=current_user.id,
            name=target.name,
            split_type=target.split_type,
            days_per_week=target.days_per_week,
            description=target.description,
            is_template=False,
            is_active=True,
        )
        db.add(cloned)
        db.flush()
        for day in sorted(target.days, key=lambda d: d.day_order):
            new_day = WorkoutDay(
                split_id=cloned.id,
                day_order=day.day_order,
                name=day.name,
                is_rest_day=day.is_rest_day,
            )
            db.add(new_day)
            db.flush()
            for sm in day.scheduled_muscles:
                db.add(ScheduledMuscle(workout_day_id=new_day.id, muscle_group_id=sm.muscle_group_id))
            for se in day.scheduled_exercises:
                db.add(
                    ScheduledExercise(
                        workout_day_id=new_day.id,
                        exercise_id=se.exercise_id,
                        order_index=se.order_index,
                        target_sets=se.target_sets,
                        target_reps=se.target_reps,
                    )
                )
        db.add(
            UserCustomSplit(
                user_id=current_user.id,
                base_split_id=target.id,
                custom_split_id=cloned.id,
            )
        )
        db.commit()
        return _to_split_read(_hydrate_split(db, cloned.id))

    target.is_active = True
    db.commit()
    return _to_split_read(_hydrate_split(db, target.id))


@router.get("/workout-plans/current", response_model=CurrentWorkoutPlanResponse)
def get_current_workout_plan(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> CurrentWorkoutPlanResponse:
    """Return the user's active split and scheduled next workout day."""
    active = db.scalar(
        select(WorkoutSplit)
        .where(WorkoutSplit.user_id == current_user.id, WorkoutSplit.is_active.is_(True))
        .options(*_split_load_options())
    )
    if active is None:
        return CurrentWorkoutPlanResponse(
            active_split=None,
            todays_day=None,
            note="No active workout split selected yet. Choose a template or build a custom split.",
        )

    split_read = _to_split_read(active)
    # Default to first non-rest day until workout completion history advances rotation in Phase 3
    next_day = next((d for d in split_read.days if not d.is_rest_day), split_read.days[0] if split_read.days else None)
    return CurrentWorkoutPlanResponse(
        active_split=split_read,
        todays_day=next_day,
        note="Active split loaded from your saved plan.",
    )
