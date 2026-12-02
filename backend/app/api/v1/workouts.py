"""Workout session logging, idempotent sync, history, and personal records endpoints."""

from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Response, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session, selectinload

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.user import User
from app.models.workout import PersonalRecord, WorkoutSession
from app.schemas.workouts import (
    PersonalRecordRead,
    WorkoutCompleteRequest,
    WorkoutHistoryResponse,
    WorkoutSessionCreate,
    WorkoutSessionRead,
    WorkoutSessionUpdate,
)
from app.services.workout_service import (
    complete_session,
    create_or_replay_session,
    hydrate_session,
    session_load_options,
    to_session_read,
    update_session_with_concurrency,
)

router = APIRouter(tags=["workouts"])


@router.post("/workouts", response_model=WorkoutSessionRead, status_code=status.HTTP_201_CREATED)
def create_workout(
    payload: WorkoutSessionCreate,
    response: Response,
    idempotency_key: str | None = Header(default=None, alias="Idempotency-Key"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSessionRead:
    """Start or sync a workout session idempotently."""
    result = create_or_replay_session(db, current_user, payload, idempotency_key)
    if result.idempotent_replay:
        response.status_code = status.HTTP_200_OK
    return result


@router.get("/workouts/history", response_model=WorkoutHistoryResponse)
def get_workout_history(
    status_filter: str | None = Query(default=None, alias="status"),
    limit: int = Query(default=25, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutHistoryResponse:
    """List the authenticated user's workout sessions in reverse chronological order."""
    stmt = select(WorkoutSession).where(WorkoutSession.user_id == current_user.id)
    if status_filter in ("in_progress", "completed"):
        stmt = stmt.where(WorkoutSession.status == status_filter)

    total = db.scalar(select(func.count()).select_from(stmt.subquery())) or 0
    rows = db.scalars(
        stmt.options(*session_load_options())
        .order_by(WorkoutSession.started_at.desc())
        .limit(limit)
        .offset(offset)
    ).all()
    return WorkoutHistoryResponse(
        items=[to_session_read(db, row) for row in rows],
        total=int(total),
        limit=limit,
        offset=offset,
    )


@router.get("/workouts/{session_id}", response_model=WorkoutSessionRead)
def get_workout_detail(
    session_id: uuid.UUID,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSessionRead:
    """Return full details of one workout session owned by the authenticated user."""
    session = db.get(WorkoutSession, session_id)
    if session is None or session.user_id != current_user.id:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout session not found")
    return to_session_read(db, hydrate_session(db, session.id))


@router.put("/workouts/{session_id}", response_model=WorkoutSessionRead)
def update_workout(
    session_id: uuid.UUID,
    payload: WorkoutSessionUpdate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSessionRead:
    """Update sets, weights, reps, RIR, notes, or duration with optimistic concurrency."""
    return update_session_with_concurrency(db, current_user, session_id, payload)


@router.post("/workouts/{session_id}/complete", response_model=WorkoutSessionRead)
def complete_workout(
    session_id: uuid.UUID,
    payload: WorkoutCompleteRequest,
    idempotency_key: str | None = Header(default=None, alias="Idempotency-Key"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WorkoutSessionRead:
    """Complete a workout session, persist volumes, detect PRs, and store muscle contributions."""
    return complete_session(db, current_user, session_id, payload, idempotency_key)


@router.get("/personal-records", response_model=list[PersonalRecordRead])
def list_personal_records(
    exercise_id: uuid.UUID | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[PersonalRecordRead]:
    """List personal records achieved by the authenticated user."""
    stmt = (
        select(PersonalRecord)
        .where(PersonalRecord.user_id == current_user.id)
        .options(selectinload(PersonalRecord.exercise))
        .order_by(PersonalRecord.achieved_at.desc())
    )
    if exercise_id is not None:
        stmt = stmt.where(PersonalRecord.exercise_id == exercise_id)
    rows = db.scalars(stmt).all()
    return [
        PersonalRecordRead(
            id=r.id,
            exercise_id=r.exercise_id,
            exercise_name=r.exercise.name if r.exercise else "",
            session_id=r.session_id,
            record_type=r.record_type,
            value=r.value,
            achieved_at=r.achieved_at,
        )
        for r in rows
    ]
