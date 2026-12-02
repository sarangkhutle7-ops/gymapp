"""Pydantic schemas for AI recommendations, AI coach chat, and weekly/monthly reports."""

from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, Field

RecommendationType = Literal["next_session", "split_adjustment", "weekly_review"]


class SuggestedExerciseItem(BaseModel):
    exercise_id: str | None = None
    exercise_name: str
    target_sets: str
    target_reps: str
    rationale: str


class StructuredRecommendationOutput(BaseModel):
    headline: str
    summary: str
    recommended_focus: str
    avoid_muscles: list[str] = Field(default_factory=list)
    neglected_muscles: list[str] = Field(default_factory=list)
    suggested_exercises: list[SuggestedExerciseItem] = Field(default_factory=list)
    split_or_recovery_notes: list[str] = Field(default_factory=list)
    referenced_session_ids: list[str] = Field(default_factory=list)
    citations: list[str] = Field(default_factory=list)


class AiRecommendationRequest(BaseModel):
    recommendation_type: RecommendationType = "next_session"
    focus_note: str | None = Field(default=None, max_length=300)


class AiRecommendationRead(BaseModel):
    id: uuid.UUID
    recommendation_type: str
    provider_used: str
    model_name: str | None
    summary_text: str
    recommendation: StructuredRecommendationOutput
    created_at: datetime


class AiChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=1500)
    conversation_id: uuid.UUID | None = None


class AiMessageRead(BaseModel):
    id: uuid.UUID
    role: str
    content: str
    provider_used: str | None
    referenced_session_ids: list[str] = Field(default_factory=list)
    citations: list[str] = Field(default_factory=list)
    created_at: datetime


class AiConversationSummaryRead(BaseModel):
    id: uuid.UUID
    title: str
    updated_at: datetime


class AiChatResponse(BaseModel):
    conversation_id: uuid.UUID
    assistant_message: AiMessageRead
    suggested_followups: list[str] = Field(default_factory=list)
    data_as_of: datetime


class WeeklyReportResponse(BaseModel):
    start_date: date
    end_date: date
    completed_workouts: int
    total_sets: int
    total_repetitions: int
    total_volume_kg: float
    consistency_pct: float
    muscle_group_frequency: dict[str, int] = Field(default_factory=dict)
    estimated_muscle_stimulus: dict[str, float] = Field(default_factory=dict)
    recovering_muscles: list[str] = Field(default_factory=list)
    ready_muscles: list[str] = Field(default_factory=list)
    strength_highlights: list[str] = Field(default_factory=list)
    potentially_neglected_muscles: list[str] = Field(default_factory=list)


class MonthlyWeightPoint(BaseModel):
    recorded_date: date
    weight_kg: float
    bmi: float | None


class MonthlyReportResponse(BaseModel):
    start_date: date
    end_date: date
    completed_workouts: int
    total_volume_kg: float
    previous_period_volume_kg: float
    volume_change_pct: float | None
    weekly_consistency_pct: float
    weight_progression: list[MonthlyWeightPoint] = Field(default_factory=list)
    personal_records_count: int
    personal_record_highlights: list[str] = Field(default_factory=list)
    training_distribution: dict[str, float] = Field(default_factory=dict)
    exercise_performance_trends: list[str] = Field(default_factory=list)
