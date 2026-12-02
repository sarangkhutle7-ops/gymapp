"""ORM models for progressive overload, muscle balance reports, load, fatigue, and substitutions."""

from __future__ import annotations

import uuid
from datetime import date, datetime, timezone

from sqlalchemy import (
    Boolean,
    Date,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    JSON,
    String,
    Text,
    UniqueConstraint,
    Uuid,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.session import Base


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


class ProgressiveOverloadHistory(Base):
    __tablename__ = "progressive_overload_history"
    __table_args__ = (
        Index("ix_overload_user_ex_rec", "user_id", "exercise_id", "recorded_at"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False
    )
    session_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False, index=True
    )
    recorded_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    max_weight_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    best_reps: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    completed_sets: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    total_volume_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    estimated_1rm_kg: Mapped[float | None] = mapped_column(Float, nullable=True)
    avg_rir: Mapped[float | None] = mapped_column(Float, nullable=True)
    trend_status: Mapped[str] = mapped_column(String(32), default="baseline", nullable=False)
    recommendation_code: Mapped[str] = mapped_column(String(40), default="maintain_load", nullable=False)
    recommendation_text: Mapped[str] = mapped_column(Text, nullable=False)


class MuscleBalanceReport(Base):
    __tablename__ = "muscle_balance_reports"
    __table_args__ = (Index("ix_balance_user_gen", "user_id", "generated_at"),)

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    period_days: Mapped[int] = mapped_column(Integer, default=7, nullable=False)
    generated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)
    distribution_json: Mapped[dict] = mapped_column(JSON, default=dict, nullable=False)


class TrainingLoadHistory(Base):
    __tablename__ = "training_load_history"
    __table_args__ = (
        UniqueConstraint("user_id", "week_start_date", name="uq_user_week_load"),
        Index("ix_training_load_user_week", "user_id", "week_start_date"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    week_start_date: Mapped[date] = mapped_column(Date, nullable=False)
    workout_count: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    total_working_sets: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    total_volume_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    total_duration_sec: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    avg_rir: Mapped[float | None] = mapped_column(Float, nullable=True)
    acute_chronic_ratio: Mapped[float | None] = mapped_column(Float, nullable=True)
    workload_spike_pct: Mapped[float | None] = mapped_column(Float, nullable=True)


class FatigueAssessment(Base):
    __tablename__ = "fatigue_assessments"
    __table_args__ = (Index("ix_fatigue_user_assessed", "user_id", "assessed_at"),)

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    assessed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)
    weekly_volume_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    weekly_sets: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    avg_sleep_hours: Mapped[float | None] = mapped_column(Float, nullable=True)
    reported_fatigue: Mapped[str | None] = mapped_column(String(32), nullable=True)
    reported_soreness: Mapped[str | None] = mapped_column(String(32), nullable=True)
    spike_detected: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    fatigue_status: Mapped[str] = mapped_column(String(40), nullable=False)
    recommendation: Mapped[str] = mapped_column(Text, nullable=False)
    disclaimer: Mapped[str] = mapped_column(Text, nullable=False)


class ExerciseSubstitution(Base):
    __tablename__ = "exercise_substitutions"
    __table_args__ = (
        UniqueConstraint("exercise_id", "substitute_exercise_id", name="uq_ex_substitute"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False, index=True
    )
    substitute_exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False
    )
    similarity_score: Mapped[float] = mapped_column(Float, nullable=False)
    biomechanical_diff_notes: Mapped[str] = mapped_column(Text, nullable=False)

    substitute_exercise = relationship("Exercise", foreign_keys=[substitute_exercise_id])
