"""ORM models for muscle stimulus history, explainable recovery estimates, readiness, and rollups."""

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


class RecoveryModelVersion(Base):
    __tablename__ = "recovery_model_versions"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    version_tag: Mapped[str] = mapped_column(String(32), unique=True, nullable=False, index=True)
    is_active: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)
    stimulus_config_json: Mapped[dict] = mapped_column(JSON, nullable=False)
    recovery_config_json: Mapped[dict] = mapped_column(JSON, nullable=False)
    notes: Mapped[str | None] = mapped_column(Text, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)


class MuscleStimulusHistory(Base):
    __tablename__ = "muscle_stimulus_history"
    __table_args__ = (
        Index(
            "ix_muscle_stimulus_user_muscle_rec",
            "user_id",
            "individual_muscle_id",
            "recorded_at",
        ),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    session_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False, index=True
    )
    individual_muscle_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False
    )
    model_version_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("recovery_model_versions.id", ondelete="RESTRICT"), nullable=False
    )
    stimulus_score: Mapped[float] = mapped_column(Float, nullable=False)
    effective_sets: Mapped[float] = mapped_column(Float, nullable=False)
    primary_sets: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    secondary_sets: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    volume_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    avg_rir: Mapped[float | None] = mapped_column(Float, nullable=True)
    calculation_inputs_json: Mapped[dict] = mapped_column(JSON, default=dict, nullable=False)
    recorded_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    individual_muscle = relationship("IndividualMuscle")
    model_version = relationship("RecoveryModelVersion")


class MuscleRecoveryEstimate(Base):
    __tablename__ = "muscle_recovery_estimates"
    __table_args__ = (
        Index(
            "ix_muscle_recovery_user_muscle_ready",
            "user_id",
            "individual_muscle_id",
            "estimated_ready_at",
        ),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    individual_muscle_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False
    )
    last_session_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False, index=True
    )
    model_version_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("recovery_model_versions.id", ondelete="RESTRICT"), nullable=False
    )
    trained_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    estimated_recovery_hours: Mapped[float] = mapped_column(Float, nullable=False)
    estimated_ready_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    latest_status: Mapped[str] = mapped_column(String(32), nullable=False)
    calculation_inputs_json: Mapped[dict] = mapped_column(JSON, default=dict, nullable=False)
    formula_breakdown_json: Mapped[dict] = mapped_column(JSON, default=dict, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    individual_muscle = relationship("IndividualMuscle")
    model_version = relationship("RecoveryModelVersion")


class MuscleReadinessAssessment(Base):
    __tablename__ = "muscle_readiness_assessments"
    __table_args__ = (
        Index(
            "ix_muscle_readiness_user_muscle_at",
            "user_id",
            "individual_muscle_id",
            "assessed_at",
        ),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    individual_muscle_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False
    )
    recovery_estimate_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True),
        ForeignKey("muscle_recovery_estimates.id", ondelete="SET NULL"),
        nullable=True,
    )
    soreness_level: Mapped[str] = mapped_column(String(24), nullable=False)
    unusual_pain: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    strength_status: Mapped[str] = mapped_column(String(32), nullable=False)
    overall_fatigue: Mapped[str] = mapped_column(String(32), nullable=False)
    warmup_assessment_passed: Mapped[bool | None] = mapped_column(Boolean, nullable=True)
    computed_status: Mapped[str] = mapped_column(String(40), nullable=False)
    rationale: Mapped[str] = mapped_column(Text, nullable=False)
    notes: Mapped[str | None] = mapped_column(Text, nullable=True)
    assessed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    individual_muscle = relationship("IndividualMuscle")


class MuscleTrainingHistory(Base):
    __tablename__ = "muscle_training_history"
    __table_args__ = (
        UniqueConstraint("user_id", "individual_muscle_id", "training_date", name="uq_user_muscle_date"),
        Index("ix_muscle_training_user_date", "user_id", "training_date"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False
    )
    individual_muscle_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False
    )
    training_date: Mapped[date] = mapped_column(Date, nullable=False)
    total_stimulus: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    total_volume_kg: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    working_sets: Mapped[float] = mapped_column(Float, default=0.0, nullable=False)
    session_count: Mapped[int] = mapped_column(Integer, default=0, nullable=False)

    individual_muscle = relationship("IndividualMuscle")
