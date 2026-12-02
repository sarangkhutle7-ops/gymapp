"""Phase 6 endpoints: progressive overload, training balance, smart replacements, and load."""

from __future__ import annotations

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.user import User
from app.schemas.advanced import (
    ExerciseAlternativesResponse,
    ExerciseProgressionResponse,
    FatigueHistoryItemRead,
    MuscleBalanceResponse,
    TrainingLoadResponse,
)
from app.services.advanced_intelligence_service import (
    get_exercise_alternatives,
    get_exercise_progression,
    get_fatigue_history,
    get_muscle_balance_report,
    get_training_load,
)

router = APIRouter(tags=["advanced-intelligence"])


@router.get("/progression/{exercise_id}", response_model=ExerciseProgressionResponse)
def read_exercise_progression(
    exercise_id: str,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> ExerciseProgressionResponse:
    """Return exercise strength/volume/rep progression and conservative overload advice."""
    return get_exercise_progression(db, current_user.id, exercise_id)


@router.get("/muscle-balance", response_model=MuscleBalanceResponse)
def read_muscle_balance(
    days: int = Query(default=7, ge=1, le=90),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MuscleBalanceResponse:
    """Analyze logged training distribution, antagonist ratios, and L/R unilateral volume."""
    return get_muscle_balance_report(db, current_user.id, period_days=days)


@router.get("/exercises/{exercise_id}/alternatives", response_model=ExerciseAlternativesResponse)
def read_exercise_alternatives(
    exercise_id: str,
    location: str | None = Query(default=None),
    use_my_equipment: bool = Query(default=True),
    max_difficulty: str | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> ExerciseAlternativesResponse:
    """Suggest suitable alternative exercises filtered by equipment, location, and difficulty."""
    return get_exercise_alternatives(
        db,
        current_user.id,
        exercise_id,
        location=location,
        use_my_equipment=use_my_equipment,
        max_difficulty=max_difficulty,
    )


@router.get("/training-load", response_model=TrainingLoadResponse)
def read_training_load(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> TrainingLoadResponse:
    """Return weekly workload history, sudden spike detection, and fatigue recommendations."""
    return get_training_load(db, current_user.id)


@router.get("/fatigue-history", response_model=list[FatigueHistoryItemRead])
def read_fatigue_history(
    limit: int = Query(default=30, ge=1, le=100),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[FatigueHistoryItemRead]:
    """Return historical systemic fatigue assessments."""
    return get_fatigue_history(db, current_user.id, limit=limit)
