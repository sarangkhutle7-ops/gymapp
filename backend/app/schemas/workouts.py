"""Pydantic schemas for workout session logging, sync conflict resolution, history, and PRs."""

from __future__ import annotations

import uuid
from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field

SetType = Literal["warmup", "working", "drop", "failure"]
SideType = Literal["bilateral", "left", "right"]
SessionStatus = Literal["in_progress", "completed"]


class WorkoutSetInput(BaseModel):
    set_number: int = Field(ge=1, le=50)
    set_type: SetType = "working"
    side: SideType = "bilateral"
    weight_kg: float = Field(default=0.0, ge=0.0, le=1000.0)
    reps: int = Field(default=0, ge=0, le=500)
    duration_sec: int | None = Field(default=None, ge=0, le=14400)
    distance_m: float | None = Field(default=None, ge=0.0, le=100000.0)
    rir: float | None = Field(default=None, ge=0.0, le=10.0)
    rest_sec: int | None = Field(default=None, ge=0, le=1800)
    is_completed: bool = True
    notes: str | None = Field(default=None, max_length=500)


class SessionExerciseInput(BaseModel):
    exercise_id: uuid.UUID
    order_index: int = Field(default=0, ge=0)
    side: SideType = "bilateral"
    notes: str | None = Field(default=None, max_length=500)
    sets: list[WorkoutSetInput] = Field(default_factory=list, max_length=50)


class WorkoutSessionCreate(BaseModel):
    client_session_id: str | None = Field(default=None, min_length=8, max_length=64)
    split_id: uuid.UUID | None = None
    split_day_id: uuid.UUID | None = None
    workout_day_name: str = Field(default="Custom Workout", min_length=1, max_length=120)
    started_at: datetime | None = None
    sleep_hours_prior: float | None = Field(default=None, ge=0.0, le=24.0)
    session_notes: str | None = Field(default=None, max_length=1000)
    exercises: list[SessionExerciseInput] = Field(default_factory=list)


class WorkoutSessionUpdate(BaseModel):
    expected_revision: int = Field(ge=1)
    force_overwrite: bool = False
    workout_day_name: str | None = Field(default=None, min_length=1, max_length=120)
    duration_sec: int | None = Field(default=None, ge=0, le=43200)
    sleep_hours_prior: float | None = Field(default=None, ge=0.0, le=24.0)
    session_notes: str | None = Field(default=None, max_length=1000)
    exercises: list[SessionExerciseInput] | None = None


class WorkoutCompleteRequest(BaseModel):
    expected_revision: int | None = Field(default=None, ge=1)
    duration_sec: int | None = Field(default=None, ge=0, le=43200)
    completed_at: datetime | None = None
    sleep_hours_prior: float | None = Field(default=None, ge=0.0, le=24.0)
    session_notes: str | None = Field(default=None, max_length=1000)
    exercises: list[SessionExerciseInput] | None = None


class WorkoutSetRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    set_number: int
    set_type: str
    side: str
    weight_kg: float
    system_load_kg: float | None
    reps: int
    duration_sec: int | None
    distance_m: float | None
    rir: float | None
    rest_sec: int | None
    is_completed: bool
    notes: str | None


class SessionExerciseRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    exercise_id: uuid.UUID
    exercise_name_snapshot: str
    modality_snapshot: str
    order_index: int
    side: str
    exercise_volume_kg: float
    completed_sets: int
    total_reps: int
    estimated_1rm_kg: float | None
    notes: str | None
    sets: list[WorkoutSetRead] = Field(default_factory=list)


class PersonalRecordRead(BaseModel):
    id: uuid.UUID
    exercise_id: uuid.UUID
    exercise_name: str
    session_id: uuid.UUID
    record_type: str
    value: float
    achieved_at: datetime


class WorkoutSessionRead(BaseModel):
    id: uuid.UUID
    client_session_id: str | None
    split_id: uuid.UUID | None
    split_name_snapshot: str | None
    workout_day_name_snapshot: str
    status: str
    revision: int
    started_at: datetime
    completed_at: datetime | None
    duration_sec: int
    total_volume_kg: float
    total_external_volume_kg: float
    total_sets: int
    total_completed_sets: int
    total_reps: int
    sleep_hours_prior: float | None
    session_notes: str | None
    muscle_contributions: dict[str, float] = Field(default_factory=dict)
    exercises: list[SessionExerciseRead] = Field(default_factory=list)
    new_personal_records: list[PersonalRecordRead] = Field(default_factory=list)
    idempotent_replay: bool = False


class WorkoutHistoryResponse(BaseModel):
    items: list[WorkoutSessionRead]
    total: int
    limit: int
    offset: int
