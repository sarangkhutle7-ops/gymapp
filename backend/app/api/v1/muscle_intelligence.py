"""Muscle map, stimulus history, recovery estimation, and readiness endpoints."""

from __future__ import annotations

from datetime import date, datetime, timedelta, timezone

from fastapi import APIRouter, Depends, Query, status
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.user import User
from app.schemas.intelligence import (
    MuscleHistoryResponse,
    MuscleMapResponse,
    MuscleReadinessCreate,
    MuscleReadinessResponse,
    MuscleRecoveryResponse,
)
from app.services.intelligence_service import (
    get_muscle_history,
    get_muscle_map,
    get_muscle_recovery,
    submit_muscle_readiness,
)

router = APIRouter(tags=["muscle-intelligence"])


@router.get("/muscle-map", response_model=MuscleMapResponse)
def read_muscle_map(
    period: str | None = Query(default="7d", description="today | yesterday | 7d | 30d | custom"),
    target_date: date | None = Query(default=None),
    start_date: date | None = Query(default=None),
    end_date: date | None = Query(default=None),
    compare_start_date: date | None = Query(default=None),
    compare_end_date: date | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MuscleMapResponse:
    """Return dynamic per-muscle visual state, stimulus intensity, and recovery progress."""
    today = datetime.now(timezone.utc).date()
    if target_date is not None:
        s_date, e_date, label = target_date, target_date, f"date:{target_date.isoformat()}"
    elif start_date is not None and end_date is not None:
        s_date, e_date, label = start_date, end_date, "custom"
    elif period == "today":
        s_date, e_date, label = today, today, "today"
    elif period == "yesterday":
        y = today - timedelta(days=1)
        s_date, e_date, label = y, y, "yesterday"
    elif period == "30d":
        s_date, e_date, label = today - timedelta(days=29), today, "30d"
    else:
        s_date, e_date, label = today - timedelta(days=6), today, "7d"

    return get_muscle_map(
        db=db,
        user_id=current_user.id,
        start_date=s_date,
        end_date=e_date,
        period_label=label,
        compare_start_date=compare_start_date,
        compare_end_date=compare_end_date,
    )


@router.get("/muscle-history", response_model=MuscleHistoryResponse)
def read_muscle_history(
    muscle_slug: str | None = Query(default=None),
    days: int = Query(default=30, ge=1, le=365),
    start_date: date | None = Query(default=None),
    end_date: date | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MuscleHistoryResponse:
    """Return daily historical muscle stimulus, sets, and volume."""
    today = datetime.now(timezone.utc).date()
    e_date = end_date or today
    s_date = start_date or (e_date - timedelta(days=days - 1))
    return get_muscle_history(db, current_user.id, s_date, e_date, muscle_slug=muscle_slug)


@router.get("/muscle-recovery", response_model=MuscleRecoveryResponse)
def read_muscle_recovery(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MuscleRecoveryResponse:
    """Return per-muscle recovery estimates with model version and explainable inputs."""
    return get_muscle_recovery(db, current_user.id)


@router.post(
    "/muscle-readiness",
    response_model=MuscleReadinessResponse,
    status_code=status.HTTP_201_CREATED,
)
def create_muscle_readiness(
    payload: MuscleReadinessCreate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MuscleReadinessResponse:
    """Submit a muscle readiness check with pain & weakness override safety logic."""
    return submit_muscle_readiness(db, current_user.id, payload)
