"""Pydantic schemas for muscles, exercises, media, and workout split planning."""

from __future__ import annotations

import uuid
from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field

SplitType = Literal[
    "push_pull_legs",
    "upper_lower",
    "full_body",
    "bro_split",
    "arnold_split",
    "single_muscle",
    "double_muscle",
    "triple_muscle",
    "custom",
]


class IndividualMuscleRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    slug: str
    anatomical_name: str
    side: str
    mesh_node_name: str | None
    base_recovery_hours: int
    is_large_muscle: bool


class MuscleGroupRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    slug: str
    name: str
    parent_group_id: uuid.UUID | None
    display_order: int
    individual_muscles: list[IndividualMuscleRead] = Field(default_factory=list)


class MuscleDetailResponse(BaseModel):
    muscle_group: MuscleGroupRead
    exercises: list["ExerciseSummaryRead"] = Field(default_factory=list)


class ExerciseMediaRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    media_type: str
    url: str
    caption: str | None
    display_order: int
    source_name: str
    license_spdx: str
    attribution_text: str


class ExerciseMuscleTargetRead(BaseModel):
    muscle_slug: str
    anatomical_name: str
    muscle_group_slug: str
    muscle_group_name: str
    role: str
    contribution_weight: float


class ExerciseSummaryRead(BaseModel):
    id: uuid.UUID
    slug: str
    name: str
    category: str
    modality: str
    difficulty: str
    location_support: str
    equipment_slug: str | None
    equipment_name: str | None
    primary_muscles: list[str]
    secondary_muscles: list[str]
    thumbnail_url: str | None
    suggested_sets: str
    suggested_reps: str
    is_custom: bool = False


class ExerciseListResponse(BaseModel):
    items: list[ExerciseSummaryRead]
    total: int
    limit: int
    offset: int


class ExerciseDetailRead(BaseModel):
    id: uuid.UUID
    slug: str
    name: str
    description: str
    category: str
    modality: str
    difficulty: str
    location_support: str
    equipment_slug: str | None
    equipment_name: str | None
    starting_position: str
    movement_technique: str
    breathing_instructions: str
    common_mistakes: list[str]
    safety_considerations: str
    suggested_sets: str
    suggested_reps: str
    source_name: str
    license_spdx: str
    muscle_targets: list[ExerciseMuscleTargetRead]
    media: list[ExerciseMediaRead]
    is_custom: bool = False


class CustomExerciseCreate(BaseModel):
    name: str = Field(min_length=2, max_length=160)
    description: str = Field(default="", max_length=2000)
    category: Literal["compound", "isolation", "cardio", "mobility", "core"] = "compound"
    modality: Literal["weighted", "bodyweight", "unilateral", "assisted", "timed", "distance"] = "weighted"
    difficulty: Literal["beginner", "intermediate", "advanced"] = "intermediate"
    location_support: Literal["gym", "home", "both"] = "both"
    equipment_slug: str | None = Field(default=None, max_length=64)
    suggested_sets: str = Field(default="3-4", min_length=1, max_length=32)
    suggested_reps: str = Field(default="8-12", min_length=1, max_length=32)
    primary_muscle_slugs: list[str] = Field(min_length=1, max_length=16)
    secondary_muscle_slugs: list[str] = Field(default_factory=list, max_length=16)
    starting_position: str | None = Field(default=None, max_length=1000)
    movement_technique: str | None = Field(default=None, max_length=2000)
    breathing_instructions: str | None = Field(default=None, max_length=500)
    common_mistakes: list[str] = Field(default_factory=list, max_length=10)
    safety_considerations: str | None = Field(default=None, max_length=1000)


class ScheduledExerciseInput(BaseModel):
    exercise_id: uuid.UUID
    order_index: int = Field(default=0, ge=0)
    target_sets: int = Field(default=3, ge=1, le=20)
    target_reps: str = Field(default="8-12", min_length=1, max_length=32)


class WorkoutDayInput(BaseModel):
    day_order: int = Field(ge=1, le=7)
    name: str = Field(min_length=1, max_length=120)
    is_rest_day: bool = False
    muscle_group_slugs: list[str] = Field(default_factory=list)
    exercises: list[ScheduledExerciseInput] = Field(default_factory=list)


class WorkoutSplitCreate(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    split_type: SplitType = "custom"
    days_per_week: int = Field(ge=1, le=7)
    description: str | None = Field(default=None, max_length=1000)
    base_split_id: uuid.UUID | None = None
    activate: bool = True
    days: list[WorkoutDayInput] = Field(min_length=1, max_length=7)


class WorkoutSplitUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=120)
    split_type: SplitType | None = None
    days_per_week: int | None = Field(default=None, ge=1, le=7)
    description: str | None = Field(default=None, max_length=1000)
    is_active: bool | None = None
    days: list[WorkoutDayInput] | None = Field(default=None, min_length=1, max_length=7)


class ScheduledExerciseRead(BaseModel):
    id: uuid.UUID
    exercise_id: uuid.UUID
    exercise_slug: str
    exercise_name: str
    order_index: int
    target_sets: int
    target_reps: str


class WorkoutDayRead(BaseModel):
    id: uuid.UUID
    day_order: int
    name: str
    is_rest_day: bool
    muscle_group_slugs: list[str]
    muscle_group_names: list[str]
    exercises: list[ScheduledExerciseRead]


class SplitWarningRead(BaseModel):
    code: str
    severity: str
    message: str
    affected_days: list[int]
    muscle_slugs: list[str]


class SplitValidationRead(BaseModel):
    has_warnings: bool
    warnings: list[SplitWarningRead]
    weekly_muscle_frequency: dict[str, int]


class WorkoutSplitRead(BaseModel):
    id: uuid.UUID
    user_id: uuid.UUID | None
    name: str
    split_type: str
    days_per_week: int
    description: str | None
    is_template: bool
    is_active: bool
    created_at: datetime
    updated_at: datetime
    days: list[WorkoutDayRead]
    validation: SplitValidationRead


class CurrentWorkoutPlanResponse(BaseModel):
    active_split: WorkoutSplitRead | None
    todays_day: WorkoutDayRead | None
    note: str
