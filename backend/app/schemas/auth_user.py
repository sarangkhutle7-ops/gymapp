"""Pydantic v2 schemas for authentication, user profiles, equipment, and measurements."""

from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, EmailStr, Field, model_validator

ExperienceLevel = Literal["beginner", "intermediate", "advanced"]
PrimaryGoalType = Literal[
    "muscle_gain",
    "fat_loss",
    "strength_development",
    "general_fitness",
    "endurance",
    "fitness_maintenance",
]
WorkoutLocation = Literal["gym", "home", "both"]


class RegisterRequest(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    email: EmailStr
    password: str = Field(min_length=8, max_length=128)


class LoginRequest(BaseModel):
    email: EmailStr
    password: str = Field(min_length=1, max_length=128)


class RefreshRequest(BaseModel):
    refresh_token: str = Field(min_length=16, max_length=512)


class LogoutRequest(BaseModel):
    refresh_token: str = Field(min_length=16, max_length=512)


class TokenResponse(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"
    expires_in: int


class EquipmentRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    slug: str
    name: str
    category: str
    location_type: str


class EquipmentSelectionRequest(BaseModel):
    equipment_slugs: list[str] = Field(default_factory=list, max_length=100)


class UserProfileUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=120)
    date_of_birth: date | None = None
    age_years: int | None = Field(default=None, ge=13, le=120)
    gender: str | None = Field(default=None, max_length=40)
    height_cm: float | None = Field(default=None, ge=90.0, le=260.0)
    current_weight_kg: float | None = Field(default=None, ge=25.0, le=400.0)
    experience_level: ExperienceLevel | None = None
    primary_goal: PrimaryGoalType | None = None
    target_weight_kg: float | None = Field(default=None, ge=25.0, le=400.0)
    workout_location: WorkoutLocation | None = None
    preferred_duration_min: int | None = Field(default=None, ge=10, le=240)
    weekly_frequency: int | None = Field(default=None, ge=1, le=7)
    equipment_slugs: list[str] | None = None
    onboarding_completed: bool | None = None


class BodyMeasurementCreate(BaseModel):
    weight_kg: float = Field(ge=25.0, le=400.0)
    recorded_at: datetime | None = None
    body_fat_pct: float | None = Field(default=None, ge=2.0, le=70.0)
    body_fat_method: str | None = Field(default=None, max_length=64)
    chest_cm: float | None = Field(default=None, ge=30.0, le=250.0)
    waist_cm: float | None = Field(default=None, ge=30.0, le=250.0)
    hips_cm: float | None = Field(default=None, ge=30.0, le=250.0)
    arm_left_cm: float | None = Field(default=None, ge=10.0, le=100.0)
    arm_right_cm: float | None = Field(default=None, ge=10.0, le=100.0)
    thigh_left_cm: float | None = Field(default=None, ge=20.0, le=150.0)
    thigh_right_cm: float | None = Field(default=None, ge=20.0, le=150.0)
    notes: str | None = Field(default=None, max_length=1000)

    @model_validator(mode="after")
    def validate_body_fat_method(self) -> "BodyMeasurementCreate":
        if self.body_fat_pct is not None and not self.body_fat_method:
            raise ValueError("body_fat_method is required when body_fat_pct is provided")
        return self


class BodyMeasurementRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: uuid.UUID
    recorded_at: datetime
    weight_kg: float
    height_cm_snapshot: float | None
    bmi: float | None
    bmi_category: str | None
    bmi_disclaimer: str | None
    body_fat_pct: float | None
    body_fat_method: str | None
    chest_cm: float | None
    waist_cm: float | None
    hips_cm: float | None
    arm_left_cm: float | None
    arm_right_cm: float | None
    thigh_left_cm: float | None
    thigh_right_cm: float | None
    notes: str | None


class UserMeResponse(BaseModel):
    id: uuid.UUID
    email: EmailStr
    name: str
    date_of_birth: date | None
    age_years: int | None
    gender: str | None
    height_cm: float | None
    current_weight_kg: float | None
    bmi: float | None
    bmi_category: str | None
    bmi_disclaimer: str | None
    experience_level: str
    primary_goal: str | None
    target_weight_kg: float | None
    workout_location: str
    preferred_duration_min: int
    weekly_frequency: int
    onboarding_completed: bool
    equipment: list[EquipmentRead]


class DashboardSummaryResponse(BaseModel):
    greeting_name: str
    onboarding_completed: bool
    current_weight_kg: float | None
    weight_change_kg: float | None
    latest_bmi: float | None
    latest_bmi_category: str | None
    bmi_disclaimer: str
    weekly_frequency_target: int
    weekly_workouts_completed: int
    training_streak_days: int
    weekly_volume_kg: float
    equipment_count: int
    todays_workout_title: str | None
    recently_trained_muscles: list[str]
    low_frequency_muscles: list[str]
    ai_suggestions_available: bool
    status_note: str
