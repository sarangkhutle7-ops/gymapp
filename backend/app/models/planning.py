"""ORM models for muscle groups, exercise library, verified media, and workout splits."""

from __future__ import annotations

import uuid
from datetime import datetime, timezone

from sqlalchemy import (
    Boolean,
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


class MuscleGroup(Base):
    __tablename__ = "muscle_groups"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    slug: Mapped[str] = mapped_column(String(64), unique=True, nullable=False, index=True)
    name: Mapped[str] = mapped_column(String(120), nullable=False)
    parent_group_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("muscle_groups.id", ondelete="SET NULL"), nullable=True
    )
    display_order: Mapped[int] = mapped_column(Integer, default=0, nullable=False)

    parent_group: Mapped["MuscleGroup | None"] = relationship(
        remote_side="MuscleGroup.id", back_populates="sub_groups"
    )
    sub_groups: Mapped[list["MuscleGroup"]] = relationship(back_populates="parent_group")
    individual_muscles: Mapped[list["IndividualMuscle"]] = relationship(back_populates="muscle_group")


class IndividualMuscle(Base):
    __tablename__ = "individual_muscles"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    muscle_group_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("muscle_groups.id", ondelete="CASCADE"), nullable=False, index=True
    )
    slug: Mapped[str] = mapped_column(String(80), unique=True, nullable=False, index=True)
    anatomical_name: Mapped[str] = mapped_column(String(160), nullable=False)
    side: Mapped[str] = mapped_column(String(16), default="bilateral", nullable=False)
    mesh_node_name: Mapped[str | None] = mapped_column(String(128), nullable=True)
    base_recovery_hours: Mapped[int] = mapped_column(Integer, default=48, nullable=False)
    is_large_muscle: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)

    muscle_group: Mapped["MuscleGroup"] = relationship(back_populates="individual_muscles")


class Exercise(Base):
    __tablename__ = "exercises"
    __table_args__ = (
        Index("ix_exercises_name", "name"),
        Index("ix_exercises_category_difficulty_loc", "category", "difficulty", "location_support"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    created_by_user_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=True, index=True
    )
    is_custom: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    slug: Mapped[str] = mapped_column(String(120), unique=True, nullable=False, index=True)
    name: Mapped[str] = mapped_column(String(160), nullable=False)
    description: Mapped[str] = mapped_column(Text, nullable=False)
    category: Mapped[str] = mapped_column(String(48), nullable=False)
    modality: Mapped[str] = mapped_column(String(32), default="weighted", nullable=False)
    difficulty: Mapped[str] = mapped_column(String(32), default="intermediate", nullable=False)
    location_support: Mapped[str] = mapped_column(String(16), default="both", nullable=False)
    equipment_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("equipment.id", ondelete="SET NULL"), nullable=True, index=True
    )
    starting_position: Mapped[str] = mapped_column(Text, nullable=False)
    movement_technique: Mapped[str] = mapped_column(Text, nullable=False)
    breathing_instructions: Mapped[str] = mapped_column(Text, nullable=False)
    common_mistakes_json: Mapped[list[str]] = mapped_column(JSON, default=list, nullable=False)
    safety_considerations: Mapped[str] = mapped_column(Text, nullable=False)
    suggested_sets: Mapped[str] = mapped_column(String(32), default="3-4", nullable=False)
    suggested_reps: Mapped[str] = mapped_column(String(32), default="8-12", nullable=False)
    source_name: Mapped[str] = mapped_column(String(64), nullable=False)
    license_spdx: Mapped[str] = mapped_column(String(64), nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    equipment = relationship("Equipment")
    muscle_mappings: Mapped[list["ExerciseMuscleMapping"]] = relationship(
        back_populates="exercise", cascade="all, delete-orphan"
    )
    media: Mapped[list["ExerciseMedia"]] = relationship(
        back_populates="exercise", cascade="all, delete-orphan", order_by="ExerciseMedia.display_order"
    )


class ExerciseMuscleMapping(Base):
    __tablename__ = "exercise_muscle_mappings"
    __table_args__ = (
        UniqueConstraint("exercise_id", "individual_muscle_id", "role", name="uq_exercise_muscle_role"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False, index=True
    )
    individual_muscle_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False, index=True
    )
    role: Mapped[str] = mapped_column(String(24), nullable=False)  # primary | secondary | stabilizer
    contribution_weight: Mapped[float] = mapped_column(Float, nullable=False)

    exercise: Mapped["Exercise"] = relationship(back_populates="muscle_mappings")
    individual_muscle: Mapped["IndividualMuscle"] = relationship()


class ExerciseMedia(Base):
    __tablename__ = "exercise_media"
    __table_args__ = (UniqueConstraint("exercise_id", "url", name="uq_exercise_media_url"),)

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False, index=True
    )
    media_type: Mapped[str] = mapped_column(String(24), nullable=False)  # mp4 | gif | image | skeletal
    url: Mapped[str] = mapped_column(String(512), nullable=False)
    caption: Mapped[str | None] = mapped_column(String(200), nullable=True)
    display_order: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    source_name: Mapped[str] = mapped_column(String(64), nullable=False)
    license_spdx: Mapped[str] = mapped_column(String(64), nullable=False)
    attribution_text: Mapped[str] = mapped_column(String(256), nullable=False)
    verified_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    exercise: Mapped["Exercise"] = relationship(back_populates="media")


class WorkoutSplit(Base):
    __tablename__ = "workout_splits"
    __table_args__ = (Index("ix_workout_splits_user_active", "user_id", "is_active"),)

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=True, index=True
    )
    name: Mapped[str] = mapped_column(String(120), nullable=False)
    split_type: Mapped[str] = mapped_column(String(48), nullable=False)
    days_per_week: Mapped[int] = mapped_column(Integer, nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    is_template: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    is_active: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=utcnow, onupdate=utcnow, nullable=False
    )

    days: Mapped[list["WorkoutDay"]] = relationship(
        back_populates="split", cascade="all, delete-orphan", order_by="WorkoutDay.day_order"
    )


class UserCustomSplit(Base):
    __tablename__ = "user_custom_splits"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True
    )
    base_split_id: Mapped[uuid.UUID | None] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_splits.id", ondelete="SET NULL"), nullable=True
    )
    custom_split_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_splits.id", ondelete="CASCADE"), nullable=False
    )
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)


class WorkoutDay(Base):
    __tablename__ = "workout_days"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    split_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_splits.id", ondelete="CASCADE"), nullable=False, index=True
    )
    day_order: Mapped[int] = mapped_column(Integer, nullable=False)
    name: Mapped[str] = mapped_column(String(120), nullable=False)
    is_rest_day: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)

    split: Mapped["WorkoutSplit"] = relationship(back_populates="days")
    scheduled_muscles: Mapped[list["ScheduledMuscle"]] = relationship(
        back_populates="workout_day", cascade="all, delete-orphan"
    )
    scheduled_exercises: Mapped[list["ScheduledExercise"]] = relationship(
        back_populates="workout_day",
        cascade="all, delete-orphan",
        order_by="ScheduledExercise.order_index",
    )


class ScheduledMuscle(Base):
    __tablename__ = "scheduled_muscles"
    __table_args__ = (
        UniqueConstraint("workout_day_id", "muscle_group_id", name="uq_day_muscle_group"),
    )

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    workout_day_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_days.id", ondelete="CASCADE"), nullable=False, index=True
    )
    muscle_group_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("muscle_groups.id", ondelete="CASCADE"), nullable=False
    )

    workout_day: Mapped["WorkoutDay"] = relationship(back_populates="scheduled_muscles")
    muscle_group: Mapped["MuscleGroup"] = relationship()


class ScheduledExercise(Base):
    __tablename__ = "scheduled_exercises"

    id: Mapped[uuid.UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True, default=uuid.uuid4)
    workout_day_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("workout_days.id", ondelete="CASCADE"), nullable=False, index=True
    )
    exercise_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True), ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False
    )
    order_index: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    target_sets: Mapped[int] = mapped_column(Integer, default=3, nullable=False)
    target_reps: Mapped[str] = mapped_column(String(32), default="8-12", nullable=False)

    workout_day: Mapped["WorkoutDay"] = relationship(back_populates="scheduled_exercises")
    exercise: Mapped["Exercise"] = relationship()
