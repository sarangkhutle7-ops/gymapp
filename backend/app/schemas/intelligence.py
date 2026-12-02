"""Pydantic schemas for muscle map, stimulus history, explainable recovery, and readiness."""

from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, Field

SorenessLevel = Literal["none", "mild", "moderate", "severe"]
StrengthStatus = Literal["normal", "slightly_reduced", "significantly_reduced"]
OverallFatigue = Literal["normal", "slightly_tired", "very_tired"]


class MuscleMapNodeRead(BaseModel):
    individual_muscle_id: uuid.UUID
    muscle_slug: str
    anatomical_name: str
    muscle_group_slug: str
    muscle_group_name: str
    side: str
    mesh_node_name: str | None
    visual_state: str  # recently_trained | recovering | recovery_window_reached | not_recently_trained
    stimulus_score: float
    normalized_stimulus: float  # 0.0 .. 1.0
    effective_sets: float
    volume_kg: float
    estimated_recovery_hours: float | None
    remaining_recovery_hours: float
    recovery_progress_pct: float
    last_trained_at: datetime | None
    estimated_ready_at: datetime | None
    latest_readiness_status: str | None
    comparison_stimulus_delta: float | None = None


class MuscleMapResponse(BaseModel):
    period_label: str
    start_date: date
    end_date: date
    model_version_tag: str
    stimulus_disclaimer: str
    recovery_disclaimer: str
    muscles: list[MuscleMapNodeRead]


class MuscleHistoryEntryRead(BaseModel):
    training_date: date
    muscle_slug: str
    anatomical_name: str
    muscle_group_name: str
    total_stimulus: float
    total_volume_kg: float
    working_sets: float
    session_count: int


class MuscleHistoryResponse(BaseModel):
    start_date: date
    end_date: date
    entries: list[MuscleHistoryEntryRead]


class MuscleRecoveryItemRead(BaseModel):
    id: uuid.UUID
    individual_muscle_id: uuid.UUID
    muscle_slug: str
    anatomical_name: str
    muscle_group_name: str
    model_version_tag: str
    trained_at: datetime
    estimated_recovery_hours: float
    estimated_ready_at: datetime
    remaining_hours: float
    recovery_progress_pct: float
    dynamic_status: str
    calculation_inputs: dict
    formula_breakdown: dict
    latest_readiness_status: str | None


class MuscleRecoveryResponse(BaseModel):
    as_of: datetime
    recovery_disclaimer: str
    accuracy_distinction: dict[str, str]
    estimates: list[MuscleRecoveryItemRead]


class MuscleReadinessCreate(BaseModel):
    muscle_slug: str = Field(min_length=1, max_length=80)
    soreness_level: SorenessLevel
    unusual_pain: bool = False
    strength_status: StrengthStatus = "normal"
    overall_fatigue: OverallFatigue = "normal"
    warmup_assessment_passed: bool | None = None
    notes: str | None = Field(default=None, max_length=500)


class MuscleReadinessResponse(BaseModel):
    id: uuid.UUID
    individual_muscle_id: uuid.UUID
    muscle_slug: str
    anatomical_name: str
    computed_status: str
    pain_or_weakness_override: bool
    suggest_warmup_check: bool
    remaining_recovery_hours: float
    rationale: str
    disclaimer: str
    assessed_at: datetime
