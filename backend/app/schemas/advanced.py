"""Pydantic schemas for progressive overload, muscle balance, replacements, and training load."""

from __future__ import annotations

import uuid
from datetime import date, datetime

from pydantic import BaseModel, Field


class ProgressionPointRead(BaseModel):
    session_id: uuid.UUID
    recorded_at: datetime
    max_weight_kg: float
    best_reps: int
    completed_sets: int
    total_volume_kg: float
    estimated_1rm_kg: float | None
    avg_rir: float | None
    trend_status: str
    recommendation_code: str
    recommendation_text: str


class ExerciseProgressionResponse(BaseModel):
    exercise_id: uuid.UUID
    exercise_name: str
    latest_trend: str
    recommendation_code: str
    recommendation_text: str
    suggested_next_weight_kg: float | None
    suggested_next_reps: int | None
    consistency_pct: float
    personal_records: dict[str, float] = Field(default_factory=dict)
    history: list[ProgressionPointRead] = Field(default_factory=list)


class MuscleDistributionRead(BaseModel):
    muscle_group_slug: str
    muscle_group_name: str
    total_volume_kg: float
    primary_sets: float
    secondary_sets: float
    session_frequency: int
    volume_change_pct: float | None


class AntagonistRatioRead(BaseModel):
    pair_name: str
    group_a_name: str
    group_b_name: str
    group_a_volume_kg: float
    group_b_volume_kg: float
    logged_volume_ratio: float | None
    status: str
    note: str


class UnilateralDeltaRead(BaseModel):
    region_name: str
    left_volume_kg: float
    right_volume_kg: float
    left_sets: int
    right_sets: int
    logged_volume_delta_pct: float
    status: str
    note: str


class MuscleBalanceResponse(BaseModel):
    period_days: int
    generated_at: datetime
    muscle_distributions: list[MuscleDistributionRead]
    antagonist_ratios: list[AntagonistRatioRead]
    unilateral_deltas: list[UnilateralDeltaRead]
    neglected_muscle_groups: list[str]
    recommendations: list[str]
    disclaimer: str


class ExerciseAlternativeRead(BaseModel):
    exercise_id: uuid.UUID
    slug: str
    name: str
    equipment_slug: str | None
    equipment_name: str | None
    location_support: str
    difficulty: str
    thumbnail_url: str | None
    target_muscles: list[str]
    similarity_score: float
    why_suitable: str
    biomechanical_differences: str


class ExerciseAlternativesResponse(BaseModel):
    original_exercise_id: uuid.UUID
    original_exercise_name: str
    disclaimer: str
    alternatives: list[ExerciseAlternativeRead]


class WeeklyTrainingLoadRead(BaseModel):
    week_start_date: date
    workout_count: int
    total_working_sets: int
    total_volume_kg: float
    total_duration_sec: int
    avg_rir: float | None
    acute_chronic_ratio: float | None
    workload_spike_pct: float | None


class TrainingLoadResponse(BaseModel):
    current_week: WeeklyTrainingLoadRead
    history: list[WeeklyTrainingLoadRead]
    spike_detected: bool
    consistency_pct: float
    fatigue_status: str
    recommendation: str
    suggest_rest_day: bool
    suggest_lighter_session: bool
    disclaimer: str


class FatigueHistoryItemRead(BaseModel):
    id: uuid.UUID
    assessed_at: datetime
    weekly_volume_kg: float
    weekly_sets: int
    avg_sleep_hours: float | None
    reported_fatigue: str | None
    reported_soreness: str | None
    spike_detected: bool
    fatigue_status: str
    recommendation: str
    disclaimer: str
